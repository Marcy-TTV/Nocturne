package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** INT-026: legal six-person games can reach circles smaller than a full trio. */
class CriticalSmallCircleGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats) {
        GameSession game = new GameSession(new GameRules(Map.of(), 6, 5,
                false, false, false, false, false, RuleProfile.THIERCELIEUX), 9041);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 6; seat++) {
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            if (game.phase() == GamePhase.GAME_END) {
                fail("Game ended before the requested small-circle action");
            }
            game.tick();
        }
        fail("Step not reached: " + game.phase() + " / " + game.turn());
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private Set<UUID> living(GameSession game) {
        return game.alive().stream().map(player -> player.id()).collect(Collectors.toSet());
    }

    private void abandonOtherSeats(GameSession game, Set<UUID> survivors) {
        game.participants().keySet().stream().filter(player -> !survivors.contains(player))
                .forEach(game::disconnect);
        for (int tick = 0; tick < 5; tick++) game.tick();
        assertEquals(survivors, living(game));
        assertNull(game.result());
    }

    private List<GameEvent> events(GameSession game, String key) {
        return game.drainEvents().stream().filter(event -> event.key().equals(key)).toList();
    }

    @Test
    void foxSniffsOnlyTheTwoDistinctSurvivorsAndKeepsItsResultPrivate() {
        GameSession game = game(Map.of(1, RoleId.FOX, 4, RoleId.WEREWOLF));
        abandonOtherSeats(game, Set.of(id(1), id(4)));
        turn(game, NightTurn.FOX);

        assertEquals(List.of(id(4), id(1)), game.foxTrio(id(1)));
        assertEquals(List.of(id(1), id(4)), game.foxTrio(id(4)));
        assertEquals(Set.of(id(1), id(4)), Set.copyOf(game.eligibleTargets(id(1), ActionType.FOX_SNIFF)));
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.FOX_SNIFF, List.of(id(1)), game.token()));

        List<GameEvent> results = events(game, "fox-result");
        assertEquals(1, results.size());
        assertEquals(id(1), results.getFirst().recipient());
        assertEquals(Map.of("result", "oui", "players", "Joueur4, Joueur1"), results.getFirst().values());
        assertTrue(game.participants().get(id(1)).foxPowerAvailable());
        assertNull(game.result());
    }

    @Test
    void foxThreeSurvivorTrioSkipsEveryDeadSeatAndWrapsAroundTheOriginalCircle() {
        GameSession game = game(Map.of(1, RoleId.FOX, 6, RoleId.WEREWOLF));
        abandonOtherSeats(game, Set.of(id(1), id(3), id(6)));
        turn(game, NightTurn.FOX);

        assertEquals(List.of(id(6), id(1), id(3)), game.foxTrio(id(1)));
        assertEquals(List.of(id(3), id(6), id(1)), game.foxTrio(id(6)));
        assertTrue(game.foxTrio(id(2)).isEmpty());
        assertFalse(game.eligibleTargets(id(1), ActionType.FOX_SNIFF).contains(id(2)));
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.FOX_SNIFF, List.of(id(6)), game.token()));

        List<GameEvent> results = events(game, "fox-result");
        assertEquals(1, results.size());
        assertEquals(id(1), results.getFirst().recipient());
        assertEquals(Map.of("result", "oui", "players", "Joueur3, Joueur6, Joueur1"),
                results.getFirst().values());
    }

    @Test
    void bearGrowlsOnceForItsSoleNeighborAfterTheThirdSurvivorDiesThatNight() {
        GameSession game = game(Map.of(1, RoleId.BEAR_TAMER, 3, RoleId.WEREWOLF));
        abandonOtherSeats(game, Set.of(id(1), id(3), id(6)));
        turn(game, NightTurn.PACK);
        game.drainEvents();
        assertTrue(game.submit(id(3), ActionType.PACK_VOTE, List.of(id(6)), game.token()));
        until(game, current -> current.phase() == GamePhase.DAWN);

        assertEquals(Set.of(id(1), id(3)), living(game));
        List<GameEvent> growls = events(game, "bear-growl");
        assertEquals(1, growls.size());
        assertNull(growls.getFirst().recipient());
        assertEquals(Map.of(), growls.getFirst().values());
        assertNull(game.result());
    }

    @Test
    void soleSurvivingBearHasNoGrowlAfterPoisonAndPackDeathsBeforeVillageVictory() {
        GameSession game = game(Map.of(1, RoleId.BEAR_TAMER, 3, RoleId.WEREWOLF, 6, RoleId.WITCH));
        abandonOtherSeats(game, Set.of(id(1), id(3), id(6)));
        turn(game, NightTurn.PACK);
        assertTrue(game.submit(id(3), ActionType.PACK_VOTE, List.of(id(6)), game.token()));
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(game.submit(id(6), ActionType.POISON, List.of(id(3)), game.token()));
        until(game, current -> current.phase() == GamePhase.GAME_END);

        assertEquals(Set.of(id(1)), living(game));
        assertTrue(events(game, "bear-growl").isEmpty());
        assertEquals(GameResult.Outcome.VILLAGE, game.result().outcome());
        assertEquals(List.of(id(1)), game.foxTrio(id(1)));
        assertTrue(game.foxTrio(id(3)).isEmpty());
    }
}
