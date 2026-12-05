package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Victory claims are checked only after all required death choices have resolved. */
@Tag("critical-interactions")
class CriticalOutcomeMatrixGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(RuleProfile profile, Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 3, 60, false, true,
                false, false, false, profile);
        GameSession game = new GameSession(rules, 9049);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= seats.size(); seat++) {
            RoleId role = seats.get(seat);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private Participant player(GameSession game, int seat) {
        return game.participants().get(id(seat));
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void attack(GameSession game, int night, int target) {
        turn(game, night, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(target)), game.token()));
        }
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private void oneDeath(List<GameEvent> source, int seat, String cause) {
        List<GameEvent> deaths = events(source, "death").stream().filter(event ->
                id(seat).toString().equals(event.values().get("uuid"))).toList();
        assertEquals(1, deaths.size());
        assertEquals(cause, deaths.getFirst().values().get("cause"));
    }

    @ParameterizedTest(name = "INT-049 — tir du Chasseur sur le siège {0}")
    @ValueSource(ints = {1, 2})
    @DisplayName("INT-049 — la revendication Flûte attend le tir puis la succession du Capitaine")
    void fluteClaimWaitsForHunterShotAndCaptainSuccessionBeforeTheSurvivingClaimWins(int shotTarget) {
        GameSession game = game(RuleProfile.THIERCELIEUX, Map.of(1, RoleId.FLUTE_PLAYER,
                2, RoleId.WEREWOLF, 3, RoleId.HUNTER, 4, RoleId.VILLAGER));
        attack(game, 1, 4);
        turn(game, 1, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(2)));
        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(3)), game.token()));
        }
        phase(game, GamePhase.DAY_DISCUSSION);
        assertEquals(id(3), game.mayor());
        attack(game, 2, 3);
        turn(game, 2, NightTurn.FLUTE_PLAYER);
        assertTrue(game.pass(id(1), game.token()));
        phase(game, GamePhase.DEATH_RESOLUTION);

        assertFalse(player(game, 3).alive());
        assertTrue(player(game, 2).charmed());
        assertNull(game.result());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(3)));
        ActionToken shot = game.token();
        assertTrue(game.submit(id(3), ActionType.SHOOT, List.of(id(shotTarget)), shot));
        assertFalse(game.submit(id(3), ActionType.SHOOT, List.of(id(shotTarget)), shot));
        assertNull(game.result(), "La succession obligatoire reste à résoudre après le tir");
        assertEquals(Set.of(ActionType.SUCCESSOR), game.availableActions(id(3)));
        List<GameEvent> pending = game.drainEvents();
        assertTrue(events(pending, "game-end").isEmpty());
        int survivor = shotTarget == 1 ? 2 : 1;
        assertEquals(Set.of(id(survivor)), Set.copyOf(game.eligibleTargets(id(3), ActionType.SUCCESSOR)));
        ActionToken successor = game.token();
        assertTrue(game.submit(id(3), ActionType.SUCCESSOR, List.of(id(survivor)), successor));
        assertFalse(game.submit(id(3), ActionType.SUCCESSOR, List.of(id(survivor)), successor));

        assertEquals(GamePhase.GAME_END, game.phase());
        assertEquals(shotTarget == 1 ? GameResult.Outcome.WOLVES : GameResult.Outcome.FLUTE_PLAYER,
                game.result().outcome());
        assertEquals(Set.of(id(survivor)), game.result().winners());
        oneDeath(pending, 3, "PACK");
        oneDeath(pending, shotTarget, "HUNTER");
        assertEquals(1, events(pending, "hunter-turn").size());
        assertEquals(1, events(pending, "successor-turn").size());
        assertEquals(1, events(game.drainEvents(), "game-end").size());
    }

    @ParameterizedTest(name = "INT-049 — point stable du Chasseur, profil {0}")
    @EnumSource(RuleProfile.class)
    @DisplayName("INT-049 — le tir du Chasseur précède la victoire de camp dans les deux profils")
    void hunterShotResolvesBeforeCampVictoryIncludingClassicParity(RuleProfile profile) {
        GameSession game = game(profile, Map.of(1, RoleId.HUNTER, 2, RoleId.WEREWOLF, 3, RoleId.VILLAGER));
        attack(game, 1, 1);
        phase(game, GamePhase.DEATH_RESOLUTION);
        assertNull(game.result());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        ActionToken shot = game.token();
        assertTrue(game.submit(id(1), ActionType.SHOOT, List.of(id(2)), shot));
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(2)), shot));
        assertEquals(GamePhase.GAME_END, game.phase());
        assertEquals(GameResult.Outcome.VILLAGE, game.result().outcome());
        assertEquals(Set.of(id(1), id(3)), game.result().winners());
        List<GameEvent> resolved = game.drainEvents();
        oneDeath(resolved, 1, "PACK");
        oneDeath(resolved, 2, "HUNTER");
        assertEquals(1, events(resolved, "hunter-turn").size());
        assertEquals(1, events(resolved, "game-end").size());
    }

    @ParameterizedTest(name = "INT-049 — couple adverse avec {0}")
    @EnumSource(value = RoleId.class, names = {"WEREWOLF", "WHITE_WOLF"})
    @DisplayName("INT-049 — le couple adverse gagne après le tir sans priorité implicite du Blanc")
    void hunterShotLeavesOpposedLoversAsTheOnlyClaimEvenWhenOneLoverIsTheWhiteWolf(RoleId wolf) {
        GameSession game = game(RuleProfile.THIERCELIEUX,
                Map.of(1, RoleId.CUPID, 2, wolf, 3, RoleId.VILLAGER, 4, RoleId.HUNTER));
        turn(game, 1, NightTurn.CUPID);
        assertTrue(act(game, 1, ActionType.CUPID, id(2), id(3)));
        attack(game, 1, 4);
        phase(game, GamePhase.DEATH_RESOLUTION);
        assertNull(game.result());
        assertTrue(act(game, 4, ActionType.SHOOT, id(1)));
        assertEquals(GamePhase.GAME_END, game.phase());
        assertEquals(GameResult.Outcome.LOVERS, game.result().outcome());
        assertEquals(Set.of(id(2), id(3)), game.result().winners());
        List<GameEvent> resolved = game.drainEvents();
        oneDeath(resolved, 4, "PACK");
        oneDeath(resolved, 1, "HUNTER");
        assertEquals(1, events(resolved, "hunter-turn").size());
        assertEquals(1, events(resolved, "game-end").size());
    }
}
