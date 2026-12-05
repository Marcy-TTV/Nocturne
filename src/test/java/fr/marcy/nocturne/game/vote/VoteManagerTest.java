package fr.marcy.nocturne.game.vote;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoteManagerTest {
    private final UUID a = new UUID(0, 1), b = new UUID(0, 2), c = new UUID(0, 3);

    private VoteManager election() { return new VoteManager(List.of(a, b, c), List.of(a, b, c)); }

    @Test void oneEligibleVoterHasExactlyOneBallot() {
        var votes = election();
        assertTrue(votes.cast(a, b));
        assertEquals(b, votes.choice(a));
        assertEquals(1, votes.totals().get(b));
        assertEquals(List.of(b), votes.leaders());
    }

    @Test void selectingAnotherCandidateMovesTheVote() {
        var votes = election(); votes.cast(a, b);
        assertTrue(votes.cast(a, c));
        assertEquals(0, votes.totals().get(b));
        assertEquals(1, votes.totals().get(c));
        assertEquals(1, votes.ballots().size());
    }

    @Test void captainWeightChangesOnlyTheVoteTotalNotTheBallotCount() {
        var votes = election();
        votes.weight(a, 2);
        assertTrue(votes.cast(a, b));
        assertEquals(2, votes.totals().get(b));
        assertEquals(1, votes.ballots().size());
        assertThrows(IllegalArgumentException.class, () -> votes.weight(a, 3));
    }

    @Test void selectingTheSameCandidateAgainCancelsTheVote() {
        var votes = election(); votes.cast(a, b);
        assertTrue(votes.cast(a, b));
        assertNull(votes.choice(a));
        assertEquals(0, votes.totals().get(b));
        assertTrue(votes.leaders().isEmpty());
    }

    @Test void deadOrIneligibleVotersAndTargetsAreRejected() {
        var votes = new VoteManager(List.of(a), List.of(b));
        assertFalse(votes.cast(c, b));
        assertFalse(votes.cast(a, c));
        assertTrue(votes.ballots().isEmpty());
    }

    @Test void tiedLeadersAreReportedWithoutInventingAWinner() {
        var votes = election(); votes.cast(a, b); votes.cast(b, c);
        assertEquals(Set.of(b, c), Set.copyOf(votes.leaders()));
    }

    @Test void ravenAddsExactlyTwoVotesAndDoesNotCreateANormalBallot() {
        var votes = election(); votes.cast(a, b); votes.bonus(c, 2); votes.bonus(c, 2);
        assertEquals(2, votes.totals().get(c));
        assertEquals(1, votes.ballots().size());
        assertEquals(List.of(c), votes.leaders());
        votes.bonus(new UUID(1, 1), 10);
        assertEquals(3, votes.totals().size());
    }

    @Test void removalInvalidatesVotesForTheDeadPlayerAndTheirOwnVote() {
        var votes = election(); votes.cast(a, b); votes.cast(b, c); votes.bonus(b, 2);
        votes.remove(b);
        assertFalse(votes.voters().contains(b));
        assertFalse(votes.candidates().contains(b));
        assertNull(votes.choice(a));
        assertNull(votes.choice(b));
        assertFalse(votes.totals().containsKey(b));
        assertFalse(votes.cast(a, b));
        assertFalse(votes.cast(b, c));
    }

    @Test void abstentionsCompleteACollectiveTurnAndRemainReversible() {
        var votes = election(); votes.cast(a, b); votes.abstain(b);
        assertFalse(votes.complete());
        votes.abstain(c);
        assertTrue(votes.complete());
        votes.cast(c, a);
        assertTrue(votes.complete());
        votes.cast(c, a);
        assertFalse(votes.complete());
        assertFalse(votes.abstain(new UUID(1, 9)));
    }

    @Test void callersCannotMutateTheBallotStateThroughViews() {
        var votes = election(); votes.cast(a, b);
        assertThrows(UnsupportedOperationException.class, () -> votes.ballots().clear());
        assertThrows(UnsupportedOperationException.class, () -> votes.voters().clear());
        assertThrows(UnsupportedOperationException.class, () -> votes.candidates().clear());
        assertThrows(UnsupportedOperationException.class, () -> votes.totals().clear());
    }
}
