#include "panel/snapshot.h"

#include "core/objects.h"
#include "engine/actor.h"
#include "extension/extension.h"
#include "extension/windows.h"
#include "panel/json.h"
#include "panel/lookup.h"
#include "panel/player_state.h"
#include "panel/script_access.h"

#include <algorithm>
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

        void energy(JsonWriter& json, dx::UObject* player)
        {
            json.field("energy", script::real(player, "Energy"));
            json.field("energyMax", script::real(player, "EnergyMax"));
        }

        // The colours the player chose for the original's HUD, in the order of its ColorThemeHUD classes.
        void theme(JsonWriter& json, dx::UObject* player)
        {
            constexpr int32_t Colors = 14;
            dx::UObject* manager = script::actor(player, "ThemeManager");
            dx::UObject* current = manager ? script::alive(script::callObject(manager, "GetCurrentHUDColorTheme")) : nullptr;
            if (!current) {
                return;
            }
            json.key("theme").beginArray();
            for (int32_t i = 0; i < Colors; i++) {
                const dx::Color* color = script::find<dx::Color>(current, "colors", i);
                json.value(color ? (color->r << 16) + (color->g << 8) + color->b : 0);
            }
            json.endArray();
        }

        void picture(JsonWriter& json, const char* key, dx::UObject* texture)
        {
            json.key(key);
            if (script::alive(texture)) {
                json.value(texture->pathName());
            } else {
                json.null();
            }
        }

        // The large icon is what the inventory grid shows. Not every item has one.
        void largePicture(JsonWriter& json, dx::UObject* item)
        {
            dx::UObject* large = script::object(item, "largeIcon");
            picture(json, "icon", large ? large : script::object(item, "Icon"));
            if (large) {
                json.field("iconWidth", script::integer(item, "largeIconWidth"));
                json.field("iconHeight", script::integer(item, "largeIconHeight"));
            }
        }

        int32_t copies(dx::UObject* player, const char* className)
        {
            dx::UObject* item = lookup::itemOfClass(player, className);
            return item ? script::integer(item, "NumCopies") : 0;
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
                picture(json, "icon", script::object(item, "Icon"));
                json.field("held", item == inHand);
                json.field("pending", item == pending && item != inHand);
                json.endObject();
            }
            json.endArray();
        }

        // The numbers and warning colours of the original's HUDAmmoDisplay.
        void ammo(JsonWriter& json, dx::UObject* player)
        {
            dx::UObject* weapon = script::actor(player, "Weapon");
            if (!weapon || !weapon->isA(dx::Name("DeusExWeapon"))) {
                return;
            }
            dx::UObject* ammoType = script::actor(weapon, "AmmoType");
            int32_t total = script::integer(ammoType, "AmmoAmount");
            int32_t reload = script::integer(weapon, "ReloadCount");
            json.key("ammo").beginObject();
            json.field("total", total);
            json.field("low", total < script::integer(weapon, "LowAmmoWaterMark"));
            json.field("reloading", dx::vm::stateName(weapon) == dx::Name("Reload"));
            json.field("uses", reload > 0);
            if (reload > 1) {
                int32_t clips = script::callInteger(weapon, "NumClips");
                json.field("loaded", script::callInteger(weapon, "AmmoLeftInClip"));
                json.field("clips", clips);
                json.field("clipsLow", clips == 0 || (clips == 1 && total < 2 * reload));
            }
            json.field("type", reload > 0 ? script::string(ammoType, "ItemName") : std::string());
            json.endObject();
        }

        // The original's breath meter, there only while the head is under water.
        void air(JsonWriter& json, dx::UObject* player)
        {
            dx::UObject* zone = reinterpret_cast<const dx::PointRegion*>(dx::pawn::HeadRegion(player))->zone;
            float duration = script::real(player, "swimDuration");
            if (script::alive(zone) && script::flag(zone, "bWaterZone") && duration > 0) {
                json.field("air", std::clamp(100.0f * script::real(player, "swimTimer") / duration, 0.0f, 100.0f));
            }
        }

        // Armour, goggles and the like, which the original's HUD shows with their charge.
        void worn(JsonWriter& json, dx::UObject* player)
        {
            json.key("worn").beginArray();
            lookup::walk(script::object(player, "Inventory"), "Inventory", [&json](dx::UObject* item) {
                if (item->isA(dx::Name("ChargedPickup")) && script::flag(item, "bIsActive")) {
                    json.beginObject();
                    json.field("name", script::string(item, "ItemName"));
                    json.field("charge", static_cast<int32_t>(script::callReal(item, "GetCurrentCharge")));
                    json.endObject();
                }
                return false;
            });
            json.endArray();
        }

        void goals(JsonWriter& json, dx::UObject* player, bool includeCompleted)
        {
            json.key("goals").beginArray();
            lookup::walk(script::object(player, "FirstGoal"), "next", [&](dx::UObject* goal) {
                bool completed = script::flag(goal, "bCompleted");
                if (includeCompleted || !completed) {
                    json.beginObject();
                    json.field("text", script::string(goal, "text"));
                    json.field("primary", script::flag(goal, "bPrimaryGoal"));
                    json.field("completed", completed);
                    json.endObject();
                }
                return false;
            });
            json.endArray();
        }

        template <typename Visitor>
        void eachAugmentation(dx::UObject* player, Visitor visit)
        {
            dx::UObject* first = script::object(script::actor(player, "AugmentationSystem"), "FirstAug");
            lookup::walk(first, "next", [&](dx::UObject* augmentation) {
                if (script::flag(augmentation, "bHasIt") && !script::string(augmentation, "AugmentationName").empty()) {
                    visit(augmentation);
                }
                return false;
            });
        }

        // Stacks, uses left and loaded ammunition: the text the belt would show for this item.
        std::string countText(dx::UObject* item)
        {
            if (item->isA(dx::Name("DeusExPickup"))) {
                int32_t count = script::integer(item, "NumCopies");
                return count > 1 ? std::to_string(count) : std::string();
            }
            dx::UObject* ammoType = script::actor(item, "AmmoType");
            if (item->isA(dx::Name("DeusExWeapon")) && ammoType && script::integer(item, "ReloadCount") > 0 && !script::flag(item, "bHandToHand")) {
                return std::to_string(script::integer(ammoType, "AmmoAmount"));
            }
            return {};
        }

        // Which buttons the original's inventory screen would enable.
        void itemActions(JsonWriter& json, dx::UObject* item)
        {
            bool weapon = item->isA(dx::Name("DeusExWeapon"));
            bool mod = item->isA(dx::Name("WeaponMod"));
            bool keyRing = item->isA(dx::Name("NanoKeyRing"));
            bool cannister = item->isA(dx::Name("AugmentationUpgradeCannister"));
            json.field("canUse", !weapon && !mod && !keyRing && !cannister && !item->isA(dx::Name("Ammo")) && script::flag(item, "bActivatable"));
            json.field("canEquip", weapon || item->isA(dx::Name("SkilledTool")) || item->isA(dx::Name("Binoculars")));
            json.field("canDrop", !keyRing);
            json.field("isMod", mod);
            json.field("canChangeAmmo", weapon && script::callInteger(item, "NumAmmoTypesAvailable") >= 2);
        }

        void windowText(JsonWriter& json, dx::extension::UWindow* window)
        {
            for (dx::extension::UWindow* child = window->firstChild(); child; child = child->nextSibling()) {
                if (child->isA(dx::Name("PersonaInfoItemWindow"))) {
                    json.beginObject();
                    json.field("label", script::callString(script::object(child, "winLabel"), "GetText"));
                    json.field("text", script::callString(script::object(child, "winText"), "GetText"));
                    json.field("strong", script::flag(child, "bHighlight"));
                    json.endObject();
                } else if (child->isA(dx::Name("TextWindow"))) {
                    std::string text = script::callString(child, "GetText");
                    if (!text.empty()) {
                        json.beginObject().field("text", text).endObject();
                    }
                } else if (!child->isA(dx::Name("PersonaAmmoDetailButton"))) {
                    windowText(json, child);
                }
            }
        }

        // Lets the object describe itself, as it does for the original screens, into a window
        // that is never shown.
        void describe(JsonWriter& json, dx::UObject* object)
        {
            json.key("lines").beginArray();
            auto* root = dynamic_cast<dx::extension::UWindow*>(dx::extension::rootWindow());
            dx::UClass* infoClass = dx::objects::findClass("DeusEx.PersonaInventoryInfoWindow");
            dx::extension::UWindow* info = root && infoClass ? root->newChild(infoClass, false) : nullptr;
            if (info) {
                dx::vm::Call update(object, "UpdateInfo");
                if (update.valid()) {
                    update.obj(info).run();
                    windowText(json, info);
                }
                info->destroyWindowTree();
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
            dx::UObject* inHand = script::actor(player, "inHand");
            theme(json, player);
            energy(json, player);
            body(json, player);
            belt(json, player);
            json.field("held", inHand ? script::string(inHand, "ItemName") : std::string());
            ammo(json, player);
            goals(json, player, false);
            air(json, player);
            worn(json, player);
            json.key("augs").beginArray();
            eachAugmentation(player, [&json](dx::UObject* augmentation) {
                if (script::flag(augmentation, "bIsActive")) {
                    json.beginObject();
                    json.field("id", augmentation->handle);
                    json.field("name", script::string(augmentation, "AugmentationName"));
                    picture(json, "icon", script::object(augmentation, "smallIcon"));
                    json.field("always", script::flag(augmentation, "bAlwaysActive"));
                    json.endObject();
                }
            });
            json.endArray();
        }
        json.endObject();
        return json.text();
    }

    std::string inventory(dx::UObject* player)
    {
        dx::UObject* inHand = script::actor(player, "inHand");
        dx::UObject* pending = script::actor(player, "inHandPending");
        JsonWriter json;
        json.beginObject();
        json.field("columns", script::integer(player, "maxInvCols"));
        json.field("rows", script::integer(player, "maxInvRows"));
        json.field("credits", script::integer(player, "Credits"));
        json.key("items").beginArray();
        lookup::walk(script::object(player, "Inventory"), "Inventory", [&](dx::UObject* item) {
            int32_t x = script::integer(item, "invPosX");
            int32_t y = script::integer(item, "invPosY");
            if (!script::flag(item, "bDisplayableInv") || x < 0 || y < 0) {
                return false;
            }
            json.beginObject();
            json.field("id", item->handle);
            json.field("name", script::string(item, "ItemName"));
            json.field("shortName", script::string(item, "beltDescription"));
            json.field("x", x).field("y", y);
            json.field("width", script::integer(item, "invSlotsX"));
            json.field("height", script::integer(item, "invSlotsY"));
            largePicture(json, item);
            json.field("text", countText(item));
            json.field("held", item == inHand);
            json.field("pending", item == pending && item != inHand);
            json.field("belt", script::flag(item, "bInObjectBelt") ? script::integer(item, "beltPos") : -1);
            itemActions(json, item);
            json.endObject();
            return false;
        });
        json.endArray();
        // Ammunition takes no room in the grid. The original lists it on a separate page.
        json.key("ammo").beginArray();
        lookup::walk(script::object(player, "Inventory"), "Inventory", [&](dx::UObject* item) {
            if (item->isA(dx::Name("DeusExAmmo")) && script::integer(item, "AmmoAmount") > 0 && script::flag(item, "bShowInfo")) {
                json.beginObject();
                json.field("name", script::string(item, "ItemName"));
                json.field("count", script::integer(item, "AmmoAmount"));
                json.field("max", script::integer(item, "MaxAmmo"));
                picture(json, "icon", script::object(item, "Icon"));
                json.endObject();
            }
            return false;
        });
        json.endArray();
        json.endObject();
        return json.text();
    }

    std::string augmentations(dx::UObject* player)
    {
        JsonWriter json;
        json.beginObject();
        energy(json, player);
        json.field("cells", copies(player, "BioelectricCell"));
        json.field("cannisters", copies(player, "AugmentationUpgradeCannister"));
        json.key("items").beginArray();
        eachAugmentation(player, [&json](dx::UObject* augmentation) {
            json.beginObject();
            json.field("id", augmentation->handle);
            json.field("name", script::string(augmentation, "AugmentationName"));
            picture(json, "icon", script::object(augmentation, "Icon"));
            uint8_t location = script::byte(augmentation, "AugmentationLocation");
            // The slot on the original's screen: cranial, eyes, torso, arms, legs, subdermal, default.
            json.field("location", static_cast<int32_t>(location));
            json.field("place", script::string(augmentation, "AugLocsText", location));
            json.field("key", script::integer(augmentation, "HotKeyNum"));
            json.field("level", script::integer(augmentation, "CurrentLevel") + 1);
            json.field("maxLevel", script::integer(augmentation, "MaxLevel") + 1);
            json.field("rate", script::callReal(augmentation, "GetEnergyRate"));
            json.field("active", script::flag(augmentation, "bIsActive"));
            json.field("always", script::flag(augmentation, "bAlwaysActive"));
            json.field("canUpgrade", script::callFlag(augmentation, "CanBeUpgraded"));
            json.endObject();
        });
        json.endArray();
        json.endObject();
        return json.text();
    }

    std::string health(dx::UObject* player)
    {
        dx::UObject* medKit = lookup::itemOfClass(player, "MedKit");
        JsonWriter json;
        json.beginObject();
        body(json, player);
        json.field("medkits", copies(player, "MedKit"));
        int32_t points = 0;
        if (medKit) {
            dx::vm::Call amount(player, "CalculateSkillHealAmount");
            if (amount.valid()) {
                points = script::result<int32_t>(amount.i(script::integer(medKit, "healAmount")));
            }
        }
        json.field("points", points);
        json.endObject();
        return json.text();
    }

    std::string skills(dx::UObject* player)
    {
        int32_t points = script::integer(player, "SkillPointsAvail");
        JsonWriter json;
        json.beginObject();
        json.field("points", points);
        json.key("items").beginArray();
        lookup::walk(script::object(script::actor(player, "SkillSystem"), "FirstSkill"), "next", [&](dx::UObject* skill) {
            std::string name = script::string(skill, "SkillName");
            if (name.empty()) {
                return false;
            }
            int32_t level = script::integer(skill, "CurrentLevel");
            json.beginObject();
            json.field("id", skill->handle);
            json.field("name", name);
            picture(json, "icon", script::object(skill, "SkillIcon"));
            json.field("level", level);
            json.field("levelName", script::callString(skill, "GetCurrentLevelString"));
            json.field("cost", level < 3 ? script::callInteger(skill, "GetCost") : 0);
            dx::vm::Call afford(skill, "CanAffordToUpgrade");
            json.field("canUpgrade", afford.valid() && script::result<uint32_t>(afford.i(points)) != 0);
            json.endObject();
            return false;
        });
        json.endArray();
        json.endObject();
        return json.text();
    }

    std::string data(dx::UObject* player)
    {
        JsonWriter json;
        json.beginObject();
        goals(json, player, true);
        json.key("notes").beginArray();
        lookup::walk(script::object(player, "FirstNote"), "next", [&json](dx::UObject* note) {
            json.beginObject();
            json.field("id", note->handle);
            json.field("text", script::string(note, "text"));
            json.endObject();
            return false;
        });
        json.endArray();
        json.key("conversations").beginArray();
        lookup::walk(script::object(player, "conHistory"), "next", [&json](dx::UObject* conversation) {
            json.beginObject();
            json.field("id", conversation->handle);
            json.field("who", script::string(conversation, "conOwnerName"));
            json.field("where", script::string(conversation, "strLocation"));
            json.field("infolink", script::flag(conversation, "bInfoLink"));
            json.endObject();
            return false;
        });
        json.endArray();
        json.key("images").beginArray();
        lookup::walk(script::object(player, "FirstImage"), "nextImage", [&json](dx::UObject* image) {
            json.beginObject();
            json.field("id", image->handle);
            json.field("name", script::string(image, "imageDescription"));
            json.field("width", script::integer(image, "sizeX"));
            json.field("height", script::integer(image, "sizeY"));
            json.key("tiles").beginArray();
            for (int32_t i = 0; i < 4; i++) {
                dx::UObject* tile = script::object(image, "imageTextures", i);
                if (script::alive(tile)) {
                    json.value(tile->pathName());
                } else {
                    json.null();
                }
            }
            json.endArray();
            json.endObject();
            return false;
        });
        json.endArray();
        json.endObject();
        return json.text();
    }

    std::string details(dx::UObject* player, int64_t handle)
    {
        JsonWriter json;
        json.beginObject();
        json.field("id", handle);
        dx::UObject* subject = nullptr;
        if ((subject = lookup::item(player, handle)) != nullptr) {
            describe(json, subject);
            if (subject->isA(dx::Name("WeaponMod"))) {
                json.key("fits").beginArray();
                lookup::walk(script::object(player, "Inventory"), "Inventory", [&json, subject](dx::UObject* weapon) {
                    dx::vm::Call allowed(subject, "CanUpgradeWeapon");
                    if (weapon->isA(dx::Name("DeusExWeapon")) && allowed.valid() && script::result<uint32_t>(allowed.obj(weapon)) != 0) {
                        json.beginObject();
                        json.field("id", weapon->handle);
                        json.field("name", script::string(weapon, "ItemName"));
                        json.endObject();
                    }
                    return false;
                });
                json.endArray();
            }
        } else if ((subject = lookup::augmentation(player, handle)) != nullptr) {
            describe(json, subject);
        } else if ((subject = lookup::skill(player, handle)) != nullptr) {
            describe(json, subject);
        } else if ((subject = lookup::conversation(player, handle)) != nullptr) {
            json.key("lines").beginArray();
            lookup::walk(script::object(subject, "firstEvent"), "next", [&json](dx::UObject* event) {
                json.beginObject();
                json.field("label", script::string(event, "conSpeaker"));
                json.field("text", script::string(event, "speech"));
                json.endObject();
                return false;
            });
            json.endArray();
        } else {
            return {};
        }
        json.endObject();
        return json.text();
    }
}
