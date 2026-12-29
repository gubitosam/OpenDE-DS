#pragma once

#include <cstdint>
#include <string>

namespace dx {
    class UObject;
}

// Read-only views of the game for the panel, as JSON. Game thread only.
// `player` is the DeusExPlayer and may be null only for hud(). None of these may change the game.
namespace panel::snapshot {
    std::string hud(dx::UObject* player);
    std::string inventory(dx::UObject* player);
    std::string augmentations(dx::UObject* player);
    std::string health(dx::UObject* player);
    std::string skills(dx::UObject* player);
    std::string data(dx::UObject* player);

    // The original's description of one item, augmentation or skill, or the text of one
    // conversation. Empty when the object is gone.
    std::string details(dx::UObject* player, int64_t handle);
}
