#include "panel/actions.h"

#include "core/objects.h"
#include "extension/extension.h"
#include "extension/windows.h"
#include "panel/lookup.h"
#include "panel/script_access.h"

#include <string_view>
#include <vector>

namespace panel::actions {
    namespace {
        void callWith(dx::UObject* target, const char* function, dx::UObject* argument)
        {
            dx::vm::Call call(target, function);
            if (call.valid()) {
                call.obj(argument).run();
            }
        }

        void updateBeltText(dx::UObject* player, dx::UObject* item)
        {
            callWith(player, "UpdateBeltText", item);
        }

        void removeFromBelt(dx::UObject* player, dx::UObject* item)
        {
            callWith(player, "RemoveObjectFromBelt", item);
        }

        bool isHeld(dx::UObject* player, dx::UObject* item)
        {
            return item == script::actor(player, "inHand") || item == script::actor(player, "inHandPending");
        }

        // The same function the number keys call.
        bool activateBelt(dx::UObject* player, const Command& command)
        {
            int64_t slot = command.arg(0);
            if (slot < 0 || slot > 9) {
                return false;
            }
            dx::vm::Call call(player, "ActivateBelt");
            if (!call.valid()) {
                return false;
            }
            call.i(static_cast<int32_t>(slot)).run();
            return true;
        }

        // PersonaScreenInventory.EquipSelectedItem
        bool equip(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            if (!item || item->isA(dx::Name("NanoKeyRing")) || item->isA(dx::Name("Ammo")) || item->isA(dx::Name("WeaponMod"))) {
                return false;
            }
            // Binoculars in use hold the view, so they are switched off first.
            for (const char* place : { "inHand", "inHandPending" }) {
                dx::UObject* held = script::actor(player, place);
                if (held && held->isA(dx::Name("Binoculars"))) {
                    if (script::flag(held, "bActive")) {
                        script::callVoid(held, "Activate");
                    }
                    break;
                }
            }
            if (isHeld(player, item)) {
                callWith(player, "PutInHand", nullptr);
                callWith(player, "SetInHandPending", nullptr);
            } else {
                callWith(player, "PutInHand", item);
            }
            return true;
        }

        // PersonaScreenInventory.UseSelectedItem
        bool use(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            if (!item || !script::flag(item, "bActivatable")) {
                return false;
            }
            for (const char* other : { "DeusExWeapon", "WeaponMod", "NanoKeyRing", "AugmentationUpgradeCannister", "Ammo" }) {
                if (item->isA(dx::Name(other))) {
                    return false;
                }
            }
            if (script::actor(player, "inHandPending") == item) {
                callWith(player, "SetInHandPending", nullptr);
            }
            if (item->isA(dx::Name("Binoculars"))) {
                callWith(player, "PutInHand", item);
            }
            script::callVoid(item, "Activate");
            if (script::alive(item)) {
                updateBeltText(player, item);
            }
            return true;
        }

        // PersonaScreenInventory.DropSelectedItem
        bool drop(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            if (!item || item->isA(dx::Name("NanoKeyRing"))) {
                return false;
            }
            bool stack = item->isA(dx::Name("DeusExPickup")) && script::integer(item, "NumCopies") > 1;
            dx::vm::Call call(player, "DropItem");
            if (!call.valid() || script::result<uint32_t>(call.obj(item).b(true)) == 0) {
                return false;
            }
            if (isHeld(player, item)) {
                callWith(player, "SetInHandPending", nullptr);
            }
            if (!stack) {
                removeFromBelt(player, item);
            }
            updateBeltText(player, item);
            return true;
        }

        // Dragging an item inside the grid of PersonaScreenInventory: its own cells count as free,
        // and it goes back to them when it does not fit. Arguments: item, column, row.
        bool move(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            int64_t column = command.arg(1);
            int64_t row = command.arg(2);
            int32_t oldColumn = script::integer(item, "invPosX");
            int32_t oldRow = script::integer(item, "invPosY");
            // IsEmptyItemSlot checks only the right and the lower edge.
            if (!item || oldColumn < 0 || oldRow < 0 || column < 0 || row < 0
                || column >= script::integer(player, "maxInvCols") || row >= script::integer(player, "maxInvRows")) {
                return false;
            }
            dx::vm::Call release(player, "SetInvSlots");
            dx::vm::Call fits(player, "IsEmptyItemSlot");
            dx::vm::Call place(player, "PlaceItemInSlot");
            if (!release.valid() || !fits.valid() || !place.valid()) {
                return false;
            }
            release.obj(item).i(0).run();
            bool free = script::result<uint32_t>(fits.obj(item).i(static_cast<int32_t>(column)).i(static_cast<int32_t>(row))) != 0;
            place.obj(item).i(free ? static_cast<int32_t>(column) : oldColumn).i(free ? static_cast<int32_t>(row) : oldRow).run();
            return free;
        }

        // Dragging an item onto the belt. Slot 0 belongs to the key ring.
        bool assignBelt(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            int64_t slot = command.arg(1);
            if (!item || item->isA(dx::Name("NanoKeyRing")) || slot < 1 || slot > 9) {
                return false;
            }
            dx::vm::Call add(player, "AddObjectToBelt");
            if (!add.valid()) {
                return false;
            }
            removeFromBelt(player, item);
            add.obj(item).i(static_cast<int32_t>(slot)).b(true).run();
            return true;
        }

        bool clearBelt(dx::UObject* player, const Command& command)
        {
            dx::UObject* item = lookup::item(player, command.arg(0));
            if (!item || item->isA(dx::Name("NanoKeyRing"))) {
                return false;
            }
            removeFromBelt(player, item);
            return true;
        }

        // PersonaScreenInventory.WeaponChangeAmmo
        bool changeAmmo(dx::UObject* player, const Command& command)
        {
            dx::UObject* weapon = lookup::item(player, command.arg(0));
            if (!weapon || !weapon->isA(dx::Name("DeusExWeapon")) || script::callInteger(weapon, "NumAmmoTypesAvailable") < 2) {
                return false;
            }
            script::callVoid(weapon, "CycleAmmo");
            updateBeltText(player, weapon);
            return true;
        }

        // Dropping a weapon mod on a weapon in PersonaScreenInventory
        bool applyMod(dx::UObject* player, const Command& command)
        {
            dx::UObject* mod = lookup::item(player, command.arg(0));
            dx::UObject* weapon = lookup::item(player, command.arg(1));
            if (!mod || !mod->isA(dx::Name("WeaponMod")) || !weapon || !weapon->isA(dx::Name("DeusExWeapon"))) {
                return false;
            }
            dx::vm::Call allowed(mod, "CanUpgradeWeapon");
            if (!allowed.valid() || script::result<uint32_t>(allowed.obj(weapon)) == 0) {
                return false;
            }
            callWith(mod, "ApplyMod", weapon);
            removeFromBelt(player, mod);
            script::callVoid(mod, "DestroyMod");
            return true;
        }

        // The function keys. The original numbers them from F3 up and takes 0 for the first.
        bool toggleAugmentation(dx::UObject* player, const Command& command)
        {
            dx::UObject* augmentation = lookup::augmentation(player, command.arg(0));
            if (!augmentation || script::flag(augmentation, "bAlwaysActive")) {
                return false;
            }
            dx::vm::Call call(player, "ActivateAugmentation");
            if (!call.valid()) {
                return false;
            }
            call.i(script::integer(augmentation, "HotKeyNum") - 3).run();
            return true;
        }

        // PersonaScreenAugmentations.UpgradeAugmentation
        bool upgradeAugmentation(dx::UObject* player, const Command& command)
        {
            dx::UObject* augmentation = lookup::augmentation(player, command.arg(0));
            dx::UObject* cannister = lookup::itemOfClass(player, "AugmentationUpgradeCannister");
            if (!augmentation || !cannister || !script::callFlag(augmentation, "CanBeUpgraded")) {
                return false;
            }
            script::callVoid(augmentation, "IncLevel");
            script::callVoid(cannister, "UseOnce");
            return true;
        }

        // PersonaScreenAugmentations.UseCell
        bool useCell(dx::UObject* player, const Command&)
        {
            dx::UObject* cell = lookup::itemOfClass(player, "BioelectricCell");
            if (!cell || script::real(player, "Energy") >= script::real(player, "EnergyMax")) {
                return false;
            }
            script::callVoid(cell, "Activate");
            return true;
        }

        // Healing one body part exists only inside the original's health screen, so that screen
        // is created without being shown and its button pressed. Argument: a part, or -1 for all.
        bool heal(dx::UObject* player, const Command& command)
        {
            int64_t part = command.arg(0);
            if (part < -1 || part > 5 || !lookup::itemOfClass(player, "MedKit")) {
                return false;
            }
            auto* root = dynamic_cast<dx::extension::UWindow*>(dx::extension::rootWindow());
            dx::UClass* screenClass = dx::objects::findClass("DeusEx.PersonaScreenHealth");
            dx::extension::UWindow* screen = root && screenClass ? root->newChild(screenClass, false) : nullptr;
            if (!screen) {
                return false;
            }
            dx::UObject* button = nullptr;
            if (part < 0) {
                button = script::callFlag(screen, "IsPlayerDamaged") ? script::actor(screen, "btnHealAll") : nullptr;
            } else {
                dx::UObject* region = script::actor(screen, "regionWindows", static_cast<int32_t>(part));
                button = script::callFlag(region, "IsDamaged") ? script::actor(region, "btnHeal") : nullptr;
            }
            if (button) {
                callWith(screen, "ButtonActivated", button);
            }
            screen->destroyWindowTree();
            return button != nullptr;
        }

        // PersonaScreenSkills.UpgradeSkill
        bool upgradeSkill(dx::UObject* player, const Command& command)
        {
            dx::UObject* skill = lookup::skill(player, command.arg(0));
            if (!skill) {
                return false;
            }
            dx::vm::Call afford(skill, "CanAffordToUpgrade");
            if (!afford.valid() || script::result<uint32_t>(afford.i(script::integer(player, "SkillPointsAvail"))) == 0) {
                return false;
            }
            return script::callFlag(skill, "IncLevel");
        }

        struct Action {
            std::string_view verb;
            bool (*run)(dx::UObject* player, const Command& command);
        };

        constexpr Action Actions[] = {
            { "belt", activateBelt },
            { "equip", equip },
            { "use", use },
            { "drop", drop },
            { "move", move },
            { "assign", assignBelt },
            { "unassign", clearBelt },
            { "ammo", changeAmmo },
            { "mod", applyMod },
            { "aug", toggleAugmentation },
            { "augup", upgradeAugmentation },
            { "cell", useCell },
            { "heal", heal },
            { "skillup", upgradeSkill },
        };
    }

    // PersonaScreenInventory.CreateInventoryButtons
    void placeNewItems(dx::UObject* player)
    {
        auto placed = [](dx::UObject* item) { return script::integer(item, "invPosX") >= 0 && script::integer(item, "invPosY") >= 0; };
        std::vector<dx::UObject*> all;
        std::vector<dx::UObject*> waiting;
        lookup::walk(script::object(player, "Inventory"), "Inventory", [&](dx::UObject* item) {
            if (script::flag(item, "bDisplayableInv")) {
                (placed(item) ? all : waiting).push_back(item);
            }
            return false;
        });
        if (waiting.empty()) {
            return;
        }
        // The game's table of taken cells is made anew first, as the original does.
        script::callVoid(player, "ClearInventorySlots");
        for (dx::UObject* item : all) {
            dx::vm::Call take(player, "SetInvSlots");
            if (take.valid()) {
                take.obj(item).i(1).run();
            }
        }
        for (dx::UObject* item : waiting) {
            callWith(player, "FindInventorySlot", item);
        }
    }

    bool perform(dx::UObject* player, const Command& command)
    {
        for (const Action& action : Actions) {
            if (action.verb == command.verb) {
                return action.run(player, command);
            }
        }
        return false;
    }
}
