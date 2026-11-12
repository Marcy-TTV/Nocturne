package fr.marcy.nocturne.game.win;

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
    @Test void whiteAndOrdinaryWolfLoversCannotReachEitherFinalObjective(){
        var white=player(1,RoleId.WHITE_WOLF);var wolf=player(2,RoleId.WEREWOLF);
        white.link(wolf.id());wolf.link(white.id());
        var result=evaluator.evaluate(List.of(white,wolf),Set.of()).orElseThrow();
        assertEquals(GameResult.Outcome.DRAW,result.outcome());assertTrue(result.winners().isEmpty());
    }
    @Test void mixedWolfLoversAtParityCanStillWinByEliminatingANeutral(){
        var wolf=player(1,RoleId.WEREWOLF);var village=player(2,RoleId.VILLAGER);var jester=player(3,RoleId.JESTER);
        wolf.link(village.id());village.link(wolf.id());
        assertTrue(evaluator.evaluate(List.of(wolf,village,jester),Set.of()).isEmpty());
        jester.die();var result=evaluator.evaluate(List.of(wolf,village,jester),Set.of(jester.id())).orElseThrow();
        assertEquals(GameResult.Outcome.LOVERS,result.outcome());assertEquals(Set.of(wolf.id(),village.id()),result.winners());
        assertEquals(Set.of(jester.id()),result.individualWinners());
    }

}
