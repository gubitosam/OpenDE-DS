#pragma once

#include "panel/script_access.h"

#include <cstdint>

// Finds the object a command names. An object counts only while it is still in the list the
// panel was shown, so a stale number can never reach anything else in the game.
namespace panel::lookup {
    // Calls visit(object) along a linked list of script objects until it returns true.
    // The limit guards against a damaged list that loops.
    template <typename Visitor>
    dx::UObject* walk(dx::UObject* first, const dx::Name& next, Visitor visit)
    {
        int limit = 2000;
        for (dx::UObject* object = script::alive(first); object && limit-- > 0; object = script::actor(object, next)) {
            if (visit(object)) {
                return object;
            }
        }
        return nullptr;
    }

    inline dx::UObject* byHandle(dx::UObject* first, const dx::Name& next, int64_t handle)
    {
        return walk(first, next, [handle](dx::UObject* object) { return static_cast<int64_t>(object->handle) == handle; });
    }

    inline dx::UObject* item(dx::UObject* player, int64_t handle)
    {
        return byHandle(script::object(player, "Inventory"), "Inventory", handle);
    }

    inline dx::UObject* itemOfClass(dx::UObject* player, const dx::Name& className)
    {
        return walk(script::object(player, "Inventory"), "Inventory", [&className](dx::UObject* object) { return object->isA(className); });
    }

    inline dx::UObject* augmentation(dx::UObject* player, int64_t handle)
    {
        dx::UObject* found = byHandle(script::object(script::actor(player, "AugmentationSystem"), "FirstAug"), "next", handle);
        return found && script::flag(found, "bHasIt") ? found : nullptr;
    }

    inline dx::UObject* skill(dx::UObject* player, int64_t handle)
    {
        return byHandle(script::object(script::actor(player, "SkillSystem"), "FirstSkill"), "next", handle);
    }

    inline dx::UObject* conversation(dx::UObject* player, int64_t handle)
    {
        return byHandle(script::object(player, "conHistory"), "next", handle);
    }
}
