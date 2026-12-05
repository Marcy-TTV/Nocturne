package fr.marcy.nocturne.game.win;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ThiercelieuxWinConditionEvaluatorTest {
    private final WinConditionEvaluator evaluator = new WinConditionEvaluator();

    private Participant player(int id, RoleId role) {
        Participant participant = new Participant(new UUID(0, id), "Joueur" + id);
        participant.assign(role);
        return participant;
    }

    private void link(Participant first, Participant second) {
        first.link(second.id());
        second.link(first.id());
    }

    private WinConditionEvaluator.Objective objective(Participant participant, List<Participant> all) {
        return evaluator.objectiveOf(participant, all, RuleProfile.THIERCELIEUX);
    }

    @Test void everyOrdinaryWolfIdentitySharesThePackObjectiveAndReward() {
        var wolf = player(1, RoleId.WEREWOLF);
        var bigBad = player(2, RoleId.BIG_BAD_WOLF);
        var infected = player(3, RoleId.INFECTED_WOLF);
        var mother = player(4, RoleId.POWERFUL_WOLF_MOTHER);
        var villager = player(5, RoleId.VILLAGER);
        bigBad.die();
        infected.die();
        mother.die();
        villager.die();
        var all = List.of(wolf, bigBad, infected, mother, villager);

        for (Participant participant : List.of(wolf, bigBad, infected, mother)) {
            assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(participant, all));
        }
        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(wolf.id(), bigBad.id(), infected.id(), mother.id()), result.winners());
    }

    @Test void anInfectedVillageCardPreventsVillageVictoryUntilItsDeath() {
        var infected = player(1, RoleId.SEER);
        var villager = player(2, RoleId.VILLAGER);
        var deadWolf = player(3, RoleId.WEREWOLF);
        infected.infect();
        deadWolf.die();
        var all = List.of(infected, villager, deadWolf);

        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(infected, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());

        infected.die();
        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(villager.id()), result.winners());
    }

    @Test void anInfectedSurvivorWinsWithDeadLoyalWolvesAfterVillageElimination() {
        var infected = player(1, RoleId.HUNTER);
        var villager = player(2, RoleId.VILLAGER);
        var deadWolf = player(3, RoleId.BIG_BAD_WOLF);
        infected.infect();
        infected.suppressPowers();
        villager.die();
        deadWolf.die();

        var result = evaluator.evaluate(List.of(infected, villager, deadWolf), Set.of(),
                RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(infected.id(), deadWolf.id()), result.winners());
        assertEquals(RoleId.HUNTER, infected.role());
    }

    @Test void convertedChildAndDogUseTheirCurrentCampWithoutChangingTheirCards() {
        var child = player(1, RoleId.WILD_CHILD);
        var dog = player(2, RoleId.WOLF_DOG);
        var deadWolf = player(3, RoleId.WEREWOLF);
        var village = player(4, RoleId.VILLAGER);
        child.joinWolves();
        dog.joinWolves();
        deadWolf.die();
        village.die();
        var all = List.of(child, dog, deadWolf, village);

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(child.id(), dog.id(), deadWolf.id()), result.winners());
        assertEquals(RoleId.WILD_CHILD, child.role());
        assertEquals(RoleId.WOLF_DOG, dog.role());
    }

    @Test void anUnconvertedChildAndDogKeepTheirVillageObjective() {
        var child = player(1, RoleId.WILD_CHILD);
        var dog = player(2, RoleId.WOLF_DOG);
        var wolf = player(3, RoleId.WEREWOLF);
        var all = List.of(child, dog, wolf);

        assertEquals(WinConditionEvaluator.Objective.VILLAGE, objective(child, all));
        assertEquals(WinConditionEvaluator.Objective.VILLAGE, objective(dog, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        wolf.die();

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(child.id(), dog.id()), result.winners());
    }

    @Test void anInfectedServantKeepsItsPackObjectiveWhenAcquiringAVillageCard() {
        var servant = player(1, RoleId.DEVOTED_SERVANT);
        var village = player(2, RoleId.VILLAGER);
        servant.infect();
        servant.replaceRole(RoleId.SEER);
        var all = List.of(servant, village);

        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(servant, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        village.die();

        assertEquals(GameResult.Outcome.WOLVES,
                evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow().outcome());
    }

    @Test void anInfectedServantAcquiringTheWhiteWolfKeepsItsSolitaryObjective() {
        var servant = player(1, RoleId.DEVOTED_SERVANT);
        var wolf = player(2, RoleId.INFECTED_WOLF);
        servant.infect();
        servant.replaceRole(RoleId.WHITE_WOLF);
        var all = List.of(servant, wolf);

        assertTrue(servant.wolfAligned());
        assertEquals(WinConditionEvaluator.Objective.WHITE_WOLF, objective(servant, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        wolf.die();

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.WHITE_WOLF, result.outcome());
        assertEquals(Set.of(servant.id()), result.winners());
    }

    @Test void aMixedThreePersonComponentWinsOnlyAfterItsOutsiderDies() {
        var seer = player(1, RoleId.SEER);
        var wolf = player(2, RoleId.BIG_BAD_WOLF);
        var village = player(3, RoleId.VILLAGER);
        var outsider = player(4, RoleId.GUARD);
        link(seer, wolf);
        link(wolf, village);
        var all = List.of(seer, wolf, village, outsider);

        for (Participant lover : List.of(seer, wolf, village)) {
            assertEquals(WinConditionEvaluator.Objective.LOVERS, objective(lover, all));
        }
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        outsider.die();

        var result = evaluator.evaluate(all, Set.of(outsider.id()), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(seer.id(), wolf.id(), village.id()), result.winners());
        assertEquals(Set.of(outsider.id()), result.individualWinners());
    }

    @Test void overlappingMixedCouplesBecomeOneFourPersonComponent() {
        var seer = player(1, RoleId.SEER);
        var wolf = player(2, RoleId.WEREWOLF);
        var village = player(3, RoleId.VILLAGER);
        var witch = player(4, RoleId.WITCH);
        link(seer, wolf);
        link(wolf, village);
        link(village, witch);
        var all = List.of(seer, wolf, village, witch);

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(all.stream().map(Participant::id).collect(Collectors.toSet()), result.winners());
    }

    @Test void aSameCampVillageComponentKeepsItsCampObjective() {
        var seer = player(1, RoleId.SEER);
        var guard = player(2, RoleId.GUARD);
        var witch = player(3, RoleId.WITCH);
        link(seer, guard);
        link(guard, witch);
        var all = List.of(seer, guard, witch);

        for (Participant lover : all) {
            assertEquals(WinConditionEvaluator.Objective.VILLAGE, objective(lover, all));
        }
        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(all.stream().map(Participant::id).collect(Collectors.toSet()), result.winners());
    }

    @Test void infectionCanTurnAMixedCoupleIntoLoyalPackMembers() {
        var village = player(1, RoleId.SEER);
        var wolf = player(2, RoleId.WEREWOLF);
        link(village, wolf);
        var all = List.of(village, wolf);
        assertEquals(WinConditionEvaluator.Objective.LOVERS, objective(village, all));
        village.infect();

        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(village, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(wolf, all));
        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(village.id(), wolf.id()), result.winners());
    }

    @Test void aWhiteWolfAndAnotherWolfComponentDrawOnlyWhenTheyAreTheLastSurvivors() {
        var white = player(1, RoleId.WHITE_WOLF);
        var bigBad = player(2, RoleId.BIG_BAD_WOLF);
        var infected = player(3, RoleId.SEER);
        var outsider = player(4, RoleId.WEREWOLF);
        infected.infect();
        link(white, bigBad);
        link(bigBad, infected);
        var all = List.of(white, bigBad, infected, outsider);

        assertEquals(WinConditionEvaluator.Objective.WHITE_WOLF, objective(white, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(bigBad, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        outsider.die();

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
    }

    @Test void mixedLoversWithTheWhiteWolfKeepTheirCommonObjective() {
        var white = player(1, RoleId.WHITE_WOLF);
        var wolf = player(2, RoleId.INFECTED_WOLF);
        var village = player(3, RoleId.VILLAGER);
        link(white, wolf);
        link(wolf, village);
        var all = List.of(white, wolf, village);

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(white.id(), wolf.id(), village.id()), result.winners());
    }

    @Test void oneWayAndUnknownLinksNeverCreateAWinningComponent() {
        var village = player(1, RoleId.VILLAGER);
        var wolf = player(2, RoleId.WEREWOLF);
        village.link(wolf.id());
        village.link(new UUID(0, 99));
        var all = List.of(village, wolf);

        assertEquals(WinConditionEvaluator.Objective.VILLAGE, objective(village, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, objective(wolf, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void deadMixedComponentMembersDoNotShareALoyalVillageVictory() {
        var seer = player(1, RoleId.SEER);
        var wolf = player(2, RoleId.WEREWOLF);
        var witch = player(3, RoleId.WITCH);
        var village = player(4, RoleId.VILLAGER);
        link(seer, wolf);
        link(wolf, witch);
        seer.die();
        wolf.die();
        witch.die();

        var result = evaluator.evaluate(List.of(seer, wolf, witch, village), Set.of(),
                RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(village.id()), result.winners());
    }

    @Test void personalObjectivesAreNotReclassifiedAsVillageByDefault() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var sectarian = player(2, RoleId.ABOMINABLE_SECTARIAN);
        var angel = player(3, RoleId.ANGEL);
        var all = List.of(flute, sectarian, angel);

        assertEquals(WinConditionEvaluator.Objective.FLUTE_PLAYER, objective(flute, all));
        assertEquals(WinConditionEvaluator.Objective.ABOMINABLE_SECTARIAN, objective(sectarian, all));
        assertEquals(WinConditionEvaluator.Objective.NEUTRAL, objective(angel, all));
    }

    @Test void classicKeepsCardBasedObjectivesAndItsOriginalFirstCoupleLink() {
        var first = player(1, RoleId.VILLAGER);
        var middle = player(2, RoleId.SEER);
        var wolf = player(3, RoleId.WEREWOLF);
        link(first, middle);
        link(middle, wolf);
        first.infect();
        var all = List.of(first, middle, wolf);

        assertEquals(WinConditionEvaluator.Objective.VILLAGE, evaluator.objectiveOf(first, all));
        assertEquals(WinConditionEvaluator.Objective.VILLAGE,
                evaluator.objectiveOf(first, all, RuleProfile.CLASSIC));
        assertEquals(WinConditionEvaluator.Objective.VILLAGE, evaluator.objectiveOf(middle, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, evaluator.objectiveOf(wolf, all));
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.CLASSIC).isEmpty());

        var official = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, official.outcome());
        assertEquals(Set.of(first.id(), middle.id(), wolf.id()), official.winners());
    }
}
