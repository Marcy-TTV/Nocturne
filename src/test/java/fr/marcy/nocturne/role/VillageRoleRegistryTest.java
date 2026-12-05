package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VillageRoleRegistryTest {
    @Test
    void classicRetainsItsExactTenCardsIncludingRavenWhenTheFlagIsPresent() {
        var expected = Set.of(RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER, RoleId.WITCH, RoleId.GUARD,
                RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN, RoleId.WHITE_WOLF, RoleId.JESTER);
        for (var registry : new RoleRegistry[]{new RoleRegistry(), new RoleRegistry(RuleProfile.CLASSIC, true)}) {
            assertEquals(expected, registry.all().stream().map(Role::id).collect(Collectors.toSet()));
            assertTrue(registry.playable(RoleId.RAVEN));
            assertFalse(registry.playable(RoleId.PYROMANIAC));
            assertFalse(registry.villageModule());
        }
    }

    @Test
    void officialVillageAddsOnlyTheTwoCardsWhoseBuildingBehaviorIsEnabled() {
        var normal = new RoleRegistry(RuleProfile.THIERCELIEUX);
        var village = new RoleRegistry(RuleProfile.THIERCELIEUX, true);
        assertFalse(normal.villageModule());
        assertTrue(village.villageModule());
        var expected = EnumSet.noneOf(RoleId.class);
        normal.all().forEach(role -> expected.add(role.id()));
        expected.add(RoleId.RAVEN);
        expected.add(RoleId.PYROMANIAC);
        assertEquals(expected, village.all().stream().map(Role::id).collect(Collectors.toSet()));
        for (RoleId role : new RoleId[]{RoleId.RAVEN, RoleId.PYROMANIAC}) {
            assertTrue(normal.supports(role));
            assertFalse(normal.playable(role));
            assertTrue(village.playable(role));
            assertEquals(normal.get(role), village.get(role));
        }
    }

    @Test
    void villageDoesNotUnlockLittleGirlOrGypsyAndKeepsTheFullIdentityCatalogue() {
        for (RuleProfile profile : RuleProfile.values()) {
            for (boolean enabled : new boolean[]{false, true}) {
                var registry = new RoleRegistry(profile, enabled);
                for (RoleId role : new RoleId[]{RoleId.LITTLE_GIRL, RoleId.GYPSY}) {
                    assertNotNull(registry.get(role));
                    assertFalse(registry.playable(role));
                }
                assertEquals(RoleId.values().length, registry.catalogue().size());
                assertFalse(registry.playable(null));
            }
        }
    }

    @Test
    void assignmentUsesTheInjectedRegistryForVillageCompositions() {
        var composition = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 3, RoleId.RAVEN, 1, RoleId.PYROMANIAC, 1);
        var enabled = new RoleAssignmentService(new RoleRegistry(RuleProfile.THIERCELIEUX, true));
        var disabled = new RoleAssignmentService(new RoleRegistry(RuleProfile.THIERCELIEUX));
        assertTrue(enabled.validate(composition, 6, 6).isEmpty());
        var errors = disabled.validate(composition, 6, 6);
        assertTrue(errors.stream().anyMatch(error -> error.contains("Corbeau")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("Pyromane")));
        assertTrue(new RoleAssignmentService(new RoleRegistry(RuleProfile.CLASSIC, true))
                .validate(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4, RoleId.RAVEN, 1), 6, 6).isEmpty());
    }
}
