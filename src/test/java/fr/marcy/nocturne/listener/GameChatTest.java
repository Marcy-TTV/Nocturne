package fr.marcy.nocturne.listener;

import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameChatTest {
    @Test
    void packChatIsRestrictedToLivingConnectedWolvesDuringTheirOwnTurn() {
        var wolf = new Participant(UUID.randomUUID(), "Loup");
        wolf.assign(RoleId.WHITE_WOLF);
        assertTrue(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, wolf));
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.WHITE_WOLF, wolf));
        wolf.connected(false);
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, wolf));
        wolf.connected(true);
        wolf.die();
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, wolf));
    }
}
