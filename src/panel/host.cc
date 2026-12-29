#include "panel/host.h"

#include "core/objects.h"
#include "engine/resources.h"
#include "panel/actions.h"
#include "panel/font_file.h"
#include "panel/keyboard.h"
#include "panel/player_state.h"
#include "panel/snapshot.h"

#include <algorithm>
#include <chrono>
#include <exception>

namespace panel {
    namespace {
        struct TabSection {
            Tab tab;
            const char* section;
            std::string (*build)(dx::UObject* player);
        };

        constexpr TabSection TabSections[] = {
            { Tab::Inventory, "inventory", snapshot::inventory },
            { Tab::Augmentations, "augs", snapshot::augmentations },
            { Tab::Health, "health", snapshot::health },
            { Tab::Skills, "skills", snapshot::skills },
            { Tab::Data, "data", snapshot::data },
        };
    }

    void Host::showTab(Tab tab)
    {
        if (tab < Tab::Hidden || tab >= Tab::Count) {
            tab = Tab::Hidden;
        }
        visibleTab = tab;
        resend = true;
    }

    void Host::tick(dx::UObject* pawn, double now)
    {
        if (visibleTab == Tab::Hidden) {
            // The panel may have slept or gone away. Its parts of the HUD come back.
            gameHud.hide(deusExPlayer(pawn), 0);
            menus::leaveOutOnGameScreen(nullptr, 0, nullptr);
            return;
        }
        auto start = std::chrono::steady_clock::now();
        update(pawn, now);
        double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - start).count();
        cost.frames++;
        cost.totalMs += ms;
        cost.worstMs = std::max(cost.worstMs, ms);
    }

    void Host::update(dx::UObject* pawn, double now)
    {
        if (resend.exchange(false)) {
            sent.clear();
            nextHud = 0;
            nextTab = 0;
        }
        dx::UObject* player = deusExPlayer(pawn);
        runCommands(player, now);
        gameHud.hide(player, hudParts);
        menus::leaveOutOnGameScreen(player, movedMenus, keyboard::gamepadKeyboard());
        if (now >= nextHud) {
            nextHud = now + HudInterval;
            publish("hud", snapshot::hud(player));
            publish("keyboard", keyboard::snapshot(player, movedMenus, keyboardRequests));
            if (movedMenus != 0 && player) {
                publish("menu", menus::snapshot(player, movedMenus));
            }
        }
        if (player && now >= nextTab) {
            nextTab = now + TabInterval;
            Tab tab = visibleTab;
            // Not under an open menu, which may be the original's inventory with an item in its hand.
            Block block = currentBlock(player);
            if (tab == Tab::Inventory && block != Block::Menu && block != Block::Dead) {
                actions::placeNewItems(player);
            }
            for (const TabSection& section : TabSections) {
                if (section.tab == tab) {
                    publish(section.section, section.build(player));
                }
            }
        }
        sendTextures();
    }

    bool Host::answer(dx::UObject* player, const Command& command)
    {
        if (command.verb == "info") {
            std::string text = player ? snapshot::details(player, command.arg(0)) : std::string();
            if (!text.empty()) {
                sent.erase("info");
                publish("info", text);
            }
            return true;
        }
        if (command.verb == "icon" || command.verb == "image") {
            wantedTextures.push_back({ command.text, command.verb == "icon" });
            return true;
        }
        if (command.verb == "font") {
            auto* font = dx::cast<dx::UFont>(dx::objects::loadObject(command.text, dx::objects::findClass("Engine.Font")));
            if (fontSink) {
                // No bytes for an unknown font, so the panel does not ask again.
                fontSink(command.text, font ? trueTypeFile(*font) : std::vector<uint8_t>());
            }
            return true;
        }
        return false;
    }

    void Host::sendTextures()
    {
        for (int i = 0; i < TexturesPerFrame && !wantedTextures.empty(); i++) {
            auto [path, icon] = std::move(wantedTextures.front());
            wantedTextures.pop_front();
            uint32_t width = 0;
            uint32_t height = 0;
            std::vector<uint8_t> pixels;
            auto* texture = dx::cast<dx::UTexture>(dx::objects::loadObject(path, dx::objects::findClass("Engine.Texture")));
            if (texture && texture->decodable()) {
                try {
                    pixels = texture->rgba(0);
                    const auto& indices = texture->mips[0].data;
                    if (icon && texture->palette() && indices.size() * 4 == pixels.size()) {
                        for (size_t p = 0; p < indices.size(); p++) {
                            if (indices[p] == 0) {
                                pixels[p * 4 + 3] = 0;
                            }
                        }
                    }
                    width = texture->mips[0].width;
                    height = texture->mips[0].height;
                } catch (const std::exception&) {
                    // Answered with no pixels, so the panel does not ask again.
                    pixels.clear();
                }
            }
            if (textureSink) {
                textureSink(path, width, height, pixels);
            }
        }
    }

    void Host::runCommands(dx::UObject* player, double now)
    {
        for (const Command& command : commands.drain()) {
            if (command.epoch != currentEpoch) {
                continue;
            }
            // Questions are answered however slow the frame was. Only an action can come too late.
            if (answer(player, command) || now - command.time > MaxCommandAge) {
                continue;
            }
            if (keyboard::perform(command)) {
                nextHud = 0;
                continue;
            }
            // A menu that moved to the panel takes commands while it is open. All else is refused then.
            if (player && movedMenus != 0 && menus::perform(player, movedMenus, command)) {
                nextHud = 0;
                continue;
            }
            // Checked for each command, because the one before may have opened a menu.
            if (currentBlock(player) != Block::None) {
                continue;
            }
            if (actions::perform(player, command)) {
                nextHud = 0;
                nextTab = 0;
            }
        }
    }

    void Host::beginMapChange()
    {
        currentEpoch++;
        commands.clear();
        wantedTextures.clear();
        sent.clear();
        nextHud = 0;
        nextTab = 0;
        if (visibleTab != Tab::Hidden) {
            publish("loading", "{}");
            sent.clear();
        }
    }

    void Host::publish(std::string_view section, const std::string& json)
    {
        std::string& previous = sent[std::string(section)];
        if (previous == json) {
            return;
        }
        previous = json;
        if (sink) {
            // The epoch travels in front of the JSON so that an unchanged section stays equal.
            sink(section, std::to_string(currentEpoch) + " " + json);
        }
    }

    Host& host()
    {
        static Host instance;
        return instance;
    }
}
