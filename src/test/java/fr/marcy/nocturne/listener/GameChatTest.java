package fr.marcy.nocturne.listener;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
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

    @Test
    void aConcealedRustDeathCannotSendOrReceiveSpectatorChatBeforeDawn() {
        var game = new GameSession(GameRules.acceleratedDefaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX), 9041L);
        UUID knight = new UUID(0, 5), rustedWolf = new UUID(0, 2), otherWolf = new UUID(0, 8);
        for (int index = 1; index <= 10; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
        }
        game.start(Map.of(RoleId.RUSTY_SWORD_KNIGHT, 1, RoleId.WEREWOLF, 2, RoleId.VILLAGER, 7),
                Map.of(knight, RoleId.RUSTY_SWORD_KNIGHT,
                        rustedWolf, RoleId.WEREWOLF, otherWolf, RoleId.WEREWOLF));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.PACK);
        for (UUID wolf : List.of(rustedWolf, otherWolf)) {
            assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(knight), game.token()));
        }
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_TRANSITION);

        var rusted = game.participants().get(rustedWolf);
        assertFalse(rusted.alive());
        assertTrue(game.publiclyAlive(rustedWolf));
        assertFalse(GameListener.spectatorChat(game, rustedWolf));
        assertTrue(GameListener.spectatorChat(game, knight));
        assertFalse(GameListener.spectatorChat(game, otherWolf));
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, rusted));
        assertFalse(GameListener.canHearWhisper(rusted,
                new Location(null, 0, 65, 0), new Location(null, 1, 65, 0)));

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        assertTrue(GameListener.spectatorChat(game, rustedWolf));
        assertTrue(GameListener.spectatorChat(game, knight));
        assertFalse(GameListener.spectatorChat(game, otherWolf));
    }

    private static void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 300; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }
}
