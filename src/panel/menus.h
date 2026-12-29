#pragma once

#include "core/objects.h"
#include "panel/command_queue.h"

#include <cstdint>
#include <string>

namespace panel {
    // Menus of the original that can move to the panel, each by its own setting.
    // The numbers are also in Settings.java.
    enum MovedMenu : uint32_t {
        MenuChoices = 1,
        MenuPickups = 2,
        MenuKeypads = 4,
        MenuComputers = 8,
        MenuHacking = 16,
    };

    // The original menu always exists and does all the work. The panel shows what is in it, and a
    // tap there presses the menu's own button. Only the drawing on the game screen is left out.
    namespace menus {
        // What the panel should show, as JSON, and which windows the game screen should not draw.
        // An empty "kind" means that no moved menu is open.
        std::string snapshot(dx::UObject* player, uint32_t moved);
        // `keyboard` is one more window to leave out, or null.
        void leaveOutOnGameScreen(dx::UObject* player, uint32_t moved, dx::UObject* keyboard);
        // Whether a window is part of a moved menu that is open now.
        bool shows(dx::UObject* player, uint32_t moved, dx::UObject* window);

        // Commands for a moved menu: press, row, focus, type, erase, enter, close.
        // False if the verb is not one of these.
        bool perform(dx::UObject* player, uint32_t moved, const Command& command);
    }
}
