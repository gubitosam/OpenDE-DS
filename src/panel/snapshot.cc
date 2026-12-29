#include "panel/snapshot.h"

#include "extension/extension.h"
#include "panel/json.h"
#include "panel/player_state.h"
#include "panel/script_access.h"

#include <array>

namespace panel::snapshot {
    namespace {
        struct BodyPart {
            const char* key;
            const char* property;
        };

        // The order of the regions on the original health screen.
        constexpr std::array<BodyPart, 6> BodyParts = { {
            { "head", "HealthHead" },
            { "torso", "HealthTorso" },
            { "armRight", "HealthArmRight" },
            { "armLeft", "HealthArmLeft" },
            { "legRight", "HealthLegRight" },
            { "legLeft", "HealthLegLeft" },
        } };

        void body(JsonWriter& json, dx::UObject* player)
        {
            const dx::UObject* defaults = player->cls->defaultObject;
            json.key("body").beginArray();
            for (const BodyPart& part : BodyParts) {
                json.beginObject();
                json.field("part", part.key);
                json.field("health", script::integer(player, part.property));
                json.field("max", script::integer(defaults, part.property));
                json.endObject();
            }
            json.endArray();
        }

        void belt(JsonWriter& json, dx::UObject* player)
        {
            dx::UObject* hud = script::actor(dx::extension::rootWindow(), "hud");
            dx::UObject* slots = script::actor(hud, "belt");
            dx::UObject* inHand = script::actor(player, "inHand");
            dx::UObject* pending = script::actor(player, "inHandPending");
            json.key("belt").beginArray();
            for (int32_t i = 0; slots && i < 10; i++) {
                dx::UObject* slot = script::actor(slots, "objects", i);
                dx::UObject* item = script::actor(slot, "item");
                if (!item) {
                    json.null();
                    continue;
                }
                json.beginObject();
                json.field("id", item->handle);
                json.field("name", script::string(item, "beltDescription"));
                json.field("text", script::string(slot, "itemText"));
                json.field("held", item == inHand);
                json.field("pending", item == pending && item != inHand);
                json.endObject();
            }
            json.endArray();
        }
    }

    std::string hud(dx::UObject* player)
    {
        JsonWriter json;
        json.beginObject();
        json.field("blocked", blockName(currentBlock(player)));
        if (player) {
            json.field("energy", script::real(player, "Energy"));
            json.field("energyMax", script::real(player, "EnergyMax"));
            body(json, player);
            belt(json, player);
        }
        json.endObject();
        return json.text();
    }
}
