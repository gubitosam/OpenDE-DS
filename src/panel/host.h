#pragma once

#include "panel/command_queue.h"
#include "panel/game_hud.h"
#include "panel/menus.h"

#include <atomic>
#include <cstdint>
#include <deque>
#include <functional>
#include <string>
#include <string_view>
#include <unordered_map>
#include <utility>
#include <vector>

namespace dx {
    class UObject;
}

namespace panel {
    enum class Tab : int32_t {
        Hidden = -1,
        Hud = 0,
        Inventory,
        Augmentations,
        Health,
        Skills,
        Data,
        Count,
    };

    // The game thread's end of the panel: sends snapshots out, carries out queued commands.
    // Costs one atomic read per frame while no panel is showing.
    class Host {
    public:
        // Called on the game thread with a section name and its JSON.
        using Sink = std::function<void(std::string_view section, const std::string& json)>;

        // Called on the game thread with a texture the panel asked for. No pixels when it
        // cannot be shown.
        using TextureSink = std::function<void(const std::string& path, uint32_t width, uint32_t height, const std::vector<uint8_t>& rgba)>;

        static constexpr double HudInterval = 0.1;
        static constexpr double TabInterval = 0.2;
        // A font of the game as a TrueType file, or no bytes if there is no such font.
        using FontSink = std::function<void(const std::string& path, const std::vector<uint8_t>& file)>;

        // Decoding is spread over frames, so opening a tab full of icons does not stall one.
        static constexpr int TexturesPerFrame = 2;
        // A tap answered later than this would surprise the player more than one that is lost.
        static constexpr double MaxCommandAge = 1.0;

        void setSink(Sink newSink) { sink = std::move(newSink); }
        void setFontSink(FontSink newSink) { fontSink = std::move(newSink); }
        void setTextureSink(TextureSink newSink) { textureSink = std::move(newSink); }

        // Any thread.
        void showTab(Tab tab);
        // Parts of the game's HUD to hide while the panel is visible, as HudPart bits.
        void hideHud(uint32_t parts) { hudParts = parts; }
        // Menus of the original that the panel shows instead of the game screen, as MovedMenu bits.
        void moveMenus(uint32_t menus) { movedMenus = menus; }
        // While this is true the game's text fields use the panel's keyboard and no other.
        bool takesKeyboard() const { return visibleTab != Tab::Hidden; }
        // Game thread. The player asked for a keyboard for the focused field.
        void requestKeyboard() { keyboardRequests++; }
        bool send(std::string_view command, double now) { return commands.push(command, now); }

        // Game thread. `player` may be null or any pawn.
        void tick(dx::UObject* player, double now);
        // Before a map is unloaded: object handles in older snapshots become invalid.
        void beginMapChange();
        uint32_t epoch() const { return currentEpoch; }

        /** What the panel has cost the game thread since the last call. */
        struct Cost {
            int frames = 0;
            double totalMs = 0;
            double worstMs = 0;
        };
        Cost takeCost() { return std::exchange(cost, {}); }

    private:
        void update(dx::UObject* pawn, double now);
        void runCommands(dx::UObject* player, double now);
        // Requests that only read. They work while actions are refused.
        bool answer(dx::UObject* player, const Command& command);
        void sendTextures();
        void publish(std::string_view section, const std::string& json);

        Sink sink;
        TextureSink textureSink;
        FontSink fontSink;
        struct WantedTexture {
            std::string path;
            /** Icons are drawn over the panel, so palette entry 0 is see-through, like the original's masked style. */
            bool icon = false;
        };
        std::deque<WantedTexture> wantedTextures;
        CommandQueue commands;
        std::atomic<uint32_t> hudParts { 0 };
        std::atomic<uint32_t> movedMenus { 0 };
        GameHud gameHud;
        std::atomic<Tab> visibleTab { Tab::Hidden };
        // Set when a panel appears, so that it gets every section even if nothing changed.
        std::atomic<bool> resend { false };
        uint32_t currentEpoch = 1;
        uint32_t keyboardRequests = 0;
        Cost cost;
        double nextHud = 0;
        double nextTab = 0;
        std::unordered_map<std::string, std::string> sent;
    };

    // The one instance the game and the Android bridge share.
    Host& host();
}
