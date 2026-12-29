#include "panel/player_state.h"

#include "extension/extension.h"
#include "panel/script_access.h"

namespace panel {
    dx::UObject* deusExPlayer(dx::UObject* pawn)
    {
        dx::UObject* player = script::alive(pawn);
        return player && player->isA(dx::Name("DeusExPlayer")) ? player : nullptr;
    }

    Block currentBlock(dx::UObject* player)
    {
        if (!player) {
            return Block::NoPlayer;
        }
        if (script::integer(player, "Health") <= 0) {
            return Block::Dead;
        }
        if (script::callFlag(player, "InConversation")) {
            return Block::Conversation;
        }
        dx::UObject* root = dx::extension::rootWindow();
        if (!root || dx::extension::isModalOpen() || script::callObject(root, "GetTopWindow")) {
            return Block::Menu;
        }
        if (script::callFlag(player, "RestrictInput")) {
            return Block::Restricted;
        }
        return Block::None;
    }

    const char* blockName(Block block)
    {
        switch (block) {
        case Block::None:
            return "";
        case Block::NoPlayer:
            return "none";
        case Block::Dead:
            return "dead";
        case Block::Conversation:
            return "talk";
        case Block::Menu:
            return "menu";
        case Block::Restricted:
            return "locked";
        }
        return "";
    }
}
