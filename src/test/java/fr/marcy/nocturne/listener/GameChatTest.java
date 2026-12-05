package fr.marcy.nocturne.listener;

import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import java.util.UUID;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameChatTest {
    @Test
    void onlyLivingConnectedParticipantsCanHearWhispersWithinTwelveBlocks() {
        var recipient = new Participant(UUID.randomUUID(), "Habitant");
        Location origin = new Location(null, 0, 65, 0);
        Location edge = new Location(null, 0, 65, 12);
        assertTrue(GameListener.canHearWhisper(recipient, origin, edge));
        assertFalse(GameListener.canHearWhisper(recipient, origin, edge.clone().add(0, 1, 0)));
        assertFalse(GameListener.canHearWhisper(null, origin, edge));
        recipient.connected(false);
        assertFalse(GameListener.canHearWhisper(recipient, origin, edge));
        recipient.connected(true);
        recipient.die();
        assertFalse(GameListener.canHearWhisper(recipient, origin, edge));
    }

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
