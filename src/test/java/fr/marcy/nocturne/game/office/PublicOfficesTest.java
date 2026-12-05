package fr.marcy.nocturne.game.office;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PublicOfficesTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);
    private static final UUID UNKNOWN = new UUID(0, 99);

    private PublicOffices offices() {
        var offices = new PublicOffices(RuleProfile.THIERCELIEUX, true, List.of(A, B, C, D));
        offices.startDay(0);
        assertTrue(offices.recordCaptain(A));
        return offices;
    }

    @Test
    void theFunctionIsOptInAndCannotBeEnabledInClassic() {
        assertThrows(IllegalArgumentException.class,
            () -> new PublicOffices(RuleProfile.CLASSIC, true, List.of(A, B)));
        for (RuleProfile profile : RuleProfile.values()) {
            var disabled = new PublicOffices(profile, false, List.of(A, B));
            disabled.startDay(0);
            assertTrue(disabled.recordCaptain(A));
            assertFalse(disabled.canAppointTownCrier(A));
            assertFalse(disabled.appointTownCrier(A, B));
            assertFalse(disabled.mayAnnounceEvent(B));
            assertTrue(disabled.townCrier().isEmpty());
        }
    }

    @Test
    void onlyTheCurrentLivingCaptainMayAppointAnotherKnownLivingPerson() {
        var offices = offices();
        assertFalse(offices.appointTownCrier(B, C));
        assertFalse(offices.appointTownCrier(UNKNOWN, B));
        assertFalse(offices.appointTownCrier(null, B));
        assertFalse(offices.appointTownCrier(A, null));
        assertFalse(offices.appointTownCrier(A, A));
        assertFalse(offices.appointTownCrier(A, UNKNOWN));
        assertTrue(offices.recordDeath(D));
        assertFalse(offices.appointTownCrier(A, D));
        assertEquals(List.of(B, C), offices.eligibleTownCriers(A));
        assertTrue(offices.eligibleTownCriers(B).isEmpty());
        assertTrue(offices.appointTownCrier(A, B));
        assertEquals(Optional.of(A), offices.captain());
        assertEquals(Optional.of(B), offices.townCrier());
        assertFalse(offices.appointTownCrier(A, B));
        assertFalse(offices.appointTownCrier(A, C));
        assertEquals(Optional.of(B), offices.townCrier());
    }

    @Test
    @DisplayName("INT-039 — nomination au jour 0, événement dès le lendemain puis remplacement avant vote")
    void ordinaryReplacementWaitsForAnActualEventOnAFollowingMorningAndClosesAtTheVote() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertFalse(offices.recordEventAnnouncement(B));
        offices.closeForVillageVote();
        assertFalse(offices.appointTownCrier(A, C));
        offices.startDay(1);
        assertTrue(offices.mayAnnounceEvent(B));
        assertFalse(offices.recordEventAnnouncement(A));
        assertFalse(offices.recordEventAnnouncement(UNKNOWN));
        assertFalse(offices.appointTownCrier(A, C));
        assertTrue(offices.recordEventAnnouncement(B));
        assertFalse(offices.recordEventAnnouncement(B));
        assertTrue(offices.appointTownCrier(A, C));
        assertFalse(offices.mayAnnounceEvent(C));
        assertFalse(offices.appointTownCrier(A, D), "Une annonce ne permet qu'un remplacement");
        assertTrue(offices.eligibleTownCriers(A).isEmpty());
        assertFalse(offices.appointTownCrier(B, D));
        offices.closeForVillageVote();
        assertFalse(offices.appointTownCrier(A, D));
        assertEquals(Optional.of(C), offices.townCrier());
        assertThrows(IllegalArgumentException.class, () -> offices.startDay(1));
        offices.startDay(2);
        assertFalse(offices.appointTownCrier(A, D));
        assertTrue(offices.mayAnnounceEvent(C));
    }

    @Test
    void aNewCaptainMayKeepTheCurrentGuardWithoutAnEventAndLaterNeedsAnAnnouncement() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertTrue(offices.recordCaptain(C));
        assertFalse(offices.retainTownCrier(A));
        assertFalse(offices.appointTownCrier(A, D));
        assertTrue(offices.retainTownCrier(C));
        assertEquals(Optional.of(B), offices.townCrier());
        assertFalse(offices.appointTownCrier(C, D));
        assertFalse(offices.recordCaptain(C), "Répéter l'élection ne renouvelle pas la possibilité");
        assertFalse(offices.appointTownCrier(C, D));
        offices.startDay(1);
        assertTrue(offices.recordEventAnnouncement(B));
        assertTrue(offices.appointTownCrier(C, D));
    }

    @Test
    void aNewCaptainMayReplaceTheCurrentGuardWithoutAnEventAndInvalidTargetsKeepThatChoice() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertTrue(offices.recordCaptain(C));
        assertFalse(offices.appointTownCrier(C, C));
        assertFalse(offices.appointTownCrier(C, UNKNOWN));
        assertEquals(Optional.of(B), offices.townCrier());
        assertTrue(offices.appointTownCrier(C, D));
        assertEquals(Optional.of(D), offices.townCrier());
        assertFalse(offices.appointTownCrier(C, B));
    }

    @Test
    void anElectedGuardImmediatelyVacatesTheIncompatibleFunctionAndAppointsAnotherPerson() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertTrue(offices.recordCaptain(B));
        assertEquals(Optional.of(B), offices.captain());
        assertTrue(offices.townCrier().isEmpty());
        assertFalse(offices.appointTownCrier(B, B));
        assertEquals(List.of(A, C, D), offices.eligibleTownCriers(B));
        assertTrue(offices.appointTownCrier(B, D));
        assertEquals(Optional.of(D), offices.townCrier());
    }

    @Test
    void aDeadGuardIsReplacedByTheCurrentCaptainWithoutWaitingForAnEvent() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertTrue(offices.recordDeath(B));
        assertFalse(offices.recordDeath(B));
        assertFalse(offices.recordDeath(UNKNOWN));
        assertTrue(offices.townCrier().isEmpty());
        assertFalse(offices.recordEventAnnouncement(B));
        assertFalse(offices.appointTownCrier(A, B));
        assertTrue(offices.appointTownCrier(A, C));
    }

    @Test
    void aNightDeathKeepsAppointmentsClosedUntilTheNextMorning() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        offices.closeForVillageVote();
        assertTrue(offices.recordDeath(B));
        assertFalse(offices.appointTownCrier(A, C));
        offices.startDay(1);
        assertTrue(offices.appointTownCrier(A, C));
    }

    @Test
    void aDeadCaptainLeavesTheGuardInOfficeAndTheLivingSuccessorChoosesDuringDaylight() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        offices.closeForVillageVote();
        assertTrue(offices.recordDeath(A));
        assertTrue(offices.captain().isEmpty());
        assertEquals(Optional.of(B), offices.townCrier());
        assertFalse(offices.recordCaptain(A));
        assertFalse(offices.recordCaptain(UNKNOWN));
        assertTrue(offices.recordCaptain(C));
        assertFalse(offices.appointTownCrier(C, D));
        offices.startDay(1);
        assertTrue(offices.appointTownCrier(C, D));
        assertFalse(offices.appointTownCrier(A, B));
    }

    @Test
    @DisplayName("Le retrait du Capitaine ne retire pas la fonction indépendante du Garde")
    void captainRetirementPreservesTheSeparateGuardAndLeavesSuccessionToTheEngine() {
        var offices = offices();
        assertTrue(offices.appointTownCrier(A, B));
        assertFalse(offices.retireCaptain(B));
        assertEquals(Optional.of(B), offices.townCrier());
        assertTrue(offices.retireCaptain(A));
        assertTrue(offices.captain().isEmpty());
        assertEquals(Optional.of(B), offices.townCrier());
        assertFalse(offices.appointTownCrier(A, C));
        assertTrue(offices.recordCaptain(C));
        assertTrue(offices.retainTownCrier(C));
        assertEquals(Optional.of(B), offices.townCrier());
    }

    @Test
    void anOpeningOrRestrictedDayWithoutACaptainCannotInventAnAppointment() {
        var offices = new PublicOffices(RuleProfile.THIERCELIEUX, true, List.of(A, B));
        offices.startDay(0);
        assertFalse(offices.appointTownCrier(A, B));
        assertTrue(offices.eligibleTownCriers(A).isEmpty());
        assertFalse(offices.retainTownCrier(A));
        assertFalse(offices.recordCaptain(null));
        assertFalse(offices.retireCaptain(null));
        assertFalse(offices.recordDeath(null));
        offices.closeForVillageVote();
        offices.startDay(1);
        assertTrue(offices.recordCaptain(A));
        assertTrue(offices.appointTownCrier(A, B));
    }

    @Test
    void participantsAndCandidateSnapshotsCannotBeMutatedOutsideTheModel() {
        var participants = new ArrayList<>(List.of(A, B, C));
        var offices = new PublicOffices(RuleProfile.THIERCELIEUX, true, participants);
        participants.clear();
        offices.startDay(0);
        assertTrue(offices.recordCaptain(A));
        List<UUID> candidates = offices.eligibleTownCriers(A);
        assertThrows(UnsupportedOperationException.class, candidates::clear);
        assertTrue(offices.recordDeath(B));
        assertEquals(List.of(B, C), candidates);
        assertEquals(List.of(C), offices.eligibleTownCriers(A));
    }

    @Test
    void malformedInitialDataOrRewoundDaysAreRejected() {
        assertThrows(NullPointerException.class,
            () -> new PublicOffices(null, false, List.of(A)));
        assertThrows(NullPointerException.class,
            () -> new PublicOffices(RuleProfile.THIERCELIEUX, true, null));
        assertThrows(NullPointerException.class,
            () -> new PublicOffices(RuleProfile.THIERCELIEUX, true, Arrays.asList(A, null)));
        assertThrows(IllegalArgumentException.class,
            () -> new PublicOffices(RuleProfile.THIERCELIEUX, true, List.of(A, A)));
        var offices = offices();
        assertThrows(IllegalArgumentException.class, () -> offices.startDay(-1));
        assertThrows(IllegalArgumentException.class, () -> offices.startDay(0));
    }
}
