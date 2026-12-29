#include "panel/actions.h"

#include "panel/script_access.h"

namespace panel::actions {
    namespace {
        // The same function the number keys call.
        bool activateBelt(dx::UObject* player, int64_t slot)
        {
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
    }

    bool perform(dx::UObject* player, const Command& command)
    {
        if (command.verb == "belt") {
            return activateBelt(player, command.arg(0));
        }
        return false;
    }
}
