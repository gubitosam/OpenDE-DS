#include "panel/json.h"

#include <array>
#include <cmath>
#include <cstdio>

namespace panel {
    namespace {
        // Code points of Windows-1252 0x80..0x9f; 0 marks the five unassigned bytes.
        constexpr std::array<uint16_t, 32> HighControls = {
            0x20ac, 0, 0x201a, 0x0192, 0x201e, 0x2026, 0x2020, 0x2021, 0x02c6, 0x2030, 0x0160, 0x2039, 0x0152, 0, 0x017d, 0,
            0, 0x2018, 0x2019, 0x201c, 0x201d, 0x2022, 0x2013, 0x2014, 0x02dc, 0x2122, 0x0161, 0x203a, 0x0153, 0, 0x017e, 0x0178
        };

        void appendUtf8(std::string& out, uint32_t code)
        {
            if (code < 0x80) {
                out += static_cast<char>(code);
            } else if (code < 0x800) {
                out += static_cast<char>(0xc0 | (code >> 6));
                out += static_cast<char>(0x80 | (code & 0x3f));
            } else {
                out += static_cast<char>(0xe0 | (code >> 12));
                out += static_cast<char>(0x80 | ((code >> 6) & 0x3f));
                out += static_cast<char>(0x80 | (code & 0x3f));
            }
        }
    }

    std::string toUtf8(std::string_view text)
    {
        std::string out;
        out.reserve(text.size());
        for (char raw : text) {
            uint32_t code = static_cast<unsigned char>(raw);
            if (code >= 0x80 && code < 0xa0) {
                code = HighControls[code - 0x80];
            }
            if (code != 0) {
                appendUtf8(out, code);
            }
        }
        return out;
    }

    std::string fromUtf8(std::string_view text)
    {
        std::string out;
        for (size_t i = 0; i < text.size();) {
            uint32_t lead = static_cast<unsigned char>(text[i]);
            size_t extra = lead >= 0xf0 ? 3 : (lead >= 0xe0 ? 2 : (lead >= 0xc0 ? 1 : 0));
            uint32_t code = extra == 3 ? lead & 0x07 : (extra == 2 ? lead & 0x0f : (extra == 1 ? lead & 0x1f : lead));
            for (size_t j = 1; j <= extra && i + j < text.size(); j++) {
                code = (code << 6) | (static_cast<unsigned char>(text[i + j]) & 0x3f);
            }
            i += extra + 1;
            if (code < 0x80 || (code >= 0xa0 && code <= 0xff)) {
                out += static_cast<char>(code);
                continue;
            }
            char found = '?';
            for (size_t j = 0; j < HighControls.size(); j++) {
                if (HighControls[j] != 0 && HighControls[j] == code) {
                    found = static_cast<char>(0x80 + j);
                }
            }
            out += found;
        }
        return out;
    }

    void JsonWriter::separate()
    {
        if (needComma) {
            out += ',';
        }
        needComma = true;
    }

    JsonWriter& JsonWriter::beginObject()
    {
        separate();
        out += '{';
        needComma = false;
        return *this;
    }

    JsonWriter& JsonWriter::endObject()
    {
        out += '}';
        needComma = true;
        return *this;
    }

    JsonWriter& JsonWriter::beginArray()
    {
        separate();
        out += '[';
        needComma = false;
        return *this;
    }

    JsonWriter& JsonWriter::endArray()
    {
        out += ']';
        needComma = true;
        return *this;
    }

    JsonWriter& JsonWriter::key(std::string_view name)
    {
        separate();
        out += '"';
        out += name;
        out += "\":";
        needComma = false;
        return *this;
    }

    JsonWriter& JsonWriter::value(std::string_view gameText)
    {
        separate();
        out += '"';
        std::string utf8 = toUtf8(gameText);
        for (size_t i = 0; i < utf8.size(); i++) {
            char c = utf8[i];
            unsigned char byte = static_cast<unsigned char>(c);
            if (c == '|' && i + 1 < utf8.size() && utf8[i + 1] == 'n') {
                // The game's own line break.
                out += "\\n";
                i++;
            } else if (c == '"' || c == '\\') {
                out += '\\';
                out += c;
            } else if (c == '\n') {
                out += "\\n";
            } else if (byte < 0x20) {
                char escaped[8];
                std::snprintf(escaped, sizeof(escaped), "\\u%04x", static_cast<unsigned>(byte));
                out += escaped;
            } else {
                out += c;
            }
        }
        out += '"';
        return *this;
    }

    JsonWriter& JsonWriter::value(int64_t number)
    {
        separate();
        out += std::to_string(number);
        return *this;
    }

    JsonWriter& JsonWriter::value(bool flag)
    {
        separate();
        out += flag ? "true" : "false";
        return *this;
    }

    JsonWriter& JsonWriter::value(float number)
    {
        separate();
        // The Android build uses -ffast-math, so test the range instead of isfinite.
        double limited = (number > -1.0e9f && number < 1.0e9f) ? static_cast<double>(number) : 0.0;
        char text[32];
        std::snprintf(text, sizeof(text), "%.1f", limited);
        out += text;
        return *this;
    }

    JsonWriter& JsonWriter::null()
    {
        separate();
        out += "null";
        return *this;
    }
}
