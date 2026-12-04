package fr.marcy.nocturne.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatsServiceTest {
    @Test
    void personalHistoryContainsOnlyCompletedGamesAndKeepsLegacyCounters() {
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
        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        for (int tick = 0; tick < 500 && session.phase() != GamePhase.DAY_VOTE; tick++) session.tick();
        assertEquals(GamePhase.DAY_VOTE, session.phase());
        var wolf = session.alive().stream().filter(player -> player.role().isWolf()).findFirst().orElseThrow();
        for (var player : session.alive()) {
            assertTrue(session.submit(player.id(), ActionType.VOTE, List.of(wolf.id()), session.token()));
        }
        assertEquals(GamePhase.GAME_END, session.phase());
        stats.record(session);
        stats.record(session);
        assertEquals(5, stats.personal(viewer, "Villageois0").played());
        assertEquals("Cercle de cuivre", stats.activeTitle(viewer, "Villageois0", "COPPER"));
        assertNull(stats.activeTitle(viewer, "Villageois0", "UNKNOWN"));
        var entry = stats.recentGames(viewer).getFirst();
        assertEquals(session.participants().get(viewer).role(), entry.role());
        assertEquals(session.result().winners().contains(viewer), entry.won());
        assertEquals(1, stats.recentGames(viewer).size());
        assertTrue(stats.recentGames(UUID.randomUUID()).isEmpty());
        assertEquals(session.sessionId(), entry.match());
        var replay = stats.replay(viewer, entry.match());
        assertTrue(replay.stream().anyMatch(row -> row.key().equals("death.announced")));
        assertTrue(replay.stream().anyMatch(row -> row.key().equals("chronicle.vote-result")));
        assertTrue(stats.replay(UUID.randomUUID(), entry.match()).isEmpty());
        assertTrue(replay.stream().noneMatch(row -> row.values().containsKey("role") || row.values().containsKey("uuid")));
        yaml.set("chronicles." + entry.match(), List.of(
                Map.of("night", 1, "key", "events.inspect", "values", Map.of("role", "WEREWOLF")),
                Map.of("night", 1, "key", "death.announced", "values", Map.of("player", "Habitant", "role", "WEREWOLF"))));
        assertEquals(Map.of("player", "Habitant"), stats.replay(viewer, entry.match()).getFirst().values());
        assertEquals(1, stats.replay(viewer, entry.match()).size());
        assertEquals(List.of(1), saves);
    }

    @Test
    void burstOfVotesUpdatesTheLiveCountAndPersistsOncePerInterval() {
        var yaml = new YamlConfiguration();
        UUID player = UUID.randomUUID();
        String votes = "players." + player + ".votes";
        List<Long> snapshots = new ArrayList<>();
        var stats = new StatsService(yaml, () -> snapshots.add(yaml.getLong(votes)));

        stats.vote(player);
        for (int i = 0; i < 4; i++) {
            stats.tick();
            stats.vote(player);
        }
        assertEquals(5, yaml.getLong(votes));
        assertTrue(snapshots.isEmpty());
        stats.tick();
        stats.tick();
        assertEquals(List.of(5L), snapshots);

        stats.vote(player);
        stats.flushVotes();
        stats.flushVotes();
        assertEquals(List.of(5L, 6L), snapshots);
    }
}
