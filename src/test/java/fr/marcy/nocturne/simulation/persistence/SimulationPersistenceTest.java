package fr.marcy.nocturne.simulation.persistence;

import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.simulation.preset.PresetStore;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.report.ReportStore;
import fr.marcy.nocturne.simulation.report.SimulationReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class SimulationPersistenceTest {
    @TempDir Path directory;

    @Test void persistsCustomSettingsRenameAndDeletionWithoutChangingTemplates() {
        var store = new PresetStore(directory, quietLogger());
        var defaults = store.defaults();
        assertEquals(6, defaults.size());
        var saved = SimulationPreset.builder().name("Épreuve d'été").participants(12).human(true)
                .rules(SimulationPreset.minimalRules()).speed(7).runs(3).seed(Long.MIN_VALUE)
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

    private static Logger quietLogger() {
        var logger = Logger.getAnonymousLogger();
        logger.setLevel(Level.OFF);
        return logger;
    }
}
