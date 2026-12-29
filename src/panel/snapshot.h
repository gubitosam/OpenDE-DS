#pragma once

#include <string>

namespace dx {
    class UObject;
}

// Read-only views of the game for the panel, as JSON. Game thread only.
// `player` is the DeusExPlayer. None of these may change the game.
namespace panel::snapshot {
    std::string hud(dx::UObject* player);
}
