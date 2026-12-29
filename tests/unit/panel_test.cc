#include "core/config.h"
#include "core/objects.h"
#include "core/vm.h"
#include "engine/actor.h"
#include "engine/console.h"
#include "engine/world.h"
#include "extension/extension.h"
#include "panel/bridge.h"
#include "panel/command_queue.h"
#include "panel/host.h"
#include "panel/json.h"
#include "panel/lookup.h"
#include "panel/player_state.h"
#include "panel/script_access.h"
#include "panel/snapshot.h"

#include <catch_amalgamated.hpp>

#include <map>
#include <memory>
#include <string>
#include <thread>
#include <vector>

namespace {
    const char* const Island = "01_NYC_UNATCOIsland";

    // A running level with a host attached, the way the game loop drives it.
    struct Playground {
        std::unique_ptr<dx::World> world;
        dx::UObject* player = nullptr;
        panel::Host host;
        std::map<std::string, std::string> sections;
        int sent = 0;
        double now = 100;

        Playground()
        {
            dx::engine::initialize(DEUSEX_GAME_DATA);
            dx::config::system().set("Engine.Engine", "Root", "DeusEx.DeusExRootWindow");
            dx::objects::unloadPackage(dx::Name(Island));
            world = std::make_unique<dx::World>();
            REQUIRE(world->loadMap(Island));
            player = world->player();
            REQUIRE(player != nullptr);
            // Skip the opening conversation, which would block the panel.
            panel::script::callVoid(player, "AbortConversation");
            host.setSink([this](std::string_view section, const std::string& json) {
                sections[std::string(section)] = json;
                sent++;
            });
            host.showTab(panel::Tab::Hud);
            for (const char* item : { "DeusEx.WeaponPistol", "DeusEx.MedKit", "DeusEx.Lockpick" }) {
                INFO(item);
                REQUIRE(panel::debugGive(player, item));
            }
            run(5);
        }

        ~Playground()
        {
            dx::console::resetInput(world->player());
            dx::objects::unloadPackage(dx::Name(Island));
            world.reset();
        }

        Playground(const Playground&) = delete;
        Playground& operator=(const Playground&) = delete;

        void run(int frames)
        {
            for (int i = 0; i < frames; i++) {
                now += 1.0 / 30.0;
                world->tick(1.0f / 30.0f);
                host.tick(world->player(), now);
            }
        }

        void command(const std::string& text)
        {
            REQUIRE(host.send(std::to_string(host.epoch()) + " " + text, now));
        }

        bool shows(const std::string& section, const std::string& text)
        {
            return sections[section].find(text) != std::string::npos;
        }

        // The item of a class the player carries, given to them if need be.
        dx::UObject* carried(const std::string& className)
        {
            dx::Name name(className);
            if (!panel::lookup::itemOfClass(player, name)) {
                INFO(className);
                REQUIRE(panel::debugGive(player, "DeusEx." + className));
            }
            dx::UObject* item = panel::lookup::itemOfClass(player, name);
            REQUIRE(item != nullptr);
            return item;
        }

        void act(const std::string& verb, dx::UObject* target, const std::string& rest = "")
        {
            command(verb + " " + std::to_string(target->handle) + rest);
            run(2);
        }

        int32_t& integer(dx::UObject* object, const char* name)
        {
            return *const_cast<int32_t*>(panel::script::find<int32_t>(object, name));
        }

        float& real(dx::UObject* object, const char* name)
        {
            return *const_cast<float*>(panel::script::find<float>(object, name));
        }

        dx::UObject* inHand()
        {
            return panel::script::actor(player, "inHand");
        }

        dx::UObject* beltItem(int32_t slot)
        {
            dx::UObject* hud = panel::script::actor(dx::extension::rootWindow(), "hud");
            dx::UObject* belt = panel::script::actor(hud, "belt");
            return panel::script::actor(panel::script::actor(belt, "objects", slot), "item");
        }
    };
}

TEST_CASE("panel JSON escapes text and converts Windows-1252 to UTF-8", "[panel]")
{
    panel::JsonWriter json;
    json.beginObject();
    json.field("quote", "a \"b\" \\ c\n\x01");
    json.field("curly", "\x93Paul\x94 caf\xe9");
    json.field("count", 3);
    json.field("on", true);
    json.field("energy", 12.34f);
    json.key("list").beginArray().value(1).null().beginObject().endObject().endArray();
    json.endObject();
    CHECK(json.text() == "{\"quote\":\"a \\\"b\\\" \\\\ c\\n\\u0001\",\"curly\":\"\u201cPaul\u201d caf\u00e9\",\"count\":3,\"on\":true,\"energy\":12.3,\"list\":[1,null,{}]}");
    CHECK(panel::fromUtf8(panel::toUtf8("\x93Paul\x94 caf\xe9 \x80")) == "\x93Paul\x94 caf\xe9 \x80");
    CHECK(panel::fromUtf8("\u4e2d!") == "?!");
}

TEST_CASE("panel commands parse an epoch, a verb, numbers and text", "[panel]")
{
    std::optional<panel::Command> command = panel::parseCommand("7 note.set 12 -3 call Paul 2 times");
    REQUIRE(command.has_value());
    CHECK(command->epoch == 7);
    CHECK(command->verb == "note.set");
    CHECK(command->args == std::vector<int64_t> { 12, -3 });
    CHECK(command->arg(0) == 12);
    CHECK(command->arg(5) == -1);
    CHECK(command->text == "call Paul 2 times");
    CHECK_FALSE(panel::parseCommand("").has_value());
    CHECK_FALSE(panel::parseCommand("belt 1").has_value());
    CHECK_FALSE(panel::parseCommand("7").has_value());
    CHECK_FALSE(panel::parseCommand("-7 belt").has_value());
}

TEST_CASE("panel command queue keeps order, is bounded and drains once", "[panel]")
{
    panel::CommandQueue queue;
    CHECK_FALSE(queue.push("nonsense", 1));
    for (size_t i = 0; i < panel::CommandQueue::Capacity; i++) {
        CHECK(queue.push("1 belt " + std::to_string(i), 1));
    }
    CHECK_FALSE(queue.push("1 belt 99", 1));
    std::vector<panel::Command> commands = queue.drain();
    REQUIRE(commands.size() == panel::CommandQueue::Capacity);
    CHECK(commands.front().arg(0) == 0);
    CHECK(commands.back().arg(0) == static_cast<int64_t>(panel::CommandQueue::Capacity) - 1);
    CHECK(queue.drain().empty());
}

TEST_CASE("panel command queue loses nothing between two threads", "[panel]")
{
    panel::CommandQueue queue;
    constexpr int64_t Count = 5000;
    std::thread writer([&queue]() {
        for (int64_t i = 0; i < Count; i++) {
            while (!queue.push("1 belt " + std::to_string(i), 0)) {
                std::this_thread::yield();
            }
        }
    });
    int64_t expected = 0;
    bool inOrder = true;
    while (expected < Count) {
        for (const panel::Command& command : queue.drain()) {
            inOrder = inOrder && command.arg(0) == expected;
            expected++;
        }
    }
    writer.join();
    CHECK(inOrder);
}

TEST_CASE("panel host without a player reports that and performs nothing", "[panel]")
{
    panel::Host host;
    std::map<std::string, std::string> sections;
    int sent = 0;
    host.setSink([&](std::string_view section, const std::string& json) {
        sections[std::string(section)] = json;
        sent++;
    });
    host.tick(nullptr, 1);
    CHECK(sent == 0);
    host.showTab(panel::Tab::Hud);
    CHECK(host.send("1 belt 1", 1));
    host.tick(nullptr, 1);
    CHECK(sections["hud"] == "1 {\"blocked\":\"none\"}");
    host.tick(nullptr, 2);
    CHECK(sent == 1);
    host.showTab(panel::Tab::Hidden);
    host.tick(nullptr, 3);
    CHECK(sent == 1);
}

TEST_CASE("panel HUD snapshot follows health and energy", "[data][panel]")
{
    Playground game;
    CHECK(game.shows("hud", "\"blocked\":\"\""));
    CHECK(game.shows("hud", "{\"part\":\"head\",\"health\":100,\"max\":100}"));
    CHECK(game.shows("hud", "\"energyMax\":100.0"));
    int before = game.sent;
    game.run(30);
    CHECK(game.sent == before);
    *const_cast<int32_t*>(panel::script::find<int32_t>(game.player, "HealthLegLeft")) = 37;
    *const_cast<float*>(panel::script::find<float>(game.player, "Energy")) = 42.0f;
    game.run(5);
    CHECK(game.shows("hud", "{\"part\":\"legLeft\",\"health\":37,\"max\":100}"));
    CHECK(game.shows("hud", "\"energy\":42.0"));
}

TEST_CASE("panel belt tap equips the item in that slot", "[data][panel]")
{
    Playground game;
    int32_t slot = 0;
    for (int32_t i = 1; i < 10 && slot == 0; i++) {
        dx::UObject* item = game.beltItem(i);
        if (item && item->isA(dx::Name("DeusExWeapon")) && item != panel::script::actor(game.player, "inHand")) {
            slot = i;
        }
    }
    INFO(game.sections["hud"]);
    REQUIRE(slot != 0);
    dx::UObject* item = game.beltItem(slot);

    SECTION("a fresh tap works")
    {
        game.command("belt " + std::to_string(slot));
        game.run(60);
        CHECK(panel::script::actor(game.player, "inHand") == item);
        CHECK(game.shows("hud", "\"held\":true"));
    }
    SECTION("a tap from before a map change is dropped")
    {
        std::string old = std::to_string(game.host.epoch());
        game.host.beginMapChange();
        REQUIRE(game.host.send(old + " belt " + std::to_string(slot), game.now));
        game.run(60);
        CHECK(panel::script::actor(game.player, "inHand") != item);
    }
    SECTION("a tap the game was too busy to answer is dropped")
    {
        game.command("belt " + std::to_string(slot));
        game.now += 5;
        game.run(60);
        CHECK(panel::script::actor(game.player, "inHand") != item);
    }
    SECTION("a dead player cannot equip")
    {
        *const_cast<int32_t*>(panel::script::find<int32_t>(game.player, "Health")) = 0;
        CHECK(panel::currentBlock(game.player) == panel::Block::Dead);
        game.command("belt " + std::to_string(slot));
        game.host.tick(game.player, game.now);
        CHECK(panel::script::actor(game.player, "inHandPending") != item);
        *const_cast<int32_t*>(panel::script::find<int32_t>(game.player, "Health")) = 100;
    }
}

TEST_CASE("panel equips, holsters, uses and drops inventory items", "[data][panel]")
{
    Playground game;
    game.host.showTab(panel::Tab::Inventory);
    dx::UObject* pistol = game.carried("WeaponPistol");
    dx::UObject* kit = game.carried("MedKit");
    game.run(10);
    CHECK(game.shows("inventory", "\"name\":\"Pistol\""));
    CHECK(game.shows("inventory", "\"columns\":5,\"rows\":6"));

    game.act("equip", pistol);
    game.run(60);
    CHECK(game.inHand() == pistol);
    game.act("equip", pistol);
    game.run(60);
    CHECK(game.inHand() == nullptr);

    game.integer(game.player, "HealthTorso") = 50;
    game.act("use", kit);
    game.run(30);
    CHECK(panel::script::integer(game.player, "HealthTorso") > 50);
    CHECK(panel::lookup::itemOfClass(game.player, "MedKit") == nullptr);
    game.act("use", pistol);
    CHECK(game.inHand() == nullptr);

    game.act("drop", pistol);
    game.run(5);
    CHECK(panel::lookup::itemOfClass(game.player, "WeaponPistol") == nullptr);
    CHECK_FALSE(game.shows("inventory", "\"name\":\"Pistol\""));
    CHECK(game.beltItem(1) != pistol);
    // It is on the ground now, so its number no longer names anything.
    game.act("equip", pistol);
    game.run(30);
    CHECK(game.inHand() != pistol);

    dx::UObject* keyRing = panel::script::actor(game.player, "KeyRing");
    REQUIRE(keyRing != nullptr);
    game.act("drop", keyRing);
    CHECK(panel::lookup::itemOfClass(game.player, "NanoKeyRing") == keyRing);
}

TEST_CASE("panel assigns belt slots but never the key ring's", "[data][panel]")
{
    Playground game;
    dx::UObject* pistol = game.carried("WeaponPistol");
    dx::UObject* keyRing = game.beltItem(0);
    game.act("assign", pistol, " 7");
    CHECK(game.beltItem(7) == pistol);
    CHECK(game.beltItem(1) != pistol);
    game.act("assign", pistol, " 0");
    CHECK(game.beltItem(0) == keyRing);
    CHECK(game.beltItem(7) == pistol);
    game.act("unassign", pistol);
    CHECK(game.beltItem(7) == nullptr);
}

TEST_CASE("panel fits a weapon mod only where the game allows it", "[data][panel]")
{
    Playground game;
    dx::UObject* pistol = game.carried("WeaponPistol");
    dx::UObject* mod = game.carried("WeaponModSilencer");
    dx::UObject* rifle = game.carried("WeaponRifle");
    dx::vm::Call allowed(mod, "CanUpgradeWeapon");
    REQUIRE(panel::script::result<uint32_t>(allowed.obj(rifle)) != 0);
    dx::UObject* baton = game.carried("WeaponBaton");
    game.act("mod", mod, " " + std::to_string(baton->handle));
    CHECK(panel::lookup::itemOfClass(game.player, "WeaponModSilencer") == mod);
    game.act("mod", mod, " " + std::to_string(rifle->handle));
    CHECK(panel::script::flag(rifle, "bHasSilencer"));
    CHECK(panel::lookup::itemOfClass(game.player, "WeaponModSilencer") == nullptr);
    CHECK_FALSE(panel::script::flag(pistol, "bHasSilencer"));
}

TEST_CASE("panel heals one body part through the original health screen", "[data][panel]")
{
    Playground game;
    game.carried("MedKit");
    game.host.showTab(panel::Tab::Health);
    game.run(10);
    CHECK(game.shows("health", "\"medkits\":1"));
    // Nothing is damaged, so nothing is spent.
    game.command("heal 1");
    game.command("heal -1");
    game.run(2);
    CHECK(panel::lookup::itemOfClass(game.player, "MedKit") != nullptr);

    game.integer(game.player, "HealthArmLeft") = 20;
    game.integer(game.player, "HealthLegLeft") = 20;
    game.command("heal 3");
    game.run(10);
    CHECK(panel::script::integer(game.player, "HealthArmLeft") == 50);
    CHECK(panel::script::integer(game.player, "HealthLegLeft") == 20);
    CHECK(panel::lookup::itemOfClass(game.player, "MedKit") == nullptr);
    CHECK(panel::currentBlock(game.player) == panel::Block::None);
    // No kit left.
    game.command("heal 5");
    game.run(2);
    CHECK(panel::script::integer(game.player, "HealthLegLeft") == 20);

    game.carried("MedKit");
    game.command("heal -1");
    game.run(2);
    int32_t healed = panel::script::integer(game.player, "HealthArmLeft") + panel::script::integer(game.player, "HealthLegLeft") - 70;
    CHECK(healed == 30);
    CHECK_FALSE(game.world->paused);
}

TEST_CASE("panel skill upgrades cost points and stop when they run out", "[data][panel]")
{
    Playground game;
    game.host.showTab(panel::Tab::Skills);
    dx::UObject* skill = panel::script::object(panel::script::actor(game.player, "SkillSystem"), "FirstSkill");
    REQUIRE(skill != nullptr);
    int32_t cost = panel::script::callInteger(skill, "GetCost");
    int32_t level = panel::script::integer(skill, "CurrentLevel");
    REQUIRE(cost > 0);
    game.integer(game.player, "SkillPointsAvail") = cost - 1;
    game.act("skillup", skill);
    CHECK(panel::script::integer(skill, "CurrentLevel") == level);
    game.integer(game.player, "SkillPointsAvail") = cost + 5;
    game.act("skillup", skill);
    CHECK(panel::script::integer(skill, "CurrentLevel") == level + 1);
    CHECK(panel::script::integer(game.player, "SkillPointsAvail") == 5);
}

TEST_CASE("panel augmentation taps follow the game's energy rules", "[data][panel]")
{
    Playground game;
    game.host.showTab(panel::Tab::Augmentations);
    game.run(10);
    dx::UObject* first = panel::script::object(panel::script::actor(game.player, "AugmentationSystem"), "FirstAug");
    dx::UObject* light = panel::lookup::walk(first, "next", [](dx::UObject* aug) { return aug->isA(dx::Name("AugLight")); });
    dx::UObject* infolink = panel::lookup::walk(first, "next", [](dx::UObject* aug) { return aug->isA(dx::Name("AugDatalink")); });
    REQUIRE(light != nullptr);
    REQUIRE(infolink != nullptr);
    REQUIRE(panel::script::flag(light, "bHasIt"));

    game.act("aug", light);
    CHECK(panel::script::flag(light, "bIsActive"));
    game.run(60);
    CHECK(panel::script::real(game.player, "Energy") < 100.0f);
    game.act("aug", light);
    CHECK_FALSE(panel::script::flag(light, "bIsActive"));
    bool before = panel::script::flag(infolink, "bIsActive");
    game.act("aug", infolink);
    CHECK(panel::script::flag(infolink, "bIsActive") == before);

    game.real(game.player, "Energy") = 0;
    game.act("aug", light);
    CHECK_FALSE(panel::script::flag(light, "bIsActive"));

    game.carried("BioelectricCell");
    game.command("cell");
    game.run(10);
    CHECK(panel::script::real(game.player, "Energy") > 0.0f);
    CHECK(panel::lookup::itemOfClass(game.player, "BioelectricCell") == nullptr);
}

TEST_CASE("panel details come from the item's own description", "[data][panel]")
{
    Playground game;
    dx::UObject* pistol = game.carried("WeaponPistol");
    game.act("info", pistol);
    INFO(game.sections["info"]);
    CHECK(game.shows("info", "\"id\":" + std::to_string(pistol->handle)));
    CHECK(game.shows("info", "\"label\":\"Ammo loaded:\""));
    CHECK(game.shows("info", "{\"text\":\"Pistol\"}"));
    dx::UObject* skill = panel::script::object(panel::script::actor(game.player, "SkillSystem"), "FirstSkill");
    game.act("info", skill);
    CHECK(game.shows("info", "Weapons: Heavy"));
    CHECK(panel::currentBlock(game.player) == panel::Block::None);
}

TEST_CASE("panel textures arrive once per request, with no pixels for unknown ones", "[data][panel]")
{
    Playground game;
    std::map<std::string, size_t> textures;
    game.host.setTextureSink([&textures](const std::string& path, uint32_t width, uint32_t height, const std::vector<uint8_t>& rgba) {
        textures[path] = rgba.size();
        CHECK(rgba.size() == static_cast<size_t>(width) * height * 4);
    });
    game.command("icon DeusExUI.Icons.BeltIconPistol");
    // A slow frame must not lose the request: the panel asks only once.
    game.now += 5;
    game.command("image DeusExUI.Icons.NoSuchIcon");
    game.run(3);
    CHECK(textures["DeusExUI.Icons.BeltIconPistol"] > 0);
    REQUIRE(textures.count("DeusExUI.Icons.NoSuchIcon") == 1);
    CHECK(textures["DeusExUI.Icons.NoSuchIcon"] == 0);
}

TEST_CASE("panel data tab lists goals and notes", "[data][panel]")
{
    Playground game;
    game.host.showTab(panel::Tab::Data);
    dx::vm::Call note(game.player, "AddNote");
    note.s("Code: 0451|nin the \x93shed\x94").b(false).b(false).run();
    dx::vm::Call goal(game.player, "AddGoal");
    goal.n("TestGoal").b(true);
    dx::UObject* made = panel::script::result<dx::UObject*>(goal);
    REQUIRE(made != nullptr);
    dx::vm::Call(made, "SetText").s("Find Paul").run();
    game.run(10);
    INFO(game.sections["data"]);
    CHECK(game.shows("data", "Code: 0451\\nin the \u201cshed\u201d"));
    CHECK(game.shows("data", "{\"text\":\"Find Paul\",\"primary\":true,\"completed\":false}"));
    CHECK(game.shows("hud", "Find Paul"));
}

TEST_CASE("panel hides parts of the game's HUD only while it is visible", "[data][panel]")
{
    Playground game;
    dx::UObject* hud = panel::script::actor(dx::extension::rootWindow(), "hud");
    REQUIRE(hud != nullptr);
    dx::UObject* belt = panel::script::actor(hud, "belt");
    dx::UObject* hit = panel::script::actor(hud, "hit");
    auto beltShown = [belt] { return panel::script::callFlag(belt, "IsVisible"); };
    auto hitShown = [hit] { return panel::script::callFlag(hit, "IsVisible"); };
    // The windows hide and show themselves in their own tick, which the game loop runs first.
    auto run = [&game] {
        for (int i = 0; i < 3; i++) {
            dx::extension::tick(1.0f / 30.0f);
            game.run(1);
        }
    };
    run();
    REQUIRE(beltShown());
    REQUIRE(hitShown());

    game.host.hideHud(panel::HudBelt | panel::HudHealth);
    run();
    CHECK_FALSE(beltShown());
    CHECK_FALSE(hitShown());

    // The original shows its HUD again when a menu closes.
    dx::vm::Call(hud, "UpdateSettings").obj(game.player).run();
    run();
    CHECK_FALSE(beltShown());
    CHECK_FALSE(hitShown());
    CHECK(panel::script::flag(game.player, "bObjectBeltVisible"));

    SECTION("one part comes back when its setting changes")
    {
        game.host.hideHud(panel::HudHealth);
        run();
        CHECK(beltShown());
        CHECK_FALSE(hitShown());
    }
    SECTION("everything comes back when the panel goes away")
    {
        game.host.showTab(panel::Tab::Hidden);
        run();
        CHECK(beltShown());
        CHECK(hitShown());
    }
}

TEST_CASE("panel shows worn gear with its charge", "[data][panel]")
{
    Playground game;
    dx::UObject* armor = game.carried("BallisticArmor");
    CHECK_FALSE(game.shows("hud", "\"charge\":"));
    game.act("use", armor);
    game.run(10);
    INFO(game.sections["hud"]);
    CHECK(game.shows("hud", "\"charge\":"));
}
