package fr.marcy.nocturne.game.seating;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogicalSeatingTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);
    private static final UUID E = new UUID(0, 5);
    private static final UUID F = new UUID(0, 6);
    private static final UUID OUTSIDER = new UUID(0, 99);

    @Test
    void registrationRejectsDuplicateAndNullSeats() {
        assertThrows(IllegalArgumentException.class, () -> new LogicalSeating(List.of(A, B, A)));
        assertThrows(NullPointerException.class, () -> new LogicalSeating(null));
        assertThrows(NullPointerException.class, () -> new LogicalSeating(Arrays.asList(A, null)));
    }

    @Test
    void anEmptyCircleHasNoNeighborsTrioOrEligiblePlayer() {
        var seating = new LogicalSeating(List.of());
        assertEquals(List.of(), seating.neighbors(A, Set.of(A)));
        assertEquals(List.of(), seating.trio(A, Set.of(A)));
        assertTrue(seating.firstLeft(A, Set.of(A)).isEmpty());
    }

    @Test
    void aSoleSurvivorIsItsOwnTrioButNeverItsOwnNeighborOrVictim() {
        var seating = new LogicalSeating(List.of(A));
        assertEquals(List.of(), seating.neighbors(A, Set.of(A)));
        assertEquals(List.of(A), seating.trio(A, Set.of(A)));
        assertTrue(seating.firstLeft(A, Set.of(A)).isEmpty());
        assertEquals(List.of(), seating.trio(A, Set.of()));
    }

    @Test
    void twoSurvivorsOnlyReturnTheOtherPlayerOnce() {
        var seating = new LogicalSeating(List.of(A, B));
        assertEquals(List.of(B), seating.neighbors(A, Set.of(A, B)));
        assertEquals(List.of(A), seating.neighbors(B, Set.of(A, B)));
        assertEquals(List.of(B, A), seating.trio(A, Set.of(A, B)));
        assertEquals(List.of(A, B), seating.trio(B, Set.of(A, B)));
    }

    @Test
    void threeSurvivorsUsePreviousCenterNextIncludingAcrossTheBoundary() {
        var seating = new LogicalSeating(List.of(A, B, C));
        var alive = Set.of(A, B, C);
        assertEquals(List.of(C, B), seating.neighbors(A, alive));
        assertEquals(List.of(C, A, B), seating.trio(A, alive));
        assertEquals(List.of(A, B, C), seating.trio(B, alive));
        assertEquals(List.of(B, C, A), seating.trio(C, alive));
    }

    @Test
    void logicalNeighborsSkipDeadSeatsOnBothSides() {
        var seating = new LogicalSeating(List.of(A, B, C, D, E, F));
        var alive = Set.of(A, C, F);
        assertEquals(List.of(A, F), seating.neighbors(C, alive));
        assertEquals(List.of(A, C, F), seating.trio(C, alive));
        assertEquals(List.of(F, C), seating.neighbors(A, alive));
        assertEquals(List.of(F, A, C), seating.trio(A, alive));
    }

    @Test
    void anUnregisteredAnchorNeverFallsBackToAnotherSeat() {
        var seating = new LogicalSeating(List.of(A, B, C));
        var alive = Set.of(A, B, C, OUTSIDER);
        assertEquals(List.of(), seating.neighbors(OUTSIDER, alive));
        assertEquals(List.of(), seating.trio(OUTSIDER, alive));
        assertTrue(seating.firstLeft(OUTSIDER, alive).isEmpty());
        assertEquals(List.of(C, B), seating.neighbors(A, alive));
        assertEquals(List.of(C, A, B), seating.trio(A, alive));
    }

    @Test
    void aDeadCenterHasNoTrioButItsSeatStillLocatesLivingNeighbors() {
        var seating = new LogicalSeating(List.of(A, B, C, D));
        assertEquals(List.of(A, C), seating.neighbors(B, Set.of(A, C, D)));
        assertEquals(List.of(), seating.trio(B, Set.of(A, C, D)));
        assertEquals(List.of(), seating.neighbors(B, Set.of()));
    }

    @Test
    void theKnightSelectsOnlyTheFirstResponsiblePlayerToTheLeft() {
        var seating = new LogicalSeating(List.of(A, B, C, D, E));
        assertEquals(B, seating.firstLeft(C, Set.of(B, D)).orElseThrow());
        assertEquals(E, seating.firstLeft(C, Set.of(D, E)).orElseThrow());
        assertEquals(E, seating.firstLeft(A, Set.of(B, E)).orElseThrow());
        assertEquals(D, seating.firstLeft(C, Set.of(D)).orElseThrow());
        assertTrue(seating.firstLeft(C, Set.of(C, OUTSIDER)).isEmpty());
        assertTrue(seating.firstLeft(C, Set.of()).isEmpty());
    }

    @Test
    void candidateIterationOrderNeverChangesTheChosenSeat() {
        var seating = new LogicalSeating(List.of(A, B, C, D, E));
        var eligible = new LinkedHashSet<>(List.of(D, E, B));
        assertEquals(B, seating.firstLeft(C, eligible).orElseThrow());
        assertEquals(List.of(B, D), seating.neighbors(C, eligible));
        assertEquals(List.of(D, E, B), List.copyOf(eligible));
    }

    @Test
    void theCircleKeepsAnImmutableSnapshotOfRegistrationOrder() {
        var registration = new ArrayList<>(List.of(A, B, C));
        var seating = new LogicalSeating(registration);
        registration.clear();
        registration.addAll(List.of(C, B, A, D));
        assertEquals(List.of(C, B), seating.neighbors(A, Set.of(A, B, C, D)));
        assertEquals(List.of(C, A, B), seating.trio(A, Set.of(A, B, C, D)));
        assertEquals(C, seating.firstLeft(A, Set.of(C, D)).orElseThrow());
    }

    @Test
    void resultsAreImmutableSnapshotsAndDoNotRetainTheCallerSets() {
        var seating = new LogicalSeating(List.of(A, B, C, D));
        var alive = new HashSet<>(Set.of(A, B, C, D));
        var neighbors = seating.neighbors(B, alive);
        var trio = seating.trio(B, alive);
        assertThrows(UnsupportedOperationException.class, () -> neighbors.add(D));
        assertThrows(UnsupportedOperationException.class, () -> trio.remove(A));
        alive.remove(A);
        assertEquals(List.of(A, C), neighbors);
        assertEquals(List.of(A, B, C), trio);
        assertEquals(List.of(D, C), seating.neighbors(B, alive));
        assertEquals(List.of(D, B, C), seating.trio(B, alive));
    }

    @Test
    void allSmallCircleStatesStayDistinctAndBoundedByActualSurvivors() {
        var registered = List.of(A, B, C);
        for (int size = 0; size <= registered.size(); size++) {
            var circle = registered.subList(0, size);
            var seating = new LogicalSeating(circle);
            for (int mask = 0; mask < (1 << size); mask++) {
                var alive = new HashSet<UUID>();
                for (int index = 0; index < size; index++) {
                    if ((mask & (1 << index)) != 0) alive.add(circle.get(index));
                }
                for (UUID anchor : registered) {
                    var neighbors = seating.neighbors(anchor, alive);
                    var trio = seating.trio(anchor, alive);
                    assertEquals(neighbors.size(), new HashSet<>(neighbors).size());
                    assertFalse(neighbors.contains(anchor));
                    assertTrue(alive.containsAll(neighbors));
                    assertTrue(neighbors.size() <= 2);
                    assertEquals(trio.size(), new HashSet<>(trio).size());
                    assertTrue(alive.containsAll(trio));
                    assertTrue(trio.size() <= Math.min(3, alive.size()));
                    if (alive.contains(anchor)) assertTrue(trio.contains(anchor));
                    else assertTrue(trio.isEmpty());
                }
            }
        }
    }

    @Test
    void nullQueriesAreRejectedExplicitly() {
        var seating = new LogicalSeating(List.of(A));
        assertThrows(NullPointerException.class, () -> seating.neighbors(null, Set.of(A)));
        assertThrows(NullPointerException.class, () -> seating.neighbors(A, null));
        assertThrows(NullPointerException.class, () -> seating.trio(null, Set.of(A)));
        assertThrows(NullPointerException.class, () -> seating.trio(A, null));
        assertThrows(NullPointerException.class, () -> seating.firstLeft(null, Set.of(A)));
        assertThrows(NullPointerException.class, () -> seating.firstLeft(A, null));
    }
}
