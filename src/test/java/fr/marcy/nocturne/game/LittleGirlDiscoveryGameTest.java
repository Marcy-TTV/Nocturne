package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Engine contract only: the optical prototype remains locked behind the D06 human recipe. */
@Tag("critical-interactions")
class LittleGirlDiscoveryGameTest {
    private static final UUID GIRL = new UUID(0, 1);
    private static final UUID WOLF = new UUID(0, 2);
    private static final UUID OTHER_WOLF = new UUID(0, 3);
    private static final UUID VILLAGER = new UUID(0, 4);
    private static final UUID GUARD = new UUID(0, 5);
    private static final UUID WITCH = new UUID(0, 6);

    private GameSession game(RuleProfile profile) {
        GameSession game = new GameSession(new GameRules(Map.of(), 6, 60,
                false, false, false, false, false, profile), 6052);
        Map<UUID, RoleId> pins = new LinkedHashMap<>();
        for (int seat = 1; seat <= 10; seat++) {
            UUID id = new UUID(0, seat);
            assertTrue(game.join(id, "Joueur" + seat));
            assertTrue(game.ready(id, true));
            pins.put(id, RoleId.VILLAGER);
        }
        pins.put(WOLF, RoleId.WEREWOLF);
        pins.put(OTHER_WOLF, RoleId.WEREWOLF);
        pins.put(GUARD, RoleId.GUARD);
        pins.put(WITCH, RoleId.WITCH);
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.GUARD, 1,
                RoleId.WITCH, 1, RoleId.VILLAGER, 6), pins);
        // Exercise the engine without making the unapproved D06 card selectable.
        game.participants().get(GIRL).assign(RoleId.LITTLE_GIRL);
        return game;
    }

    private GameSession readyPack() {
        GameSession game = game(RuleProfile.THIERCELIEUX);
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.PACK);
        return game;
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn());
    }

    private void dawn(GameSession game) {
        until(game, current -> current.phase() == GamePhase.DAWN);
    }

    private Participant player(GameSession game, UUID id) {
        return game.participants().get(id);
    }

    @Test
    @DisplayName("INT-002/045 — une découverte remplace le vote et clôt la seule fenêtre de meute")
    void discoveryReplacesThePendingVictimAndClosesTheCollectiveWindowOnce() {
        GameSession game = readyPack();
        ActionToken packToken = game.token();
        assertTrue(game.submit(WOLF, ActionType.PACK_VOTE, List.of(VILLAGER), packToken));
        assertTrue(game.discoverLittleGirl(OTHER_WOLF, GIRL, packToken));
        assertEquals(NightTurn.WITCH, game.turn());
        assertEquals(List.of(GIRL), game.eligibleTargets(WITCH, ActionType.HEAL));
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, packToken));
        assertFalse(game.submit(WOLF, ActionType.PACK_VOTE, List.of(VILLAGER), packToken));
        game.drainEvents();
        dawn(game);
        assertFalse(player(game, GIRL).alive());
        assertTrue(player(game, VILLAGER).alive());
        assertEquals(1, game.drainEvents().stream().filter(event -> "death".equals(event.key())
                && GIRL.toString().equals(event.values().get("uuid"))).count());
    }

    @Test
    void discoveryRequiresAKnownLivingConnectedCurrentWolf() {
        GameSession game = readyPack();
        ActionToken token = game.token();
        assertFalse(game.discoverLittleGirl(UUID.randomUUID(), GIRL, token));
        assertFalse(game.discoverLittleGirl(VILLAGER, GIRL, token));
        player(game, WOLF).connected(false);
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, token));
        player(game, WOLF).connected(true);
        player(game, WOLF).die();
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, token));
        assertEquals(NightTurn.PACK, game.turn());
        assertTrue(game.discoverLittleGirl(OTHER_WOLF, GIRL, token));
    }

    @Test
    void discoveryRejectsUnknownDisconnectedDeadInfectedAndPowerlessTargets() {
        GameSession game = readyPack();
        ActionToken token = game.token();
        assertFalse(game.discoverLittleGirl(WOLF, UUID.randomUUID(), token));
        assertFalse(game.discoverLittleGirl(WOLF, VILLAGER, token));
        player(game, GIRL).connected(false);
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, token));
        player(game, GIRL).connected(true);
        player(game, GIRL).die();
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, token));

        GameSession infected = readyPack();
        player(infected, GIRL).infect();
        assertFalse(infected.discoverLittleGirl(WOLF, GIRL, infected.token()));

        GameSession suppressed = readyPack();
        player(suppressed, GIRL).suppressPowers();
        assertFalse(suppressed.discoverLittleGirl(WOLF, GIRL, suppressed.token()));
    }

    @Test
    void discoveryCannotUseAPausedStaleNullOrForeignSessionToken() {
        GameSession game = readyPack();
        ActionToken original = game.token();
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, null));
        assertFalse(game.discoverLittleGirl(WOLF, GIRL,
                new ActionToken(original.sessionId(), original.revision() - 1)));
        assertFalse(game.discoverLittleGirl(WOLF, GIRL,
                new ActionToken(UUID.randomUUID(), original.revision())));
        assertTrue(game.pause());
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, original));
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, game.token()));
        assertTrue(game.resume());
        assertFalse(game.discoverLittleGirl(WOLF, GIRL, original));
        assertTrue(game.discoverLittleGirl(WOLF, GIRL, game.token()));
    }

    @Test
    void theClassicProfileAndOtherNightWindowsRejectDiscovery() {
        GameSession official = game(RuleProfile.THIERCELIEUX);
        assertFalse(official.discoverLittleGirl(WOLF, GIRL, official.token()));
        until(official, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.GUARD);
        assertFalse(official.discoverLittleGirl(WOLF, GIRL, official.token()));

        GameSession classic = game(RuleProfile.CLASSIC);
        until(classic, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.PACK);
        assertFalse(classic.discoverLittleGirl(WOLF, GIRL, classic.token()));
        assertEquals(NightTurn.PACK, classic.turn());
    }

    @Test
    @DisplayName("INT-002 — la protection reste sélectionnable sans oracle mais ne sauve pas la Petite Fille")
    void protectingTheLittleGirlDoesNotExposeHerCardOrPreventHerPackDeath() {
        GameSession game = game(RuleProfile.THIERCELIEUX);
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.GUARD);
        assertTrue(game.eligibleTargets(GUARD, ActionType.PROTECT).contains(GIRL));
        assertTrue(game.eligibleTargets(GUARD, ActionType.PROTECT).contains(VILLAGER));
        game.drainEvents();
        assertTrue(game.submit(GUARD, ActionType.PROTECT, List.of(GIRL), game.token()));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.PACK);
        assertTrue(game.submit(WOLF, ActionType.PACK_VOTE, List.of(GIRL), game.token()));
        assertTrue(game.submit(OTHER_WOLF, ActionType.PACK_VOTE, List.of(GIRL), game.token()));
        List<GameEvent> beforeDawn = game.drainEvents();
        assertTrue(beforeDawn.stream().filter(event -> event.recipient() == null
                || GUARD.equals(event.recipient())).noneMatch(event ->
                event.values().containsValue(RoleId.LITTLE_GIRL.name())));
        dawn(game);
        assertFalse(player(game, GIRL).alive());
        assertTrue(player(game, VILLAGER).alive());
    }

    @Test
    @DisplayName("INT-002 — une découverte ne rétablit pas l'effet interdit du Salvateur")
    void discoveryCannotBeCanceledByTheLittleGirlsEarlierGuardProtection() {
        GameSession game = game(RuleProfile.THIERCELIEUX);
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.GUARD);
        assertTrue(game.submit(GUARD, ActionType.PROTECT, List.of(GIRL), game.token()));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.PACK);
        assertTrue(game.discoverLittleGirl(WOLF, GIRL, game.token()));
        dawn(game);
        assertFalse(player(game, GIRL).alive());
    }
}
