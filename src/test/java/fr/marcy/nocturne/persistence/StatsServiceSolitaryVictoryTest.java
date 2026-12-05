package fr.marcy.nocturne.persistence;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.game.win.GameResult.Outcome;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class StatsServiceSolitaryVictoryTest {
    @ParameterizedTest
    @EnumSource(value = Outcome.class, names = {"ANGEL", "FLUTE_PLAYER", "ABOMINABLE_SECTARIAN"})
    void solitaryEndingsCountPersonalVictoriesOnce(Outcome outcome) {
        GameSession game = finishedGame(outcome);
        var yaml = new YamlConfiguration();
        var stats = new StatsService(yaml, () -> {});
        stats.record(game);
        stats.record(game);

        var winner = stats.personal(id(1), "Joueur1");
        assertEquals(1, winner.played());
        assertEquals(1, winner.wins());
        assertEquals(1, winner.individualWins());
        assertEquals(0, winner.villageWins());
        assertEquals(0, winner.wolfWins());
        assertEquals("Destin singulier", stats.activeTitle(id(1), "Joueur1", "DESTINY"));
        assertEquals(outcome, stats.recentGames(id(1)).getFirst().outcome());
        assertTrue(stats.recentGames(id(1)).getFirst().won());
        for (int seat = 2; seat <= 6; seat++) {
            var loser = stats.personal(id(seat), "Joueur" + seat);
            assertEquals(1, loser.played());
            assertEquals(0, loser.wins());
            assertEquals(0, loser.individualWins());
            assertFalse(stats.recentGames(id(seat)).getFirst().won());
        }
        var reloaded = new StatsService(yaml, () -> fail("Lecture seule"));
        assertEquals(winner, reloaded.personal(id(1), "Joueur1"));
        assertEquals(outcome, reloaded.recentGames(id(1)).getFirst().outcome());
    }

    @ParameterizedTest
    @EnumSource(value = Outcome.class, names = {"ANGEL", "FLUTE_PLAYER", "ABOMINABLE_SECTARIAN"})
    void anAlreadyAwardedVictoryIsNotCountedAgainAtTheEnding(Outcome outcome) {
        GameSession game = finishedGame(outcome);
        var stats = new StatsService(new YamlConfiguration(), () -> {});
        stats.individual(game, id(1));
        stats.record(game);
        stats.record(game);
        var winner = stats.personal(id(1), "Joueur1");
        assertEquals(1, winner.played());
        assertEquals(1, winner.wins());
        assertEquals(1, winner.individualWins());
    }

    private GameSession finishedGame(Outcome outcome) {
        RoleId role = switch (outcome) {
            case ANGEL -> RoleId.ANGEL;
            case FLUTE_PLAYER -> RoleId.FLUTE_PLAYER;
            case ABOMINABLE_SECTARIAN -> RoleId.ABOMINABLE_SECTARIAN;
            default -> throw new IllegalArgumentException("Victoire solitaire attendue");
        };
        var rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        var game = new GameSession(rules, 9041);
        for (int seat = 1; seat <= 6; seat++) {
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
        }
        game.start(Map.of(role, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4),
                Map.of(id(1), role, id(2), RoleId.WEREWOLF));
        if (outcome == Outcome.ANGEL) {
            voteFor(game, id(1));
        } else if (outcome == Outcome.FLUTE_PLAYER) {
            for (int night = 1; night <= 3; night++) {
                int currentNight = night;
                until(game, current -> current.night() == currentNight
                        && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.FLUTE_PLAYER);
                List<UUID> targets = night < 3 ? List.of(id(night * 2), id(night * 2 + 1)) : List.of(id(6));
                assertTrue(game.submit(id(1), ActionType.CHARM, targets, game.token()));
            }
        } else {
            int group = game.participants().get(id(1)).sectarianGroup();
            var opponents = game.participants().values().stream()
                    .filter(player -> player.sectarianGroup() != group).map(player -> player.id()).toList();
            for (UUID opponent : opponents) {
                voteFor(game, opponent);
                until(game, current -> !current.participants().get(opponent).alive());
            }
        }
        until(game, current -> current.phase() == GamePhase.GAME_END);
        assertEquals(outcome, game.result().outcome());
        return game;
    }

    private void voteFor(GameSession game, UUID target) {
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        for (var voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(target), game.token()));
            }
        }
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private UUID id(int seat) {
        return new UUID(0, seat);
    }
}
