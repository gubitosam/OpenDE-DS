# The second screen

OpenDE-DS shows a live touch panel on the lower screen of a dual-screen handheld while Deus Ex runs on the upper one. It was made for the AYN Thor. This file records how it works and why. The OpenMW-DS project was studied for its behaviour; none of its code or assets are used, because it is GPL-3.0 and this repository is MIT.

## How the parts fit

```
game thread (SDL main thread)                         Android UI thread
Game::step()
  world->tick, extension::tick
  panel::Host::tick
    runs queued commands  <---- CommandQueue <------- PanelBridge.send("belt 3")
    builds snapshots, sends changed ones -----------> PanelBridge.onSection -> tab views
```

| Where | What |
| --- | --- |
| `src/panel/snapshot.*` | Reads game state and writes JSON. Never changes anything. |
| `src/panel/actions.*` | Turns a command into calls to the game's own script functions. |
| `src/panel/command_queue.*` | The only thing both threads touch, besides a few atomics. |
| `src/panel/host.*` | Timing, change detection, epochs, and when commands are refused. |
| `src/panel/game_hud.*` | Hides parts of the game's HUD while the panel shows them. |
| `src/panel/menus.*` | The original's open menus, for those that moved to the panel. |
| `src/panel/bridge.*` | JNI, and the `panel` debug verb. |
| `com.opende.deusex.panel` | The Android side: finding the display, the window, the tabs. |

The engine keeps all rules. The panel knows how to draw and which command a tap sends.

### What the code offers

- The engine runs the original UnrealScript bytecode. `dx::vm::Call(object, "Function")` calls any script function, and `UObject::propertyAddress` reads any script variable by name. The panel needs no changes to the scripts.
- SDL's main thread is the game thread. It is not the Android UI thread, so views must never read game objects.
- `OpenDEActivity` is an `SDLActivity` in its own process. SDL owns one window with one `SurfaceView`. Gamepad input arrives through the focused window.

## Drawing: an Android Presentation with native views

The panel is an `android.app.Presentation`, made of ordinary views, on the first display that Android offers for presentations. The alternative was a second surface drawn by the engine.

- **Frame rate.** An engine-drawn surface needs a second EGL surface, a context switch and a second swap each frame, all on the thread that already limits the game. Native views are drawn by Android's own render thread, and only when something changes.
- **Touch and text.** Scrolling, long press and wrapped text come with the views.
- **Isolation.** Displays come and go. A presentation can be closed and reopened without touching SDL or the GL context.

The cost is that game textures have to be converted for the panel. Each one is converted once.

A presentation cannot be placed on the default display. That would matter for swapping the screens, which Michael decided to leave out.

### Input focus

Android sends gamepad and key events to the focused window. The panel's window has `FLAG_NOT_FOCUSABLE`, so it receives touches and never focus, and the gamepad stays with the game.

### Displays coming and going

`SecondScreen` listens for display changes between the activity's `onStart` and `onStop`.

- No second display: nothing is created, and `Host::tick` returns after one atomic read.
- The display sleeps: snapshots stop. They start again, complete, when it wakes.
- The display disappears or changes size: Android closes the window, and it is opened again if the display is still there.
- The game goes to the background: the panel closes. It returns with the game.

`density`, `fontScale`, `touchscreen` and `colorMode` were added to the activity's `configChanges`. Without them, Android restarts the activity when they change, and the running game is lost.

## Snapshots and commands

Snapshots are split into sections. Only the ones on screen are built: ten times a second for the HUD, less often for the rest. A section is sent only when its text differs from the last one.

A command is a line of text, `<epoch> <verb> <arguments>`.

- **Epoch.** Loading a map recreates every object, so object numbers in old snapshots would mean something else. The epoch goes up with each map, and commands from an older one are dropped.
- **Age.** A command the game could not answer within a second is dropped, so taps made during a long stall do not all fire at once afterwards.
- **Validity.** An object number is accepted only if that object is still in the list it came from, such as the player's inventory.

Requests for pictures and details are only checked for their epoch. They change nothing, and the panel asks for a picture only once.

### The tabs

| Tab | Tap | Hold |
| --- | --- | --- |
| HUD | Belt slot: equip | |
| Inventory | Equip or use, by the same rule as the original's buttons | Details, drop, belt slot, ammunition, weapon mods. Dragging moves an item in the grid or onto a belt slot |
| Augs | Switch on or off | Description, upgrade |
| Health | Heal one part, or all | |
| Skills | Details, upgrade | |
| Data | Goals, notes, conversations, images | |

- **Details** come from the original's own code. The game fills an information window that is never shown, and the panel reads its text. Weapon statistics therefore include skills and mods exactly as the original shows them.
- **Healing** calls the functions of the original's health screen on a hidden copy of it, so the medicine skill and the number of medkits count as usual.
- **Pictures** are read from the player's own game files, two at most per frame, and kept in memory. Icons are see-through where the original draws them so.
- **Notes are read-only.** The panel window never takes focus, so it cannot have a keyboard. Notes can still be written in the original menu.

### The original's look

The panel is dressed in the original's own interface art. None of it is in the app: everything comes from the player's copy of the game while it runs.

- **Windows and buttons.** `Frame.java` cuts the window, box, button and key out of the original's pictures and stretches their middles, so corners and edges stay as drawn. One pixel of the art becomes two or three on the screen.
- **Augmentations** use the original screen itself: the body, a place for each augmentation, the organs that light up when one is installed, the connecting lines, yellow for off and green for on. The sizes and places come from `PersonaScreenAugmentations`.
- **Health** uses the body from the augmentation screen as well, with the original's boxes and lines. The original has another body for health, but this one was asked for. A hurt part is tinted from yellow to red, and a lost one is dark red. The picture lacks the right shin, because the original covers that corner with a box. The panel covers it too. The page has no size of its own: the body is as tall as fits, and the boxes share what is left.
- **The belt** is the original's, at 2.2 times its size.
- **Fonts.** The game has bitmap fonts, and Android only lays out text in outline fonts. `src/panel/font_file.cc` turns a game font into a TrueType file in memory, with an outline for every run of pixels. Android can only load that from a file, so the app keeps it in its private cache. Characters that a game font lacks come from Android's fonts.
- **Colours.** The HUD snapshot carries the colours of the theme chosen in the game's options, and the panel is made again when they change. Window and button colours are doubled, because the original draws them at half strength over the lit game and the panel has only black behind it.
- **Bars** take their colour from the original's rule: green above 80%, yellow at 40%, red below 10%.

### Settings and the game's own HUD

The Setup tab keeps its settings in the app's own preferences, not in the game's.

- **Moving items.** A finger that moves takes the item with it, also after holding has opened its details. The `move` command calls `SetInvSlots`, `IsEmptyItemSlot` and `PlaceItemInSlot`, as the original's inventory screen does when a drag ends: the item's own cells count as free, items never swap, and one that does not fit goes back. The green and red under the finger come from the last snapshot, and the game decides again on the drop. If it has not confirmed the move within 700 ms, the panel shows the item at its old place. Belt slots 1 to 9 appear beside the grid during a drag.
- **Starting items.** The game gives what the player starts with no place in the grid. The original's inventory screen finds one when it opens. While the panel's Inventory tab is open, the panel does the same with the same functions, but marks the items that have a place first, so that a new one never lands on them.
- **Keyboard.** While the panel is visible, text fields on the game screen use the panel's keyboard. In the game (`src/panel/keyboard.cc`) the panel shows the field's text, and its keys are commands to that field. SDL's text input still runs, so that a real keyboard works, but without opening Android's. The gamepad's own keyboard stays open for its buttons but is not drawn, and the panel marks the key it is on. The launcher runs before the panel hears from the game, so there `SDLActivity.onTextInput`, a small hook in SDL's Java code, opens the same keyboard, and its keys go to SDL. With no second screen, or a dark panel, the keyboards are where they were. The panel's has only ASCII, so accented letters need a real keyboard.
- **Hidden HUD parts.** The belt, health, ammunition and active items can be hidden on the game screen. The panel calls the same `SetVisibility` that the original's HUD options use, in every frame, because the original shows its HUD again after menus. The player's saved options are not touched. When the panel sleeps, goes dark or disappears, `UpdateSettings` brings everything back, so the player is never left without either.
- **Air and worn gear.** The original draws the breath meter inside the health display and shows armour and goggles among the active items. The panel shows both, so hiding those parts loses nothing. The damage direction marks have no counterpart on the panel and always stay.
- **Brightness** is a black layer over the panel, because Android does not reliably dim a second display for one window.

Swapping the two screens was planned and then left out, as Michael decided.

### Menus that move to the panel

Conversation choices, items picked up, keypads, computers with ATMs, and hacking each have a switch in Setup. All are off at first, which leaves the original menus alone.

The original menu still opens and does all the work. `src/panel/menus.*` lists the buttons, text fields, lists and texts of the open window, and the panel lays them out again in the same order with room for fingers. A tap calls `PressButton` on the original's own button, and a key goes to its own text field. Wrong passwords, hacking time, detection and lockouts are therefore the original's. Commands reach only windows inside the menu that is open.

The game screen leaves the moved window out when drawing (`extension::setUndrawnWindows`). The window stays open and keeps the focus, so the gamepad still works in it, and Back closes it. The panel then marks the control that the gamepad is on. If the panel sleeps or goes away in the middle, the menu appears on the game screen at once.

What differs from the brief or from the original:

- **Looting.** Deus Ex has no loot menu. Searching a body takes everything at once and announces it. Only that announcement can move.
- **Security cameras.** Their pictures are drawn by the game, so that screen stays on the game screen while its controls are on the panel as well. The pan speed slider is only on the game screen.
- **No explanations.** The panel carries labels, values and the game's own words, and no hints, notes or status messages. When the game takes no commands, the tabs are only dimmed.
- **Keyboard.** The panel never has focus, so Android's keyboard cannot open for it. `KeyboardView` sends letters, digits and spaces.

None of this changes the balance. The original does not pause for these menus, and neither does the panel.

### When the panel may only look

Commands other than those for a moved menu are refused when the original would not let the player do the same: no player, dead, in a conversation, a menu or modal window open, or `RestrictInput()` true (cutscenes, paralysis). The panel dims and says why.

## Pausing and balance

The original pauses the game while a full-screen menu is open. It does not pause for the belt or the augmentation keys. The panel does not pause either, because the point is to keep the game visible.

This changes the balance in both directions:

- Inventory, medkits on a chosen body part, skill upgrades and augmentation upgrades happen in real time. The original gives a free pause for them. In a fight the panel is **harder** in that respect.
- Reading goals, notes and health takes no menu, so checking them is **easier**.

The original menus remain available from the gamepad, and they still pause.

## A separate app

- The application id is `com.opende.ds` and the name OpenDE-DS, so it installs beside OpenDE and has its own saves and settings. The Java namespace keeps upstream's `com.opende.deusex`, which keeps merges and JNI names simple.
- The in-app updater looks only at the releases of `gubitosam/OpenDE-DS`, and refuses a file whose package name is not this app's. Android itself also refuses a package signed with another key.
- Release builds are signed with a key that is not in git. `OPENDE_DS_SIGNING` names a properties file with `storeFile` (beside that file), `storePassword`, `keyAlias` and `keyPassword`. Losing the key means that no update can be installed over an existing copy.

```
cd android
OPENDE_DS_SIGNING=/path/opende-ds.properties bash gradlew assembleRelease
```

## Testing without a handheld

`tests/unit/panel_test.cc` covers the JSON, the queue and, with game data, real snapshots and actions.

The `panel` verb drives the panel in a scripted desktop run or through the Android debug bridge:

```
deusex --game <dir> --frames 90 --at "10:panel show 0" --at "20:panel give DeusEx.WeaponPistol" \
       --at "40:panel belt 1" --at "80:panel dump" 01_NYC_UNATCOIsland
```

`panel open <class>` puts a keypad or a computer in the level and uses it. `panel save <dir>` writes the snapshots and pictures to files, and `panel cost` prints the time that the panel took on the game thread since the last `panel cost`. On Android the lines go into `OpenDE/debug_cmd.txt`, and the answer to `logcat`. The activity's `map` extra opens a map directly.

Measured on a desktop machine, on Liberty Island with a full belt, each tab costs 0.02 ms per frame on average and 0.3 ms at worst. That covers the game thread only. The time Android needs to draw the views has to be measured on the handheld.

Sleep, wake, leaving the game and removing the display were tried on an Android 13 emulator with a simulated second display, and repeatedly in a simulation of `SecondScreen` alone.

## Risks

- **Focus.** If a system update gives focus to the panel after all, the gamepad stops working. Only the real device can show this.
- **Mods.** Snapshots read variables by name. A missing one gives an empty value and not a crash, but a mod that changes how inventory works could make an action behave differently.
- **Upstream merges.** `src/extension/window.cc` skips the moved windows when drawing, and `main.cc` calls the panel in a few places. Everything else is in new files.
