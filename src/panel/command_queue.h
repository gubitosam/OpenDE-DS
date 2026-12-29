#pragma once

#include <cstddef>
#include <cstdint>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace panel {
    // One request from the panel, such as "7 equip 1234" or "7 note.add 0 some text".
    // The first word is the epoch of the snapshot the player was looking at. Object handles are
    // only meaningful within one epoch, because loading a map recreates every object.
    struct Command {
        uint32_t epoch = 0;
        std::string verb;
        std::vector<int64_t> args;
        // Everything after the leading numbers, for verbs that carry text.
        std::string text;
        double time = 0;

        int64_t arg(size_t index, int64_t fallback = -1) const
        {
            return index < args.size() ? args[index] : fallback;
        }
    };

    std::optional<Command> parseCommand(std::string_view line);

    // Written by the Android UI thread, drained by the game thread.
    class CommandQueue {
    public:
        static constexpr size_t Capacity = 64;

        // False when the line is malformed or the game has stopped draining the queue.
        bool push(std::string_view line, double now);
        std::vector<Command> drain();
        void clear();

    private:
        std::mutex mutex;
        std::vector<Command> commands;
    };
}
