package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AdvancedRoleGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9041);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 10; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + (seat - 1)));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private Participant player(GameSession game, int seat) {
        return game.participants().get(id(seat));
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void attack(GameSession game, int target) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(target)), game.token()));
        }
    }

    private void voteFor(GameSession game, int target) {
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private long deathCount(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).count();
    }

    private void dawnWithout(GameSession game, int night, NightTurn forbidden) {
        until(game, current -> {
            assertFalse(current.night() == night && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == forbidden);
            return current.night() == night && current.phase() == GamePhase.DAWN;
        });
    }

    @Test void colossusWakesAfterTheWitchWithThePackAndPrivatelyChoosesOneCurrentWolf() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        assertFalse(act(game, 1, ActionType.COLOSSUS_REVENGE, id(2)));
        game.drainEvents();
        assertTrue(game.pass(id(3), game.token()));
        turn(game, NightTurn.COLOSSUS);
        List<GameEvent> awakening = events(game.drainEvents(), "colossus-turn");
        assertEquals(Set.of(id(1), id(2), id(8)), awakening.stream()
                .map(GameEvent::recipient).collect(Collectors.toSet()));
        assertEquals(Set.of(id(2), id(8)), Set.copyOf(game.eligibleTargets(id(1), ActionType.COLOSSUS_REVENGE)));
        assertFalse(act(game, 2, ActionType.COLOSSUS_REVENGE, id(8)));
        assertFalse(act(game, 1, ActionType.COLOSSUS_REVENGE));
        assertFalse(act(game, 1, ActionType.COLOSSUS_REVENGE, id(2), id(8)));
        assertFalse(act(game, 1, ActionType.COLOSSUS_REVENGE, id(4)));
        assertFalse(act(game, 1, ActionType.COLOSSUS_REVENGE, id(99)));
        ActionToken token = game.token();
        assertTrue(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(2)), token));
        assertFalse(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(8)), token));
        List<GameEvent> choice = events(game.drainEvents(), "colossus-choice");
        assertEquals(1, choice.size());
        assertEquals(id(1), choice.getFirst().recipient());
        assertTrue(game.nightClues(id(4)).stream().noneMatch(clue ->
                Set.of("colossus-turn", "colossus-choice").contains(clue.event().key())));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertFalse(player(game, 2).alive());
        assertTrue(player(game, 8).alive());
    }

    @Test void healingTheColossusCancelsItsRetaliationAndPackDisclosure() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF, 3, RoleId.WITCH));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.HEAL));
        dawnWithout(game, 1, NightTurn.COLOSSUS);
        assertTrue(player(game, 1).alive());
        assertTrue(events(game.drainEvents(), "colossus-turn").isEmpty());
    }

    @Test void guardingTheColossusCancelsItsRetaliationAndPackDisclosure() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF, 3, RoleId.GUARD));
        turn(game, NightTurn.GUARD);
        assertTrue(act(game, 3, ActionType.PROTECT, id(1)));
        attack(game, 1);
        game.drainEvents();
        dawnWithout(game, 1, NightTurn.COLOSSUS);
        assertTrue(player(game, 1).alive());
        assertTrue(events(game.drainEvents(), "colossus-turn").isEmpty());
    }

    @Test void poisonAloneKillsTheColossusWithoutRetaliation() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF, 3, RoleId.WITCH));
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        dawnWithout(game, 1, NightTurn.COLOSSUS);
        assertFalse(player(game, 1).alive());
        assertTrue(player(game, 2).alive());
        assertTrue(events(game.drainEvents(), "colossus-turn").isEmpty());
    }

    @Test void simultaneousBiteAndPoisonKeepColossusRetaliationButNeverDuplicateItsDeath() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        if (game.turn() == NightTurn.WITCH) assertTrue(game.pass(id(3), game.token()));
        turn(game, NightTurn.COLOSSUS);
        assertTrue(act(game, 1, ActionType.COLOSSUS_REVENGE, id(2)));
        phase(game, GamePhase.DAWN);
        assertEquals(1, deathCount(game.drainEvents(), 1));
        assertFalse(player(game, 2).alive());
    }

    @Test void healedBiteAndPoisonKillColossusWithoutRestoringACancelledRetaliation() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF, 3, RoleId.WITCH));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.HEAL));
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        dawnWithout(game, 1, NightTurn.COLOSSUS);
        assertEquals(1, deathCount(game.drainEvents(), 1));
        assertFalse(player(game, 1).alive());
        assertTrue(player(game, 2).alive());
    }

    @Test void motherSuppressionBeforeTheColossusWindowRemovesItsFutureRetaliation() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.POWERFUL_WOLF_MOTHER,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        game.drainEvents();
        dawnWithout(game, 1, NightTurn.COLOSSUS);
        assertFalse(player(game, 1).alive());
        assertTrue(events(game.drainEvents(), "colossus-turn").isEmpty());
        assertTrue(player(game, 2).alive());
    }

    @Test void anInfectedColossusIsExcludedFromCollectivePredation() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF));
        player(game, 1).infect();
        turn(game, NightTurn.PACK);
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
        assertFalse(act(game, 2, ActionType.PACK_VOTE, id(1)));
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
    }

    @Test void monkeyActsBeforeSeerAndCanInspectSeveralVillagersWithTheSameContext() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF, 6, RoleId.SEER));
        turn(game, NightTurn.SAVANT_MONKEY);
        assertFalse(act(game, 6, ActionType.INSPECT, id(2)));
        ActionToken token = game.token();
        game.drainEvents();
        for (int target : List.of(3, 4, 5)) {
            assertTrue(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(target)), token));
            assertEquals(token, game.token());
            assertTrue(player(game, 1).alive());
            assertEquals(NightTurn.SAVANT_MONKEY, game.turn());
        }
        List<GameEvent> inspected = events(game.drainEvents(), "monkey-inspect");
        assertEquals(3, inspected.size());
        assertTrue(inspected.stream().allMatch(event -> id(1).equals(event.recipient())
                && "VILLAGER".equals(event.values().get("role"))));
        assertTrue(game.pass(id(1), token));
        turn(game, NightTurn.SEER);
        assertFalse(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(7)), token));
        assertTrue(act(game, 6, ActionType.INSPECT, id(2)));
    }

    @Test void monkeyValidatesActorTargetsPauseAndStaleTokens() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.SAVANT_MONKEY);
        assertEquals(Set.of(ActionType.MONKEY_INSPECT), game.availableActions(id(1)));
        assertFalse(act(game, 3, ActionType.MONKEY_INSPECT, id(4)));
        assertFalse(act(game, 1, ActionType.MONKEY_INSPECT));
        assertFalse(act(game, 1, ActionType.MONKEY_INSPECT, id(3), id(4)));
        assertFalse(act(game, 1, ActionType.MONKEY_INSPECT, id(1)));
        assertFalse(act(game, 1, ActionType.MONKEY_INSPECT, id(99)));
        ActionToken token = game.token();
        assertTrue(game.pause());
        assertFalse(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(3)), token));
        assertTrue(game.resume());
        assertFalse(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(3)), token));
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(3)));
    }

    @Test void discoveringAWolfKillsMonkeyImmediatelyBeforeTheSeerAndRejectsAThirdClick() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.WITCH));
        turn(game, NightTurn.SAVANT_MONKEY);
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(5)));
        ActionToken token = game.token();
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(2)), token));
        assertFalse(player(game, 1).alive());
        turn(game, NightTurn.SEER);
        assertEquals(1, game.night());
        assertFalse(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(6)), token));
        assertTrue(game.availableActions(id(1)).isEmpty());
        List<GameEvent> failed = game.drainEvents();
        assertTrue(events(failed, "monkey-inspect").stream().allMatch(event -> id(1).equals(event.recipient())));
        List<GameEvent> screams = events(failed, "monkey-scream");
        assertEquals(1, screams.size());
        assertNull(screams.getFirst().recipient());
        assertTrue(screams.getFirst().values().isEmpty());
        turn(game, NightTurn.WITCH);
        assertFalse(game.eligibleTargets(id(4), ActionType.POISON).contains(id(1)));
        assertFalse(act(game, 4, ActionType.POISON, id(1)));
        assertFalse(act(game, 4, ActionType.HEAL, id(1)));
    }

    @Test void monkeyDiesFromAnInfectedVillageCardUsingCurrentCampRatherThanPrintedCard() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF, 3, RoleId.SEER));
        player(game, 3).infect();
        turn(game, NightTurn.SAVANT_MONKEY);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(3)));
        assertFalse(player(game, 1).alive());
        List<GameEvent> inspection = events(game.drainEvents(), "monkey-inspect");
        assertEquals(1, inspection.size());
        assertEquals("SEER", inspection.getFirst().values().get("role"));
        assertEquals(id(1), inspection.getFirst().recipient());
    }

    @Test void aNonWolfSolitaryCardEndsMonkeySequenceWithoutKillingIt() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF,
                3, RoleId.FLUTE_PLAYER, 4, RoleId.SEER));
        turn(game, NightTurn.SAVANT_MONKEY);
        ActionToken token = game.token();
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(3)));
        assertTrue(player(game, 1).alive());
        turn(game, NightTurn.SEER);
        assertFalse(game.submit(id(1), ActionType.MONKEY_INSPECT, List.of(id(5)), token));
        assertEquals(Camp.NEUTRAL, player(game, 3).activeCamp());
    }

    @Test void monkeyInspectionKnowledgeIsPrivateAndSurvivesReconnectionWithoutRearming() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.SAVANT_MONKEY);
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(3)));
        assertTrue(game.pass(id(1), game.token()));
        game.disconnect(id(1));
        assertTrue(game.join(id(1), "Joueur0"));
        assertTrue(game.nightClues(id(1)).stream().anyMatch(clue -> "monkey-inspect".equals(clue.event().key())));
        assertTrue(game.nightClues(id(3)).stream().noneMatch(clue ->
                Set.of("monkey-inspect", "monkey-continue").contains(clue.event().key())));
        dawnWithout(game, 2, NightTurn.SAVANT_MONKEY);
        assertTrue(game.availableActions(id(1)).isEmpty());
    }

    @Test void firstEffectiveWolfAttackRevealsPuppetAndRemovesSpeechWhileKeepingItsVote() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF));
        assertTrue(game.canSpeak(id(1)));
        assertTrue(game.revealedRole(id(1)).isEmpty());
        attack(game, 1);
        game.drainEvents();
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertEquals(RoleId.PUPPET_MASTER, game.revealedRole(id(1)).orElseThrow());
        assertFalse(game.canSpeak(id(1)));
        List<GameEvent> reveal = events(game.drainEvents(), "puppet-revealed");
        assertEquals(1, reveal.size());
        assertNull(reveal.getFirst().recipient());
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(game.availableActions(id(1)).contains(ActionType.VOTE));
        assertTrue(act(game, 1, ActionType.VOTE, id(3)));
        assertFalse(game.canSpeak(id(1)));
    }

    @Test void aGuardedAttackDoesNotConsumePuppetResistanceOrRevealItsCard() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF, 3, RoleId.GUARD));
        turn(game, NightTurn.GUARD);
        assertTrue(act(game, 3, ActionType.PROTECT, id(1)));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertTrue(game.canSpeak(id(1)));
        assertTrue(game.revealedRole(id(1)).isEmpty());
        turn(game, 2, NightTurn.PACK);
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertFalse(game.canSpeak(id(1)));
        assertEquals(RoleId.PUPPET_MASTER, game.revealedRole(id(1)).orElseThrow());
    }

    @Test void aHealedAttackDoesNotConsumePuppetResistanceOrRevealItsCard() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF, 3, RoleId.WITCH));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.HEAL));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertTrue(game.canSpeak(id(1)));
        assertTrue(game.revealedRole(id(1)).isEmpty());
        turn(game, 2, NightTurn.PACK);
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertFalse(game.canSpeak(id(1)));
    }

    @Test void reconnectingDoesNotRestorePuppetSpeechOrItsConsumedResistance() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        game.disconnect(id(1));
        assertTrue(game.join(id(1), "Joueur0"));
        assertFalse(game.canSpeak(id(1)));
        assertEquals(RoleId.PUPPET_MASTER, game.revealedRole(id(1)).orElseThrow());
        turn(game, 2, NightTurn.PACK);
        attack(game, 1);
        game.drainEvents();
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertEquals(1, deathCount(game.drainEvents(), 1));
    }

    @Test void villageVerdictKillsPuppetWithoutInvokingItsWolfResistance() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF));
        voteFor(game, 1);
        until(game, current -> !player(current, 1).alive());
        assertFalse(player(game, 1).alive());
        assertTrue(events(game.drainEvents(), "puppet-revealed").isEmpty());
    }

    @Test void motherSuppressionBeforeDawnPreventsPuppetSurvivalAndRevelation() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.POWERFUL_WOLF_MOTHER,
                8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        game.drainEvents();
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertTrue(events(game.drainEvents(), "puppet-revealed").isEmpty());
    }

    @Test void servantCannotAcquireThePubliclyRevealedPuppetCard() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF,
                3, RoleId.DEVOTED_SERVANT));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertEquals(RoleId.PUPPET_MASTER, game.revealedRole(id(1)).orElseThrow());
        voteFor(game, 1);
        until(game, current -> {
            assertNotEquals(GamePhase.SERVANT_CHOICE, current.phase());
            return !player(current, 1).alive();
        });
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 3).role());
        assertFalse(act(game, 3, ActionType.SERVE));
    }

    @Test void motherActsAfterPackBeforeWitchAndPrivatelySuppressesOneVillagePower() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.WITCH, 5, RoleId.VILLAGER));
        turn(game, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(2)));
        attack(game, 6);
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertEquals(Set.of(ActionType.MOTHER_SUPPRESS), game.availableActions(id(1)));
        assertFalse(act(game, 4, ActionType.POISON, id(2)));
        assertFalse(act(game, 2, ActionType.MOTHER_SUPPRESS, id(3)));
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS));
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3), id(4)));
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, id(99)));
        ActionToken token = game.token();
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.MOTHER_SUPPRESS, List.of(id(3)), token));
        assertFalse(game.submit(id(1), ActionType.MOTHER_SUPPRESS, List.of(id(4)), token));
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertEquals(RoleId.SEER, player(game, 3).initialRole());
        assertTrue(game.nightClues(id(3)).stream().anyMatch(clue -> "inspect".equals(clue.event().key())));
        List<GameEvent> emitted = game.drainEvents();
        assertEquals(List.of(id(1)), events(emitted, "mother-choice").stream().map(GameEvent::recipient).toList());
        assertEquals(List.of(id(3)), events(emitted, "mother-targeted").stream().map(GameEvent::recipient).toList());
        assertTrue(game.nightClues(id(5)).stream().noneMatch(clue ->
                Set.of("mother-choice", "mother-targeted").contains(clue.event().key())));
        turn(game, NightTurn.WITCH);
        assertTrue(game.availableActions(id(4)).contains(ActionType.HEAL));
    }

    @Test void motherHasOneCalendarWindowInEachOfTheFirstTwoNightsAndNoneOnTheThird() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.GUARD));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        turn(game, 2, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(4)));
        dawnWithout(game, 3, NightTurn.POWERFUL_WOLF_MOTHER);
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertEquals(RoleId.VILLAGER, player(game, 4).role());
    }

    @Test void motherMayDesignateItselfOrAnotherWolfWithoutChangingTheirCardsOrCamp() {
        for (int target : List.of(1, 2)) {
            GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF));
            turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
            assertTrue(game.eligibleTargets(id(1), ActionType.MOTHER_SUPPRESS).contains(id(target)));
            assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(target)));
            assertEquals(RoleId.POWERFUL_WOLF_MOTHER, player(game, 1).role());
            assertEquals(RoleId.WEREWOLF, player(game, 2).role());
            assertTrue(player(game, target).wolfAligned());
            assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        }
    }

    @Test void motherDoesNotEraseANonWolfSolitaryObjectiveOrItsPower() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.FLUTE_PLAYER));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        assertEquals(RoleId.FLUTE_PLAYER, player(game, 3).role());
        assertEquals(Camp.NEUTRAL, player(game, 3).activeCamp());
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 3, ActionType.CHARM, id(4)));
        assertTrue(player(game, 4).charmed());
    }

    @Test void motherKeepsExistingLoveAndCharmWhenRemovingTheVillagePower() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.CUPID));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 4, ActionType.CUPID, id(3), id(5)));
        player(game, 3).charm();
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertTrue(player(game, 3).lovers().contains(id(5)));
        assertTrue(player(game, 5).lovers().contains(id(3)));
        assertTrue(player(game, 3).charmed());
    }

    @Test void motherDoesNotRemoveAnInfectedVillageCardsCurrentPackMembership() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER));
        player(game, 3).infect();
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        assertTrue(player(game, 3).infected());
        assertTrue(player(game, 3).wolfAligned());
        assertEquals(RoleId.SEER, player(game, 3).role());
    }

    @Test void neutralizedSeerStillHasAMaskedCallWithoutBeingAbleToInspectAgain() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        turn(game, 2, NightTurn.SEER);
        assertTrue(game.availableActions(id(3)).isEmpty());
        assertFalse(act(game, 3, ActionType.INSPECT, id(2)));
        turn(game, 2, NightTurn.PACK);
    }

    @Test void motherSuppressionRemovesAnIdiotsFutureVillageGrace() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.IDIOT));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        voteFor(game, 3);
        until(game, current -> !player(current, 3).alive());
        assertFalse(player(game, 3).idiotRevealed());
    }

    @Test void motherSuppressionRemovesAHuntersFutureDeathReaction() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.HUNTER));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));
        voteFor(game, 3);
        until(game, current -> !player(current, 3).alive());
        assertFalse(game.availableActions(id(3)).contains(ActionType.SHOOT));
        assertFalse(act(game, 3, ActionType.SHOOT, id(2)));
        assertTrue(player(game, 2).alive());
    }

    @Test void servantAcquiringMotherAfterNightTwoGetsNoThirdCalendarOpportunity() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.POWERFUL_WOLF_MOTHER,
                8, RoleId.WEREWOLF));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(game.pass(id(2), game.token()));
        turn(game, 2, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(game.pass(id(2), game.token()));
        voteFor(game, 2);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.POWERFUL_WOLF_MOTHER, player(game, 1).role());
        assertTrue(player(game, 1).wolfAligned());
        dawnWithout(game, 3, NightTurn.POWERFUL_WOLF_MOTHER);
    }
}
