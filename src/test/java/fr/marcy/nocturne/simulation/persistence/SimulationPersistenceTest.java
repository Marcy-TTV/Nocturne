package fr.marcy.nocturne.simulation.persistence;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Version;
import fr.marcy.nocturne.simulation.engine.SimulationRun;
import fr.marcy.nocturne.simulation.preset.PresetStore;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.report.ReportStore;
import fr.marcy.nocturne.simulation.report.SimulationReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.bukkit.configuration.file.YamlConfiguration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class SimulationPersistenceTest {
    @TempDir Path directory;

    @Test void persistsCustomSettingsRenameAndDeletionWithoutChangingTemplates() {
        var store = new PresetStore(directory, quietLogger());
        var defaults = store.defaults();
        assertEquals(6, defaults.size());
        var minimum = SimulationPreset.minimalRules();
        var tactics = new GameRules(minimum.timers(), minimum.minimumPlayers(), minimum.reconnectGraceSeconds(),
                minimum.accelerated(), minimum.devMode(), true);
        var saved = SimulationPreset.builder().name("Épreuve d'été").participants(12).human(true)
                .rules(tactics).speed(7).runs(3).seed(Long.MIN_VALUE)
                .behavior(SimulationPreset.BotBehavior.STRATEGIC).interactive(true).stopOnError(false)
                .composition(SimulationPreset.Composition.CUSTOM).roles(new RoleAssignmentService().preset(12)).build();
        store.save(saved, null);
        assertThrows(IllegalArgumentException.class, () -> store.save(saved.withName("E\u0301PREUVE D'ÉTÉ"), null));
        assertThrows(IllegalArgumentException.class, () -> store.save(saved.withName(defaults.getFirst().name()), null));

        var reopened = new PresetStore(directory, quietLogger());
        assertEquals(List.of(saved), reopened.custom());
        var renamed = saved.withName("Nouvelle épreuve");
        reopened.save(renamed, saved.name());
        assertEquals(List.of(renamed), new PresetStore(directory, quietLogger()).custom());
        reopened.delete(renamed.name());
        var afterDeletion = new PresetStore(directory, quietLogger());
        assertTrue(afterDeletion.custom().isEmpty());
        assertEquals(defaults, afterDeletion.defaults());
    }

    @Test void preservesUnreadablePresetFile() throws Exception {
        Path path = directory.resolve("simulation-presets.yml");
        String malformed = "presets: [unclosed\n";
        Files.writeString(path, malformed);
        var store = new PresetStore(directory, quietLogger());
        assertFalse(store.defaults().isEmpty());
        assertThrows(IllegalStateException.class, () -> store.save(SimulationPreset.builder().build(), null));
        assertEquals(malformed, Files.readString(path));
    }

    @Test void readsPresetsSavedBeforeRuleFlagsWereRecorded() throws Exception {
        var preset = SimulationPreset.builder().name("Format précédent").build();
        var store = new PresetStore(directory, quietLogger());
        store.save(preset, null);
        Path path = directory.resolve("simulation-presets.yml");
        var yaml = YamlConfiguration.loadConfiguration(path.toFile());
        yaml.set("presets.preset-1.rules.accelerated", null);
        yaml.set("presets.preset-1.rules.dev-mode", null);
        yaml.save(path.toFile());
        assertEquals(List.of(preset), new PresetStore(directory, quietLogger()).custom());
    }

    @Test void replaysA24PlayerGameFromThePersistedRulesAndSeed() {
        var preset = SimulationPreset.builder().name("Rejeu à 24").participants(24)
                .rules(GameRules.devRules(Map.of("pack", 4), 6, 5, true))
                .behavior(SimulationPreset.BotBehavior.STRATEGIC)
                .composition(SimulationPreset.Composition.RANDOM).build();
        long seed = -621L;
        var original = finishRun(preset, seed, Version.CURRENT);
        Instant time = Instant.parse("2026-11-12T12:30:05Z");
        var report = new SimulationReport(UUID.randomUUID(), preset, null, seed,
                SimulationReport.Status.PASSED, time, time, original.session().result().outcome().name(),
                Map.of(), original.log(), List.of(), List.of());
        try (var store = new ReportStore(directory, quietLogger())) {
            store.save(report);
        }
        try (var reopened = new ReportStore(directory, quietLogger())) {
            var saved = reopened.load(report.id()).orElseThrow();
            assertEquals(report, saved);
            var replay = finishRun(saved.preset(), saved.seed(), saved.botPolicyVersion());
            assertEquals(original.session().result(), replay.session().result());
            assertEquals(saved.actions(), replay.log());
        }
    }

    @Test void removesFailedWritesFromTheVisibleHistory() throws Exception {
        var preset = SimulationPreset.builder().build();
        Instant time = Instant.parse("2026-11-12T12:30:05Z");
        var existing = new SimulationReport(UUID.randomUUID(), preset, null, 1,
                SimulationReport.Status.PASSED, time, time, "Fin", Map.of(), List.of(), List.of(), List.of());
        var failed = new SimulationReport(UUID.randomUUID(), preset, null, 2,
                SimulationReport.Status.PASSED, time, time.plusSeconds(1), "Fin",
                Map.of(), List.of(), List.of(), List.of());
        Path obstructed = directory.resolve("simulation-reports").resolve(failed.id() + ".yml");
        Files.createDirectories(obstructed);
        Files.writeString(obstructed.resolve("obstacle"), "Empêche le remplacement du dossier");
        var failure = new CountDownLatch(1);
        try (var store = new ReportStore(directory, quietLogger())) {
            store.save(existing);
            assertEquals(List.of(existing), store.history());
            store.saveLater(failed, error -> failure.countDown());
            assertTrue(failure.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(existing), store.history());
            assertTrue(store.load(failed.id()).isEmpty());
            assertEquals(existing, store.load(existing.id()).orElseThrow());
        }
    }

    @Test void queuedReportsSurviveShutdownWithExactReplayInputsAndStatuses() {
        var preset = SimulationPreset.builder().seed(17L).build();
        Instant started = Instant.parse("2026-11-12T12:30:05Z");
        var statuses = SimulationReport.Status.values();
        List<SimulationReport> expected = new ArrayList<>();
        var failures = new ConcurrentLinkedQueue<RuntimeException>();
        try (var store = new ReportStore(directory, quietLogger())) {
            for (int i = 0; i < statuses.length; i++) {
                var report = new SimulationReport(UUID.randomUUID(), preset, "egalite-capitaine", Long.MAX_VALUE - i,
                        statuses[i], started, started.plusSeconds(i + 1), "Fin",
                        Map.of("roles.camp", "Village"), List.of("Vote du capitaine"),
                        List.of("La voix du capitaine départage l'égalité"), List.of("Diagnostic"));
                expected.add(report);
                store.saveLater(report, failures::add);
                assertEquals(report, store.history().getFirst());
            }
        }
        assertTrue(failures.isEmpty());
        try (var reopened = new ReportStore(directory, quietLogger())) {
            assertEquals(expected.reversed(), reopened.history());
            expected.forEach(report -> assertEquals(report, reopened.load(report.id()).orElseThrow()));
        }
    }

    @Test void replacesPendingReportsWithSameIdWhileWriterHandlesAnotherFailure() throws Exception {
        var preset = SimulationPreset.builder().build();
        Instant time = Instant.parse("2026-11-12T12:30:05Z");
        UUID sharedId = UUID.randomUUID();
        var failed = new SimulationReport(UUID.randomUUID(), preset, null, 0,
                SimulationReport.Status.FAILED, time, time, "Échec", Map.of(), List.of(), List.of(), List.of());
        var older = new SimulationReport(sharedId, preset, null, 1,
                SimulationReport.Status.PASSED, time, time.plusSeconds(1), "Premier rapport", Map.of(), List.of(), List.of(), List.of());
        var newest = new SimulationReport(sharedId, preset, null, 2,
                SimulationReport.Status.PASSED, time, time.plusSeconds(2), "Dernier rapport", Map.of(), List.of(), List.of(), List.of());
        Path obstructed = directory.resolve("simulation-reports").resolve(failed.id() + ".yml");
        Files.createDirectories(obstructed);
        Files.writeString(obstructed.resolve("obstacle"), "Empêche le remplacement du dossier");
        var callbackStarted = new CountDownLatch(1);
        var releaseWriter = new CountDownLatch(1);
        var unexpected = new ConcurrentLinkedQueue<RuntimeException>();
        try (var store = new ReportStore(directory, quietLogger())) {
            store.saveLater(failed, error -> {
                callbackStarted.countDown();
                try { releaseWriter.await(); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            });
            try {
                assertTrue(callbackStarted.await(5, TimeUnit.SECONDS));
                store.saveLater(older, unexpected::add);
                assertEquals(older, store.load(sharedId).orElseThrow());
                store.saveLater(newest, unexpected::add);
                assertEquals(newest, store.load(sharedId).orElseThrow());
                assertEquals(List.of(newest), store.history());
            } finally {
                releaseWriter.countDown();
            }
        }
        assertTrue(unexpected.isEmpty());
        try (var reopened = new ReportStore(directory, quietLogger())) {
            assertEquals(List.of(newest), reopened.history());
            assertEquals(newest, reopened.load(sharedId).orElseThrow());
        }
    }

    private static Logger quietLogger() {
        var logger = Logger.getAnonymousLogger();
        logger.setLevel(Level.OFF);
        return logger;
    }

    @Test void versionedReportsReadLegacyFastRulesAndPreserveUnsupportedFiles() throws Exception {
        long seed = 1L;
        var preset = SimulationPreset.builder().rules(GameRules.acceleratedDefaults()).seed(seed)
                .behavior(SimulationPreset.BotBehavior.STRATEGIC).build();
        var original = finishRun(preset, seed, Version.V1);
        Instant now = Instant.parse("2026-12-03T04:00:00Z");
        var report = new SimulationReport(UUID.randomUUID(), preset, null, seed, SimulationReport.Status.PASSED,
                now, now, original.session().result().outcome().name(), Map.of(), original.log(), List.of(), List.of(), Version.V1);
        Path path = directory.resolve("simulation-reports").resolve(report.id() + ".yml");
        try (var store = new ReportStore(directory, quietLogger())) {
            store.save(report);
        }
        var yaml = YamlConfiguration.loadConfiguration(path.toFile());
        assertEquals(2, yaml.getInt("format-version"));
        assertEquals("V1", yaml.getString("bot-policy-version"));
        yaml.set("format-version", 1);
        yaml.set("bot-policy-version", null);
        yaml.save(path.toFile());
        try (var store = new ReportStore(directory, quietLogger())) {
            var legacy = store.load(report.id()).orElseThrow();
            assertEquals(report, legacy);
            assertEquals(legacy.actions(), finishRun(legacy.preset(), legacy.seed(), legacy.botPolicyVersion()).log());
            assertNotEquals(legacy.actions(), finishRun(legacy.preset(), legacy.seed(), Version.V2).log());
        }

        yaml.set("format-version", null);
        yaml.set("preset.rules.accelerated", null);
        yaml.set("preset.rules.dev-mode", null);
        yaml.save(path.toFile());
        try (var store = new ReportStore(directory, quietLogger())) {
            var legacy = store.load(report.id()).orElseThrow();
            assertEquals(report.actions(), legacy.actions());
            assertEquals(preset.rules(), legacy.preset().rules());
            assertEquals(Version.V1, legacy.botPolicyVersion());
        }

        yaml.set("format-version", 999);
        yaml.save(path.toFile());
        try (var store = new ReportStore(directory, quietLogger())) {
            assertTrue(store.load(report.id()).isEmpty());
            assertTrue(store.history().isEmpty());
        }
        assertEquals(999, YamlConfiguration.loadConfiguration(path.toFile()).getInt("format-version"));

        yaml.set("format-version", 2);
        yaml.set("bot-policy-version", "V999");
        yaml.save(path.toFile());
        try (var store = new ReportStore(directory, quietLogger())) {
            assertTrue(store.load(report.id()).isEmpty());
        }
        assertEquals("V999", YamlConfiguration.loadConfiguration(path.toFile()).getString("bot-policy-version"));
    }

    private static SimulationRun finishRun(SimulationPreset preset, long seed, Version version) {
        var run = new SimulationRun(preset.rules(), seed, preset.roleCounts(seed), null, null, preset.behavior(), version);
        for (int phase = 0; phase < 500 && !run.finished(); phase++) assertTrue(run.step());
        assertTrue(run.finished());
        return run;
    }
}
