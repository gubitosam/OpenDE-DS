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
