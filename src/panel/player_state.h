#pragma once

#include <cstdint>

namespace dx {
    class UObject;
}

namespace panel {
    // Why the panel may look but not touch. The original has no way to open the inventory or
    // press a belt key in these situations either.
    enum class Block : uint8_t {
        None,
        NoPlayer,
        Dead,
        Conversation,
        Menu,
        Restricted,
    };

    // The DeusExPlayer, or null for any other pawn (spectators, other games' player classes).
    dx::UObject* deusExPlayer(dx::UObject* pawn);
    Block currentBlock(dx::UObject* player);
    const char* blockName(Block block);
}
