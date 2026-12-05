package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RoleDealTest {
    private final RoleAssignmentService service = new RoleAssignmentService(RuleProfile.THIERCELIEUX);

    @Test void classicDealKeepsTheLegacySeededAllocationAndHasNoReserve() {
        var classic = new RoleAssignmentService();
        var players = players(8);
        var deal = classic.deal(players, classic.preset(8), 9876L, Map.of(), false);

        assertEquals(List.of(RoleId.WEREWOLF, RoleId.WEREWOLF, RoleId.VILLAGER, RoleId.VILLAGER,
                RoleId.WITCH, RoleId.VILLAGER, RoleId.VILLAGER, RoleId.SEER), new ArrayList<>(deal.assignment().values()));
        assertEquals(players, new ArrayList<>(deal.assignment().keySet()));
        assertTrue(deal.thiefReserve().isEmpty());
        assertTrue(deal.actorReserve().isEmpty());
        assertEquals(classic.assign(players, classic.preset(8), 9876L), deal.assignment());
    }

    @Test void thiefUsesTwoConfiguredCardsAndAlwaysReceivesAPlayer() {
        var counts = Map.of(RoleId.THIEF, 1, RoleId.WEREWOLF, 2, RoleId.VILLAGER, 5);
        for (long seed = 0; seed < 64; seed++) {
            var deal = service.deal(players(6), counts, seed, Map.of(), false);
            assertEquals(6, deal.assignment().size());
            assertEquals(2, deal.thiefReserve().size());
            assertTrue(deal.actorReserve().isEmpty());
            assertTrue(deal.assignment().containsValue(RoleId.THIEF));
            assertFalse(deal.thiefReserve().contains(RoleId.THIEF));
            assertConserved(counts, deal);
        }
    }

    @Test void actorReservesExactlyThreeConfiguredVillagePowers() {
        var counts = actorCounts();
        var deal = service.deal(players(6), counts, 17L, Map.of(), false);

        assertTrue(deal.assignment().containsValue(RoleId.COMEDIAN));
        assertTrue(deal.thiefReserve().isEmpty());
        assertEquals(3, deal.actorReserve().size());
        assertEquals(List.of(RoleId.SEER, RoleId.WITCH, RoleId.GUARD).stream().sorted().toList(),
                deal.actorReserve().stream().sorted().toList());
        assertConserved(counts, deal);
    }

    @Test void thiefReserveIsTakenBeforeTheActorReserve() {
        var counts = bothCounts();
        var deal = service.deal(players(6), counts, 73L, Map.of(), false);

        assertEquals(List.of(RoleId.GUARD, RoleId.VILLAGER), deal.thiefReserve());
        assertEquals(List.of(RoleId.WITCH, RoleId.HUNTER, RoleId.FOX), deal.actorReserve());
        assertTrue(deal.assignment().containsValue(RoleId.THIEF));
        assertTrue(deal.assignment().containsValue(RoleId.COMEDIAN));
        assertConserved(counts, deal);
    }

    @Test void everySeedPreservesTheOnlyThreeActorCardsWhenBothReservesArePresent() {
        var counts = actorCounts();
        counts.put(RoleId.THIEF, 1);
        counts.put(RoleId.WEREWOLF, 2);
        for (long seed = 0; seed < 128; seed++) {
            var deal = service.deal(players(6), counts, seed, Map.of(), false);
            assertEquals(2, deal.thiefReserve().size(), "seed=" + seed);
            assertEquals(3, deal.actorReserve().size(), "seed=" + seed);
            assertFalse(deal.thiefReserve().stream().anyMatch(List.of(RoleId.SEER, RoleId.WITCH, RoleId.GUARD)::contains));
            assertTrue(deal.assignment().containsValue(RoleId.THIEF));
            assertTrue(deal.assignment().containsValue(RoleId.COMEDIAN));
            assertConserved(counts, deal);
        }
    }

    @Test void fixedPlayerCardsArePreservedAndConsumedOnlyOnce() {
        var players = players(6);
        var fixed = Map.of(players.get(0), RoleId.THIEF, players.get(1), RoleId.COMEDIAN, players.get(2), RoleId.SEER);
        var counts = bothCounts();
        var deal = service.deal(players, counts, 25L, fixed, false);

        fixed.forEach((player, role) -> assertEquals(role, deal.assignment().get(player)));
        assertFalse(deal.thiefReserve().contains(RoleId.SEER));
        assertFalse(deal.actorReserve().contains(RoleId.SEER));
        assertConserved(counts, deal);
        assertEquals(deal.assignment(), service.assign(players, counts, 25L, fixed));
    }

    @Test void impossibleFixedCardsAreRejectedWithoutDisclosingAnAllocation() {
        var players = players(6);
        var error = assertThrows(IllegalArgumentException.class, () -> service.deal(players, actorCounts(), 25L,
                Map.of(players.getFirst(), RoleId.SEER), false));

        assertTrue(error.getMessage().contains("réserve du Comédien"));
        for (UUID player : players) assertFalse(error.getMessage().contains(player.toString()));
    }

    @Test void fixedCardsCannotLeaveTheReserveOwnersWithoutAPlayer() {
        var players = players(6);
        var fixed = Map.of(players.get(0), RoleId.VILLAGER, players.get(1), RoleId.VILLAGER,
                players.get(2), RoleId.WEREWOLF, players.get(3), RoleId.WEREWOLF,
                players.get(4), RoleId.SEER, players.get(5), RoleId.WITCH);

        var error = assertThrows(IllegalArgumentException.class, () -> service.deal(players, bothCounts(), 11L, fixed, false));
        assertTrue(error.getMessage().contains("personnages liés aux réserves"));
    }

    @Test void reservationsAreDeterministicAndIndependentOfMapIterationOrder() {
        var counts = bothCounts();
        List<RoleId> keys = new ArrayList<>(counts.keySet());
        Collections.reverse(keys);
        Map<RoleId, Integer> reversed = new LinkedHashMap<>();
        for (RoleId role : keys) reversed.put(role, counts.get(role));

        var one = service.deal(players(6), counts, 912L, Map.of(), false);
        assertEquals(one, service.deal(players(6), reversed, 912L, Map.of(), false));
        assertEquals(one, service.deal(players(6), counts, 912L, Map.of(), false));
    }

    @Test void validationRequiresTheWholeConfiguredDeckIncludingReserves() {
        var thiefWithoutExtraCards = Map.of(RoleId.THIEF, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4);
        var errors = service.validate(thiefWithoutExtraCards, 6, 6);
        assertTrue(errors.stream().anyMatch(error -> error.contains("8 cartes") && error.contains("2 en réserve")));
        assertTrue(service.validate(actorCounts(), 6, 6).isEmpty());
        assertTrue(service.validate(bothCounts(), 6, 6).isEmpty());
        assertFalse(service.validate(actorCounts(), 9, 6).isEmpty());
    }

    @Test void actorReserveRejectsTheFourExcludedPowersAndIdentityWithoutPower() {
        for (RoleId excluded : List.of(RoleId.CUPID, RoleId.DEVOTED_SERVANT, RoleId.IDIOT,
                RoleId.PUPPET_MASTER, RoleId.REVEALED_VILLAGER, RoleId.WHITE_WOLF)) {
            var counts = actorCounts();
            counts.remove(RoleId.GUARD);
            counts.put(excluded, 1);
            assertTrue(service.validate(counts, 6, 6).stream().anyMatch(error -> error.contains("réserve du Comédien")),
                    "role=" + excluded);
        }
    }

    @Test void actorReserveRejectsGroupCardsWithoutAnApprovedBorrowingProtocol() {
        for (RoleId group : List.of(RoleId.TWO_SISTERS, RoleId.THREE_BROTHERS)) {
            int groupSize = group == RoleId.TWO_SISTERS ? 2 : 3;
            var counts = actorCounts();
            counts.remove(RoleId.GUARD);
            counts.put(group, groupSize);
            counts.put(RoleId.VILLAGER, 5 - groupSize);
            assertTrue(service.validate(counts, 6, 6).stream().anyMatch(error -> error.contains("réserve du Comédien")),
                    "role=" + group);
        }
    }

    @Test void actorReserveKeepsSupportedReactionsAndNeighborhoodPowersEligible() {
        for (List<RoleId> powers : List.of(List.of(RoleId.ELDER, RoleId.HUNTER, RoleId.FOX),
                List.of(RoleId.BEAR_TAMER, RoleId.RUSTY_SWORD_KNIGHT, RoleId.SCAPEGOAT))) {
            var counts = new EnumMap<RoleId, Integer>(RoleId.class);
            counts.put(RoleId.COMEDIAN, 1);
            counts.put(RoleId.WEREWOLF, 1);
            counts.put(RoleId.VILLAGER, 4);
            powers.forEach(role -> counts.put(role, 1));

            var deal = service.deal(players(6), counts, 38L, Map.of(), false);
            assertEquals(powers.stream().sorted().toList(), deal.actorReserve().stream().sorted().toList());
            assertConserved(counts, deal);
        }
    }

    @Test void configuredPresetsCompleteTheFullDeckInsteadOfDroppingReserveCards() {
        var roles = service.preset(6, Map.of(6, Map.of(RoleId.THIEF, 1, RoleId.COMEDIAN, 1,
                RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.WITCH, 1, RoleId.GUARD, 1)));

        assertEquals(11, roles.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(5, roles.get(RoleId.VILLAGER));
        assertTrue(service.validate(roles, 6, 6).isEmpty());
        assertConserved(roles, service.deal(players(6), roles, 81L, Map.of(), false));
    }

    @Test void devAssignmentUsesTheSameFullDeckContractForThreePlayers() {
        var counts = Map.of(RoleId.COMEDIAN, 1, RoleId.WEREWOLF, 1, RoleId.SEER, 1,
                RoleId.WITCH, 1, RoleId.GUARD, 1, RoleId.VILLAGER, 1);
        var players = players(3);
        var deal = service.deal(players, counts, 9L, Map.of(), true);

        assertEquals(3, deal.assignment().size());
        assertEquals(3, deal.actorReserve().size());
        assertEquals(deal.assignment(), service.assignDev(players, counts, 9L));
        assertTrue(deal.assignment().containsValue(RoleId.COMEDIAN));
        assertConserved(counts, deal);
        assertThrows(IllegalArgumentException.class, () -> service.deal(players, counts, 9L, Map.of(), false));
    }

    @Test void dealDefensivelyCopiesItsCollectionsAndExposesNoMutableViews() {
        UUID player = new UUID(0, 1);
        Map<UUID, RoleId> assignment = new LinkedHashMap<>(Map.of(player, RoleId.THIEF));
        List<RoleId> thief = new ArrayList<>(List.of(RoleId.SEER, RoleId.WEREWOLF));
        List<RoleId> actor = new ArrayList<>(List.of(RoleId.HUNTER, RoleId.FOX, RoleId.GUARD));
        var deal = new RoleDeal(assignment, thief, actor);

        assignment.clear();
        thief.clear();
        actor.clear();
        assertEquals(RoleId.THIEF, deal.assignment().get(player));
        assertEquals(2, deal.thiefReserve().size());
        assertEquals(3, deal.actorReserve().size());
        assertThrows(UnsupportedOperationException.class, () -> deal.assignment().clear());
        assertThrows(UnsupportedOperationException.class, () -> deal.thiefReserve().clear());
        assertThrows(UnsupportedOperationException.class, () -> deal.actorReserve().clear());
    }

    @Test void invalidFixedTargetsAndDuplicateParticipantsAreRejected() {
        var players = players(6);
        assertThrows(IllegalArgumentException.class, () -> service.deal(players, actorCounts(), 8L,
                Map.of(new UUID(0, 90), RoleId.SEER), false));
        assertThrows(IllegalArgumentException.class, () -> service.deal(players, actorCounts(), 8L, null, false));
        var duplicate = new ArrayList<>(players);
        duplicate.set(1, duplicate.getFirst());
        assertThrows(IllegalArgumentException.class, () -> service.deal(duplicate, actorCounts(), 8L, Map.of(), false));
    }

    private static EnumMap<RoleId, Integer> actorCounts() {
        return new EnumMap<>(Map.of(RoleId.COMEDIAN, 1, RoleId.WEREWOLF, 1, RoleId.SEER, 1,
                RoleId.WITCH, 1, RoleId.GUARD, 1, RoleId.VILLAGER, 4));
    }

    private static EnumMap<RoleId, Integer> bothCounts() {
        return new EnumMap<>(Map.of(RoleId.THIEF, 1, RoleId.COMEDIAN, 1, RoleId.SEER, 1,
                RoleId.WITCH, 1, RoleId.GUARD, 1, RoleId.HUNTER, 1, RoleId.FOX, 1,
                RoleId.WEREWOLF, 2, RoleId.VILLAGER, 2));
    }

    private static List<UUID> players(int count) {
        List<UUID> players = new ArrayList<>();
        for (int index = 0; index < count; index++) players.add(new UUID(0, index + 1));
        return List.copyOf(players);
    }

    private static void assertConserved(Map<RoleId, Integer> counts, RoleDeal deal) {
        var expected = new EnumMap<RoleId, Integer>(RoleId.class);
        counts.forEach((role, amount) -> { if (amount > 0) expected.put(role, amount); });
        var actual = new EnumMap<RoleId, Integer>(RoleId.class);
        deal.assignment().values().forEach(role -> actual.merge(role, 1, Integer::sum));
        deal.thiefReserve().forEach(role -> actual.merge(role, 1, Integer::sum));
        deal.actorReserve().forEach(role -> actual.merge(role, 1, Integer::sum));
        assertEquals(expected, actual);
    }
}
