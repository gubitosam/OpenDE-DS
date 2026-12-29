#include "panel/menus.h"

#include "engine/input.h"
#include "extension/extension.h"
#include "extension/windows.h"
#include "panel/json.h"
#include "panel/script_access.h"

#include <algorithm>
#include <vector>

namespace panel::menus {
    namespace {
        using dx::extension::UButtonWindow;
        using dx::extension::UClipWindow;
        using dx::extension::UEditWindow;
        using dx::extension::UListWindow;
        using dx::extension::UTextWindow;
        using dx::extension::UToggleWindow;
        using dx::extension::UWindow;

        UWindow* window(dx::UObject* object)
        {
            auto* found = script::alive(object) ? dx::cast<UWindow>(object) : nullptr;
            return found && !found->destroyed ? found : nullptr;
        }

        UWindow* shownWindow(dx::UObject* object)
        {
            UWindow* found = window(object);
            return found && found->visible() ? found : nullptr;
        }

        // The moved menu that is open, if any. At most one of these is set.
        struct Open {
            UWindow* conversation = nullptr;
            UWindow* keypad = nullptr;
            UWindow* terminal = nullptr;
            // The parts of whatever is open that belong on the panel.
            std::vector<UWindow*> parts;
            bool security = false;

            const char* kind() const
            {
                return conversation ? "choices" : keypad ? "keypad" : security ? "security" : terminal ? "computer" : "";
            }
        };

        void addPart(Open& open, dx::UObject* part)
        {
            if (UWindow* shown = shownWindow(part)) {
                open.parts.push_back(shown);
            }
        }

        Open findOpen(dx::UObject* player, uint32_t moved)
        {
            Open open;
            if (moved & MenuChoices) {
                UWindow* conversation = shownWindow(script::object(script::actor(player, "conPlay"), "conWinThird"));
                int32_t count = conversation ? script::integer(conversation, "numChoices") : 0;
                for (int32_t i = 0; i < std::min(count, 10); i++) {
                    addPart(open, script::object(conversation, "conChoices", i));
                }
                if (!open.parts.empty()) {
                    open.conversation = conversation;
                    return open;
                }
            }
            UWindow* root = window(dx::extension::rootWindow());
            for (UWindow* child = root ? root->lastChild() : nullptr; child; child = child->prevSibling()) {
                if (child->destroyed || !child->visible()) {
                    continue;
                }
                if ((moved & MenuKeypads) && child->isA(dx::Name("HUDKeypadWindow"))) {
                    open.keypad = child;
                    open.parts.push_back(child);
                    return open;
                }
                if ((moved & (MenuComputers | MenuHacking)) && child->isA(dx::Name("NetworkTerminal"))) {
                    if (moved & MenuComputers) {
                        dx::UObject* screen = script::object(child, "winComputer");
                        addPart(open, screen);
                        open.security = script::alive(screen) && screen->isA(dx::Name("ComputerScreenSecurity"));
                    }
                    if (moved & MenuHacking) {
                        addPart(open, script::object(child, "winHack"));
                        addPart(open, script::object(child, "winHackAccounts"));
                    }
                    if (!open.parts.empty()) {
                        open.terminal = child;
                    }
                    return open;
                }
            }
            return open;
        }

        // Without the original's codes for shortcut keys (|&), colours (|p1, |cRRGGBB) and line ends (|n).
        std::string plain(const std::string& text)
        {
            std::string out;
            for (size_t i = 0; i < text.size(); i++) {
                char code = text[i] == '|' && i + 1 < text.size() ? text[i + 1] : '\0';
                if (code == '&') {
                    i += 1;
                } else if (code == 'n') {
                    out += '\n';
                    i += 1;
                } else if (code == 'p') {
                    i += 2;
                } else if (code == 'c') {
                    i += 7;
                } else {
                    out += text[i];
                }
            }
            return out;
        }

        // Entered digits, then the ones still to come, which the original tells apart by colour only.
        std::string keypadText(const std::string& text)
        {
            size_t split = text.find("|p5");
            if (text.find('~') == std::string::npos) {
                return plain(text);
            }
            std::string entered = plain(text.substr(0, split));
            std::replace(entered.begin(), entered.end(), '~', '*');
            return entered + (split == std::string::npos ? std::string() : plain(text.substr(split)));
        }

        // The control that the gamepad is on, when the player uses one.
        dx::UObject* gamepadFocus()
        {
            constexpr int32_t GamepadMode = 0;
            dx::UObject* root = dx::extension::rootWindow();
            return script::integer(root, "cursorMode") == GamepadMode ? script::object(script::object(root, "activeNav"), "focused") : nullptr;
        }

        struct Place {
            float x = 0;
            float y = 0;
        };

        // Buttons without a text, by the variable of the security screen that holds them.
        constexpr std::pair<const char*, const char*> PictureButtons[] = {
            { "btnPanUp", "Up" },
            { "btnPanDown", "Down" },
            { "btnPanLeft", "Left" },
            { "btnPanRight", "Right" },
            { "btnZoomIn", "Zoom in" },
            { "btnZoomOut", "Zoom out" },
        };

        const char* pictureButton(UWindow* button, UWindow* part)
        {
            if (part->isA(dx::Name("ComputerScreenSecurity"))) {
                for (const auto& [variable, name] : PictureButtons) {
                    if (script::object(part, variable) == button) {
                        return name;
                    }
                }
            }
            return nullptr;
        }

        std::string buttonLabel(UButtonWindow* button, UWindow* part)
        {
            if (button->isA(dx::Name("HUDKeypadButton"))) {
                static constexpr const char* Keys[] = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#" };
                int32_t number = script::integer(button, "num");
                return number >= 0 && number < 12 ? Keys[number] : "";
            }
            if (button->isA(dx::Name("ComputerSecurityCameraViewButton"))) {
                return "Select";
            }
            std::string label = script::string(button, "buttonText");
            if (label.empty()) {
                label = button->text();
            }
            if (const char* name = label.empty() ? pictureButton(button, part) : nullptr) {
                return name;
            }
            return plain(label);
        }

        void beginItem(JsonWriter& json, const char* type, UWindow* item, UWindow* part, Place place)
        {
            json.beginObject();
            json.field("type", type);
            json.field("id", item->handle);
            // The hacking windows and the camera controls go beside the computer's own screen.
            json.field("side", part->isA(dx::Name("ComputerScreenHack")) || part->isA(dx::Name("ComputerScreenHackAccounts")) || pictureButton(item, part) != nullptr);
            json.field("x", static_cast<int32_t>(place.x)).field("y", static_cast<int32_t>(place.y));
            json.field("w", static_cast<int32_t>(item->width())).field("h", static_cast<int32_t>(item->height()));
        }

        void textBelow(UWindow* top, std::string& text)
        {
            if (!top->visible() || top->destroyed) {
                return;
            }
            if (auto* words = dx::cast<UTextWindow>(top); words && !words->text().empty()) {
                text += (text.empty() ? "" : "\n") + plain(words->text());
            }
            for (UWindow* child = top->firstChild(); child; child = child->nextSibling()) {
                textBelow(child, text);
            }
        }

        template <typename Type>
        Type* firstBelow(UWindow* top)
        {
            if (auto* found = dx::cast<Type>(top)) {
                return found;
            }
            for (UWindow* child = top->firstChild(); child; child = child->nextSibling()) {
                if (Type* found = firstBelow<Type>(child)) {
                    return found;
                }
            }
            return nullptr;
        }

        void list(JsonWriter& json, UListWindow* rows, UWindow* frame, UWindow* part, Place place)
        {
            beginItem(json, "list", frame, part, place);
            json.field("list", rows->handle);
            json.key("rows").beginArray();
            for (const UListWindow::Row& row : rows->rows) {
                std::string text;
                for (size_t i = 0; i < row.fields.size(); i++) {
                    bool hidden = i < rows->columns.size() && rows->columns[i].hidden;
                    if (!hidden && !row.fields[i].empty()) {
                        text += (text.empty() ? "" : "   ") + row.fields[i];
                    }
                }
                json.beginObject().field("row", row.id).field("text", text).field("selected", row.selected).endObject();
            }
            json.endArray();
            json.endObject();
        }

        void items(JsonWriter& json, UWindow* top, UWindow* part, Place place)
        {
            if (!top->visible() || top->destroyed) {
                return;
            }
            if (auto* clip = dx::cast<UClipWindow>(top)) {
                // Something longer than its frame. The panel does its own scrolling.
                if (auto* rows = firstBelow<UListWindow>(clip)) {
                    list(json, rows, clip, part, place);
                    return;
                }
                if (!firstBelow<UButtonWindow>(clip) && !firstBelow<UEditWindow>(clip)) {
                    std::string text;
                    textBelow(clip, text);
                    beginItem(json, "page", clip, part, place);
                    json.field("text", text).endObject();
                    return;
                }
            } else if (auto* rows = dx::cast<UListWindow>(top)) {
                list(json, rows, rows, part, place);
                return;
            } else if (auto* edit = dx::cast<UEditWindow>(top)) {
                beginItem(json, "edit", edit, part, place);
                json.field("text", edit->text());
                json.field("editable", script::flag(edit, "bEditable") && edit->sensitive());
                json.field("focused", script::object(dx::extension::rootWindow(), "FocusWindow") == edit);
                json.endObject();
                return;
            } else if (auto* button = dx::cast<UButtonWindow>(top)) {
                std::string label = buttonLabel(button, part);
                if (!label.empty()) {
                    beginItem(json, "button", button, part, place);
                    json.field("text", label);
                    json.field("enabled", button->sensitive());
                    json.field("focused", gamepadFocus() == button);
                    if (auto* toggle = dx::cast<UToggleWindow>(button)) {
                        json.field("on", toggle->toggled);
                    }
                    json.endObject();
                }
                return;
            } else if (auto* words = dx::cast<UTextWindow>(top)) {
                // The hacking window rains random letters behind its message.
                bool rain = part->isA(dx::Name("ComputerScreenHack")) && script::object(part, "winDigits") == words;
                // "Click on a camera view", and those are not on the panel.
                bool cameraHint = part->isA(dx::Name("ComputerScreenSecurity")) && script::object(part, "winInfo") == words;
                bool keypad = part->isA(dx::Name("HUDKeypadWindow"));
                std::string text = rain || cameraHint ? std::string() : keypad ? keypadText(words->text()) : plain(words->text());
                if (!text.empty()) {
                    beginItem(json, "text", words, part, place);
                    json.field("text", text).endObject();
                }
            } else if (top->isA(dx::Name("ProgressBarWindow"))) {
                float low = script::real(top, "lowValue");
                float high = script::real(top, "highValue");
                beginItem(json, "bar", top, part, place);
                json.field("value", high > low ? (script::real(top, "currentValue") - low) / (high - low) : 0.0f).endObject();
                return;
            }
            bool scrollArea = top->isA(dx::Name("ScrollAreaWindow"));
            for (UWindow* child = top->firstChild(); child; child = child->nextSibling()) {
                // The scroll bar beside a scrolling area is of no use on the panel.
                if (!scrollArea || dx::cast<UClipWindow>(child)) {
                    items(json, child, part, { place.x + child->x(), place.y + child->y() });
                }
            }
        }

        // Things just picked up, in the window where the original announces them.
        UWindow* pickups(dx::UObject* player)
        {
            dx::UObject* conversation = script::object(script::actor(player, "conPlay"), "conWinThird");
            if (UWindow* shown = shownWindow(script::object(conversation, "winReceived"))) {
                return shown;
            }
            return shownWindow(script::object(script::object(dx::extension::rootWindow(), "hud"), "receivedItems"));
        }

        void received(JsonWriter& json, UWindow* top)
        {
            for (UWindow* child = top->firstChild(); child; child = child->nextSibling()) {
                if (child->isA(dx::Name("HUDReceivedDisplayItem"))) {
                    dx::UObject* icon = script::object(script::object(child, "winIcon"), "Background");
                    json.beginObject();
                    json.field("text", script::callString(script::object(child, "winLabel"), "GetText"));
                    if (script::alive(icon)) {
                        json.field("icon", icon->pathName());
                    }
                    json.endObject();
                } else {
                    received(json, child);
                }
            }
        }

        bool contains(UWindow* top, int64_t handle, UWindow*& found)
        {
            if (!top->visible() || top->destroyed) {
                return false;
            }
            if (static_cast<int64_t>(top->handle) == handle) {
                found = top;
                return true;
            }
            for (UWindow* child = top->firstChild(); child; child = child->nextSibling()) {
                if (contains(child, handle, found)) {
                    return true;
                }
            }
            return false;
        }

        // Only windows inside the menu that is open now can be reached.
        template <typename Type>
        Type* target(const Open& open, int64_t handle)
        {
            UWindow* found = nullptr;
            for (UWindow* part : open.parts) {
                if (contains(part, handle, found)) {
                    return dx::cast<Type>(found);
                }
            }
            return nullptr;
        }

        void pressRow(UListWindow* list, int32_t id)
        {
            const UListWindow::Row* row = list->row(id);
            if (!row) {
                return;
            }
            // As with the mouse: the first press selects, another one on the same row opens it.
            if (row->selected) {
                list->notifyActivated(id);
            } else {
                list->setRow(id, true, true);
            }
        }
    }

    std::string snapshot(dx::UObject* player, uint32_t moved)
    {
        Open open = findOpen(player, moved);
        for (UWindow* part : open.parts) {
            if (part->width() <= 0) {
                // Opened in this frame. Drawing would lay it out, but that comes later.
                dx::cast<UWindow>(dx::extension::rootWindow())->updateLayout();
                break;
            }
        }
        JsonWriter json;
        json.beginObject();
        json.field("kind", open.kind());
        json.key("items").beginArray();
        for (UWindow* part : open.parts) {
            // Places are within the terminal or the conversation, so that parts keep their order.
            items(json, part, part, { part->x(), part->y() });
        }
        json.endArray();
        json.key("received").beginArray();
        if (UWindow* shown = (moved & MenuPickups) ? pickups(player) : nullptr) {
            received(json, shown);
        }
        json.endArray();
        json.endObject();
        return json.text();
    }

    bool shows(dx::UObject* player, uint32_t moved, dx::UObject* window)
    {
        return moved != 0 && player && window && target<UWindow>(findOpen(player, moved), window->handle);
    }

    void leaveOutOnGameScreen(dx::UObject* player, uint32_t moved, dx::UObject* keyboard)
    {
        std::vector<const dx::UObject*> hidden;
        if (keyboard) {
            hidden.push_back(keyboard);
        }
        if (moved != 0 && player) {
            Open open = findOpen(player, moved);
            for (UWindow* part : open.parts) {
                // The pictures of the security cameras exist only on the game screen.
                if (!(open.security && part->isA(dx::Name("ComputerScreenSecurity")))) {
                    hidden.push_back(part);
                }
            }
            if (open.terminal && (moved & MenuHacking)) {
                hidden.push_back(script::object(open.terminal, "winHackShadow"));
                hidden.push_back(script::object(open.terminal, "winHackAccountsShadow"));
            }
            // The gamepad's focus frame and button hints would hang in the air without the menu.
            bool whole = !open.parts.empty() && !open.security && (!open.terminal || (moved & MenuComputers));
            UWindow* root = whole ? window(dx::extension::rootWindow()) : nullptr;
            for (UWindow* child = root ? root->firstChild() : nullptr; child; child = child->nextSibling()) {
                if (child->isA(dx::Name("MenuFocusOverlay")) || child->isA(dx::Name("ControllerHintOverlay"))) {
                    hidden.push_back(child);
                }
            }
            if (moved & MenuPickups) {
                hidden.push_back(pickups(player));
            }
        }
        dx::extension::setUndrawnWindows(std::move(hidden));
    }

    bool perform(dx::UObject* player, uint32_t moved, const Command& command)
    {
        static constexpr std::string_view Verbs[] = { "press", "row", "focus", "type", "erase", "enter", "close" };
        if (std::find(std::begin(Verbs), std::end(Verbs), command.verb) == std::end(Verbs)) {
            return false;
        }
        Open open = findOpen(player, moved);
        if (open.parts.empty()) {
            return true;
        }
        if (command.verb == "press") {
            auto* button = target<UButtonWindow>(open, command.arg(0));
            if (button && button->sensitive()) {
                dx::vm::Call(button, "PressButton").run();
            }
        } else if (command.verb == "row") {
            if (auto* list = target<UListWindow>(open, command.arg(0))) {
                pressRow(list, static_cast<int32_t>(command.arg(1)));
            }
        } else if (command.verb == "close") {
            // A conversation cannot be left this way, and neither can it in the original.
            if (!open.conversation) {
                dx::extension::keyEvent(dx::IK_Escape, dx::IST_Press, 0);
                dx::extension::keyEvent(dx::IK_Escape, dx::IST_Release, 0);
            }
        } else if (auto* edit = target<UEditWindow>(open, command.arg(0)); edit && edit->sensitive() && script::flag(edit, "bEditable")) {
            edit->setFocusWindow(edit);
            if (command.verb == "type") {
                char character = static_cast<char>(command.arg(1));
                if (character >= ' ' && character <= '~') {
                    edit->keyPressed(std::string(1, character));
                }
            } else if (command.verb == "erase") {
                edit->deleteChar(true, true);
            } else if (command.verb == "enter") {
                edit->virtualKeyPressed(dx::IK_Enter, false);
            }
        }
        return true;
    }
}
