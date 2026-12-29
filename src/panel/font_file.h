#pragma once

#include <cstdint>
#include <vector>

namespace dx {
    class UFont;
}

// The game's bitmap fonts as a TrueType file, one outline per run of pixels, so that Android can
// lay out text in them. The file is made from the player's own copy of the game while it runs.
namespace panel {
    // Units per font pixel. The em is the line height, so a text size of n line heights draws
    // each font pixel as n screen pixels.
    constexpr int FontPixel = 64;

    // Empty when the font has no usable characters.
    std::vector<uint8_t> trueTypeFile(const dx::UFont& font);
}
