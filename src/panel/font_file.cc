#include "panel/font_file.h"

#include "engine/canvas.h"
#include "engine/resources.h"

#include <algorithm>
#include <array>
#include <cstddef>
#include <exception>
#include <map>
#include <string>
#include <utility>

namespace panel {
    namespace {
        class Bytes {
        public:
            void u8(int value)
            {
                data.push_back(static_cast<uint8_t>(value));
            }

            void u16(int value)
            {
                u8((value >> 8) & 255);
                u8(value & 255);
            }

            void u32(uint32_t value)
            {
                u16(static_cast<int>(value >> 16));
                u16(static_cast<int>(value & 65535));
            }

            void append(const std::vector<uint8_t>& more)
            {
                data.insert(data.end(), more.begin(), more.end());
            }

            void align()
            {
                while (data.size() % 4 != 0) {
                    data.push_back(0);
                }
            }

            size_t size() const
            {
                return data.size();
            }

            std::vector<uint8_t> data;
        };

        // A filled rectangle in font pixels, counted from the top left of the character's cell.
        struct Run {
            int left = 0;
            int right = 0;
            int top = 0;
            int bottom = 0;
        };

        struct Shape {
            int unicode = 0;
            int advance = 0;
            std::vector<Run> runs;
        };

        // Windows-1252 differs from Unicode only here. 0 is unassigned.
        constexpr std::array<int, 32> UpperControls = {
            0x20ac, 0, 0x201a, 0x0192, 0x201e, 0x2026, 0x2020, 0x2021, 0x02c6, 0x2030, 0x0160, 0x2039, 0x0152, 0, 0x017d, 0,
            0, 0x2018, 0x2019, 0x201c, 0x201d, 0x2022, 0x2013, 0x2014, 0x02dc, 0x2122, 0x0161, 0x203a, 0x0153, 0, 0x017e, 0x0178
        };

        std::vector<Run> runsOf(const std::vector<uint8_t>& rgba, int textureWidth, int textureHeight, const dx::FontCharacter& character)
        {
            std::vector<Run> runs;
            auto lit = [&](int x, int y) {
                int column = character.u + x;
                int row = character.v + y;
                if (column < 0 || row < 0 || column >= textureWidth || row >= textureHeight) {
                    return false;
                }
                size_t at = (static_cast<size_t>(row) * static_cast<size_t>(textureWidth) + static_cast<size_t>(column)) * 4;
                // Brightness, because some fonts carry a dark shadow in the same picture.
                return std::max({ rgba[at], rgba[at + 1], rgba[at + 2] }) >= 128 && rgba[at + 3] != 0;
            };
            for (int y = 0; y < character.height; y++) {
                for (int x = 0; x < character.width; x++) {
                    if (!lit(x, y)) {
                        continue;
                    }
                    int start = x;
                    while (x < character.width && lit(x, y)) {
                        x++;
                    }
                    auto above = std::ranges::find_if(runs, [&](const Run& run) { return run.bottom == y && run.left == start && run.right == x; });
                    if (above != runs.end()) {
                        above->bottom++;
                    } else {
                        runs.push_back({ start, x, y, y + 1 });
                    }
                }
            }
            return runs;
        }

        std::vector<Shape> shapesOf(const dx::UFont& font)
        {
            std::map<dx::UTexture*, std::vector<uint8_t>> pictures;
            std::vector<Shape> shapes;
            for (int code = 32; code < 256; code++) {
                int unicode = code >= 128 && code < 160 ? UpperControls[static_cast<size_t>(code - 128)] : code;
                dx::UTexture* texture = nullptr;
                const dx::FontCharacter* character = font.glyph(static_cast<uint8_t>(code), &texture);
                if (unicode == 0 || !character || !texture || !texture->decodable()) {
                    continue;
                }
                auto [picture, isNew] = pictures.try_emplace(texture);
                if (isNew) {
                    picture->second = texture->rgba(0);
                }
                int width = static_cast<int>(texture->mips[0].width);
                int height = static_cast<int>(texture->mips[0].height);
                if (picture->second.size() < static_cast<size_t>(width) * static_cast<size_t>(height) * 4) {
                    continue;
                }
                shapes.push_back({ unicode, character->width, runsOf(picture->second, width, height, *character) });
            }
            // The character map has to be in order of code point.
            std::ranges::sort(shapes, {}, &Shape::unicode);
            return shapes;
        }

        std::vector<uint8_t> outline(const Shape& shape, int baseline)
        {
            Bytes glyph;
            if (shape.runs.empty()) {
                return glyph.data;
            }
            Run box = shape.runs.front();
            for (const Run& run : shape.runs) {
                box = { std::min(box.left, run.left), std::max(box.right, run.right), std::min(box.top, run.top), std::max(box.bottom, run.bottom) };
            }
            auto up = [baseline](int row) { return (baseline - row) * FontPixel; };
            glyph.u16(static_cast<int>(shape.runs.size()));
            glyph.u16(box.left * FontPixel);
            glyph.u16(up(box.bottom));
            glyph.u16(box.right * FontPixel);
            glyph.u16(up(box.top));
            for (size_t i = 0; i < shape.runs.size(); i++) {
                glyph.u16(static_cast<int>(i * 4 + 3));
            }
            glyph.u16(0);
            for (size_t i = 0; i < shape.runs.size() * 4; i++) {
                glyph.u8(1);
            }
            // Coordinates are differences. Clockwise, which is what counts as filled.
            int last = 0;
            for (const Run& run : shape.runs) {
                for (int x : { run.left, run.left, run.right, run.right }) {
                    glyph.u16(x * FontPixel - last);
                    last = x * FontPixel;
                }
            }
            last = 0;
            for (const Run& run : shape.runs) {
                for (int y : { up(run.bottom), up(run.top), up(run.top), up(run.bottom) }) {
                    glyph.u16(y - last);
                    last = y;
                }
            }
            glyph.align();
            return glyph.data;
        }

        std::vector<uint8_t> characterMap(const std::vector<Shape>& shapes)
        {
            Bytes map;
            int segments = static_cast<int>(shapes.size()) + 1;
            int power = 1;
            int log = 0;
            while (power * 2 <= segments) {
                power *= 2;
                log++;
            }
            map.u16(0);
            map.u16(1);
            map.u16(3); // Windows, Unicode
            map.u16(1);
            map.u32(12);
            map.u16(4);
            map.u16(16 + segments * 8);
            map.u16(0);
            map.u16(segments * 2);
            map.u16(power * 2);
            map.u16(log);
            map.u16((segments - power) * 2);
            for (const Shape& shape : shapes) {
                map.u16(shape.unicode);
            }
            map.u16(0xffff);
            map.u16(0);
            for (const Shape& shape : shapes) {
                map.u16(shape.unicode);
            }
            map.u16(0xffff);
            for (size_t i = 0; i < shapes.size(); i++) {
                map.u16(static_cast<int>(i) + 1 - shapes[i].unicode);
            }
            map.u16(1);
            for (int i = 0; i < segments; i++) {
                map.u16(0);
            }
            return map.data;
        }

        std::vector<uint8_t> names()
        {
            // Family, style, full name and PostScript name.
            const std::array<std::pair<int, std::string>, 4> entries = { { { 1, "Panel" }, { 2, "Regular" }, { 4, "Panel" }, { 6, "Panel" } } };
            Bytes table;
            Bytes text;
            table.u16(0);
            table.u16(static_cast<int>(entries.size()));
            table.u16(static_cast<int>(6 + entries.size() * 12));
            for (const auto& [id, value] : entries) {
                table.u16(3);
                table.u16(1);
                table.u16(0x409);
                table.u16(id);
                table.u16(static_cast<int>(value.size() * 2));
                table.u16(static_cast<int>(text.size()));
                for (char c : value) {
                    text.u16(c);
                }
            }
            table.append(text.data);
            return table.data;
        }

        uint32_t checksum(const std::vector<uint8_t>& data)
        {
            uint32_t sum = 0;
            for (size_t i = 0; i < data.size(); i++) {
                sum += static_cast<uint32_t>(data[i]) << (24 - 8 * (i % 4));
            }
            return sum;
        }

        std::vector<uint8_t> assemble(const std::map<std::string, std::vector<uint8_t>>& tables)
        {
            int count = static_cast<int>(tables.size());
            int power = 1;
            int log = 0;
            while (power * 2 <= count) {
                power *= 2;
                log++;
            }
            Bytes file;
            file.u32(0x00010000);
            file.u16(count);
            file.u16(power * 16);
            file.u16(log);
            file.u16((count - power) * 16);
            size_t offset = 12 + tables.size() * 16;
            size_t head = 0;
            for (const auto& [tag, data] : tables) {
                for (char c : tag) {
                    file.u8(c);
                }
                file.u32(checksum(data));
                file.u32(static_cast<uint32_t>(offset));
                file.u32(static_cast<uint32_t>(data.size()));
                if (tag == "head") {
                    head = offset;
                }
                offset += (data.size() + 3) / 4 * 4;
            }
            for (const auto& [tag, data] : tables) {
                file.append(data);
                file.align();
            }
            uint32_t adjustment = 0xb1b0afbaU - checksum(file.data);
            for (size_t i = 0; i < 4; i++) {
                file.data[head + 8 + i] = static_cast<uint8_t>(adjustment >> (24 - 8 * i));
            }
            return file.data;
        }
    }

    std::vector<uint8_t> trueTypeFile(const dx::UFont& font)
    {
        std::vector<Shape> shapes;
        try {
            shapes = shapesOf(font);
        } catch (const std::exception&) {
            return {};
        }
        int height = static_cast<int>(dx::textHeight(const_cast<dx::UFont*>(&font)));
        auto capital = std::ranges::find(shapes, int { 'H' }, &Shape::unicode);
        if (height <= 0 || capital == shapes.end() || capital->runs.empty()) {
            return {};
        }
        int baseline = std::ranges::max(capital->runs, {}, &Run::bottom).bottom;
        int capitals = baseline - std::ranges::min(capital->runs, {}, &Run::top).top;

        // Character 0 stands for everything the font lacks. Android takes those from its own fonts.
        shapes.insert(shapes.begin(), Shape { 0, capital->advance, {} });
        Bytes glyphs;
        Bytes offsets;
        Bytes metrics;
        size_t mostContours = 0;
        int widest = 0;
        for (const Shape& shape : shapes) {
            offsets.u32(static_cast<uint32_t>(glyphs.size()));
            glyphs.append(outline(shape, baseline));
            metrics.u16(shape.advance * FontPixel);
            metrics.u16(shape.runs.empty() ? 0 : std::ranges::min(shape.runs, {}, &Run::left).left * FontPixel);
            mostContours = std::max(mostContours, shape.runs.size());
            widest = std::max(widest, shape.advance);
        }
        offsets.u32(static_cast<uint32_t>(glyphs.size()));
        int count = static_cast<int>(shapes.size());
        shapes.erase(shapes.begin());
        int ascent = baseline * FontPixel;
        int descent = (height - baseline) * FontPixel;

        Bytes head;
        head.u32(0x00010000);
        head.u32(0x00010000);
        head.u32(0); // the whole file's checksum, set last
        head.u32(0x5f0f3cf5);
        head.u16(3);
        head.u16(height * FontPixel);
        for (int i = 0; i < 4; i++) {
            head.u32(0); // dates
        }
        head.u16(0);
        head.u16(-descent);
        head.u16(widest * FontPixel);
        head.u16(ascent);
        head.u16(0);
        head.u16(8);
        head.u16(2);
        head.u16(1); // long offsets
        head.u16(0);

        Bytes horizontal;
        horizontal.u32(0x00010000);
        horizontal.u16(ascent);
        horizontal.u16(-descent);
        horizontal.u16(0);
        horizontal.u16(widest * FontPixel);
        horizontal.u16(0);
        horizontal.u16(0);
        horizontal.u16(widest * FontPixel);
        horizontal.u16(1);
        for (int i = 0; i < 7; i++) {
            horizontal.u16(0);
        }
        horizontal.u16(count);

        Bytes limits;
        limits.u32(0x00010000);
        limits.u16(count);
        limits.u16(static_cast<int>(mostContours * 4));
        limits.u16(static_cast<int>(mostContours));
        limits.u16(0);
        limits.u16(0);
        limits.u16(2);
        for (int i = 0; i < 8; i++) {
            limits.u16(0);
        }

        Bytes style;
        style.u16(4);
        style.u16(widest * FontPixel / 2);
        style.u16(400);
        style.u16(5);
        for (int i = 0; i < 12; i++) {
            style.u16(0);
        }
        for (int i = 0; i < 10; i++) {
            style.u8(0);
        }
        style.u32(3); // Latin
        style.u32(0);
        style.u32(0);
        style.u32(0);
        style.u32(0x20202020);
        style.u16(0x40);
        style.u16(shapes.front().unicode);
        style.u16(shapes.back().unicode);
        style.u16(ascent);
        style.u16(-descent);
        style.u16(0);
        style.u16(ascent);
        style.u16(descent);
        style.u32(1);
        style.u32(0);
        style.u16(capitals * FontPixel);
        style.u16(capitals * FontPixel);
        style.u16(0);
        style.u16(32);
        style.u16(1);

        Bytes post;
        post.u32(0x00030000);
        for (int i = 0; i < 7; i++) {
            post.u32(0);
        }

        return assemble({
            { "OS/2", style.data },
            { "cmap", characterMap(shapes) },
            { "glyf", glyphs.data },
            { "head", head.data },
            { "hhea", horizontal.data },
            { "hmtx", metrics.data },
            { "loca", offsets.data },
            { "maxp", limits.data },
            { "name", names() },
            { "post", post.data },
        });
    }
}
