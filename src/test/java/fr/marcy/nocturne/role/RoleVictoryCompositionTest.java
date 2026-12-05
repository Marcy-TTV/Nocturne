package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RoleVictoryCompositionTest {
    private final RoleAssignmentService official = new RoleAssignmentService(RuleProfile.THIERCELIEUX);
    private final RoleAssignmentService classic = new RoleAssignmentService(RuleProfile.CLASSIC);

    @Test void everyNativeWolfCanBeTheOnlyWolfIdentityInAnOfficialComposition() {
        for (RoleId wolf : List.of(RoleId.WEREWOLF, RoleId.WHITE_WOLF, RoleId.BIG_BAD_WOLF,
                RoleId.INFECTED_WOLF, RoleId.POWERFUL_WOLF_MOTHER)) {
            var counts = Map.of(wolf, 1, RoleId.VILLAGER, 5);
            assertTrue(official.validate(counts, 6, 6).isEmpty(), wolf::name);
        }
    }

    @Test void everyNativeWolfCanBeDealtWithoutAnOrdinaryWolfInTheOfficialProfile() {
        var players = players(6);
        for (RoleId wolf : List.of(RoleId.WHITE_WOLF, RoleId.BIG_BAD_WOLF,
                RoleId.INFECTED_WOLF, RoleId.POWERFUL_WOLF_MOTHER)) {
            var counts = Map.of(wolf, 1, RoleId.VILLAGER, 5);
            var assignment = official.assign(players, counts, 9041, Map.of(players.getFirst(), wolf));
            assertEquals(wolf, assignment.get(players.getFirst()));
            assertEquals(1, assignment.values().stream().filter(wolf::equals).count());
            assertEquals(5, assignment.values().stream().filter(RoleId.VILLAGER::equals).count());
        }
    }

    @Test void advancedWolfCountsDoNotIntroduceAParityRestrictionIntoTheOfficialProfile() {
        var counts = Map.of(RoleId.BIG_BAD_WOLF, 1, RoleId.INFECTED_WOLF, 1,
                RoleId.POWERFUL_WOLF_MOTHER, 1, RoleId.VILLAGER, 3);
        assertTrue(official.validate(counts, 6, 6).isEmpty());
    }

    @Test void transformingVillageIdentitiesDoNotSatisfyTheInitialWolfRequirement() {
        for (RoleId role : List.of(RoleId.WILD_CHILD, RoleId.WOLF_DOG)) {
            var counts = Map.of(role, 1, RoleId.VILLAGER, 5);
            assertTrue(official.validate(counts, 6, 6).stream()
                    .anyMatch(error -> error.contains("Au moins un Loup-Garou")), role::name);
        }
    }

    @Test void theClassicProfileStillRequiresAnOrdinaryWolf() {
        for (RoleId role : List.of(RoleId.WHITE_WOLF, RoleId.BIG_BAD_WOLF,
                RoleId.INFECTED_WOLF, RoleId.POWERFUL_WOLF_MOTHER)) {
            assertTrue(classic.validate(Map.of(role, 1, RoleId.VILLAGER, 5), 6, 6).stream()
                    .anyMatch(error -> error.contains("Loup-Garou normal")), role::name);
        }
    }

    @Test void theClassicProfileRetainsItsOriginalMajorityRestriction() {
        var counts = Map.of(RoleId.WEREWOLF, 3, RoleId.VILLAGER, 3);
        assertTrue(classic.validate(counts, 6, 6).stream().anyMatch(error -> error.contains("majoritaire")));
        assertTrue(official.validate(counts, 6, 6).isEmpty());
    }

    @Test void fluteAndSectarianAreRejectedWithAnExplicitExplanationBeforeTheDeal() {
        var errors = official.validate(competingSolitaries(), 6, 6);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("Joueur de Flûte"));
        assertTrue(errors.getFirst().contains("Sectaire"));
        assertTrue(errors.getFirst().contains("simultanément"));
    }

    @Test void theSameConcurrentVictoryGuardAppliesInDevelopmentMode() {
        assertTrue(official.validateDev(competingSolitaries(), 6).stream()
                .anyMatch(error -> error.contains("simultanément")));
    }

    @Test void manualAssignmentsCannotBypassAnUnresolvedConcurrentVictory() {
        var players = players(6);
        var error = assertThrows(IllegalArgumentException.class, () -> official.assign(players,
                competingSolitaries(), 9041, Map.of(players.get(0), RoleId.FLUTE_PLAYER,
                        players.get(1), RoleId.ABOMINABLE_SECTARIAN)));
        assertTrue(error.getMessage().contains("simultanément"));
    }

    @Test void eachAffectedSolitaryRemainsAvailableIndividually() {
        for (RoleId role : List.of(RoleId.FLUTE_PLAYER, RoleId.ABOMINABLE_SECTARIAN)) {
            assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, role, 1,
                    RoleId.VILLAGER, 4), 6, 6).isEmpty(), role::name);
        }
    }

    @Test void aWhiteWolfDoesNotCauseABlanketBanOnOtherSolitaryIdentities() {
        for (RoleId role : List.of(RoleId.FLUTE_PLAYER, RoleId.ABOMINABLE_SECTARIAN, RoleId.ANGEL)) {
            assertTrue(official.validate(Map.of(RoleId.WHITE_WOLF, 1, role, 1,
                    RoleId.VILLAGER, 4), 6, 6).isEmpty(), role::name);
        }
    }

    @Test void zeroQuantitiesDoNotCreateAConcurrentVictory() {
        for (RoleId absent : List.of(RoleId.FLUTE_PLAYER, RoleId.ABOMINABLE_SECTARIAN)) {
            RoleId present = absent == RoleId.FLUTE_PLAYER ? RoleId.ABOMINABLE_SECTARIAN : RoleId.FLUTE_PLAYER;
            assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, present, 1,
                    absent, 0, RoleId.VILLAGER, 4), 6, 6).isEmpty(), absent::name);
        }
    }

    @Test void malformedQuantitiesProduceTheirOwnErrorsWithoutAnInventedVictoryConflict() {
        var counts = new EnumMap<RoleId, Integer>(competingSolitaries());
        counts.put(RoleId.FLUTE_PLAYER, null);
        var errors = assertDoesNotThrow(() -> official.validate(counts, 6, 6));
        assertTrue(errors.stream().anyMatch(error -> error.contains("quantité invalide")));
        assertTrue(errors.stream().noneMatch(error -> error.contains("simultanément")));
    }

    @Test void validatingConcurrentVictoriesDoesNotModifyTheConfiguredDeck() {
        var counts = new EnumMap<RoleId, Integer>(competingSolitaries());
        var before = new EnumMap<>(counts);
        assertFalse(official.validate(counts, 6, 6).isEmpty());
        assertEquals(before, counts);
    }

    private static Map<RoleId, Integer> competingSolitaries() {
        return Map.of(RoleId.WEREWOLF, 1, RoleId.FLUTE_PLAYER, 1,
                RoleId.ABOMINABLE_SECTARIAN, 1, RoleId.VILLAGER, 3);
    }

    private static List<UUID> players(int count) {
        var players = new ArrayList<UUID>();
        for (int i = 0; i < count; i++) players.add(new UUID(0, i + 1));
        return players;
    }
}
