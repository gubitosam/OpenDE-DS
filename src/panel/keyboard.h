#pragma once

#include "core/objects.h"
#include "panel/command_queue.h"

#include <cstdint>
#include <string>

// Typing into whatever text field of the game is open, wherever that field is shown. While the
// panel is visible it has the only keyboard: neither Android's nor the gamepad's is on the game screen.
namespace panel::keyboard {
    // The field and what is in it, as JSON. An "id" of -1 means that nothing needs a keyboard, or
    // that the field is in a moved menu, which comes with its own.
    // `requests` changes when the player taps the field again, which brings a hidden keyboard back.
    std::string snapshot(dx::UObject* player, uint32_t moved, uint32_t requests);

    // The keyboard that the gamepad opened, or null. It still takes the gamepad's buttons, and
    // the panel shows which key it is on.
    dx::UObject* gamepadKeyboard();

    // Commands: kbtype, kberase, kbenter, kbclose, each with the field they are meant for.
    // False if the verb is not one of these.
    bool perform(const Command& command);
}
