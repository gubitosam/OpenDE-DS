#include "panel/game_hud.h"

#include "extension/extension.h"
#include "panel/script_access.h"

namespace panel {
    namespace {
        struct Part {
            HudPart bit;
            const char* window;
            // The variable that SetVisibility changes. Two of the windows show and hide themselves
            // all the time and keep the wish in a variable of their own.
            const char* visible;
        };

        constexpr Part Parts[] = {
            { HudBelt, "belt", "bIsVisible" },
            { HudHealth, "hit", "bVisible" },
            { HudAmmo, "ammo", "bVisible" },
            { HudActiveItems, "activeItems", "bIsVisible" },
        };
    }

    void GameHud::hide(dx::UObject* player, uint32_t parts)
    {
        if (parts == 0 && hidden == 0) {
            return;
        }
        dx::UObject* hud = script::actor(dx::extension::rootWindow(), "hud");
        if (!player || !hud) {
            return;
        }
        if ((hidden & ~parts) != 0) {
            // Goes back to what the player's own options say.
            dx::vm::Call(hud, "UpdateSettings").obj(player).run();
        }
        hidden = parts;
        for (const Part& part : Parts) {
            dx::UObject* window = (parts & part.bit) ? script::actor(hud, part.window) : nullptr;
            if (window && script::flag(window, part.visible)) {
                dx::vm::Call(window, "SetVisibility").b(false).run();
            }
        }
    }
}
