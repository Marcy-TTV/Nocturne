package fr.marcy.nocturne.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatsServiceTest {
    @Test
    void personalHistoryContainsOnlyCompletedGamesAndKeepsLegacyCounters() throws InvalidConfigurationException {
        var yaml = new YamlConfiguration();
        var saves = new ArrayList<Integer>();
        var stats = new StatsService(yaml, () -> saves.add(1));
        var session = new GameSession(GameRules.acceleratedDefaults(), 21);
        for (int index = 0; index < 6; index++) {
            UUID id = new UUID(0, index + 1);
            session.join(id, "Villageois" + index);
            session.ready(id, true);
        }
        var viewer = new UUID(0, 1);
        yaml.set("players." + viewer + ".played", 4);
        assertEquals(4, stats.personal(viewer, "Villageois0").played());
        assertNull(stats.activeTitle(viewer, "Villageois0", "COPPER"));
        assertTrue(stats.recentGames(viewer).isEmpty());
        assertTrue(stats.roleStats(viewer).isEmpty());
        yaml.set("players." + viewer + ".recent", List.of(Map.of(
                "finished-at", "2026-01-01T20:40:00Z", "role", "RAVEN", "outcome", "VILLAGE",
                "won", true, "nights", 3)));
        assertEquals(Map.of(RoleId.RAVEN, new StatsService.RoleStats(1, 1)), stats.roleStats(viewer));
        assertFalse(yaml.contains("players." + viewer + ".by-role"));
        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        for (int tick = 0; tick < 500 && session.phase() != GamePhase.DAY_VOTE; tick++) session.tick();
        assertEquals(GamePhase.DAY_VOTE, session.phase());
        var wolf = session.alive().stream().filter(player -> player.role().isWolf()).findFirst().orElseThrow();
        for (var player : session.alive()) {
            assertTrue(session.submit(player.id(), ActionType.VOTE, List.of(wolf.id()), session.token()));
        }
        assertEquals(GamePhase.GAME_END, session.phase());
        var ending = new GameSession.ChronicleEntry(1, "end.village", Map.of());
        assertEquals(ending, session.chronicle().getFirst());
        stats.record(session);
        stats.record(session);
        assertEquals(5, stats.personal(viewer, "Villageois0").played());
        assertEquals("Cercle de cuivre", stats.activeTitle(viewer, "Villageois0", "COPPER"));
        assertNull(stats.activeTitle(viewer, "Villageois0", "UNKNOWN"));
        var entry = stats.recentGames(viewer).getFirst();
        assertEquals(session.participants().get(viewer).role(), entry.role());
        assertEquals(session.result().winners().contains(viewer), entry.won());
        assertEquals(2, stats.recentGames(viewer).size());
        assertTrue(stats.recentGames(UUID.randomUUID()).isEmpty());
        assertEquals(Map.of(RoleId.RAVEN, new StatsService.RoleStats(1, 1),
                entry.role(), new StatsService.RoleStats(1, entry.won() ? 1 : 0)), stats.roleStats(viewer));
        assertTrue(stats.roleStats(UUID.randomUUID()).isEmpty());
        assertEquals(session.sessionId(), entry.match());
        var replay = stats.replay(viewer, entry.match());
        assertTrue(replay.stream().anyMatch(row -> row.key().equals("death.announced")));
        assertTrue(replay.stream().anyMatch(row -> row.key().equals("chronicle.vote-result")));
        assertEquals(ending, replay.getLast());
        assertEquals(1, replay.stream().filter(GameSession.ChronicleEntry::isEnding).count());
        assertTrue(stats.replay(UUID.randomUUID(), entry.match()).isEmpty());
        assertTrue(replay.stream().noneMatch(row -> row.values().containsKey("role") || row.values().containsKey("uuid")));
        yaml.set("chronicles." + entry.match(), List.of(
                Map.of("night", 1, "key", "events.inspect", "values", Map.of("role", "WEREWOLF")),
                Map.of("night", 1, "key", "death.announced", "values", Map.of("player", "Habitant", "role", "WEREWOLF"))));
        assertEquals(Map.of("player", "Habitant"), stats.replay(viewer, entry.match()).getFirst().values());
        assertEquals(2, stats.replay(viewer, entry.match()).size());
        var reloaded = new YamlConfiguration();
        reloaded.loadFromString(yaml.saveToString());
        var reloadedStats = new StatsService(reloaded, () -> fail("Lecture seule"));
        assertEquals(stats.roleStats(viewer), reloadedStats.roleStats(viewer));
        assertEquals(ending, reloadedStats.replay(viewer, entry.match()).getLast());
        reloaded.set("chronicles." + entry.match(), null);
        assertTrue(reloadedStats.replay(viewer, entry.match()).isEmpty());
        assertEquals(List.of(1), saves);
    }

    @Test
    void earlyNaturalVictoryIsArchivedButAdministrativeStopIsNot() {
        var stats = new StatsService(new YamlConfiguration(), () -> {});
        var roles = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5);
        var rules = new GameRules(Map.of("role-reveal", 10), 6, 5);
        var early = new GameSession(rules, 21);
        var stopped = new GameSession(rules, 21);
        var viewer = new UUID(0, 1);
        for (var session : List.of(early, stopped)) {
            for (int index = 0; index < 6; index++) {
                UUID id = new UUID(0, index + 1);
                session.join(id, "Villageois" + index);
                session.ready(id, true);
            }
            session.start(roles);
        }
        stopped.stop();
        stats.record(stopped);
        assertTrue(stopped.chronicle().stream().noneMatch(GameSession.ChronicleEntry::isEnding));
        assertTrue(stats.recentGames(viewer).isEmpty());
        assertTrue(stats.replay(viewer, stopped.sessionId()).isEmpty());

        var wolf = early.alive().stream().filter(player -> player.role().isWolf()).findFirst().orElseThrow();
        early.disconnect(wolf.id());
        for (int second = 0; second < rules.reconnectGraceSeconds(); second++) early.tick();

        assertEquals(GameResult.Outcome.VILLAGE, early.result().outcome());
        assertEquals(0, early.night());
        stats.record(early);
        assertEquals(1, stats.recentGames(viewer).size());
        assertEquals(new GameSession.ChronicleEntry(0, "end.village", Map.of()),
                stats.replay(viewer, early.sessionId()).getLast());
    }

    @Test
    void burstOfVotesUpdatesTheLiveCountAndPersistsOncePerInterval() {
        var yaml = new YamlConfiguration();
        UUID player = UUID.randomUUID();
        String votes = "players." + player + ".votes";
        List<Long> snapshots = new ArrayList<>();
        var stats = new StatsService(yaml, () -> snapshots.add(yaml.getLong(votes)));

        stats.countBallots(Map.of(player, 2));
        for (int i = 0; i < 3; i++) {
            stats.tick();
            stats.countBallots(Map.of(player, 1));
        }
        assertEquals(5, yaml.getLong(votes));
        assertTrue(snapshots.isEmpty());
        stats.tick();
        assertTrue(snapshots.isEmpty());
        stats.tick();
        assertEquals(List.of(5L), snapshots);

        stats.countBallots(Map.of(player, 1));
        stats.flushVotes();
        stats.flushVotes();
        assertEquals(List.of(5L, 6L), snapshots);
    }
}
