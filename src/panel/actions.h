#pragma once

#include "panel/command_queue.h"

namespace dx {
    class UObject;
}

namespace panel::actions {
    // Carries out one command through the game's own script functions. The caller has checked
    // the epoch, the age and currentBlock(). False when the command is unknown or not allowed.
    bool perform(dx::UObject* player, const Command& command);
}
