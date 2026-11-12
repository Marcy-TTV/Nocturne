package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

class SimulationRunTest {
    private static final UUID HUMAN = new UUID(1, 2);
    private static final Map<RoleId, Integer> ROLES = new RoleAssignmentService().preset(12);

    @ParameterizedTest
    @EnumSource(BotBehavior.class)
    void botsPlayToAReproducibleActualOutcome(BotBehavior behavior) {
        var first = create(behavior, 25L, false);
        var replay = create(behavior, 25L, false);
        finish(first);
        finish(replay);

        assertEquals(first.session().result(), replay.session().result());
        assertEquals(first.log(), replay.log());
        assertTrue(first.log().stream().anyMatch(line -> line.contains("PACK_VOTE")));
        assertTrue(first.log().stream().anyMatch(line -> line.startsWith("death ")));
        assertNotEquals(GameResult.Outcome.FORCED, first.session().result().outcome());
        assertEquals(12, first.aliveBots() + first.deadBots());
    }

    @Test
    void aHumanCanUseTheRealActionValidatorWithoutMutatingTheLiveLobby() {
        var live = new GameSession(SimulationPreset.minimalRules(), 25L);
        assertTrue(live.join(HUMAN, "Testeur"));
        var run = humanSeer();
        assertNotEquals(live.sessionId(), run.session().sessionId());
        assertFalse(run.isBot(HUMAN));
        assertEquals(11, run.aliveBots());

        for (int i = 0; i < 10 && run.session().turn() != NightTurn.SEER; i++) assertTrue(run.step());
        assertEquals(NightTurn.SEER, run.session().turn());
        assertTrue(run.pendingActions().get(HUMAN).contains(ActionType.INSPECT));
        UUID target = run.session().eligibleTargets(HUMAN, ActionType.INSPECT).getFirst();
        assertFalse(run.submit(ActionType.INSPECT, List.of(HUMAN), run.session().token()));
        assertTrue(run.submit(ActionType.INSPECT, List.of(target), run.session().token()));
        assertTrue(run.drainEvents().stream()
                .anyMatch(event -> event.key().equals("inspect") && HUMAN.equals(event.recipient())));
        assertEquals(GamePhase.LOBBY, live.phase());
        assertNull(live.participants().get(HUMAN).role());
        assertEquals(1, live.participants().size());
    }

    @Test
    void accelerationPreservesTheFullHumanActionWindow() {
        var run = humanSeer();
        assertTrue(run.advance(100, true));
        assertEquals(NightTurn.SEER, run.session().turn());
        assertTrue(run.pendingActions().get(HUMAN).contains(ActionType.INSPECT));
        int window = run.session().phaseDuration();
        assertEquals(window, run.session().remainingSeconds());
        assertTrue(run.advance(100, true));
        assertEquals(window - 1, run.session().remainingSeconds());
    }

    @Test
    void pauseFreezesTimeAndStepAdvancesOneWindowWhileRemainingPaused() {
        var run = create(BotBehavior.STANDARD, 25L, false);
        assertTrue(run.pause());
        int remaining = run.session().remainingSeconds();
        assertFalse(run.advance(80));
        assertEquals(remaining, run.session().remainingSeconds());
        assertTrue(run.step());
        assertTrue(run.paused());
        assertTrue(run.resume());
        assertEquals(GamePhase.NIGHT_TRANSITION, run.session().phase());
        assertEquals(run.session().phaseDuration(), run.session().remainingSeconds());
    }

    @Test
    void resumingDoesNotMakeBotsCastTheSameBallotAgain() {
        var run = create(BotBehavior.STANDARD, 25L, false);
        for (int i = 0; i < 10 && run.session().turn() != NightTurn.PACK; i++) assertTrue(run.step());
        assertEquals(NightTurn.PACK, run.session().turn());
        assertTrue(run.advance(1));
        Map<UUID, Integer> votes = run.session().voteCounts();
        assertTrue(votes.values().stream().anyMatch(total -> total > 0));
        assertTrue(run.pause());
        assertTrue(run.resume());
        assertTrue(run.advance(1));
        assertEquals(votes, run.session().voteCounts());
    }

    @Test
    void stoppedSimulationCannotContinueOrAcceptHumanActions() {
        var run = create(BotBehavior.STANDARD, 25L, true);
        assertTrue(run.pause());
        run.stop();
        assertEquals(GameResult.Outcome.FORCED, run.session().result().outcome());
        assertFalse(run.paused());
        assertFalse(run.resume());
        assertFalse(run.advance(100));
        assertFalse(run.step());
        assertFalse(run.pass(run.session().token()));
        assertTrue(run.pendingActions().isEmpty());
        assertTrue(run.drainEvents().stream().anyMatch(event -> event.key().equals("game-end")));
        assertTrue(run.drainEvents().isEmpty());
    }

    private static SimulationRun create(BotBehavior behavior, long seed, boolean human) {
        return new SimulationRun(SimulationPreset.minimalRules(), seed, ROLES,
                human ? HUMAN : null, human ? "Testeur" : null, behavior);
    }

    private static SimulationRun humanSeer() {
        return LongStream.range(0, 100).mapToObj(seed -> create(BotBehavior.STANDARD, seed, true))
                .filter(candidate -> candidate.session().participants().get(HUMAN).role() == RoleId.SEER)
                .findFirst().orElseThrow();
    }

    private static void finish(SimulationRun run) {
        for (int i = 0; i < 500 && !run.finished(); i++) assertTrue(run.step());
        assertTrue(run.finished(), "Simulation did not reach a result");
    }
}
