package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Settings;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.Composition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SimulationCampaignTest {
    @TempDir Path output;

    @ParameterizedTest
    @EnumSource(BotPolicy.Version.class)
    void disablingTracePreservesTheWinnerAndVirtualClock(BotPolicy.Version version) {
        long seed = 84730;
        var preset = SimulationPreset.builder().participants(24).composition(Composition.RANDOM).build();
        var counts = preset.roleCounts(seed);
        var normal = new SimulationRun(preset.rules(), seed, counts, null, null, BotBehavior.STRATEGIC, version);
        var headless = SimulationRun.headless(preset.rules(), seed, counts, BotBehavior.STRATEGIC, version);

        assertTrue(normal.advance(20_000));
        assertTrue(headless.advance(20_000));
        assertTrue(normal.finished());
        assertEquals(normal.session().result(), headless.session().result());
        assertEquals(normal.virtualSeconds(), headless.virtualSeconds());
        assertTrue(normal.virtualSeconds() > 0);
        assertFalse(normal.log().isEmpty());
        assertTrue(headless.log().isEmpty());
        assertTrue(headless.drainEvents().isEmpty());
    }

    @Test
    void keepsComparisonsDeterministicAcrossThreadCountsAndReportsCorrectSeatDenominators() throws Exception {
        var serial = SimulationCampaign.run(settings(81, 1, 20_000));
        var parallel = SimulationCampaign.run(settings(81, 2, 20_000));
        Path first = output.resolve("serial");
        Path second = output.resolve("parallel");
        CampaignCli.write(serial, first);
        CampaignCli.write(parallel, second);
        for (String name : List.of("summary.csv", "roles.csv", "camps.csv", "compositions.csv", "anomalies.csv")) {
            assertEquals(Files.readString(first.resolve(name)), Files.readString(second.resolve(name)), name);
        }

        assertEquals(81, serial.groups().stream().mapToInt(group -> group.games.attempts).sum());
        assertEquals(20, serial.groups().size());
        for (var group : serial.groups()) {
            var games = group.games;
            assertEquals(games.attempts, games.completed + games.limited + games.failed);
            assertEquals(games.completed, games.outcomes.values().stream().mapToInt(Integer::intValue).sum());
            assertEquals(games.completed * group.group.size(),
                    group.camps.values().stream().mapToInt(stats -> stats.completed).sum());
            assertEquals(games.attempts * group.group.size(),
                    group.roles.values().stream().mapToInt(stats -> stats.offered).sum());
            assertEquals(games.attempts, group.compositions.values().stream().mapToInt(stats -> stats.attempts).sum());
            assertTrue(group.roles.values().stream().allMatch(stats -> stats.wins <= stats.completed));
        }
    }

    @Test
    void preservesSharedSeedsAndDescribesCappedGamesWithoutCountingThemAsDraws() throws Exception {
        var result = SimulationCampaign.run(settings(40, 2, 1));
        long firstSeed = result.groups().getFirst().anomalies.getFirst().seed();
        long secondSeed = result.groups().getFirst().anomalies.getLast().seed();
        assertNotEquals(firstSeed, secondSeed);
        for (var group : result.groups()) {
            assertEquals(2, group.games.limited);
            assertEquals(0, group.games.completed);
            assertTrue(group.games.outcomes.isEmpty());
            assertEquals(firstSeed, group.anomalies.getFirst().seed());
            assertEquals(secondSeed, group.anomalies.getLast().seed());
            assertTrue(group.anomalies.stream().allMatch(game -> game.reason().equals("TIME_LIMIT")
                    && game.phase().equals("ROLE_REVEAL") && game.virtualSeconds() == 1));
        }
        CampaignCli.write(result, output);
        assertEquals(41, Files.readAllLines(output.resolve("anomalies.csv")).size());
    }

    @Test
    void acceptsTheFullBatchAndRejectsInvalidSizesOrBounds() {
        var options = CampaignCli.parse(new String[]{"--games", "100000", "--sizes", "24,6,24",
                "--seed", "-34", "--rules", "accelerated", "--legacy-strategic"});
        assertEquals(100_000, options.settings().games());
        assertEquals(List.of(6, 24), options.settings().sizes());
        assertEquals(-34L, options.settings().seed());
        assertTrue(options.settings().includeLegacyStrategic());
        assertTrue(options.settings().rules().accelerated());
        assertThrows(IllegalArgumentException.class, () -> CampaignCli.parse(new String[]{"--sizes", "25"}));
        assertThrows(IllegalArgumentException.class, () -> CampaignCli.parse(new String[]{"--games", "100001"}));
        assertThrows(IllegalArgumentException.class, () -> CampaignCli.parse(new String[]{"--threads"}));
    }

    private static Settings settings(int games, int threads, int seconds) {
        return new Settings(games, 870L, List.of(6, 24), true, threads, GameRules.defaults(), seconds, 40);
    }
}
