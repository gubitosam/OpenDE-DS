#pragma once

#include <cstdint>
#include <string>
#include <string_view>

namespace panel {
    // Deus Ex strings are Windows-1252. The panel receives UTF-8.
    std::string toUtf8(std::string_view text);
    // The reverse, for text typed on the panel. Characters the game cannot store become '?'.
    std::string fromUtf8(std::string_view text);

    class JsonWriter {
    public:
        JsonWriter& beginObject();
        JsonWriter& endObject();
        JsonWriter& beginArray();
        JsonWriter& endArray();
        JsonWriter& key(std::string_view name);
        JsonWriter& value(std::string_view gameText);
        JsonWriter& value(const char* gameText) { return value(std::string_view(gameText)); }
        JsonWriter& value(int64_t number);
        JsonWriter& value(int32_t number) { return value(static_cast<int64_t>(number)); }
        JsonWriter& value(uint32_t number) { return value(static_cast<int64_t>(number)); }
        JsonWriter& value(bool flag);
        // Rounded to one decimal, so tiny changes do not produce a new snapshot.
        JsonWriter& value(float number);
        JsonWriter& null();

        template <typename T>
        JsonWriter& field(std::string_view name, const T& item)
        {
            key(name);
            return value(item);
        }

        const std::string& text() const { return out; }

    private:
        void separate();

        std::string out;
        bool needComma = false;
    };
}
