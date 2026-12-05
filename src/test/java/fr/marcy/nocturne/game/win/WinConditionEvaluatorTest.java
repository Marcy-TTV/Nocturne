package fr.marcy.nocturne.game.win;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WinConditionEvaluatorTest {
    private final WinConditionEvaluator evaluator = new WinConditionEvaluator();

    private Participant player(int id, RoleId role) {
        Participant p = new Participant(new UUID(0, id), "Joueur" + id);
        p.assign(role);
        return p;
    }

    @Test void villageWinsAfterTheLastWolfDiesAndDeadVillageMembersShareVictory() {
        var village = player(1, RoleId.VILLAGER);
        var seer = player(2, RoleId.SEER);
        var wolf = player(3, RoleId.WEREWOLF);
        seer.die(); wolf.die();
        var result = evaluator.evaluate(List.of(village, seer, wolf), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(village.id(), seer.id()), result.winners());
    }

    @Test void packWinsAtParityWithoutAWhiteWolf() {
        var village = player(1, RoleId.VILLAGER);
        var wolf = player(2, RoleId.WEREWOLF);
        var result = evaluator.evaluate(List.of(village, wolf), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(wolf.id()), result.winners());
    }

    @Test void aNeutralDoesNotCountTowardsVillageParity() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var jester = player(3, RoleId.JESTER);
        assertEquals(GameResult.Outcome.WOLVES,
                evaluator.evaluate(List.of(wolf, village, jester), Set.of()).orElseThrow().outcome());
    }

    @Test void livingWhiteWolfPreventsAnOrdinaryPackVictory() {
        var wolf = player(1, RoleId.WEREWOLF);
        var white = player(2, RoleId.WHITE_WOLF);
        var village = player(3, RoleId.VILLAGER);
        assertTrue(evaluator.evaluate(List.of(wolf, white, village), Set.of()).isEmpty());
        village.die();
        assertTrue(evaluator.evaluate(List.of(wolf, white, village), Set.of()).isEmpty());
    }

    @Test void whiteWolfWinsOnlyAsTheSoleSurvivor() {
        var white = player(1, RoleId.WHITE_WOLF);
        var village = player(2, RoleId.VILLAGER);
        assertTrue(evaluator.evaluate(List.of(white, village), Set.of()).isEmpty());
        village.die();
        var result = evaluator.evaluate(List.of(white, village), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.WHITE_WOLF, result.outcome());
        assertEquals(Set.of(white.id()), result.winners());
    }

    @Test void mixedLoversOverrideAParityVictoryAndIncludeAWhiteWolf() {
        var white = player(1, RoleId.WHITE_WOLF);
        var village = player(2, RoleId.VILLAGER);
        white.link(village.id()); village.link(white.id());
        var result = evaluator.evaluate(List.of(white, village), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(white.id(), village.id()), result.winners());
    }

    @Test void mixedLoversDoNotWinWithAThirdSurvivor() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var guard = player(3, RoleId.GUARD);
        wolf.link(village.id()); village.link(wolf.id());
        assertTrue(evaluator.evaluate(List.of(wolf, village, guard), Set.of()).isEmpty());
    }

    @Test void sameCampLoversShareTheirCampVictory() {
        var village = player(1, RoleId.VILLAGER);
        var seer = player(2, RoleId.SEER);
        village.link(seer.id()); seer.link(village.id());
        var result = evaluator.evaluate(List.of(village, seer), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(village.id(), seer.id()), result.winners());
    }

    @Test void mixedLoversAreExcludedFromOrdinaryCampRewards() {
        var village = player(1, RoleId.VILLAGER);
        var seer = player(2, RoleId.SEER);
        var wolf = player(3, RoleId.WEREWOLF);
        seer.link(wolf.id()); wolf.link(seer.id());
        seer.die(); wolf.die();
        var result = evaluator.evaluate(List.of(village, seer, wolf), Set.of()).orElseThrow();
        assertEquals(Set.of(village.id()), result.winners());
    }

    @Test void individualJesterVictoryDoesNotEndAnOtherwiseUnfinishedGame() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var guard = player(3, RoleId.GUARD);
        var jester = player(4, RoleId.JESTER);
        jester.die();
        assertTrue(evaluator.evaluate(List.of(wolf, village, guard, jester), Set.of(jester.id())).isEmpty());
        wolf.die();
        var result = evaluator.evaluate(List.of(wolf, village, guard, jester), Set.of(jester.id())).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(jester.id()), result.individualWinners());
        assertFalse(result.winners().contains(jester.id()));
    }

    @Test void simultaneousExtinctionIsADrawBeforeAnyCampVictory() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        wolf.die(); village.die();
        var result = evaluator.evaluate(List.of(wolf, village), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
    }

    @Test void anImpossibleNeutralOnlyGameDrawsAndKeepsIndividualAwards() {
        var jester = player(1, RoleId.JESTER);
        var result = evaluator.evaluate(List.of(jester), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
    }

    @Test void whiteAndOrdinaryWolfLoversCannotReachEitherFinalObjective() {
        var white = player(1, RoleId.WHITE_WOLF);
        var wolf = player(2, RoleId.WEREWOLF);
        white.link(wolf.id()); wolf.link(white.id());
        var result = evaluator.evaluate(List.of(white, wolf), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
    }

    @Test void mixedWolfLoversAtParityCanStillWinByEliminatingANeutral() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var jester = player(3, RoleId.JESTER);
        wolf.link(village.id()); village.link(wolf.id());
        assertTrue(evaluator.evaluate(List.of(wolf, village, jester), Set.of()).isEmpty());
        jester.die();
        var result = evaluator.evaluate(List.of(wolf, village, jester), Set.of(jester.id())).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(wolf.id(), village.id()), result.winners());
        assertEquals(Set.of(jester.id()), result.individualWinners());
    }

    @Test void villagerAndJesterLoversBlockPrematureVillageVictoryAfterWolvesDie() {
        var villager = player(1, RoleId.VILLAGER);
        var jester = player(2, RoleId.JESTER);
        var seer = player(3, RoleId.SEER);
        var wolf = player(4, RoleId.WEREWOLF);
        villager.link(jester.id());
        jester.link(villager.id());
        wolf.die();

        var all = List.of(villager, jester, seer, wolf);
        assertEquals(WinConditionEvaluator.Objective.LOVERS, evaluator.objectiveOf(villager, all));
        assertEquals(WinConditionEvaluator.Objective.LOVERS, evaluator.objectiveOf(jester, all));
        assertEquals(WinConditionEvaluator.Objective.VILLAGE, evaluator.objectiveOf(seer, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, evaluator.objectiveOf(wolf, all));

        assertTrue(evaluator.evaluate(all, Set.of()).isEmpty(),
                "Le Village ne doit pas gagner tant que le couple prioritaire Villageois + Bouffon est vivant.");

        seer.die();
        var result = evaluator.evaluate(all, Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(villager.id(), jester.id()), result.winners());
    }

    @Test void villagerAndJesterLoversDyingLetsRemainingLoyalVillageWinAlone() {
        var villager = player(1, RoleId.VILLAGER);
        var jester = player(2, RoleId.JESTER);
        var seer = player(3, RoleId.SEER);
        var wolf = player(4, RoleId.WEREWOLF);
        villager.link(jester.id());
        jester.link(villager.id());
        wolf.die();
        villager.die();
        jester.die();

        var result = evaluator.evaluate(List.of(villager, jester, seer, wolf), Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(seer.id()), result.winners());
    }

    @Test void deadLoyalWolfNeverWinsWithoutALivingLoyalWolf() {
        var deadWolf = player(1, RoleId.WEREWOLF);
        var loverWolf = player(2, RoleId.WEREWOLF);
        var jester = player(3, RoleId.JESTER);
        var villager = player(4, RoleId.VILLAGER);
        loverWolf.link(jester.id());
        jester.link(loverWolf.id());
        deadWolf.die();

        var all = List.of(deadWolf, loverWolf, jester, villager);
        assertTrue(evaluator.evaluate(all, Set.of()).isEmpty(),
                "Un loup mort ne doit jamais gagner quand aucun loup loyal n'est en vie.");

        villager.die();
        var result = evaluator.evaluate(all, Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(loverWolf.id(), jester.id()), result.winners());
    }

    @Test void twoOrdinaryWolvesLinkedKeepPackObjectiveAndShareWolfVictory() {
        var wolfA = player(1, RoleId.WEREWOLF);
        var wolfB = player(2, RoleId.WEREWOLF);
        var deadWolf = player(3, RoleId.WEREWOLF);
        var villagerA = player(4, RoleId.VILLAGER);
        var villagerB = player(5, RoleId.VILLAGER);
        wolfA.link(wolfB.id());
        wolfB.link(wolfA.id());
        deadWolf.die();

        var all = List.of(wolfA, wolfB, deadWolf, villagerA, villagerB);
        assertFalse(WinConditionEvaluator.isWhiteAndOrdinaryWolfCouple(wolfA, wolfB));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, evaluator.objectiveOf(wolfA, all));
        assertEquals(WinConditionEvaluator.Objective.WOLVES, evaluator.objectiveOf(wolfB, all));

        var result = evaluator.evaluate(all, Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(wolfA.id(), wolfB.id(), deadWolf.id()), result.winners());
    }

    @Test void whiteWolfAndJesterLoversWinTogetherAsMixedCouple() {
        var white = player(1, RoleId.WHITE_WOLF);
        var jester = player(2, RoleId.JESTER);
        var villager = player(3, RoleId.VILLAGER);
        white.link(jester.id());
        jester.link(white.id());

        var all = List.of(white, jester, villager);
        assertEquals(WinConditionEvaluator.Objective.LOVERS, evaluator.objectiveOf(white, all));
        assertEquals(WinConditionEvaluator.Objective.LOVERS, evaluator.objectiveOf(jester, all));
        assertTrue(evaluator.evaluate(all, Set.of()).isEmpty());

        villager.die();
        var result = evaluator.evaluate(all, Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(white.id(), jester.id()), result.winners());
    }

    @Test void explicitClassicProfilePreservesLegacyParityAndIndividualAwards() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var jester = player(3, RoleId.JESTER);
        jester.die();
        var all = List.of(wolf, village, jester);
        var individual = Set.of(jester.id());

        var legacy = evaluator.evaluate(all, individual).orElseThrow();
        var classic = evaluator.evaluate(all, individual, RuleProfile.CLASSIC).orElseThrow();

        assertEquals(legacy, classic);
        assertEquals(GameResult.Outcome.WOLVES, classic.outcome());
        assertEquals(Set.of(wolf.id()), classic.winners());
        assertEquals(individual, classic.individualWinners());
    }

    @Test void thiercelieuxContinuesAtParityAndWithAWolfMajorityWhileAVillagerLives() {
        var wolfA = player(1, RoleId.WEREWOLF);
        var wolfB = player(2, RoleId.WEREWOLF);
        var villager = player(3, RoleId.VILLAGER);
        var witch = player(4, RoleId.WITCH);
        var all = List.of(wolfA, wolfB, villager, witch);

        assertEquals(GameResult.Outcome.WOLVES, evaluator.evaluate(all, Set.of()).orElseThrow().outcome());
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty(),
                "La parité ne doit pas clore la partie officielle.");

        villager.die();
        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty(),
                "Une Sorcière survivante peut encore agir, même face à une majorité de Loups.");
    }

    @Test void thiercelieuxPackWinsAfterVillageEliminationAndDeadLoyalWolvesShareVictory() {
        var wolf = player(1, RoleId.WEREWOLF);
        var deadWolf = player(2, RoleId.WEREWOLF);
        var villager = player(3, RoleId.VILLAGER);
        var seer = player(4, RoleId.SEER);
        var jester = player(5, RoleId.JESTER);
        deadWolf.die();
        villager.die();
        seer.die();
        jester.die();

        var result = evaluator.evaluate(List.of(wolf, deadWolf, villager, seer, jester),
                Set.of(jester.id()), RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(wolf.id(), deadWolf.id()), result.winners());
        assertEquals(Set.of(jester.id()), result.individualWinners());
    }

    @Test void thiercelieuxVillageVictoryIncludesDeadLoyalVillageMembers() {
        var village = player(1, RoleId.VILLAGER);
        var deadSeer = player(2, RoleId.SEER);
        var wolf = player(3, RoleId.WEREWOLF);
        deadSeer.die();
        wolf.die();

        var result = evaluator.evaluate(List.of(village, deadSeer, wolf), Set.of(),
                RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(village.id(), deadSeer.id()), result.winners());
    }

    @Test void thiercelieuxMixedLoversContinueUntilTheyAreTheOnlySurvivors() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var outsider = player(3, RoleId.VILLAGER);
        wolf.link(village.id());
        village.link(wolf.id());
        var all = List.of(wolf, village, outsider);

        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        outsider.die();

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS, result.outcome());
        assertEquals(Set.of(wolf.id(), village.id()), result.winners());
    }

    @Test void thiercelieuxLivingWhiteWolfStillPreventsPackVictoryAndWinsAlone() {
        var wolf = player(1, RoleId.WEREWOLF);
        var white = player(2, RoleId.WHITE_WOLF);
        var village = player(3, RoleId.VILLAGER);
        village.die();
        var all = List.of(wolf, white, village);

        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty(),
                "La disparition du Village n’annule pas l’objectif solitaire du Blanc.");
        wolf.die();

        var result = evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).orElseThrow();
        assertEquals(GameResult.Outcome.WHITE_WOLF, result.outcome());
        assertEquals(Set.of(white.id()), result.winners());
    }

    @Test void thiercelieuxExtinctionKeepsIndividualJesterVictoryWithoutAwardingACamp() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var jester = player(3, RoleId.JESTER);
        wolf.die();
        village.die();
        jester.die();

        var result = evaluator.evaluate(List.of(wolf, village, jester), Set.of(jester.id()),
                RuleProfile.THIERCELIEUX).orElseThrow();

        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
        assertEquals(Set.of(jester.id()), result.individualWinners());
    }

    @Test void thiercelieuxWhiteAndOrdinaryWolfLoversKeepTheirDeterministicImpasse() {
        var white = player(1, RoleId.WHITE_WOLF);
        var wolf = player(2, RoleId.WEREWOLF);
        white.link(wolf.id());
        wolf.link(white.id());

        var result = evaluator.evaluate(List.of(white, wolf), Set.of(), RuleProfile.THIERCELIEUX)
                .orElseThrow();

        assertEquals(GameResult.Outcome.DRAW, result.outcome());
        assertTrue(result.winners().isEmpty());
    }
}
