package fr.marcy.nocturne.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatsServiceTest {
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
