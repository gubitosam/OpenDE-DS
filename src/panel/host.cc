#include "panel/host.h"

#include "panel/actions.h"
#include "panel/json.h"
#include "panel/player_state.h"
#include "panel/snapshot.h"

namespace panel {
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
        }
        dx::UObject* player = deusExPlayer(pawn);
        runCommands(player, now);
        if (now >= nextHud) {
            nextHud = now + HudInterval;
            publish("hud", snapshot::hud(player));
        }
    }

    void Host::runCommands(dx::UObject* player, double now)
    {
        for (const Command& command : commands.drain()) {
            if (command.epoch != currentEpoch || now - command.time > MaxCommandAge) {
                continue;
            }
            // Checked for each command, because the one before may have opened a menu.
            if (currentBlock(player) != Block::None) {
                continue;
            }
            if (actions::perform(player, command)) {
                nextHud = 0;
            }
        }
    }

    void Host::beginMapChange()
    {
        currentEpoch++;
        commands.clear();
        sent.clear();
        nextHud = 0;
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
