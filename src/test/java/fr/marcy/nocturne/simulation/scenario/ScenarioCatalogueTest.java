package fr.marcy.nocturne.simulation.scenario;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioCatalogueTest {
    @Test void everyCatalogueEntryPassesWithACompleteTrace() {
        var scenarios = ScenarioCatalogue.scenarios();
        assertEquals(scenarios.size(), scenarios.stream().map(ScenarioCatalogue.Scenario::id).distinct().count());
        for (var scenario : scenarios) {
            assertEquals(scenario, ScenarioCatalogue.byId(scenario.id()).orElseThrow());
            for (long seed : new long[]{0L, 781L, Long.MIN_VALUE}) {
                var result = scenario.execute(seed);
                assertTrue(result.passed(), () -> scenario.id() + " seed " + seed + ": " + result.errors());
                assertTrue(result.errors().isEmpty());
                assertFalse(result.actions().isEmpty());
                assertFalse(result.assertions().isEmpty());
                assertTrue(result.configuration().containsKey("roles"));
                assertTrue(result.configuration().containsKey("timers"));
            }
        }
    }

    @Test void seededRunoffReplaysWithIdenticalTraceAndAssertions() {
        var scenario = ScenarioCatalogue.byId("egalites").orElseThrow();
        var original = scenario.execute(-441L);
        assertTrue(original.passed(), () -> original.errors().toString());
        scenario.execute(18L);
        assertEquals(original, scenario.execute(-441L));
        assertTrue(original.actions().stream().anyMatch(line -> line.startsWith("deterministic-choice")));
    }

    @Test void victorySuiteProducesRealOutcomesAndCleanupReportsForcedStop() {
        assertTrue(ScenarioCatalogue.forSuite(ScenarioCatalogue.Suite.ROLES).stream()
                .anyMatch(scenario -> scenario.id().equals("victoire-bouffon")));
        var results = ScenarioCatalogue.forSuite(ScenarioCatalogue.Suite.VICTORY).stream()
                .map(scenario -> scenario.execute(231L)).toList();
        assertTrue(results.stream().allMatch(ScenarioCatalogue.Result::passed));
        assertEquals(Set.of("VILLAGE", "WOLVES", "WHITE_WOLF", "LOVERS", "DRAW"),
                results.stream().map(ScenarioCatalogue.Result::outcome).collect(Collectors.toSet()));
        var cleanup = ScenarioCatalogue.byId("erreurs-nettoyage").orElseThrow().execute(231L);
        assertTrue(cleanup.passed(), () -> cleanup.errors().toString());
        assertEquals("FORCED", cleanup.outcome());
        assertTrue(cleanup.actions().stream().anyMatch(line -> line.startsWith("phase") && line.contains("phase=LOBBY")));
    }
}
