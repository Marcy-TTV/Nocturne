package fr.marcy.nocturne.game.village;

import fr.marcy.nocturne.game.village.VillageActions.ActionResult;
import fr.marcy.nocturne.game.village.VillageActions.DeathIntent;
import fr.marcy.nocturne.game.village.VillageActions.DeathReason;
import fr.marcy.nocturne.game.village.VillageActions.PackPredationSnapshot;
import fr.marcy.nocturne.game.village.VillageActions.PyromaniacPower;
import fr.marcy.nocturne.game.village.VillageActions.Status;
import fr.marcy.nocturne.game.village.VillageActions.Window;
import fr.marcy.nocturne.game.village.VillageActions.WolfJudgment;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static fr.marcy.nocturne.game.village.VillageBuilding.*;
import static fr.marcy.nocturne.game.village.VillageHousing.InitialPlace.*;
import static org.junit.jupiter.api.Assertions.*;

class VillageActionsTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);
    private static final UUID E = new UUID(0, 5);
    private static final UUID F = new UUID(0, 6);
    private static final UUID V1 = new UUID(0, 21);
    private static final UUID V2 = new UUID(0, 22);
    private static final UUID OUTSIDER = new UUID(0, 99);

    @Test
    void windowsHaveExplicitOpenAndCloseTransitions() {
        var fixture = fixture(Map.of(FARM_1, A));
        assertEquals(Window.CLOSED, fixture.actions.window());
        assertFalse(fixture.actions.closeWindow());
        assertTrue(fixture.actions.openDay());
        assertFalse(fixture.actions.openDay());
        assertEquals(Window.DAY, fixture.actions.window());
        assertTrue(fixture.actions.closeWindow());
        assertEquals(Window.CLOSED, fixture.actions.window());
    }

    @Test
    void aVerdictRequiresADayAndALivingRegisteredCondemnedPerson() {
        var fixture = fixture(Map.of(FARM_1, A));
        assertFalse(fixture.actions.openVerdictAfterVote(A));
        fixture.actions.openDay();
        assertFalse(fixture.actions.openVerdictAfterVote(OUTSIDER));
        fixture.housing.releaseOnDeath(A);
        assertFalse(fixture.actions.openVerdictAfterVote(A));
        assertEquals(Window.DAY, fixture.actions.window());
    }

    @Test
    void anUnresolvedVerdictCannotBeSilentlyClosedOrOverwritten() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        fixture.actions.openDay();
        assertTrue(fixture.actions.openVerdictAfterVote(A));
        assertFalse(fixture.actions.closeWindow());
        assertFalse(fixture.actions.openVerdictAfterVote(B));
        assertFalse(fixture.actions.openDay());
        assertEquals(A, fixture.actions.finishVerdictBeforeReveal().orElseThrow().condemned());
        assertEquals(Window.DAY, fixture.actions.window());
    }

    @Test
    void confessionOutsideTheDayConsumesNothing() {
        var fixture = fixture(Map.of(CONFESSOR, C, FARM_1, A));
        assertStatus(Status.WRONG_WINDOW, fixture.actions.confess(C, A));
        assertTrue(fixture.housing.singleUsePowerAvailable(CONFESSOR));
    }

    @Test
    void confessionReturnsOnlyItsPrivateViewerAndLivingTargetIncludingVagabonds() {
        var fixture = fixture(Map.of(CONFESSOR, C), V1);
        fixture.actions.openDay();
        var confession = fixture.actions.confess(C, V1).intent().orElseThrow();
        assertEquals(C, confession.viewer());
        assertEquals(V1, confession.target());
        assertTrue(fixture.housing.isVagabond(V1));
        assertFalse(fixture.housing.singleUsePowerAvailable(CONFESSOR));
    }

    @Test
    void confessionIsStillAvailableAfterTheVoteBeforeRevelation() {
        var fixture = fixture(Map.of(CONFESSOR, C, FARM_1, A));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        assertTrue(fixture.actions.confess(C, A).accepted());
        assertEquals(Window.VERDICT_BEFORE_REVEAL, fixture.actions.window());
        assertTrue(fixture.housing.isHoused(A));
    }

    @Test
    void confessionRevalidatesActorAndTargetWithoutSpendingACharge() {
        var fixture = fixture(Map.of(CONFESSOR, C, FARM_1, A, FARM_2, B), V1);
        fixture.actions.openDay();
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.confess(A, B));
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.confess(V1, B));
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.confess(C, OUTSIDER));
        fixture.housing.releaseOnDeath(B);
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.confess(C, B));
        assertTrue(fixture.housing.singleUsePowerAvailable(CONFESSOR));
        fixture.housing.releaseOnDeath(C);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.confess(C, A));
    }

    @Test
    void aBurnedProfessionCannotUseItsPower() {
        var fixture = fixture(Map.of(CONFESSOR, C, FARM_1, A));
        fixture.actions.openDay();
        fixture.housing.burn(CONFESSOR);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.confess(C, A));
        assertTrue(fixture.housing.isVagabond(C));
    }

    @Test
    void confessionCannotBeRepeatedWithoutAnExplicitBuildingRecharge() {
        var fixture = fixture(Map.of(CONFESSOR, C, BONESETTER, E, FARM_1, A));
        fixture.actions.openDay();
        assertTrue(fixture.actions.confess(C, A).accepted());
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.confess(C, A));
        assertTrue(fixture.housing.restoreBuildingPower(E, CONFESSOR));
        assertTrue(fixture.actions.confess(C, A).accepted());
        assertFalse(fixture.housing.restoreBuildingPower(E, CONFESSOR));
    }

    @Test
    void shavingAWolfProducesOnlyTheTargetsDeathIntent() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A));
        fixture.actions.openDay();
        var intent = fixture.actions.shave(B, A, WolfJudgment.WOLF).intent().orElseThrow();
        assertEquals(List.of(new DeathIntent(A, DeathReason.BARBER_EXECUTION)), intent.deaths());
        assertEquals(B, intent.barber());
        assertEquals(A, intent.target());
        assertTrue(fixture.housing.isHoused(A));
        assertTrue(fixture.housing.isHoused(B));
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.shave(B, A, WolfJudgment.WOLF));
    }

    @Test
    void shavingANonWolfAlsoProducesTheBarbersBacklashIntent() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A));
        fixture.actions.openDay();
        var deaths = fixture.actions.shave(B, A, WolfJudgment.NOT_WOLF).intent().orElseThrow().deaths();
        assertEquals(List.of(new DeathIntent(A, DeathReason.BARBER_EXECUTION),
            new DeathIntent(B, DeathReason.BARBER_BACKLASH)), deaths);
        assertThrows(UnsupportedOperationException.class, () -> deaths.clear());
        assertTrue(fixture.housing.isHoused(A));
        assertTrue(fixture.housing.isHoused(B));
    }

    @Test
    void anUnresolvedTransformationJudgmentDoesNotGuessOrConsumeTheBarber() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A));
        fixture.actions.openDay();
        assertStatus(Status.TARGET_FACTS_UNRESOLVED, fixture.actions.shave(B, A, WolfJudgment.UNRESOLVED));
        assertTrue(fixture.housing.singleUsePowerAvailable(BARBER));
        assertTrue(fixture.actions.shave(B, A, WolfJudgment.WOLF).accepted());
    }

    @Test
    void theBarberRejectsVagabondDeadAndUnknownTargetsWithoutSpending() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A), V1);
        fixture.actions.openDay();
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.shave(B, V1, WolfJudgment.WOLF));
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.shave(B, OUTSIDER, WolfJudgment.WOLF));
        fixture.housing.releaseOnDeath(A);
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.shave(B, A, WolfJudgment.WOLF));
        assertTrue(fixture.housing.singleUsePowerAvailable(BARBER));
    }

    @Test
    void theBarberRequiresItsLivingProfessionAndADaytimeWindow() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A));
        assertStatus(Status.WRONG_WINDOW, fixture.actions.shave(B, A, WolfJudgment.WOLF));
        fixture.actions.openDay();
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.shave(A, B, WolfJudgment.WOLF));
        fixture.housing.releaseOnDeath(B);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.shave(B, A, WolfJudgment.WOLF));
    }

    @Test
    void theBarberCanActInTheExplicitPreRevealVerdictWindow() {
        var fixture = fixture(Map.of(BARBER, B, FARM_1, A));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        assertTrue(fixture.actions.shave(B, A, WolfJudgment.WOLF).accepted());
        assertEquals(Window.VERDICT_BEFORE_REVEAL, fixture.actions.window());
    }

    @Test
    void aPardonOutsideTheVerdictWindowConsumesNothing() {
        var fixture = fixture(Map.of(CASTELLAN, C, FARM_1, A));
        fixture.actions.openDay();
        assertStatus(Status.WRONG_WINDOW, fixture.actions.requestPardon(A));
        assertStatus(Status.WRONG_WINDOW, fixture.actions.pardon(C));
        assertTrue(fixture.housing.singleUsePowerAvailable(CASTELLAN));
    }

    @Test
    void onlyTheCondemnedLivingPersonCanRequestAPardon() {
        var fixture = fixture(Map.of(CASTELLAN, C, FARM_1, A, FARM_2, B));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.requestPardon(B));
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.requestPardon(OUTSIDER));
        fixture.housing.releaseOnDeath(A);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.requestPardon(A));
        assertTrue(fixture.housing.singleUsePowerAvailable(CASTELLAN));
    }

    @Test
    void theCastellanRequiresARequestBeforeSpendingThePardon() {
        var fixture = fixture(Map.of(CASTELLAN, C, FARM_1, A));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        assertStatus(Status.PARDON_NOT_REQUESTED, fixture.actions.pardon(C));
        assertTrue(fixture.housing.singleUsePowerAvailable(CASTELLAN));
        assertEquals(A, fixture.actions.requestPardon(A).intent().orElseThrow().condemned());
        assertStatus(Status.PARDON_ALREADY_REQUESTED, fixture.actions.requestPardon(A));
        var pardon = fixture.actions.pardon(C).intent().orElseThrow();
        assertEquals(C, pardon.castellan());
        assertEquals(A, pardon.condemned());
        assertStatus(Status.PARDON_ALREADY_GRANTED, fixture.actions.pardon(C));
        assertStatus(Status.PARDON_ALREADY_GRANTED, fixture.actions.requestPardon(A));
    }

    @Test
    void theCastellanCanRequestAndGrantTheirOwnPardon() {
        var fixture = fixture(Map.of(CASTELLAN, C));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(C);
        assertTrue(fixture.actions.requestPardon(C).accepted());
        assertTrue(fixture.actions.pardon(C).accepted());
        assertFalse(fixture.housing.singleUsePowerAvailable(CASTELLAN));
        assertTrue(fixture.housing.isHoused(C));
        var resolution = fixture.actions.finishVerdictBeforeReveal().orElseThrow();
        assertEquals(C, resolution.condemned());
        assertTrue(resolution.pardoned());
        assertEquals(Window.DAY, fixture.actions.window());
    }

    @Test
    void pardonRevalidatesBothTheCastellanAndTheCondemned() {
        var fixture = fixture(Map.of(CASTELLAN, C, FARM_1, A, FARM_2, B));
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        fixture.actions.requestPardon(A);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.pardon(B));
        fixture.housing.releaseOnDeath(A);
        assertStatus(Status.INELIGIBLE_TARGET, fixture.actions.pardon(C));
        assertTrue(fixture.housing.singleUsePowerAvailable(CASTELLAN));
        fixture.housing.releaseOnDeath(C);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.pardon(C));
    }

    @Test
    void aSpentCastellanCannotGrantAnotherPardon() {
        var fixture = fixture(Map.of(CASTELLAN, C, FARM_1, A));
        fixture.housing.consumeBuildingPower(C);
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        fixture.actions.requestPardon(A);
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.pardon(C));
        assertFalse(fixture.actions.finishVerdictBeforeReveal().orElseThrow().pardoned());
    }

    @Test
    void anUnpardonedVerdictReturnsItsDispositionWithoutKillingOrRevealing() {
        var fixture = fixture(Map.of(FARM_1, A));
        assertTrue(fixture.actions.finishVerdictBeforeReveal().isEmpty());
        fixture.actions.openDay();
        fixture.actions.openVerdictAfterVote(A);
        var resolution = fixture.actions.finishVerdictBeforeReveal().orElseThrow();
        assertEquals(A, resolution.condemned());
        assertFalse(resolution.pardoned());
        assertTrue(fixture.housing.isHoused(A));
        assertTrue(fixture.actions.finishVerdictBeforeReveal().isEmpty());
    }

    @Test
    void theBakerRequiresTheClosedCheckpointAndAPositiveNight() {
        var fixture = fixture(Map.of(BAKER, B));
        assertStatus(Status.INVALID_NIGHT, fixture.actions.openBakerObservationAfterWolvesSleep(0));
        assertStatus(Status.INVALID_NIGHT, fixture.actions.openBakerObservationAfterWolvesSleep(-1));
        fixture.actions.openDay();
        assertStatus(Status.WRONG_WINDOW, fixture.actions.openBakerObservationAfterWolvesSleep(1));
        assertTrue(fixture.actions.activeBakerObserver().isEmpty());
    }

    @Test
    void theBakerObservationContainsOnlyTheObserverAndNight() {
        var fixture = fixture(Map.of(BAKER, B, FARM_1, A));
        var observation = fixture.actions.openBakerObservationAfterWolvesSleep(1).intent().orElseThrow();
        assertEquals(B, observation.observer());
        assertEquals(1, observation.night());
        assertEquals(Optional.of(B), fixture.actions.activeBakerObserver());
        assertEquals(Window.BAKER_OBSERVATION, fixture.actions.window());
        assertEquals(2, observation.getClass().getRecordComponents().length);
        fixture.actions.closeWindow();
        assertTrue(fixture.actions.activeBakerObserver().isEmpty());
    }

    @Test
    void theBakerCanObserveOnlyOncePerNight() {
        var fixture = fixture(Map.of(BAKER, B));
        assertTrue(fixture.actions.openBakerObservationAfterWolvesSleep(2).accepted());
        fixture.actions.closeWindow();
        assertStatus(Status.OBSERVATION_ALREADY_USED, fixture.actions.openBakerObservationAfterWolvesSleep(2));
        assertStatus(Status.OBSERVATION_ALREADY_USED, fixture.actions.openBakerObservationAfterWolvesSleep(1));
        assertTrue(fixture.actions.openBakerObservationAfterWolvesSleep(3).accepted());
    }

    @Test
    void aDeadVacantOrBurnedBakeryProducesNoObservation() {
        var vacant = fixture(Map.of());
        assertStatus(Status.INELIGIBLE_ACTOR, vacant.actions.openBakerObservationAfterWolvesSleep(1));
        var dead = fixture(Map.of(BAKER, B));
        dead.housing.releaseOnDeath(B);
        assertStatus(Status.INELIGIBLE_ACTOR, dead.actions.openBakerObservationAfterWolvesSleep(1));
        var burned = fixture(Map.of(BAKER, B));
        burned.housing.burn(BAKER);
        assertStatus(Status.INELIGIBLE_ACTOR, burned.actions.openBakerObservationAfterWolvesSleep(1));
    }

    @Test
    void theActiveBakerObserverIsRevalidatedIfTheirProfessionDisappears() {
        var fixture = fixture(Map.of(BAKER, B));
        fixture.actions.openBakerObservationAfterWolvesSleep(1);
        fixture.housing.burn(BAKER);
        assertTrue(fixture.actions.activeBakerObserver().isEmpty());
        assertTrue(fixture.actions.closeWindow());
    }

    @Test
    void anUnavailableBakerDoesNotConsumeTheNightsObservationForANewResident() {
        var fixture = fixture(Map.of(BAILIFF, F), V1);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.openBakerObservationAfterWolvesSleep(1));
        var offer = fixture.housing.offerBuilding(F, V1, BAKER).orElseThrow();
        assertEquals(VillageHousing.HousingResponse.ACCEPTED, fixture.housing.respondToOffer(offer, true));
        assertEquals(V1, fixture.actions.openBakerObservationAfterWolvesSleep(1).intent().orElseThrow().observer());
    }

    @Test
    void thePyromaniacRequiresAClosedWindowALivingActorAndAPositiveNight() {
        var fixture = fixture(Map.of(FARM_1, A));
        var power = new PyromaniacPower();
        assertStatus(Status.INVALID_NIGHT, fixture.actions.openPyromaniacWindow(A, 0, power));
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.openPyromaniacWindow(OUTSIDER, 1, power));
        fixture.actions.openDay();
        assertStatus(Status.WRONG_WINDOW, fixture.actions.openPyromaniacWindow(A, 1, power));
        assertTrue(power.available());
        fixture.actions.closeWindow();
        fixture.housing.releaseOnDeath(A);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.openPyromaniacWindow(A, 1, power));
    }

    @Test
    void aSpentPyromaniacCardCannotOpenAnActionWindow() {
        var fixture = fixture(Map.of(FARM_1, A));
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.openPyromaniacWindow(A, 1, new PyromaniacPower(false)));
        assertEquals(Window.CLOSED, fixture.actions.window());
        assertFalse(fixture.housing.publicBuildings().getFirst().destroyed());
    }

    @Test
    void passingThePyromaniacWindowPreservesTheSameTransferableCardPower() {
        var fixture = fixture(Map.of(FARM_1, A), V1);
        var power = new PyromaniacPower();
        assertTrue(fixture.actions.openPyromaniacWindow(A, 1, power).accepted());
        assertTrue(fixture.actions.closeWindow());
        assertTrue(power.available());
        var turn = fixture.actions.openPyromaniacWindow(V1, 2, power).intent().orElseThrow();
        assertEquals(V1, turn.actor());
        assertEquals(2, turn.night());
    }

    @Test
    void fireRevalidatesTheActiveActorBeforeChangingHousingOrCharge() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        var power = new PyromaniacPower();
        assertStatus(Status.WRONG_WINDOW, fixture.actions.ignite(A, FARM_2, PackPredationSnapshot.none()));
        fixture.actions.openPyromaniacWindow(A, 1, power);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.ignite(B, FARM_2, PackPredationSnapshot.none()));
        fixture.housing.releaseOnDeath(A);
        assertStatus(Status.INELIGIBLE_ACTOR, fixture.actions.ignite(A, FARM_2, PackPredationSnapshot.none()));
        assertEquals(Optional.of(B), fixture.housing.occupantOf(FARM_2));
        assertTrue(power.available());
    }

    @Test
    void anAlreadyDestroyedBuildingDoesNotConsumeThePowerOrCloseTheWindow() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        var power = new PyromaniacPower();
        fixture.housing.burn(FARM_2);
        fixture.actions.openPyromaniacWindow(A, 1, power);
        assertStatus(Status.BUILDING_DESTROYED, fixture.actions.ignite(A, FARM_2, PackPredationSnapshot.none()));
        assertTrue(power.available());
        assertEquals(Window.PYROMANIAC, fixture.actions.window());
        assertTrue(fixture.actions.ignite(A, FARM_3, PackPredationSnapshot.none()).accepted());
    }

    @Test
    void acceptedFireChangesOnlyLogicalHousingAndConsumesTheSingleCardPower() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        List<UUID> circle = fixture.housing.logicalOrder();
        var power = new PyromaniacPower();
        fixture.actions.openPyromaniacWindow(A, 1, power);
        var fire = fixture.actions.ignite(A, FARM_2, PackPredationSnapshot.none()).intent().orElseThrow();
        assertEquals(A, fire.actor());
        assertEquals(FARM_2, fire.building());
        assertEquals(Optional.of(B), fire.displacedResident());
        assertTrue(fire.canceledCollectivePredationVictim().isEmpty());
        assertTrue(fire.retaliation().isEmpty());
        assertTrue(fixture.housing.isVagabond(B));
        assertEquals(circle, fixture.housing.logicalOrder());
        assertFalse(power.available());
        assertEquals(Window.CLOSED, fixture.actions.window());
    }

    @Test
    void effectiveCollectivePredationIsCanceledAndTheFirstResponsibleWolfToTheRightIsIntended() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, FARM_3, C, FARM_4, D));
        fixture.actions.openPyromaniacWindow(D, 1, new PyromaniacPower());
        var snapshot = new PackPredationSnapshot(Set.of(A), Set.of(C, B));
        var fire = fixture.actions.ignite(D, FARM_1, snapshot).intent().orElseThrow();
        assertEquals(Optional.of(A), fire.canceledCollectivePredationVictim());
        assertEquals(Optional.of(new DeathIntent(B, DeathReason.PYROMANIAC_RETALIATION)), fire.retaliation());
        assertTrue(fixture.housing.isVagabond(A));
        assertTrue(fixture.housing.isHoused(B));
    }

    @Test
    void responsibleWolvesAloneCannotCreatePredationOrRetaliation() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, FARM_3, C));
        fixture.actions.openPyromaniacWindow(C, 1, new PyromaniacPower());
        var fire = fixture.actions.ignite(C, FARM_1, new PackPredationSnapshot(Set.of(), Set.of(B)))
            .intent().orElseThrow();
        assertTrue(fire.canceledCollectivePredationVictim().isEmpty());
        assertTrue(fire.retaliation().isEmpty());
    }

    @Test
    void burningAnotherBuildingDoesNotCancelADifferentVictimsPredation() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, FARM_3, C));
        fixture.actions.openPyromaniacWindow(C, 1, new PyromaniacPower());
        var fire = fixture.actions.ignite(C, FARM_2, new PackPredationSnapshot(Set.of(A), Set.of(B)))
            .intent().orElseThrow();
        assertEquals(Optional.of(B), fire.displacedResident());
        assertTrue(fire.canceledCollectivePredationVictim().isEmpty());
        assertTrue(fire.retaliation().isEmpty());
        assertTrue(fixture.housing.isHoused(A));
    }

    @Test
    void retaliationWrapsAroundAndSkipsDeadResponsibleWolves() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, FARM_6, F), V1);
        fixture.housing.releaseOnDeath(A);
        fixture.actions.openPyromaniacWindow(V1, 1, new PyromaniacPower());
        var fire = fixture.actions.ignite(V1, FARM_6, new PackPredationSnapshot(Set.of(F), Set.of(A, B)))
            .intent().orElseThrow();
        assertEquals(Optional.of(new DeathIntent(B, DeathReason.PYROMANIAC_RETALIATION)), fire.retaliation());
    }

    @Test
    void retaliationUsesTheUpdatedLogicalCircleAfterLawfulRelocation() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, BAILIFF, F), V1);
        assertEquals(Optional.of(F), fixture.housing.firstLivingToRight(B, Set.of(F, V1)));
        var offer = fixture.housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertEquals(VillageHousing.HousingResponse.ACCEPTED, fixture.housing.respondToOffer(offer, true));
        fixture.actions.openPyromaniacWindow(A, 1, new PyromaniacPower());
        var fire = fixture.actions.ignite(A, FARM_2, new PackPredationSnapshot(Set.of(B), Set.of(F, V1)))
            .intent().orElseThrow();
        assertEquals(Optional.of(new DeathIntent(V1, DeathReason.PYROMANIAC_RETALIATION)), fire.retaliation());
    }

    @Test
    void aSavedVictimWithNoRemainingResponsibleWolfProducesNoInventedRetaliation() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        fixture.actions.openPyromaniacWindow(B, 1, new PyromaniacPower());
        var fire = fixture.actions.ignite(B, FARM_1, new PackPredationSnapshot(Set.of(A), Set.of(OUTSIDER)))
            .intent().orElseThrow();
        assertEquals(Optional.of(A), fire.canceledCollectivePredationVictim());
        assertTrue(fire.retaliation().isEmpty());
    }

    @Test
    void predationSnapshotsDefensivelyCopyTheirSets() {
        var victims = new HashSet<>(Set.of(A));
        var wolves = new HashSet<>(Set.of(B));
        var snapshot = new PackPredationSnapshot(victims, wolves);
        victims.clear();
        wolves.clear();
        assertEquals(Set.of(A), snapshot.effectiveVictims());
        assertEquals(Set.of(B), snapshot.responsibleWolves());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.effectiveVictims().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.responsibleWolves().clear());
    }

    @Test
    void aConsumedSecretPowerStaysConsumedWhenTheCardIsTransferred() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B));
        var power = new PyromaniacPower();
        fixture.actions.openPyromaniacWindow(A, 1, power);
        fixture.actions.ignite(A, FARM_3, PackPredationSnapshot.none());
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.openPyromaniacWindow(B, 2, power));
        assertFalse(power.available());
    }

    @Test
    void theBonesettersBuildingRechargeCannotRestoreTheSecretPyromaniacPower() {
        var fixture = fixture(Map.of(FARM_1, A, FARM_2, B, CONFESSOR, C, BONESETTER, E));
        var power = new PyromaniacPower();
        fixture.actions.openDay();
        fixture.actions.confess(C, B);
        fixture.actions.closeWindow();
        fixture.actions.openPyromaniacWindow(A, 1, power);
        fixture.actions.ignite(A, FARM_3, PackPredationSnapshot.none());
        assertTrue(fixture.housing.restoreBuildingPower(E, CONFESSOR));
        assertTrue(fixture.housing.singleUsePowerAvailable(CONFESSOR));
        assertFalse(power.available());
        assertStatus(Status.POWER_UNAVAILABLE, fixture.actions.openPyromaniacWindow(A, 2, power));
    }

    @Test
    void actionResultsCannotClaimAcceptanceWithoutAnIntentOrAttachAnIntentToARefusal() {
        assertThrows(IllegalArgumentException.class, () -> new ActionResult<>(Status.ACCEPTED, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new ActionResult<>(Status.WRONG_WINDOW, Optional.of(A)));
        assertThrows(NullPointerException.class, () -> new ActionResult<>(null, Optional.empty()));
        assertThrows(NullPointerException.class, () -> new ActionResult<>(Status.WRONG_WINDOW, null));
    }

    private static void assertStatus(Status expected, ActionResult<?> result) {
        assertEquals(expected, result.status());
        assertEquals(expected == Status.ACCEPTED, result.accepted());
        assertEquals(expected == Status.ACCEPTED, result.intent().isPresent());
    }

    private static Fixture fixture(Map<VillageBuilding, UUID> residents, UUID... vagabonds) {
        var places = new ArrayList<VillageHousing.InitialPlace>();
        for (VillageBuilding building : VillageBuilding.values()) {
            UUID resident = residents.get(building);
            places.add(resident == null ? vacant(building) : house(building, resident));
        }
        for (UUID vagabond : vagabonds) places.add(vagabond(vagabond));
        var housing = new VillageHousing(places);
        return new Fixture(housing, new VillageActions(housing));
    }

    private record Fixture(VillageHousing housing, VillageActions actions) { }
}
