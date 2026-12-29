#pragma once

#include "core/object.h"
#include "core/vm.h"

#include <cstdint>
#include <string>

// Short names for reading script variables and calling script functions by name.
// Everything here runs on the game thread. A missing variable or function gives the fallback,
// so a mod that removes one costs the panel a value and not a crash.
namespace panel::script {
    inline dx::UObject* alive(dx::UObject* object)
    {
        return object && !object->destroyed && object->cls && object->data ? object : nullptr;
    }

    template <typename T>
    const T* find(const dx::UObject* object, const dx::Name& name, int32_t index = 0)
    {
        if (!object || !object->data || !object->cls) {
            return nullptr;
        }
        const void* address = object->propertyAddress(name, index);
        return static_cast<const T*>(address);
    }

    inline int32_t integer(const dx::UObject* object, const dx::Name& name, int32_t index = 0)
    {
        const int32_t* value = find<int32_t>(object, name, index);
        return value ? *value : 0;
    }

    inline uint8_t byte(const dx::UObject* object, const dx::Name& name, int32_t index = 0)
    {
        const uint8_t* value = find<uint8_t>(object, name, index);
        return value ? *value : uint8_t { 0 };
    }

    inline float real(const dx::UObject* object, const dx::Name& name, int32_t index = 0)
    {
        const float* value = find<float>(object, name, index);
        return value ? *value : 0.0f;
    }

    inline bool flag(const dx::UObject* object, const dx::Name& name)
    {
        const uint32_t* value = find<uint32_t>(object, name);
        return value && *value != 0;
    }

    inline std::string string(const dx::UObject* object, const dx::Name& name, int32_t index = 0)
    {
        const std::string* value = find<std::string>(object, name, index);
        return value ? *value : std::string();
    }

    inline dx::UObject* object(const dx::UObject* owner, const dx::Name& name, int32_t index = 0)
    {
        dx::UObject* const* value = find<dx::UObject*>(owner, name, index);
        return value ? *value : nullptr;
    }

    // Like object(), but a destroyed actor counts as none.
    inline dx::UObject* actor(const dx::UObject* owner, const dx::Name& name, int32_t index = 0)
    {
        return alive(object(owner, name, index));
    }

    template <typename T>
    T result(dx::vm::Call& call)
    {
        call.run();
        void* address = call.returnValue();
        return address ? *static_cast<T*>(address) : T {};
    }

    inline bool callFlag(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        return call.valid() && result<uint32_t>(call) != 0;
    }

    inline int32_t callInteger(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        return call.valid() ? result<int32_t>(call) : 0;
    }

    inline float callReal(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        return call.valid() ? result<float>(call) : 0.0f;
    }

    inline std::string callString(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        return call.valid() ? result<std::string>(call) : std::string();
    }

    inline dx::UObject* callObject(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        return call.valid() ? result<dx::UObject*>(call) : nullptr;
    }

    inline void callVoid(dx::UObject* object, const dx::Name& function)
    {
        dx::vm::Call call(object, function);
        if (call.valid()) {
            call.run();
        }
    }
}
