#include "panel/command_queue.h"

#include <charconv>
#include <utility>

namespace panel {
    namespace {
        std::string_view nextWord(std::string_view& rest)
        {
            size_t end = rest.find(' ');
            std::string_view word = rest.substr(0, end);
            rest = end == std::string_view::npos ? std::string_view() : rest.substr(end + 1);
            return word;
        }

        template <typename T>
        bool parseNumber(std::string_view word, T& number)
        {
            auto [end, error] = std::from_chars(word.data(), word.data() + word.size(), number);
            return error == std::errc() && end == word.data() + word.size() && !word.empty();
        }
    }

    std::optional<Command> parseCommand(std::string_view line)
    {
        Command command;
        std::string_view rest = line;
        if (!parseNumber(nextWord(rest), command.epoch)) {
            return std::nullopt;
        }
        command.verb = nextWord(rest);
        if (command.verb.empty()) {
            return std::nullopt;
        }
        while (!rest.empty()) {
            std::string_view remaining = rest;
            int64_t number = 0;
            if (!parseNumber(nextWord(remaining), number)) {
                break;
            }
            command.args.push_back(number);
            rest = remaining;
        }
        command.text = rest;
        return command;
    }

    bool CommandQueue::push(std::string_view line, double now)
    {
        std::optional<Command> command = parseCommand(line);
        if (!command) {
            return false;
        }
        command->time = now;
        std::lock_guard<std::mutex> lock(mutex);
        if (commands.size() >= Capacity) {
            return false;
        }
        commands.push_back(std::move(*command));
        return true;
    }

    std::vector<Command> CommandQueue::drain()
    {
        std::lock_guard<std::mutex> lock(mutex);
        return std::exchange(commands, {});
    }

    void CommandQueue::clear()
    {
        std::lock_guard<std::mutex> lock(mutex);
        commands.clear();
    }
}
