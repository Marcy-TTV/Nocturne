package fr.marcy.nocturne.game.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static fr.marcy.nocturne.game.village.VillageBuilding.*;
import static fr.marcy.nocturne.game.village.VillageHousing.HousingResponse.*;
import static fr.marcy.nocturne.game.village.VillageHousing.InitialPlace.*;
import static org.junit.jupiter.api.Assertions.*;

class VillageHousingTest {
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
    void fourteenBuildingsRepresentNineProfessionsIncludingSixFarms() {
        assertEquals(14, VillageBuilding.values().length);
        assertEquals(9, VillageProfession.values().length);
        assertEquals(6, Arrays.stream(VillageBuilding.values())
            .filter(building -> building.profession() == VillageProfession.FARMER).count());
        assertEquals(Set.of(VillageProfession.CONFESSOR, VillageProfession.BONESETTER,
                VillageProfession.BARBER, VillageProfession.CASTELLAN),
            Arrays.stream(VillageProfession.values()).filter(VillageProfession::hasSingleUsePower)
                .collect(java.util.stream.Collectors.toSet()));
        for (VillageBuilding building : VillageBuilding.values()) assertFalse(building.displayName().isBlank());
        for (VillageProfession profession : VillageProfession.values()) assertFalse(profession.displayName().isBlank());
    }

    @Test
    void initialCircleRequiresAllBuildingsExactlyOnceAndUniqueOccupants() {
        var missing = initialPlaces(Map.of(), List.of());
        missing.removeLast();
        assertThrows(IllegalArgumentException.class, () -> new VillageHousing(missing));

        var duplicateBuilding = initialPlaces(Map.of(), List.of());
        duplicateBuilding.add(vacant(FARM_1));
        assertThrows(IllegalArgumentException.class, () -> new VillageHousing(duplicateBuilding));

        var duplicatePlayer = initialPlaces(Map.of(FARM_1, A), List.of(A));
        assertThrows(IllegalArgumentException.class, () -> new VillageHousing(duplicatePlayer));
        assertThrows(NullPointerException.class, () -> new VillageHousing(null));
        assertThrows(NullPointerException.class, () -> new VillageHousing(Arrays.asList((VillageHousing.InitialPlace) null)));
        assertThrows(IllegalArgumentException.class,
            () -> new VillageHousing.InitialPlace(Optional.empty(), Optional.empty()));
        assertThrows(NullPointerException.class, () -> house(FARM_1, null));
        assertThrows(NullPointerException.class, () -> vacant(null));
        assertThrows(NullPointerException.class, () -> vagabond(null));
    }

    @Test
    void snapshotsPreserveExplicitPlaceOrderAndDoNotRetainTheInputList() {
        var initial = initialPlaces(Map.of(FARM_1, A, BAILIFF, B), List.of(V1));
        var first = initial.removeFirst();
        initial.add(first);
        var housing = new VillageHousing(initial);
        initial.clear();

        assertEquals(List.of(B, V1, A), housing.logicalOrder());
        assertEquals(FARM_2, housing.publicBuildings().getFirst().building());
        assertEquals(FARM_1, housing.publicBuildings().getLast().building());
        assertEquals(14, housing.publicBuildings().size());
        assertThrows(UnsupportedOperationException.class, () -> housing.publicBuildings().clear());
        assertThrows(UnsupportedOperationException.class, () -> housing.logicalOrder().add(OUTSIDER));

        var before = housing.publicBuildings();
        housing.releaseOnDeath(A);
        assertEquals(Optional.of(A), before.getLast().occupant());
        assertEquals(Optional.empty(), housing.publicBuildings().getLast().occupant());
    }

    @Test
    void vagabondIsOnlyTheStatusOfALivingRegisteredPersonWithoutAHome() {
        var housing = housing(Map.of(FARM_1, A), V1);
        assertTrue(housing.isHoused(A));
        assertEquals(Optional.of(FARM_1), housing.playerHome(A));
        assertEquals(Optional.of(VillageProfession.FARMER), housing.professionOf(A));
        assertFalse(housing.isVagabond(A));
        assertTrue(housing.isVagabond(V1));
        assertTrue(housing.playerHome(V1).isEmpty());
        assertTrue(housing.professionOf(V1).isEmpty());
        assertFalse(housing.isVagabond(OUTSIDER));
        assertFalse(housing.isHoused(OUTSIDER));
        housing.releaseOnDeath(V1);
        assertFalse(housing.isVagabond(V1));
    }

    @Test
    void deathVacatesTheHouseButPreservesItsLogicalAnchor() {
        var housing = housing(Map.of(FARM_1, A, FARM_2, B, BAILIFF, F), V1);
        List<UUID> before = housing.logicalOrder();
        assertTrue(housing.releaseOnDeath(A));
        assertFalse(housing.releaseOnDeath(A));
        assertFalse(housing.releaseOnDeath(OUTSIDER));
        assertEquals(before, housing.logicalOrder());
        assertTrue(housing.occupantOf(FARM_1).isEmpty());
        assertTrue(housing.professionOf(A).isEmpty());
        assertFalse(housing.professionAllowsVoting(A));
        assertEquals(List.of(V1, B), housing.logicalSeating().neighbors(A, Set.of(B, F, V1)));
        assertTrue(housing.offerBuilding(F, V1, FARM_1).isPresent());
    }

    @Test
    void preparingAndRefusingAnOfferNeverMovesTheApplicant() {
        var housing = housing(Map.of(BAILIFF, F), V1);
        List<UUID> circle = housing.logicalOrder();
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertTrue(housing.isVagabond(V1));
        assertTrue(housing.occupantOf(CONFESSOR).isEmpty());
        assertEquals(circle, housing.logicalOrder());
        assertEquals(DECLINED, housing.respondToOffer(offer, false));
        assertEquals(circle, housing.logicalOrder());
        assertTrue(housing.isVagabond(V1));
        assertTrue(housing.offerBuilding(F, V1, CONFESSOR).isPresent());
    }

    @Test
    void acceptingAnOfferMovesOnlyTheApplicantToTheBuildingsStablePlace() {
        var housing = housing(Map.of(FARM_1, A, CONFESSOR, B, BAILIFF, F), V1, V2);
        housing.releaseOnDeath(B);
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(offer, true));
        assertEquals(List.of(A, V1, F, V2), housing.logicalOrder());
        assertEquals(Optional.of(CONFESSOR), housing.playerHome(V1));
        assertEquals(Optional.of(V1), housing.occupantOf(CONFESSOR));
        assertFalse(housing.isVagabond(V1));
        assertTrue(housing.isVagabond(V2));
        assertEquals(List.of(A, F), housing.logicalSeating().neighbors(V1, Set.of(A, V1, F, V2)));
        assertEquals(INVALID, housing.respondToOffer(offer, true));
        assertEquals(4, new HashSet<>(housing.logicalOrder()).size());
    }

    @Test
    void twoCompetingOffersAreRevalidatedBeforeTheyCanUseTheSameHouse() {
        var housing = housing(Map.of(BAILIFF, F), V1, V2);
        var first = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        var second = housing.offerBuilding(F, V2, CONFESSOR).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(first, true));
        assertEquals(INVALID, housing.respondToOffer(second, true));
        assertEquals(Optional.of(V1), housing.occupantOf(CONFESSOR));
        assertTrue(housing.isVagabond(V2));
    }

    @Test
    void anApplicantCannotAcceptASecondHouseOrAnOfferAfterDeath() {
        var housing = housing(Map.of(BAILIFF, F), V1, V2);
        var first = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        var otherHouse = housing.offerBuilding(F, V1, BARBER).orElseThrow();
        var deadApplicant = housing.offerBuilding(F, V2, BARBER).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(first, true));
        assertEquals(INVALID, housing.respondToOffer(otherHouse, true));
        housing.releaseOnDeath(V2);
        assertEquals(INVALID, housing.respondToOffer(deadApplicant, true));
        assertTrue(housing.occupantOf(BARBER).isEmpty());
    }

    @Test
    void bailiffDeathEndsDistributionAndLeavesThatHouseVacant() {
        var housing = housing(Map.of(BAILIFF, F), V1, V2);
        var pending = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertTrue(housing.distributionAvailable());
        housing.releaseOnDeath(F);
        assertFalse(housing.distributionAvailable());
        assertEquals(INVALID, housing.respondToOffer(pending, true));
        assertTrue(housing.offerBuilding(V1, V2, BAILIFF).isEmpty());
        assertTrue(housing.occupantOf(BAILIFF).isEmpty());
        assertTrue(housing.isVagabond(V1));
    }

    @Test
    void offersRejectWrongActorsOccupiedBuildingsAndNonVagabonds() {
        var housing = housing(Map.of(BAILIFF, F, FARM_1, A), V1);
        assertTrue(housing.offerBuilding(A, V1, BARBER).isEmpty());
        assertTrue(housing.offerBuilding(OUTSIDER, V1, BARBER).isEmpty());
        assertTrue(housing.offerBuilding(F, A, BARBER).isEmpty());
        assertTrue(housing.offerBuilding(F, OUTSIDER, BARBER).isEmpty());
        assertTrue(housing.offerBuilding(F, V1, FARM_1).isEmpty());
        assertTrue(housing.offerBuilding(F, F, BARBER).isEmpty());
        assertFalse(housing(Map.of(), V1).distributionAvailable());
    }

    @Test
    void burningABuildingDoesNotKillOrMoveItsOccupant() {
        var housing = housing(Map.of(FARM_1, A, BARBER, B, BAILIFF, F), V1);
        List<UUID> before = housing.logicalOrder();
        var result = housing.burn(BARBER).orElseThrow();
        assertEquals(BARBER, result.building());
        assertEquals(Optional.of(B), result.displacedOccupant());
        assertEquals(before, housing.logicalOrder());
        assertTrue(housing.isVagabond(B));
        assertTrue(housing.professionAllowsVoting(B));
        assertTrue(housing.playerHome(B).isEmpty());
        assertTrue(housing.occupantOf(BARBER).isEmpty());
        assertFalse(housing.singleUsePowerAvailable(BARBER));
        assertTrue(housing.offerBuilding(F, B, CONFESSOR).isPresent());
        assertTrue(housing.offerBuilding(F, V1, BARBER).isEmpty());
        assertTrue(housing.burn(BARBER).isEmpty());
        var snapshot = housing.publicBuildings().stream().filter(item -> item.building() == BARBER).findFirst().orElseThrow();
        assertTrue(snapshot.destroyed());
        assertTrue(snapshot.occupant().isEmpty());
    }

    @Test
    void burningAPendingOrVacantHouseInvalidatesItsOffer() {
        var housing = housing(Map.of(BAILIFF, F), V1);
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertTrue(housing.burn(CONFESSOR).orElseThrow().displacedOccupant().isEmpty());
        assertEquals(INVALID, housing.respondToOffer(offer, true));
        assertTrue(housing.isVagabond(V1));
    }

    @Test
    void burningTheBailiffsHouseRemovesThePublicProfessionWithoutKillingItsPlayer() {
        var housing = housing(Map.of(BAILIFF, F), V1);
        var offer = housing.offerBuilding(F, V1, BARBER).orElseThrow();
        housing.burn(BAILIFF);
        assertTrue(housing.isVagabond(F));
        assertFalse(housing.distributionAvailable());
        assertEquals(INVALID, housing.respondToOffer(offer, true));
    }

    @Test
    void oneUsePowersAreConsumedPerBuildingAndOnlyByTheLivingResident() {
        var housing = housing(Map.of(CONFESSOR, A, BARBER, B, CASTELLAN, C, FARM_1, D), V1);
        assertTrue(housing.consumeBuildingPower(A));
        assertFalse(housing.consumeBuildingPower(A));
        assertFalse(housing.singleUsePowerAvailable(CONFESSOR));
        assertTrue(housing.singleUsePowerAvailable(BARBER));
        assertTrue(housing.consumeBuildingPower(B));
        assertFalse(housing.consumeBuildingPower(D));
        assertFalse(housing.consumeBuildingPower(V1));
        assertFalse(housing.consumeBuildingPower(OUTSIDER));
        housing.releaseOnDeath(C);
        assertFalse(housing.consumeBuildingPower(C));
    }

    @Test
    void rehousingRestoresTheAssociatedOneUseBuildingPower() {
        var housing = housing(Map.of(CONFESSOR, A, BAILIFF, F), V1);
        housing.consumeBuildingPower(A);
        housing.releaseOnDeath(A);
        assertFalse(housing.singleUsePowerAvailable(CONFESSOR));
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(offer, true));
        assertTrue(housing.singleUsePowerAvailable(CONFESSOR));
        assertTrue(housing.consumeBuildingPower(V1));
        assertFalse(housing.consumeBuildingPower(A));
    }

    @Test
    void bonesetterRestoresOnlyOneAlreadySpentBuildingPower() {
        var housing = housing(Map.of(CONFESSOR, A, BONESETTER, B, BARBER, C));
        housing.consumeBuildingPower(A);
        housing.consumeBuildingPower(C);
        assertTrue(housing.restoreBuildingPower(B, CONFESSOR));
        assertTrue(housing.singleUsePowerAvailable(CONFESSOR));
        assertFalse(housing.singleUsePowerAvailable(BONESETTER));
        assertFalse(housing.singleUsePowerAvailable(BARBER));
        assertFalse(housing.restoreBuildingPower(B, BARBER));
        assertTrue(housing.consumeBuildingPower(A));
    }

    @Test
    void invalidBonesetterTargetsDoNotConsumeItsOwnPower() {
        var housing = housing(Map.of(CONFESSOR, A, BONESETTER, B, BARBER, C, FARM_1, D), V1);
        assertFalse(housing.restoreBuildingPower(B, CONFESSOR));
        assertFalse(housing.restoreBuildingPower(B, FARM_1));
        assertFalse(housing.restoreBuildingPower(B, BONESETTER));
        housing.consumeBuildingPower(C);
        housing.burn(BARBER);
        assertFalse(housing.restoreBuildingPower(B, BARBER));
        assertFalse(housing.restoreBuildingPower(V1, BARBER));
        assertFalse(housing.restoreBuildingPower(A, BARBER));
        assertTrue(housing.singleUsePowerAvailable(BONESETTER));
        housing.consumeBuildingPower(A);
        housing.releaseOnDeath(B);
        assertFalse(housing.restoreBuildingPower(B, CONFESSOR));
        assertFalse(housing.singleUsePowerAvailable(CONFESSOR));
    }

    @Test
    void aNewBonesetterReceivesTheRestoredBuildingPowerRatherThanThePreviousOccupantsState() {
        var housing = housing(Map.of(CONFESSOR, A, BONESETTER, B, BARBER, C, BAILIFF, F), V1);
        housing.consumeBuildingPower(A);
        housing.consumeBuildingPower(C);
        housing.restoreBuildingPower(B, CONFESSOR);
        housing.releaseOnDeath(B);
        var offer = housing.offerBuilding(F, V1, BONESETTER).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(offer, true));
        assertTrue(housing.restoreBuildingPower(V1, BARBER));
        assertTrue(housing.singleUsePowerAvailable(BARBER));
    }

    @Test
    void teacherNeverVotesAndCanOnlySelectUpToTwoLivingResidents() {
        var housing = housing(Map.of(TEACHER, A, FARM_1, B, CONFESSOR, C, BARBER, D), V1);
        assertFalse(housing.professionAllowsVoting(A));
        assertTrue(housing.professionAllowsVoting(V1));
        assertFalse(housing.professionAllowsVoting(OUTSIDER));
        assertTrue(housing.validTeacherTargets(A, Set.of()));
        assertTrue(housing.validTeacherTargets(A, Set.of(B)));
        assertTrue(housing.validTeacherTargets(A, Set.of(B, C)));
        assertFalse(housing.validTeacherTargets(A, Set.of(B, C, D)));
        assertFalse(housing.validTeacherTargets(A, Set.of(B, V1)));
        assertFalse(housing.validTeacherTargets(A, Set.of(OUTSIDER)));
        assertFalse(housing.validTeacherTargets(B, Set.of(C)));
        housing.releaseOnDeath(C);
        assertFalse(housing.validTeacherTargets(A, Set.of(B, C)));
    }

    @Test
    void residentOnlyTargetEligibilityIsRecheckedAfterBurningAndRelocation() {
        var housing = housing(Map.of(TEACHER, A, FARM_1, B, BAILIFF, F), V1);
        assertTrue(housing.validTeacherTargets(A, Set.of(B)));
        housing.burn(FARM_1);
        assertFalse(housing.validTeacherTargets(A, Set.of(B)));
        var offer = housing.offerBuilding(F, B, CONFESSOR).orElseThrow();
        housing.respondToOffer(offer, true);
        assertTrue(housing.validTeacherTargets(A, Set.of(B)));
        housing.burn(TEACHER);
        assertFalse(housing.validTeacherTargets(A, Set.of(B)));
        assertTrue(housing.professionAllowsVoting(A));
    }

    @Test
    void farmerCaptainCandidatesBeginOnTheSecondTurnAndFollowCurrentHousing() {
        var housing = housing(Map.of(FARM_1, A, FARM_2, B, BAILIFF, F), V1);
        assertEquals(List.of(), housing.farmerCaptainCandidates(1));
        assertEquals(List.of(A, B), housing.farmerCaptainCandidates(2));
        housing.releaseOnDeath(A);
        assertEquals(List.of(B), housing.farmerCaptainCandidates(3));
        var offer = housing.offerBuilding(F, V1, FARM_1).orElseThrow();
        housing.respondToOffer(offer, true);
        assertEquals(List.of(V1, B), housing.farmerCaptainCandidates(3));
        housing.releaseOnDeath(V1);
        housing.releaseOnDeath(B);
        assertEquals(List.of(), housing.farmerCaptainCandidates(4));
    }

    @Test
    void tavernImmunityAppliesOnlyToItsResidentAndDeterminesEarlyVoting() {
        var housing = housing(Map.of(INNKEEPER, A, FARM_1, B), V1);
        assertTrue(housing.innkeeperImmune(A));
        assertTrue(housing.mustVoteBeforeOthers(A));
        assertFalse(housing.innkeeperImmune(B));
        assertFalse(housing.innkeeperImmune(V1));
        assertFalse(housing.innkeeperImmune(OUTSIDER));
        assertFalse(housing.consumeBuildingPower(A));
        assertTrue(housing.markForVote(INNKEEPER));
        assertEquals(Optional.of(A), housing.markedOccupant());
        assertTrue(housing.innkeeperImmune(A));
    }

    @Test
    void tavernLosesImmunityOnTheCondemnedVoteEvenWhenThatPersonIsPardoned() {
        var housing = housing(Map.of(INNKEEPER, A, FARM_1, B, CASTELLAN, C));
        assertFalse(housing.recordVerdictVotes(B, Map.of(A, C)));
        assertTrue(housing.innkeeperImmune(A));
        assertTrue(housing.recordVerdictVotes(B, Map.of(A, B)));
        // No death is recorded: this is also the successful-pardon path.
        assertEquals(Optional.of(B), housing.occupantOf(FARM_1));
        assertFalse(housing.innkeeperImmune(A));
        assertFalse(housing.mustVoteBeforeOthers(A));
        assertFalse(housing.recordVerdictVotes(B, Map.of(A, B)));
        assertFalse(housing.publicBuildings().stream().filter(item -> item.building() == INNKEEPER)
            .findFirst().orElseThrow().innkeeperImmunity());
    }

    @Test
    void tavernImmunityIsRestoredForANewResident() {
        var housing = housing(Map.of(INNKEEPER, A, FARM_1, B, BAILIFF, F), V1);
        housing.recordVerdictVotes(B, Map.of(A, B));
        housing.releaseOnDeath(A);
        var offer = housing.offerBuilding(F, V1, INNKEEPER).orElseThrow();
        assertEquals(ACCEPTED, housing.respondToOffer(offer, true));
        assertTrue(housing.innkeeperImmune(V1));
        assertFalse(housing.innkeeperImmune(A));
        housing.burn(INNKEEPER);
        assertFalse(housing.innkeeperImmune(V1));
        assertTrue(housing.isVagabond(V1));
    }

    @Test
    void ravenMarkStaysOnTheBuildingAcrossDeathAndRehousing() {
        var housing = housing(Map.of(CONFESSOR, A, BAILIFF, F), V1);
        assertTrue(housing.markForVote(CONFESSOR));
        assertEquals(Optional.of(A), housing.markedOccupant());
        housing.releaseOnDeath(A);
        assertTrue(housing.markedOccupant().isEmpty());
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        housing.respondToOffer(offer, true);
        assertEquals(Optional.of(CONFESSOR), housing.markedBuilding());
        assertEquals(Optional.of(V1), housing.markedOccupant());
        housing.clearVoteMark();
        assertTrue(housing.markedBuilding().isEmpty());
        assertTrue(housing.markedOccupant().isEmpty());
    }

    @Test
    void aRavenMarkCannotFollowABurnedResidentToTheirNewHome() {
        var housing = housing(Map.of(CONFESSOR, A, BAILIFF, F));
        housing.markForVote(CONFESSOR);
        housing.burn(CONFESSOR);
        var offer = housing.offerBuilding(F, A, BARBER).orElseThrow();
        housing.respondToOffer(offer, true);
        assertEquals(Optional.of(CONFESSOR), housing.markedBuilding());
        assertTrue(housing.markedOccupant().isEmpty());
        assertFalse(housing.markForVote(CONFESSOR));
        assertEquals(Optional.of(BARBER), housing.playerHome(A));
    }

    @Test
    void rightwardRetaliationUsesLogicalOrderSkipsDeadAndWrapsAround() {
        var housing = housing(Map.of(FARM_1, A, FARM_2, B, CONFESSOR, C, BAILIFF, F), V1);
        assertEquals(Optional.of(B), housing.firstLivingToRight(A, Set.of(B, C)));
        assertEquals(Optional.of(C), housing.firstLivingToRight(A, Set.of(C, F)));
        assertEquals(Optional.of(A), housing.firstLivingToRight(V1, Set.of(A, C)));
        housing.releaseOnDeath(B);
        assertEquals(Optional.of(C), housing.firstLivingToRight(A, Set.of(B, C)));
        assertEquals(Optional.of(C), housing.firstLivingToRight(B, Set.of(C, F)));
        assertTrue(housing.firstLivingToRight(A, Set.of(A, B, OUTSIDER)).isEmpty());
        assertTrue(housing.firstLivingToRight(OUTSIDER, Set.of(A, C)).isEmpty());
    }

    @Test
    void rightwardRetaliationUsesTheApplicantsNewPlaceAfterRehousing() {
        var housing = housing(Map.of(FARM_1, A, FARM_2, B, CONFESSOR, C, BAILIFF, F), V1);
        assertEquals(Optional.of(A), housing.firstLivingToRight(V1, Set.of(A, B)));
        housing.releaseOnDeath(C);
        var offer = housing.offerBuilding(F, V1, CONFESSOR).orElseThrow();
        housing.respondToOffer(offer, true);
        assertEquals(Optional.of(F), housing.firstLivingToRight(V1, Set.of(A, F)));
        assertEquals(Optional.of(V1), housing.firstLivingToRight(B, Set.of(A, V1)));
    }

    @Test
    void nullArgumentsAreRejectedWithoutMutatingTheCircle() {
        var housing = housing(Map.of(BAILIFF, F), V1);
        List<UUID> circle = housing.logicalOrder();
        assertThrows(NullPointerException.class, () -> housing.occupantOf(null));
        assertThrows(NullPointerException.class, () -> housing.playerHome(null));
        assertThrows(NullPointerException.class, () -> housing.isVagabond(null));
        assertThrows(NullPointerException.class, () -> housing.professionAllowsVoting(null));
        assertThrows(NullPointerException.class, () -> housing.validTeacherTargets(F, null));
        assertThrows(NullPointerException.class, () -> housing.respondToOffer(null, true));
        assertThrows(NullPointerException.class, () -> housing.releaseOnDeath(null));
        assertThrows(NullPointerException.class, () -> housing.burn(null));
        assertThrows(NullPointerException.class, () -> housing.singleUsePowerAvailable(null));
        assertThrows(NullPointerException.class, () -> housing.consumeBuildingPower(null));
        assertThrows(NullPointerException.class, () -> housing.restoreBuildingPower(F, null));
        assertThrows(NullPointerException.class, () -> housing.recordVerdictVotes(null, Map.of()));
        assertThrows(NullPointerException.class, () -> housing.recordVerdictVotes(F, null));
        assertThrows(NullPointerException.class, () -> housing.markForVote(null));
        assertThrows(NullPointerException.class, () -> housing.firstLivingToRight(null, Set.of()));
        assertThrows(NullPointerException.class, () -> housing.firstLivingToRight(F, null));
        assertEquals(circle, housing.logicalOrder());
    }

    private static VillageHousing housing(Map<VillageBuilding, UUID> occupants, UUID... vagabonds) {
        return new VillageHousing(initialPlaces(occupants, List.of(vagabonds)));
    }

    private static ArrayList<VillageHousing.InitialPlace> initialPlaces(Map<VillageBuilding, UUID> occupants,
                                                                      List<UUID> vagabonds) {
        var copied = new EnumMap<VillageBuilding, UUID>(VillageBuilding.class);
        copied.putAll(occupants);
        var places = new ArrayList<VillageHousing.InitialPlace>();
        for (VillageBuilding building : VillageBuilding.values()) {
            UUID occupant = copied.get(building);
            places.add(occupant == null ? vacant(building) : house(building, occupant));
        }
        for (UUID player : vagabonds) places.add(vagabond(player));
        return places;
    }
}
