#pragma once

#include "core/objects.h"

#include <cstdint>

namespace panel {
    // Parts of the game's own HUD that the panel shows as well. The numbers are also in Settings.java.
    enum HudPart : uint32_t {
        HudBelt = 1,
        HudHealth = 2,
        HudAmmo = 4,
        HudActiveItems = 8,
    };

    // Hides parts of the HUD the way the original's own options do, but without touching the
    // options themselves, which are saved with the player's settings.
    class GameHud {
    public:
        // Every frame, because the original shows its HUD again after menus and conversations.
        void hide(dx::UObject* player, uint32_t parts);

    private:
        uint32_t hidden = 0;
    };
}
