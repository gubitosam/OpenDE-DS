#include "panel/keyboard.h"

#include "engine/input.h"
#include "extension/extension.h"
#include "extension/windows.h"
#include "panel/json.h"
#include "panel/menus.h"
#include "panel/script_access.h"

namespace panel::keyboard {
    namespace {
        using dx::extension::UEditWindow;

        UEditWindow* usable(dx::UObject* object)
        {
            auto* edit = script::alive(object) ? dx::cast<UEditWindow>(object) : nullptr;
            return edit && !edit->destroyed && edit->visible() && edit->sensitive() && script::flag(edit, "bEditable") ? edit : nullptr;
        }

        UEditWindow* field()
        {
            if (dx::UObject* gamepad = gamepadKeyboard()) {
                return usable(script::object(gamepad, "target"));
            }
            return dx::extension::isEditFocused() ? usable(script::object(dx::extension::rootWindow(), "FocusWindow")) : nullptr;
        }

        // It takes every key while it is open, so it has to go before one of ours can arrive.
        void closeGamepadKeyboard()
        {
            if (gamepadKeyboard()) {
                script::callFlag(dx::extension::rootWindow(), "CloseGamepadKeyboard");
            }
        }
    }

    dx::UObject* gamepadKeyboard()
    {
        dx::UObject* keyboard = script::object(dx::extension::rootWindow(), "keyboard");
        return script::alive(keyboard) && script::flag(keyboard, "bOpen") ? keyboard : nullptr;
    }

    std::string snapshot(dx::UObject* player, uint32_t moved, uint32_t requests)
    {
        dx::UObject* gamepad = gamepadKeyboard();
        UEditWindow* edit = field();
        if (edit && !gamepad && menus::shows(player, moved, edit)) {
            edit = nullptr;
        }
        JsonWriter json;
        json.beginObject();
        json.field("id", edit ? static_cast<int64_t>(edit->handle) : int64_t { -1 });
        if (edit) {
            json.field("text", edit->text());
            json.field("requests", requests);
            if (gamepad) {
                json.field("label", script::string(gamepad, "promptLabel"));
                json.field("row", script::integer(gamepad, "focusRow"));
                json.field("column", script::integer(gamepad, "focusCol"));
            }
        }
        json.endObject();
        return json.text();
    }

    bool perform(const Command& command)
    {
        bool type = command.verb == "kbtype";
        bool erase = command.verb == "kberase";
        bool enter = command.verb == "kbenter";
        if (!type && !erase && !enter && command.verb != "kbclose") {
            return false;
        }
        UEditWindow* edit = field();
        if (!edit || static_cast<int64_t>(edit->handle) != command.arg(0)) {
            return true;
        }
        if (type) {
            char character = static_cast<char>(command.arg(1));
            if (command.arg(1) >= ' ' && command.arg(1) <= '~') {
                edit->setFocusWindow(edit);
                edit->keyPressed(std::string(1, character));
            }
        } else if (erase) {
            edit->setFocusWindow(edit);
            edit->deleteChar(true, true);
        } else {
            closeGamepadKeyboard();
            if (enter) {
                // Through the root window, like the real key, because many screens act on it themselves.
                edit->setFocusWindow(edit);
                dx::extension::keyEvent(dx::IK_Enter, dx::IST_Press, 0);
                dx::extension::keyEvent(dx::IK_Enter, dx::IST_Release, 0);
            }
        }
        return true;
    }
}
