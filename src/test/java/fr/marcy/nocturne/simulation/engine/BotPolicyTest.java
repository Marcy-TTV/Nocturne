package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Candidate;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Decision;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BotPolicyTest {
    private static final UUID ACTOR = new UUID(0, 1);
    private static final Candidate ALPHA = new Candidate(new UUID(0, 2), "Alpha");
    private static final Candidate BETA = new Candidate(new UUID(0, 3), "Beta");
    private static final Candidate GAMMA = new Candidate(new UUID(0, 4), "Gamma");
    private static final Candidate DELTA = new Candidate(new UUID(0, 5), "Delta");

    @Test
    void packVotesRallyMajorityAndCleanUpAcrossCancellationsDeathsAndPhases() {
        List<Candidate> villagers = List.of(ALPHA, BETA, GAMMA, DELTA);
        Map<ActionType, List<Candidate>> options = Map.of(ActionType.PACK_VOTE, villagers);

        for (BotBehavior behavior : List.of(BotBehavior.STRATEGIC, BotBehavior.STANDARD)) {
            BotPolicy policy = new BotPolicy(behavior, 77L, 2, true);
            policy.observe(new GameEvent("role", ACTOR, Map.of("role", RoleId.WEREWOLF.name())));
            policy.observe(new GameEvent("pack", ACTOR, Map.of("members", "WolfA, WolfB, WolfC")));

            // WolfA selects Gamma, WolfC selects Beta, WolfB switches to Gamma -> Gamma leads 2-1.
            policy.observe(new GameEvent("selection", ACTOR, Map.of("voter", "WolfA", "target", "Gamma")));
            policy.observe(new GameEvent("selection", ACTOR, Map.of("voter", "WolfC", "target", "Beta")));
            policy.observe(new GameEvent("pack-changed", ACTOR, Map.of("voter", "WolfB", "target", "Gamma")));

            for (int i = 0; i < 25; i++) {
                Decision decision = policy.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, options);
                assertNotNull(decision);
                assertEquals(List.of(GAMMA.id()), decision.targets(),
                        behavior + " doit rallier la cible majoritaire de la meute (Gamma).");
            }

            // WolfA cancels and WolfB abstains -> Beta now leads 1-0.
            policy.observe(new GameEvent("pack-cancelled", ACTOR, Map.of("voter", "WolfA", "target", "—")));
            policy.observe(new GameEvent("pack-abstained", ACTOR, Map.of("voter", "WolfB", "target", "—")));
            assertEquals(Map.of("WolfC", "Beta"), policy.packVotes());

            Decision afterCancel = policy.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, options);
            assertNotNull(afterCancel);
            assertEquals(List.of(BETA.id()), afterCancel.targets());

            // Death removes target/voter from tracked votes, and DAWN clears remaining pack votes.
            policy.observe(new GameEvent("selection", ACTOR, Map.of("voter", "WolfA", "target", "Delta")));
            policy.observe(new GameEvent("death", null, Map.of("player", "Beta", "cause", "HUNTER")));
            assertFalse(policy.packVotes().containsValue("Beta"));
            assertTrue(policy.packVotes().containsValue("Delta"));

            policy.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAWN.name())));
            assertTrue(policy.packVotes().isEmpty());
        }
    }

    @Test
    void anAbandonedVotersBallotStopsCountingButTheRavenMarkRemains() {
        var policy = new BotPolicy(BotBehavior.STRATEGIC, 8L, 1, false, BotPolicy.Version.V1);
        policy.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_DISCUSSION.name())));
        policy.observe(new GameEvent("raven", null, Map.of("player", "Beta")));
        policy.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_VOTE.name())));
        policy.observe(new GameEvent("vote", null, Map.of("voter", "Alpha", "target", "Beta")));
        policy.observe(new GameEvent("vote", null, Map.of("voter", "Gamma", "target", "Beta")));
        assertEquals(Map.of("Beta", 4), policy.publicVotes());
        policy.observe(new GameEvent("death", null, Map.of("player", "Alpha", "cause", "ABANDON")));
        assertEquals(Map.of("Beta", 3), policy.publicVotes());
        policy.observe(new GameEvent("death", null, Map.of("player", "Gamma", "cause", "ABANDON")));
        assertEquals(Map.of("Beta", 2), policy.publicVotes());
    }

    @Test
    void strategicWitchUsesPoisonOnEnemyPublicSuspectOrFromNightTwo() {
        List<Candidate> targets = List.of(ALPHA, BETA, GAMMA);
        Map<ActionType, List<Candidate>> poisonOnly = Map.of(ActionType.POISON, targets);

        BotPolicy witch = new BotPolicy(BotBehavior.STRATEGIC, 123L, 1, true, BotPolicy.Version.V1);
        witch.observe(new GameEvent("role", ACTOR, Map.of("role", RoleId.WITCH.name())));

        // Night 1 without known enemy or public accusation: saves death potion.
        assertNull(witch.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, poisonOnly));

        // Mayor election ballots are NOT hostile accusations and must not trigger poison.
        witch.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.MAYOR_ELECTION.name())));
        witch.observe(new GameEvent("vote", null, Map.of("voter", "Alpha", "target", "Beta")));
        assertTrue(witch.publicVotes().isEmpty());
        assertNull(witch.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, poisonOnly));

        // Public accusation (Raven mark + day vote) triggers poison and prioritizes the top suspect.
        witch.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_DISCUSSION.name())));
        witch.observe(new GameEvent("raven", null, Map.of("player", "Gamma")));
        witch.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_VOTE.name())));
        witch.observe(new GameEvent("vote", null, Map.of("voter", "Alpha", "target", "Beta")));
        witch.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.NIGHT_TRANSITION.name())));

        assertEquals(2, witch.publicVotes().get("Gamma"));
        assertEquals(1, witch.publicVotes().get("Beta"));

        Decision onSuspect = witch.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, poisonOnly);
        assertNotNull(onSuspect);
        assertEquals(ActionType.POISON, onSuspect.action());
        assertEquals(List.of(GAMMA.id()), onSuspect.targets());

        // Dawn clears previous day's public accusations; on Night >= 2 Witch still uses poison proactively.
        witch.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAWN.name())));
        assertTrue(witch.publicVotes().isEmpty());

        Decision onNightTwo = witch.choose(GamePhase.NIGHT_ACTIONS, 2, ACTOR, poisonOnly);
        assertNotNull(onNightTwo);
        assertEquals(ActionType.POISON, onNightTwo.action());
        assertTrue(targets.stream().anyMatch(c -> c.id().equals(onNightTwo.targets().getFirst())));

        // End-to-end check inside SimulationRun: STRATEGIC Witch uses POISON in real simulated matches.
        boolean poisonObserved = false;
        Map<RoleId, Integer> roles = Map.of(
                RoleId.WEREWOLF, 2,
                RoleId.WITCH, 1,
                RoleId.GUARD, 1,
                RoleId.VILLAGER, 4
        );
        for (long seed = 1L; seed <= 25L && !poisonObserved; seed++) {
            SimulationRun run = new SimulationRun(SimulationPreset.minimalRules(), seed, roles, null, null, BotBehavior.STRATEGIC);
            while (!run.finished()) {
                if (!run.step()) run.advance(1);
            }
            poisonObserved = run.drainEvents().stream().anyMatch(ev -> "potion-death".equals(ev.key()));
        }
        assertTrue(poisonObserved, "La Sorcière STRATEGIC doit effectivement utiliser sa potion de mort en simulation.");
    }

    @Test
    void observationsDoNotExposeIndividualBallotsOrAnotherPlayersVision() {
        var witch = strategic(1, RoleId.WITCH);
        phase(witch, GamePhase.DAY_VOTE);
        BotPolicy.observePublic(new GameEvent("vote", null, Map.of("voter", "Beta", "target", "Alpha")),
                true, List.of(witch));
        var anotherPlayersVision = new GameEvent("inspect", BETA.id(), Map.of("target", "Alpha", "role", "WEREWOLF"));
        BotPolicy.observePublic(anotherPlayersVision, true, List.of(witch));
        witch.observePrivate(ACTOR, anotherPlayersVision);

        assertTrue(witch.publicVotes().isEmpty());
        assertNull(witch.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, Map.of(ActionType.POISON, List.of(ALPHA))));
    }

    @Test
    void strategicWitchRetainsPublishedEliminationTalliesAcrossNights() {
        var witch = strategic(1, RoleId.WITCH);
        phase(witch, GamePhase.MAYOR_ELECTION);
        result(witch, "Alpha : 9 · Beta : 1");
        var options = Map.of(ActionType.POISON, List.of(ALPHA, BETA, GAMMA));
        assertNull(witch.choose(GamePhase.NIGHT_ACTIONS, 1, ACTOR, options));
        phase(witch, GamePhase.DAY_VOTE);
        result(witch, "Alpha : 1 · Beta : 8 · Gamma : 1");
        phase(witch, GamePhase.NIGHT_TRANSITION);
        phase(witch, GamePhase.DAWN);
        assertEquals(List.of(BETA.id()), witch.choose(GamePhase.NIGHT_ACTIONS, 2, ACTOR, options).targets());
    }

    @Test
    void boldWolfCanDistanceItselfFromAnExposedPackmateButPrudentWolfKeepsCoveringIt() {
        var bold = strategic(3, RoleId.WEREWOLF);
        var prudent = strategic(1, RoleId.WEREWOLF);
        for (var bot : List.of(bold, prudent)) {
            bot.observePrivate(ACTOR, new GameEvent("pack", ACTOR, Map.of("members", "Self, Alpha")));
            phase(bot, GamePhase.DAY_VOTE);
            result(bot, "Alpha : 4 · Beta : 1 · Gamma : 5");
        }
        var options = Map.of(ActionType.VOTE, List.of(ALPHA, BETA));
        assertEquals(List.of(ALPHA.id()), bold.choose(GamePhase.DAY_VOTE, 2, ACTOR, options).targets());
        assertEquals(List.of(BETA.id()), prudent.choose(GamePhase.DAY_VOTE, 2, ACTOR, options).targets());
    }

    private static BotPolicy strategic(int seat, RoleId role) {
        var bot = new BotPolicy(BotBehavior.STRATEGIC, 7, seat);
        bot.observePrivate(ACTOR, new GameEvent("role", ACTOR, Map.of("role", role.name())));
        return bot;
    }

    private static void phase(BotPolicy bot, GamePhase phase) {
        BotPolicy.observePublic(new GameEvent("phase", null, Map.of("phase", phase.name())), true, List.of(bot));
    }

    private static void result(BotPolicy bot, String totals) {
        BotPolicy.observePublic(new GameEvent("vote-results", null, Map.of("totals", totals)), true, List.of(bot));
    }

    @Test
    void loverIsProtectedAgainstAllHostileActionsAndFavoredInMayorElection() {
        Candidate selfCandidate = new Candidate(ACTOR, "Self");
        List<Candidate> candidates = List.of(ALPHA, BETA, selfCandidate);

        for (BotBehavior behavior : List.of(BotBehavior.STANDARD, BotBehavior.STRATEGIC)) {
            for (boolean vary : List.of(false, true)) {
                BotPolicy policy = new BotPolicy(behavior, 512L, 1, vary);
                policy.observe(new GameEvent("role", ACTOR, Map.of("role", RoleId.WHITE_WOLF.name())));
                policy.observe(new GameEvent("pack", ACTOR, Map.of("members", "Self, Alpha")));
                policy.observe(new GameEvent("lovers", ACTOR, Map.of("partner", "Alpha")));
                // Even if packmates target Alpha or public accuses Alpha, bot must never harm its lover Alpha.
                policy.observe(new GameEvent("selection", ACTOR, Map.of("voter", "Beta", "target", "Alpha")));
                policy.observe(new GameEvent("raven", null, Map.of("player", "Alpha")));

                for (ActionType hostile : List.of(
                        ActionType.PACK_VOTE,
                        ActionType.WHITE_KILL,
                        ActionType.POISON,
                        ActionType.SHOOT,
                        ActionType.RAVEN
                )) {
                    for (int i = 0; i < 20; i++) {
                        Decision decision = policy.choose(GamePhase.NIGHT_ACTIONS, 3, ACTOR, Map.of(hostile, candidates));
                        assertNotNull(decision);
                        assertEquals(List.of(BETA.id()), decision.targets(),
                                behavior + " (vary=" + vary + ") ne doit jamais cibler son amoureux sur " + hostile);
                    }
                }

                // Hostile DAY_VOTE and day TIE_BREAK must also spare Alpha.
                policy.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_VOTE.name())));
                for (GamePhase votePhase : List.of(GamePhase.DAY_VOTE, GamePhase.TIE_BREAK)) {
                    for (int i = 0; i < 20; i++) {
                        Decision decision = policy.choose(votePhase, 2, ACTOR, Map.of(ActionType.VOTE, candidates));
                        assertNotNull(decision);
                        assertEquals(List.of(BETA.id()), decision.targets(),
                                behavior + " ne doit jamais voter contre son amoureux en " + votePhase);
                    }
                }
            }
        }

        // In MAYOR_ELECTION, STRATEGIC actively favors lover over allies and self.
        BotPolicy strategicMayor = new BotPolicy(BotBehavior.STRATEGIC, 99L, 1, true);
        strategicMayor.observe(new GameEvent("role", ACTOR, Map.of("role", RoleId.WEREWOLF.name())));
        strategicMayor.observe(new GameEvent("pack", ACTOR, Map.of("members", "Self, Beta")));
        strategicMayor.observe(new GameEvent("lovers", ACTOR, Map.of("partner", "Alpha")));
        strategicMayor.observe(new GameEvent("phase", null, Map.of("phase", GamePhase.MAYOR_ELECTION.name())));

        Decision mayorChoice = strategicMayor.choose(GamePhase.MAYOR_ELECTION, 1, ACTOR, Map.of(ActionType.VOTE, candidates));
        assertNotNull(mayorChoice);
        assertEquals(List.of(ALPHA.id()), mayorChoice.targets());
    }

    @ParameterizedTest
    @EnumSource(BotBehavior.class)
    void allFourPoliciesAreStrictlyDeterministicForIdenticalSeeds(BotBehavior behavior) {
        List<Candidate> pool = List.of(ALPHA, BETA, GAMMA, DELTA);
        for (boolean vary : List.of(false, true)) {
            BotPolicy first = new BotPolicy(behavior, 20260417L, 3, vary);
            BotPolicy second = new BotPolicy(behavior, 20260417L, 3, vary);

            List<GameEvent> events = List.of(
                    new GameEvent("role", ACTOR, Map.of("role", RoleId.WEREWOLF.name())),
                    new GameEvent("pack", ACTOR, Map.of("members", "Self, Beta")),
                    new GameEvent("lovers", ACTOR, Map.of("partner", "Alpha")),
                    new GameEvent("selection", ACTOR, Map.of("voter", "Beta", "target", "Gamma")),
                    new GameEvent("phase", null, Map.of("phase", GamePhase.DAY_VOTE.name())),
                    new GameEvent("vote", null, Map.of("voter", "Beta", "target", "Delta"))
            );
            events.forEach(first::observe);
            events.forEach(second::observe);

            List<Decision> firstDecisions = new ArrayList<>();
            List<Decision> secondDecisions = new ArrayList<>();
            for (int round = 1; round <= 15; round++) {
                firstDecisions.add(first.choose(GamePhase.NIGHT_ACTIONS, round, ACTOR, Map.of(ActionType.PACK_VOTE, pool)));
                secondDecisions.add(second.choose(GamePhase.NIGHT_ACTIONS, round, ACTOR, Map.of(ActionType.PACK_VOTE, pool)));
                firstDecisions.add(first.choose(GamePhase.DAY_VOTE, round, ACTOR, Map.of(ActionType.VOTE, pool)));
                secondDecisions.add(second.choose(GamePhase.DAY_VOTE, round, ACTOR, Map.of(ActionType.VOTE, pool)));
            }
            assertEquals(firstDecisions, secondDecisions);
        }
    }
}
