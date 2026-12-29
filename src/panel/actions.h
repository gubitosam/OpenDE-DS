#pragma once

#include "panel/command_queue.h"

namespace dx {
    class UObject;
}

namespace panel::actions {
    // Carries out one command through the game's own script functions. The caller has checked
    // the epoch, the age and currentBlock(). False when the command is unknown or not allowed.
    // Items the player starts with have no place in the grid until the original's inventory screen
    // opens and finds them one. The panel shows the grid without that screen, so it does the same.
    void placeNewItems(dx::UObject* player);

    bool perform(dx::UObject* player, const Command& command);
}
