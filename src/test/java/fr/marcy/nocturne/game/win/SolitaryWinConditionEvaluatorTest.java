package fr.marcy.nocturne.game.win;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SolitaryWinConditionEvaluatorTest {
    private final WinConditionEvaluator evaluator = new WinConditionEvaluator();

    private Participant player(int id, RoleId role) {
        var participant = new Participant(new UUID(0, id), "Joueur" + id);
        participant.assign(role);
        return participant;
    }

    private Participant grouped(int id, RoleId role, int group) {
        var participant = player(id, role);
        participant.assignSectarianGroup(group);
        return participant;
    }

    private GameResult result(List<Participant> all, Set<UUID> individual) {
        return evaluator.evaluate(all, individual, RuleProfile.THIERCELIEUX).orElseThrow();
    }

    @Test void fluteWinsAloneWhenEveryOtherLivingPersonIsCharmedRegardlessOfCamp() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var wolf = player(2, RoleId.WEREWOLF);
        var village = player(3, RoleId.VILLAGER);
        var deadUncharmed = player(4, RoleId.SEER);
        wolf.charm();
        village.charm();
        deadUncharmed.die();

        var result = result(List.of(flute, wolf, village, deadUncharmed), Set.of(deadUncharmed.id()));

        assertEquals(GameResult.Outcome.FLUTE_PLAYER, result.outcome());
        assertEquals(Set.of(flute.id()), result.winners());
        assertEquals(Set.of(deadUncharmed.id()), result.individualWinners());
        assertFalse(flute.charmed());
    }

    @Test void theLastUncharmedDeathCanCompleteTheFluteObjectiveBetweenTwoCharmActions() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var charmed = player(2, RoleId.VILLAGER);
        var uncharmed = player(3, RoleId.WEREWOLF);
        charmed.charm();
        var all = List.of(flute, charmed, uncharmed);

        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        uncharmed.die();

        assertEquals(GameResult.Outcome.FLUTE_PLAYER, result(all, Set.of()).outcome());
    }

    @Test void aDeadFluteNeverWinsAndNoLongerBlocksTheVillage() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var village = player(2, RoleId.VILLAGER);
        village.charm();
        flute.die();

        var result = result(List.of(flute, village), Set.of());

        assertEquals(GameResult.Outcome.VILLAGE, result.outcome());
        assertEquals(Set.of(village.id()), result.winners());
    }

    @Test void infectionReplacesEitherPersonalObjectiveWithThePackObjective() {
        for (RoleId role : List.of(RoleId.FLUTE_PLAYER, RoleId.ABOMINABLE_SECTARIAN)) {
            var converted = grouped(1, role, 1);
            var village = grouped(2, RoleId.VILLAGER, 2);
            var deadWolf = grouped(3, RoleId.WEREWOLF, 2);
            converted.infect();
            converted.suppressPowers();
            village.die();
            deadWolf.die();
            var all = List.of(converted, village, deadWolf);

            assertEquals(WinConditionEvaluator.Objective.WOLVES,
                    evaluator.objectiveOf(converted, all, RuleProfile.THIERCELIEUX), role.name());
            var result = result(all, Set.of());
            assertEquals(GameResult.Outcome.WOLVES, result.outcome(), role.name());
            assertEquals(Set.of(converted.id(), deadWolf.id()), result.winners(), role.name());
        }
    }

    @Test void powerSuppressionDoesNotEraseAnAlreadyReachablePersonalObjective() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var village = player(2, RoleId.VILLAGER);
        village.charm();
        flute.suppressPowers();
        assertEquals(GameResult.Outcome.FLUTE_PLAYER, result(List.of(flute, village), Set.of()).outcome());

        var sectarian = grouped(3, RoleId.ABOMINABLE_SECTARIAN, 1);
        var opponent = grouped(4, RoleId.WEREWOLF, 2);
        opponent.die();
        sectarian.suppressPowers();
        assertEquals(GameResult.Outcome.ABOMINABLE_SECTARIAN,
                result(List.of(sectarian, opponent), Set.of()).outcome());
    }

    @Test void sectarianWinsAfterTheOpposingGroupDiesAndDoesNotRewardTheirSurvivingGroup() {
        var sectarian = grouped(1, RoleId.ABOMINABLE_SECTARIAN, 2);
        var ally = grouped(2, RoleId.VILLAGER, 2);
        var opponent = grouped(3, RoleId.WEREWOLF, 1);
        var deadSectarian = grouped(4, RoleId.ABOMINABLE_SECTARIAN, 2);
        deadSectarian.die();
        var all = List.of(sectarian, ally, opponent, deadSectarian);

        assertTrue(evaluator.evaluate(all, Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
        opponent.die();

        var result = result(all, Set.of(opponent.id()));
        assertEquals(GameResult.Outcome.ABOMINABLE_SECTARIAN, result.outcome());
        assertEquals(Set.of(sectarian.id()), result.winners());
        assertEquals(Set.of(opponent.id()), result.individualWinners());
    }

    @Test void aSectarianWithoutAGroupCannotClaimAnEmptyOpposingGroup() {
        var sectarian = player(1, RoleId.ABOMINABLE_SECTARIAN);
        var village = grouped(2, RoleId.VILLAGER, 1);

        assertTrue(evaluator.evaluate(List.of(sectarian, village), Set.of(),
                RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void anUnassignedParticipantBlocksTheSectarianEvenWhenAlreadyDead() {
        var sectarian = grouped(1, RoleId.ABOMINABLE_SECTARIAN, 1);
        var opponent = grouped(2, RoleId.WEREWOLF, 2);
        var missingGroup = player(3, RoleId.VILLAGER);
        opponent.die();
        missingGroup.die();

        assertTrue(evaluator.evaluate(List.of(sectarian, opponent, missingGroup), Set.of(),
                RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void aGroupThatNeverHadAnyOpponentDoesNotProduceASectarianWin() {
        var sectarian = grouped(1, RoleId.ABOMINABLE_SECTARIAN, 1);
        var village = grouped(2, RoleId.VILLAGER, 1);

        assertTrue(evaluator.evaluate(List.of(sectarian, village), Set.of(),
                RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void aServantAcquiringTheSectarianCardKeepsTheirOwnPublicGroupForVictory() {
        var servant = grouped(1, RoleId.DEVOTED_SERVANT, 1);
        var formerSectarian = grouped(2, RoleId.ABOMINABLE_SECTARIAN, 2);
        var ally = grouped(3, RoleId.VILLAGER, 1);
        servant.replaceRole(formerSectarian.role());
        formerSectarian.die();

        var result = result(List.of(servant, formerSectarian, ally), Set.of());

        assertEquals(GameResult.Outcome.ABOMINABLE_SECTARIAN, result.outcome());
        assertEquals(Set.of(servant.id()), result.winners());
        assertEquals(1, servant.sectarianGroup());
        assertEquals(2, formerSectarian.sectarianGroup());
    }

    @Test void competingCompletedPersonalObjectivesHaveNoImplicitIterationPriority() {
        var flute = grouped(1, RoleId.FLUTE_PLAYER, 1);
        var sectarian = grouped(2, RoleId.ABOMINABLE_SECTARIAN, 1);
        var opponent = grouped(3, RoleId.WEREWOLF, 2);
        sectarian.charm();
        opponent.die();

        assertTrue(evaluator.evaluate(List.of(flute, sectarian, opponent), Set.of(),
                RuleProfile.THIERCELIEUX).isEmpty());
        assertTrue(evaluator.evaluate(List.of(opponent, sectarian, flute), Set.of(),
                RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void aSoleLivingFluteCompletesTheObjectiveWithoutNeedingToCharmThemself() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var deadWolf = player(2, RoleId.WEREWOLF);
        deadWolf.die();

        var result = result(List.of(flute, deadWolf), Set.of());

        assertEquals(GameResult.Outcome.FLUTE_PLAYER, result.outcome());
        assertEquals(Set.of(flute.id()), result.winners());
    }

    @Test void anUnfinishedLivingPersonalObjectiveBlocksBothOrdinaryCampVictories() {
        var flute = player(1, RoleId.FLUTE_PLAYER);
        var wolf = player(2, RoleId.WEREWOLF);
        assertTrue(evaluator.evaluate(List.of(flute, wolf), Set.of(), RuleProfile.THIERCELIEUX).isEmpty());

        var village = player(3, RoleId.VILLAGER);
        assertTrue(evaluator.evaluate(List.of(flute, village), Set.of(), RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void aDeadSectarianNoLongerBlocksThePackOrSharesItsVictory() {
        var sectarian = grouped(1, RoleId.ABOMINABLE_SECTARIAN, 1);
        var wolf = grouped(2, RoleId.WEREWOLF, 2);
        sectarian.die();

        var result = result(List.of(sectarian, wolf), Set.of());

        assertEquals(GameResult.Outcome.WOLVES, result.outcome());
        assertEquals(Set.of(wolf.id()), result.winners());
    }

    @Test void classicIgnoresCharmAndPublicGroupsAndRetainsItsParityResult() {
        var wolf = player(1, RoleId.WEREWOLF);
        var village = player(2, RoleId.VILLAGER);
        var all = List.of(wolf, village);
        var original = evaluator.evaluate(all, Set.of(), RuleProfile.CLASSIC).orElseThrow();
        wolf.charm();
        village.charm();
        wolf.assignSectarianGroup(1);
        village.assignSectarianGroup(2);
        wolf.consumeJudgePower();
        village.consumeJudgePower();

        assertEquals(original, evaluator.evaluate(all, Set.of(), RuleProfile.CLASSIC).orElseThrow());
        assertEquals(GameResult.Outcome.WOLVES, original.outcome());
    }
}
