package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleProfileCompositionTest {
    private static final List<RoleId> NEW_ROLES = List.of(
            RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT, RoleId.LITTLE_GIRL, RoleId.THIEF,
            RoleId.FLUTE_PLAYER, RoleId.PYROMANIAC, RoleId.REVEALED_VILLAGER, RoleId.TWO_SISTERS,
            RoleId.THREE_BROTHERS, RoleId.FOX, RoleId.BEAR_TAMER, RoleId.STUTTERING_JUDGE,
            RoleId.RUSTY_SWORD_KNIGHT, RoleId.BIG_BAD_WOLF, RoleId.INFECTED_WOLF,
            RoleId.DEVOTED_SERVANT, RoleId.COMEDIAN, RoleId.WILD_CHILD, RoleId.WOLF_DOG,
            RoleId.ANGEL, RoleId.ABOMINABLE_SECTARIAN, RoleId.GYPSY, RoleId.COLOSSUS,
            RoleId.SAVANT_MONKEY, RoleId.PUPPET_MASTER, RoleId.POWERFUL_WOLF_MOTHER);
    private static final List<RoleId> PLAYABLE_V10_ROLES = List.of(
            RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT, RoleId.REVEALED_VILLAGER,
            RoleId.TWO_SISTERS, RoleId.THREE_BROTHERS, RoleId.FOX, RoleId.BEAR_TAMER,
            RoleId.RUSTY_SWORD_KNIGHT, RoleId.THIEF, RoleId.COMEDIAN, RoleId.WOLF_DOG,
            RoleId.WILD_CHILD, RoleId.INFECTED_WOLF, RoleId.DEVOTED_SERVANT,
            RoleId.BIG_BAD_WOLF, RoleId.ANGEL, RoleId.ABOMINABLE_SECTARIAN,
            RoleId.FLUTE_PLAYER, RoleId.STUTTERING_JUDGE, RoleId.COLOSSUS,
            RoleId.SAVANT_MONKEY, RoleId.PUPPET_MASTER, RoleId.POWERFUL_WOLF_MOTHER);
    private final RoleAssignmentService classic = new RoleAssignmentService();
    private final RoleAssignmentService official = new RoleAssignmentService(RuleProfile.THIERCELIEUX);

    @Test void classicSelectionRemainsTenRolesWhileReportsCanRenderOfficialIdentities() {
        var legacy = new RoleRegistry();
        var thiercelieux = new RoleRegistry(RuleProfile.THIERCELIEUX);
        assertEquals(RuleProfile.CLASSIC, legacy.profile());
        assertEquals(10, legacy.all().size());
        assertEquals(32, thiercelieux.all().size());
        assertTrue(legacy.playable(RoleId.RAVEN));
        assertTrue(thiercelieux.supports(RoleId.RAVEN));
        assertFalse(thiercelieux.playable(RoleId.RAVEN)); // Official buildings are not implemented yet.
        assertEquals(37, thiercelieux.catalogue().size());
        assertEquals(36, thiercelieux.catalogue().stream().filter(role -> thiercelieux.supports(role.id())).count());
        assertFalse(thiercelieux.supports(RoleId.JESTER));
        assertEquals(37, RoleId.values().length);
        assertFalse(legacy.supports(null));
        assertFalse(thiercelieux.supports(null));
        for (RoleId role : NEW_ROLES) {
            assertFalse(legacy.supports(role));
            assertTrue(thiercelieux.supports(role));
            assertEquals(thiercelieux.get(role), legacy.get(role));
            assertNotNull(thiercelieux.get(role).camp());
            assertFalse(thiercelieux.get(role).frenchName().isBlank());
            assertFalse(thiercelieux.get(role).description().isBlank());
            assertEquals(PLAYABLE_V10_ROLES.contains(role), thiercelieux.playable(role));
        }
        assertThrows(UnsupportedOperationException.class, () -> legacy.all().clear());
        assertEquals("Bouffon", legacy.get(RoleId.JESTER).frenchName());
        assertEquals("Idiot du Village", thiercelieux.get(RoleId.IDIOT).frenchName());
    }

    @Test void eachNewRoleIsRejectedInClassicAndAcceptedAtItsRequiredCountInOfficial() {
        for (RoleId role : NEW_ROLES) {
            int amount = switch (role) {
                case TWO_SISTERS -> 2;
                case THREE_BROTHERS -> 3;
                default -> 1;
            };
            var counts = switch (role) {
                case THIEF -> Map.of(RoleId.WEREWOLF, 1, RoleId.THIEF, 1, RoleId.VILLAGER, 6);
                case COMEDIAN -> Map.of(RoleId.WEREWOLF, 1, RoleId.COMEDIAN, 1, RoleId.SEER, 1,
                        RoleId.WITCH, 1, RoleId.GUARD, 1, RoleId.VILLAGER, 4);
                default -> Map.of(RoleId.WEREWOLF, 1, role, amount, RoleId.VILLAGER, 5 - amount);
            };
            var officialErrors = official.validate(counts, 6, 6);
            if (PLAYABLE_V10_ROLES.contains(role)) assertTrue(officialErrors.isEmpty(), role::name);
            else assertTrue(officialErrors.stream().anyMatch(error -> error.contains("pas encore disponible")), role::name);
            assertTrue(classic.validate(counts, 6, 6).stream()
                    .anyMatch(error -> error.contains("profil Thiercelieux")), role::name);
            if (officialErrors.isEmpty() && new RoleRegistry(RuleProfile.THIERCELIEUX).get(role).unique()) {
                var duplicate = Map.of(RoleId.WEREWOLF, 1, role, 2, RoleId.VILLAGER, 3);
                assertTrue(official.validate(duplicate, 6, 6).stream()
                        .anyMatch(error -> error.contains("unique")), role::name);
            }
        }
    }

    @Test void officialCompositionsCanStartAtParityAndWithOnlyAWhiteWolf() {
        var parity = Map.of(RoleId.WEREWOLF, 3, RoleId.VILLAGER, 3);
        assertTrue(official.validate(parity, 6, 6).isEmpty());
        assertTrue(classic.validate(parity, 6, 6).stream().anyMatch(error -> error.contains("majoritaire")));
        var whiteOnly = Map.of(RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 5);
        assertTrue(official.validate(whiteOnly, 6, 6).isEmpty());
        assertFalse(classic.validate(whiteOnly, 6, 6).isEmpty());
        assertFalse(official.validate(Map.of(RoleId.ELDER, 1, RoleId.VILLAGER, 5), 6, 6).isEmpty());
    }

    @Test void presetsAndSeededAssignmentsMatchOnlyWhenBothProfilesUseTheSameCards() {
        for (int size = 6; size <= 24; size++) {
            var preset = classic.preset(size);
            var officialPreset = official.preset(size);
            NEW_ROLES.forEach(role -> {
                assertFalse(preset.containsKey(role));
                assertEquals(0, officialPreset.getOrDefault(role, 0));
            });
            assertEquals(0, officialPreset.getOrDefault(RoleId.JESTER, 0));
            assertEquals(size, officialPreset.values().stream().mapToInt(Integer::intValue).sum());
            var players = players(size);
            for (long seed : new long[]{0, 781, Long.MIN_VALUE}) {
                var assigned = official.assign(players, officialPreset, seed);
                for (var entry : officialPreset.entrySet()) {
                    assertEquals(entry.getValue().intValue(), (int) assigned.values().stream().filter(entry.getKey()::equals).count());
                }
                assertEquals(assigned, official.assign(players, officialPreset, seed));
                if (size < 16) assertEquals(classic.assign(players, preset, seed), assigned);
            }
            if (size >= 16) {
                assertEquals(1, preset.get(RoleId.RAVEN));
                assertEquals(0, officialPreset.getOrDefault(RoleId.RAVEN, 0));
            }
        }
    }

    @Test void officialAssignmentKeepsExactCountsAndManualRolesWithoutChangingTheDeck() {
        var players = players(6);
        var counts = Map.of(RoleId.WEREWOLF, 1, RoleId.ELDER, 1, RoleId.IDIOT, 1,
                RoleId.SCAPEGOAT, 1, RoleId.VILLAGER, 2);
        var pinned = Map.of(players.get(0), RoleId.ELDER, players.get(1), RoleId.IDIOT,
                players.get(2), RoleId.SCAPEGOAT);
        var assignment = official.assign(players, counts, 781, pinned);
        assertEquals(assignment, official.assign(players, counts, 781, pinned));
        pinned.forEach((player, role) -> assertEquals(role, assignment.get(player)));
        counts.forEach((role, count) -> assertEquals(count.longValue(),
                assignment.values().stream().filter(role::equals).count()));
        assertThrows(IllegalArgumentException.class, () -> classic.assign(players, counts, 781, pinned));
        assertThrows(IllegalArgumentException.class, () -> official.assign(players, counts, 781,
                Map.of(players.get(0), RoleId.ELDER, players.get(1), RoleId.ELDER)));
    }

    @Test void configuredOfficialRoleIsNeverSilentlyIntroducedIntoAClassicPreset() {
        var tier = Map.of(6, Map.of(RoleId.WEREWOLF, 1, RoleId.ELDER, 1, RoleId.VILLAGER, 4));
        assertEquals(classic.preset(6), classic.preset(6, tier));
        assertEquals(1, official.preset(6, tier).get(RoleId.ELDER));
        var invalid = new EnumMap<RoleId, Integer>(RoleId.class);
        invalid.put(RoleId.WEREWOLF, 1);
        invalid.put(RoleId.ELDER, null);
        invalid.put(RoleId.VILLAGER, 5);
        assertFalse(assertDoesNotThrow(() -> official.validate(invalid, 6, 6)).isEmpty());
    }

    @Test void officialProfileRejectsNocturneJesterAndIncompleteGroupCards() {
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 4), 6, 6)
                .stream().anyMatch(error -> error.contains("profil Classique")));
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.TWO_SISTERS, 1, RoleId.VILLAGER, 4), 6, 6)
                .stream().anyMatch(error -> error.contains("deux fois")));
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.THREE_BROTHERS, 2, RoleId.VILLAGER, 3), 6, 6)
                .stream().anyMatch(error -> error.contains("trois fois")));
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.TWO_SISTERS, 2, RoleId.VILLAGER, 3), 6, 6).isEmpty());
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.THREE_BROTHERS, 3, RoleId.VILLAGER, 2), 6, 6).isEmpty());
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.TWO_SISTERS, 4, RoleId.VILLAGER, 1), 6, 6)
                .stream().anyMatch(error -> error.contains("deux fois")));
        assertTrue(official.validate(Map.of(RoleId.WEREWOLF, 1, RoleId.THREE_BROTHERS, 4, RoleId.VILLAGER, 1), 6, 6)
                .stream().anyMatch(error -> error.contains("trois fois")));
    }

    @Test void lotTwoAssignmentRetainsWholeSiblingGroupsAndPinnedCards() {
        var players = players(12);
        var counts = Map.of(RoleId.WEREWOLF, 1, RoleId.REVEALED_VILLAGER, 1, RoleId.TWO_SISTERS, 2,
                RoleId.THREE_BROTHERS, 3, RoleId.FOX, 1, RoleId.BEAR_TAMER, 1,
                RoleId.RUSTY_SWORD_KNIGHT, 1, RoleId.VILLAGER, 2);
        var pinned = Map.of(players.get(0), RoleId.TWO_SISTERS, players.get(1), RoleId.THREE_BROTHERS,
                players.get(2), RoleId.REVEALED_VILLAGER);
        assertTrue(official.validate(counts, 12, 6).isEmpty());
        for (long seed : new long[]{0, 781, Long.MIN_VALUE}) {
            var assigned = official.assign(players, counts, seed, pinned);
            assertEquals(assigned, official.assign(players, counts, seed, pinned));
            pinned.forEach((player, role) -> assertEquals(role, assigned.get(player)));
            counts.forEach((role, count) -> assertEquals(count.longValue(),
                    assigned.values().stream().filter(role::equals).count()));
        }
        assertThrows(IllegalArgumentException.class, () -> classic.assign(players, counts, 781, pinned));
    }

    @Test void lotThreeAssignmentRetainsTransformingPlayersAndBothReserves() {
        var players = players(12);
        var counts = new EnumMap<RoleId, Integer>(RoleId.class);
        counts.putAll(Map.of(RoleId.WEREWOLF, 2, RoleId.THIEF, 1, RoleId.COMEDIAN, 1,
                RoleId.WOLF_DOG, 1, RoleId.WILD_CHILD, 1, RoleId.INFECTED_WOLF, 1,
                RoleId.DEVOTED_SERVANT, 1, RoleId.SEER, 1, RoleId.WITCH, 1, RoleId.GUARD, 1));
        counts.put(RoleId.FOX, 1);
        counts.put(RoleId.VILLAGER, 5);
        var pinned = Map.of(players.get(0), RoleId.THIEF, players.get(1), RoleId.COMEDIAN,
                players.get(2), RoleId.WOLF_DOG, players.get(3), RoleId.WILD_CHILD,
                players.get(4), RoleId.INFECTED_WOLF, players.get(5), RoleId.DEVOTED_SERVANT);
        assertTrue(official.validate(counts, 12, 6).isEmpty());
        for (long seed : new long[]{0, 781, Long.MIN_VALUE}) {
            var deal = official.deal(players, counts, seed, pinned, false);
            assertEquals(deal, official.deal(players, counts, seed, pinned, false));
            assertEquals(12, deal.assignment().size());
            assertEquals(2, deal.thiefReserve().size());
            assertEquals(3, deal.actorReserve().size());
            pinned.forEach((player, role) -> assertEquals(role, deal.assignment().get(player)));
            counts.forEach((role, count) -> assertEquals(count.longValue(),
                    deal.assignment().values().stream().filter(role::equals).count()
                            + deal.thiefReserve().stream().filter(role::equals).count()
                            + deal.actorReserve().stream().filter(role::equals).count()));
        }
        assertThrows(IllegalArgumentException.class, () -> classic.assign(players, counts, 781, pinned));
    }

    private static List<UUID> players(int count) {
        var players = new ArrayList<UUID>();
        for (int i = 0; i < count; i++) players.add(new UUID(0, i + 1));
        return players;
    }

}
