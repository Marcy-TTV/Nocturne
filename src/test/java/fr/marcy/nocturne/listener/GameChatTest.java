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
    void packChatFollowsTheActiveCampAfterInfectionAndCardReplacement() {
        var infected = new Participant(UUID.randomUUID(), "Infecté");
        infected.assign(RoleId.SEER);
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, infected));
        infected.infect();
        assertTrue(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, infected));
        infected.replaceRole(RoleId.WITCH);
        assertTrue(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, infected));
        assertEquals(RoleId.SEER, infected.initialRole());
        infected.connected(false);
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, infected));
        infected.connected(true);
        infected.die();
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, infected));
    }

    @Test
    void wolfDogOnlyJoinsPackChatAfterItsPrivateCampChoice() {
        var dog = new Participant(UUID.randomUUID(), "Chien-Loup");
        dog.assign(RoleId.WOLF_DOG);
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, dog));
        dog.joinWolves();
        assertTrue(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, dog));
        assertFalse(GameListener.packChat(GamePhase.DAY_DISCUSSION, NightTurn.PACK, dog));
        assertFalse(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.SEER, dog));
        assertEquals(RoleId.WOLF_DOG, dog.role());
    }

    @Test
    void aRevealedPuppetCannotSendManagedChatButKeepsItsVoteAndHearsWhispers() {
        var game = silencedPuppetSession();
        UUID puppet = new UUID(0, 1);
        var participant = game.participants().get(puppet);
        assertTrue(participant.alive());
        assertEquals(java.util.Optional.of(RoleId.PUPPET_MASTER), game.revealedRole(puppet));
        assertFalse(GameListener.canSendManagedChat(game, puppet));
        assertTrue(GameListener.canSendManagedChat(game, new UUID(0, 3)));
        assertTrue(GameListener.canHearWhisper(participant,
                new Location(null, 0, 65, 0), new Location(null, 1, 65, 0)));

        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        assertTrue(game.availableActions(puppet).contains(ActionType.VOTE));
        assertFalse(GameListener.canSendManagedChat(game, puppet));
        game.disconnect(puppet);
        assertTrue(game.join(puppet, "Marionnettiste"));
        assertTrue(participant.connected());
        assertFalse(GameListener.canSendManagedChat(game, puppet));

        participant.infect();
        assertTrue(GameListener.packChat(GamePhase.NIGHT_ACTIONS, NightTurn.PACK, participant));
        assertFalse(GameListener.canSendManagedChat(game, puppet), "Le chat de meute est aussi soumis au mutisme.");
        participant.die();
        assertTrue(GameListener.spectatorChat(game, puppet));
        assertTrue(GameListener.canSendManagedChat(game, puppet));
        assertFalse(GameListener.canHearWhisper(participant,
                new Location(null, 0, 65, 0), new Location(null, 1, 65, 0)));
    }

    @Test
    void managedChatDoesNotAddARestrictionBeforeTheGameStarts() {
        var game = new GameSession(GameRules.acceleratedDefaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX), 9042L);
        UUID puppet = new UUID(0, 1);
        assertTrue(GameListener.canSendManagedChat(game, puppet));
        assertTrue(game.join(puppet, "Marionnettiste"));
        game.participants().get(puppet).assign(RoleId.PUPPET_MASTER);
        assertTrue(GameListener.canSendManagedChat(game, puppet));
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

    private static GameSession silencedPuppetSession() {
        var game = new GameSession(GameRules.acceleratedDefaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX), 9043L);
        var fixed = new java.util.LinkedHashMap<UUID, RoleId>();
        UUID puppet = new UUID(0, 1), wolf = new UUID(0, 2);
        for (int index = 1; index <= 6; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
            fixed.put(id, index == 1 ? RoleId.PUPPET_MASTER : index == 2 ? RoleId.WEREWOLF : RoleId.VILLAGER);
        }
        game.start(Map.of(RoleId.PUPPET_MASTER, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4), fixed);
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.PACK);
        assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(puppet), game.token()));
        until(game, current -> current.phase() == GamePhase.DAWN);
        assertFalse(game.canSpeak(puppet));
        return game;
    }

    private static void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 300; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }
}
