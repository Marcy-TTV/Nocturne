package fr.marcy.nocturne.simulation.preset;

import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SimulationPresetTest {
    @Test void randomCompositionIsReproducibleAndValidForEverySupportedSize() {
        var assignment = new RoleAssignmentService();
        for (int size = 6; size <= 24; size++) {
            var preset = SimulationPreset.builder().participants(size).composition(SimulationPreset.Composition.RANDOM).build();
            var different = new HashSet<Map<RoleId, Integer>>();
            for (long seed = -15; seed <= 15; seed++) {
                var first = preset.roleCounts(seed);
                different.add(first);
                assertEquals(first, preset.roleCounts(seed));
                assertTrue(assignment.validate(first, size, 6).isEmpty(), first::toString);
                assertTrue(first.keySet().stream().allMatch(new RoleRegistry()::supports), first::toString);
            }
            assertTrue(different.size() > 1, "La composition ne doit pas ignorer la graine.");
        }
    }

    @Test void customCompositionUsesTheActualEngineRestrictions() {
        var draft = SimulationPreset.builder().participants(6).human(true)
                .composition(SimulationPreset.Composition.CUSTOM)
                .roles(Map.of(RoleId.VILLAGER, 3, RoleId.WHITE_WOLF, 1, RoleId.SEER, 2)).build();
        assertEquals(5, draft.bots());
        assertTrue(draft.validationErrors().stream().anyMatch(error -> error.contains("unique")));
        assertTrue(draft.validationErrors().stream().anyMatch(error -> error.contains("Loup-Garou normal")));
        var valid = draft.toBuilder().roles(new RoleAssignmentService().preset(6)).build();
        assertTrue(valid.validationErrors().isEmpty());
        assertFalse(draft.validationErrors().isEmpty());
    }
}
