package fr.marcy.nocturne.role;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RoleAssignmentServiceTest {
    private final RoleAssignmentService service = new RoleAssignmentService();

    @Test void registryContainsExactlyTenDistinctRoles() {
        var registry = new RoleRegistry();
        assertEquals(10, registry.all().size());
        for (RoleId id : List.of(RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT)) {
            assertFalse(registry.supports(id));
        }
        for (RoleId id : RoleId.values()) {
            var role = registry.get(id);
            assertEquals(id, role.id());
            assertEquals(id.camp(), role.camp());
            assertFalse(role.frenchName().isBlank());
            assertFalse(role.description().isBlank());
            boolean group = id == RoleId.TWO_SISTERS || id == RoleId.THREE_BROTHERS;
            assertEquals(!group && id != RoleId.VILLAGER && id != RoleId.WEREWOLF, role.unique());
        }
    }

    @Test void everySupportedSizeHasAnExactValidPreset() {
        for (int size = 6; size <= 24; size++) {
            var preset = service.preset(size);
            assertEquals(size, preset.values().stream().mapToInt(Integer::intValue).sum(), "size=" + size);
            assertTrue(service.validate(preset, size, 6).isEmpty(), "size=" + size);
        }
    }

    @Test void namedPresetsKeepTheSpecifiedNumbersOfVillagersAndWolves() {
        int[] sizes = {6, 8, 12, 16, 20, 24};
        int[] villagers = {3, 4, 4, 6, 7, 10};
        int[] wolves = {1, 2, 3, 4, 5, 6};
        for (int i = 0; i < sizes.length; i++) {
            var preset = service.preset(sizes[i]);
            assertEquals(villagers[i], preset.get(RoleId.VILLAGER));
            assertEquals(wolves[i], preset.get(RoleId.WEREWOLF));
        }
    }

    @Test void seededAssignmentIsExactAndRepeatable() {
        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 24; i++) players.add(new UUID(0, i + 1));
        var preset = service.preset(24);
        var one = service.assign(players, preset, 9876L);
        var two = service.assign(players, preset, 9876L);
        assertEquals(one, two);
        assertEquals(24, one.size());
        for (RoleId id : RoleId.values()) {
            assertEquals(preset.getOrDefault(id, 0).intValue(), one.values().stream().filter(id::equals).count());
        }
        assertThrows(UnsupportedOperationException.class, () -> one.clear());
    }

    @Test void insufficientPlayersAndMismatchedCountsAreRejected() {
        assertFalse(service.validate(service.preset(6), 5, 6).isEmpty());
        assertFalse(service.validate(service.preset(6), 7, 6).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.preset(25));
        assertThrows(IllegalArgumentException.class, () -> service.preset(5));
    }

    @Test void negativeAndDuplicateUniqueRolesAreRejected() {
        var counts = new EnumMap<>(service.preset(8));
        counts.put(RoleId.SEER, 2);
        counts.put(RoleId.VILLAGER, 3);
        assertFalse(service.validate(counts, 8, 6).isEmpty());
        counts.put(RoleId.SEER, -1);
        counts.put(RoleId.VILLAGER, 6);
        assertFalse(service.validate(counts, 8, 6).isEmpty());
    }

    @Test void whiteWolfWithoutAnOrdinaryWolfIsRejected() {
        var counts = new EnumMap<>(service.preset(8));
        counts.put(RoleId.WEREWOLF, 0);
        counts.put(RoleId.WHITE_WOLF, 1);
        counts.put(RoleId.VILLAGER, 5);
        assertFalse(service.validate(counts, 8, 6).isEmpty());
    }

    @Test void duplicatePlayersCannotReceiveTwoRoles() {
        var duplicate = new UUID(1, 2);
        var players = List.of(duplicate, duplicate, new UUID(0, 3), new UUID(0, 4), new UUID(0, 5), new UUID(0, 6));
        assertThrows(IllegalArgumentException.class, () -> service.assign(players, service.preset(6), 1));
    }

    @Test void nullQuantitiesProduceValidationErrorsRatherThanAnUnboxingException() {
        for (RoleId role : RoleId.values()) {
            var counts = new EnumMap<>(service.preset(8));
            counts.put(role, null);
            var errors = assertDoesNotThrow(() -> service.validate(counts, 8, 6), "role=" + role);
            assertFalse(errors.isEmpty(), "role=" + role);
            assertTrue(errors.stream().anyMatch(message -> message.contains("quantité invalide")), "role=" + role);
        }
    }

    @Test void presetWithConfiguredTiersUsesLargestApplicableTierAndCompletesVillagers() {
        Map<Integer, Map<RoleId, Integer>> tiers = Map.of(
                6, Map.of(RoleId.WEREWOLF, 1, RoleId.CUPID, 1),
                10, Map.of(RoleId.WEREWOLF, 2, RoleId.SEER, 1, RoleId.CUPID, 1, RoleId.HUNTER, 1)
        );

        var forEight = service.preset(8, tiers);
        assertEquals(8, forEight.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(1, forEight.get(RoleId.WEREWOLF));
        assertEquals(1, forEight.get(RoleId.CUPID));
        assertEquals(6, forEight.get(RoleId.VILLAGER));

        var forTwelve = service.preset(12, tiers);
        assertEquals(12, forTwelve.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(2, forTwelve.get(RoleId.WEREWOLF));
        assertEquals(1, forTwelve.get(RoleId.SEER));
        assertEquals(1, forTwelve.get(RoleId.CUPID));
        assertEquals(1, forTwelve.get(RoleId.HUNTER));
        assertEquals(7, forTwelve.get(RoleId.VILLAGER));
    }

    @Test void presetFallsBackToStandardPresetWhenConfiguredTierIsMissingOrInvalid() {
        assertEquals(service.preset(8), service.preset(8, null));
        assertEquals(service.preset(8), service.preset(8, Map.of()));
        assertEquals(service.preset(8), service.preset(8, Map.of(12, Map.of(RoleId.WEREWOLF, 3, RoleId.VILLAGER, 9))));
        assertEquals(service.preset(8), service.preset(8, Map.of(8, Map.of(RoleId.WEREWOLF, 6, RoleId.VILLAGER, 2))));
        assertEquals(service.preset(8), service.preset(8, Map.of(8, Map.of(RoleId.VILLAGER, 0))));
        assertThrows(IllegalArgumentException.class, () -> service.preset(5, Map.of()));
    }

    @Test void devValidationAndAssignmentSupportThreeToFivePlayersWithoutImpossibleSetups() {
        var threeRoles = Map.of(RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.GUARD, 1);
        assertTrue(service.validateDev(threeRoles, 3).isEmpty());

        List<UUID> threePlayers = List.of(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3));
        var assigned = service.assignDev(threePlayers, threeRoles, 42L, Map.of(threePlayers.getFirst(), RoleId.SEER));
        assertEquals(RoleId.SEER, assigned.get(threePlayers.getFirst()));
        assertEquals(3, assigned.size());

        assertTrue(service.validateDev(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 2, RoleId.JESTER, 1), 4).isEmpty());
        assertTrue(service.validateDev(Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 3), 5).isEmpty());

        assertFalse(service.validateDev(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 1), 2).isEmpty());
        assertFalse(service.validateDev(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 1, RoleId.JESTER, 1), 3).isEmpty());
        assertFalse(service.validateDev(Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 2), 4).isEmpty());
        assertThrows(IllegalArgumentException.class, () ->
                service.assignDev(threePlayers, Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 1, RoleId.JESTER, 1), 42L, Map.of()));
    }
}
