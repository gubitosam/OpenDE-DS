#include "panel/host.h"

#include "core/objects.h"
#include "engine/resources.h"
#include "panel/actions.h"
#include "panel/player_state.h"
#include "panel/snapshot.h"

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
            return;
        }
        if (resend.exchange(false)) {
            sent.clear();
            nextHud = 0;
            nextTab = 0;
        }
        dx::UObject* player = deusExPlayer(pawn);
        runCommands(player, now);
        if (now >= nextHud) {
            nextHud = now + HudInterval;
            publish("hud", snapshot::hud(player));
        }
        if (player && now >= nextTab) {
            nextTab = now + TabInterval;
            Tab tab = visibleTab;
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
        if (command.verb == "tex") {
            wantedTextures.push_back(command.text);
            return true;
        }
        return false;
    }

    void Host::sendTextures()
    {
        for (int i = 0; i < TexturesPerFrame && !wantedTextures.empty(); i++) {
            std::string path = std::move(wantedTextures.front());
            wantedTextures.pop_front();
            uint32_t width = 0;
            uint32_t height = 0;
            std::vector<uint8_t> pixels;
            auto* texture = dx::cast<dx::UTexture>(dx::objects::loadObject(path, dx::objects::findClass("Engine.Texture")));
            if (texture && texture->decodable()) {
                try {
                    pixels = texture->rgba(0);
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
            if (command.epoch != currentEpoch || now - command.time > MaxCommandAge) {
                continue;
            }
            if (answer(player, command)) {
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
