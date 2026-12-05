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

import static org.junit.jupiter.api.Assertions.*;

class TransformationGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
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
        for (RoleId role : reserve) composition.merge(role, 1, Integer::sum);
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
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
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

    private void attack(GameSession game, int seat) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(seat)), game.token()));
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

    private List<GameEvent> deaths(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).toList();
    }

    @Test void thiefReserveIsPrivateAndAcquiredSeerActsDuringTheSameNight() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.VILLAGER);
        game.drainEvents();
        turn(game, NightTurn.THIEF);

        assertTrue(game.pendingRoleChoice(id(1)));
        assertEquals(Set.of(RoleId.SEER, RoleId.VILLAGER), Set.copyOf(game.roleChoices(id(1))));
        assertFalse(game.roleChoiceRequired(id(1)));
        assertTrue(game.roleChoices(id(3)).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> game.roleChoices(id(1)).clear());
        List<GameEvent> reserves = events(game.drainEvents(), "thief-reserve");
        assertEquals(1, reserves.size());
        assertEquals(id(1), reserves.getFirst().recipient());
        assertFalse(game.chooseRole(id(3), RoleId.SEER, game.token()));
        assertFalse(game.chooseRole(id(1), RoleId.WHITE_WOLF, game.token()));
        ActionToken choiceToken = game.token();

        assertTrue(game.chooseRole(id(1), RoleId.SEER, choiceToken));

        assertEquals(RoleId.THIEF, player(game, 1).initialRole());
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(game.chooseRole(id(1), RoleId.VILLAGER, choiceToken));
        turn(game, NightTurn.SEER);
        assertTrue(act(game, 1, ActionType.INSPECT, id(2)));
        List<GameEvent> accepted = game.drainEvents();
        assertEquals(id(1), events(accepted, "thief-role").getFirst().recipient());
        assertEquals("WEREWOLF", events(accepted, "inspect").getFirst().values().get("role"));
        assertTrue(accepted.stream().filter(event -> event.key().equals("role"))
                .allMatch(event -> id(1).equals(event.recipient())));
        assertTrue(game.chronicle().stream().noneMatch(entry -> entry.key().contains("thief")));
    }

    @Test void thiefMayKeepItsCardOnceWhenAtLeastOneReserveCardIsNotAWolf() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.VILLAGER);
        turn(game, NightTurn.THIEF);
        assertTrue(game.pass(id(1), game.token()));
        assertEquals(RoleId.THIEF, player(game, 1).role());
        turn(game, 2, NightTurn.PACK);
        assertFalse(game.pendingRoleChoice(id(1)));
        assertTrue(game.roleChoices(id(1)).isEmpty());
        assertFalse(game.chooseRole(id(1), RoleId.SEER, game.token()));
    }

    @Test void twoWolfReserveCardsForceARealThiefChoice() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.WEREWOLF, RoleId.WEREWOLF);
        turn(game, NightTurn.THIEF);
        assertTrue(game.roleChoiceRequired(id(1)));
        assertFalse(game.pass(id(1), game.token()));
        assertTrue(game.chooseRole(id(1), RoleId.WEREWOLF, game.token()));
        assertTrue(player(game, 1).wolfAligned());
        turn(game, NightTurn.PACK);
        assertEquals(Set.of(ActionType.PACK_VOTE), game.availableActions(id(1)));
        assertFalse(game.eligibleTargets(id(1), ActionType.PACK_VOTE).contains(id(2)));
    }

    @Test void mandatoryThiefChoiceTimesOutIntoPauseAndResumesWithAFullChoiceWindow() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.WEREWOLF, RoleId.WEREWOLF);
        turn(game, NightTurn.THIEF);
        ActionToken expired = game.token();
        int duration = game.phaseDuration();

        for (int second = 0; second < duration; second++) game.tick();

        assertEquals(GamePhase.PAUSED, game.phase());
        assertEquals(RoleId.THIEF, player(game, 1).role());
        assertFalse(game.chooseRole(id(1), RoleId.WEREWOLF, expired));
        for (int second = 0; second < 20; second++) game.tick();
        assertEquals(GamePhase.PAUSED, game.phase());
        assertTrue(game.resume());
        assertEquals(NightTurn.THIEF, game.turn());
        assertEquals(duration, game.remainingSeconds());
        assertTrue(game.roleChoiceRequired(id(1)));
        assertFalse(game.chooseRole(id(1), RoleId.WEREWOLF, expired));
        assertTrue(game.chooseRole(id(1), RoleId.WEREWOLF, game.token()));
        assertTrue(player(game, 1).wolfAligned());
    }

    @Test void roleReserveMenusRejectPausedAndStaleTokens() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.VILLAGER);
        turn(game, NightTurn.THIEF);
        ActionToken token = game.token();
        assertTrue(game.pause());
        assertFalse(game.chooseRole(id(1), RoleId.SEER, token));
        assertTrue(game.roleChoices(id(1)).isEmpty());
        assertTrue(game.resume());
        assertFalse(game.chooseRole(id(1), RoleId.SEER, token));
        assertTrue(game.chooseRole(id(1), RoleId.SEER, game.token()));
    }

    @Test void wolfDogJoinsPrivatelyAndImmediatelySharesThePackTurn() {
        GameSession game = game(Map.of(1, RoleId.WOLF_DOG, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WOLF_DOG);
        game.drainEvents();
        assertEquals(Set.of(ActionType.WOLF_JOIN, ActionType.WOLF_STAY), game.availableActions(id(1)));
        assertTrue(game.eligibleTargets(id(1), ActionType.WOLF_JOIN).isEmpty());
        assertFalse(act(game, 1, ActionType.WOLF_JOIN, id(2)));
        assertTrue(act(game, 1, ActionType.WOLF_JOIN));
        assertEquals(RoleId.WOLF_DOG, player(game, 1).role());
        assertTrue(player(game, 1).wolfAligned());
        assertFalse(player(game, 1).infected());
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
        List<GameEvent> accepted = game.drainEvents();
        assertEquals(id(1), events(accepted, "wolf-dog-camp").getFirst().recipient());
        assertEquals("WOLVES", events(accepted, "wolf-dog-camp").getFirst().values().get("camp"));
        assertEquals(Set.of(id(1), id(2), id(8)), events(accepted, "pack").stream()
                .map(GameEvent::recipient).collect(java.util.stream.Collectors.toSet()));
        assertTrue(game.nightClues(id(3)).stream().noneMatch(clue -> clue.event().key().equals("wolf-dog-camp")));
    }

    @Test void wolfDogMayStayVillageWithoutAnotherCampChoiceTheNextNight() {
        GameSession game = game(Map.of(1, RoleId.WOLF_DOG, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WOLF_DOG);
        assertTrue(act(game, 1, ActionType.WOLF_STAY));
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).isEmpty());
        assertTrue(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
        turn(game, 2, NightTurn.PACK);
        assertFalse(act(game, 1, ActionType.WOLF_JOIN));
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
    }

    @Test void childMustChooseAnotherLivingModelAndConvertsAfterItsActualDeath() {
        GameSession game = game(Map.of(1, RoleId.WILD_CHILD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WILD_CHILD);
        assertEquals(Set.of(ActionType.MODEL), game.availableActions(id(1)));
        assertFalse(game.eligibleTargets(id(1), ActionType.MODEL).contains(id(1)));
        assertFalse(game.pass(id(1), game.token()));
        assertFalse(act(game, 1, ActionType.MODEL, id(1)));
        assertFalse(act(game, 1, ActionType.MODEL, id(99)));
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.MODEL, id(3)));
        List<GameEvent> choice = events(game.drainEvents(), "wild-child-model");
        assertEquals(1, choice.size());
        assertEquals(id(1), choice.getFirst().recipient());
        assertEquals(Map.of("player", "Joueur2"), choice.getFirst().values());
        assertFalse(player(game, 1).wolfAligned());
        attack(game, 3);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertEquals(RoleId.WILD_CHILD, player(game, 1).role());
        assertTrue(player(game, 1).wolfAligned());
        assertFalse(player(game, 1).infected());
        turn(game, 2, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
    }

    @Test void childKeepsItsVillageCampWhileItsChosenModelSurvives() {
        GameSession game = game(Map.of(1, RoleId.WILD_CHILD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WILD_CHILD);
        assertTrue(act(game, 1, ActionType.MODEL, id(3)));
        attack(game, 4);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 3).alive());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        turn(game, 2, NightTurn.PACK);
        assertFalse(act(game, 1, ActionType.MODEL, id(5)));
        assertTrue(game.availableActions(id(1)).isEmpty());
    }

    @Test void mandatoryModelChoiceTimesOutIntoPauseWithoutChoosingOnThePlayersBehalf() {
        GameSession game = game(Map.of(1, RoleId.WILD_CHILD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WILD_CHILD);
        ActionToken expired = game.token();
        int duration = game.phaseDuration();
        game.drainEvents();

        for (int second = 0; second < duration; second++) game.tick();

        assertEquals(GamePhase.PAUSED, game.phase());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        assertTrue(events(game.drainEvents(), "wild-child-model").isEmpty());
        assertFalse(game.submit(id(1), ActionType.MODEL, List.of(id(3)), expired));
        assertTrue(game.resume());
        assertEquals(NightTurn.WILD_CHILD, game.turn());
        assertEquals(duration, game.remainingSeconds());
        assertFalse(game.pass(id(1), game.token()));
        assertFalse(game.submit(id(1), ActionType.MODEL, List.of(id(3)), expired));
        assertTrue(act(game, 1, ActionType.MODEL, id(3)));
        assertEquals(GamePhase.NIGHT_ACTIONS, game.phase());
        assertNotEquals(NightTurn.WILD_CHILD, game.turn());
    }

    @Test void infectionUsesTheSecretPackVictimWithoutAcceptingAPlayerTarget() {
        GameSession game = game(Map.of(1, RoleId.INFECTED_WOLF, 2, RoleId.WEREWOLF, 3, RoleId.SEER));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        assertEquals(Set.of(ActionType.INFECT), game.availableActions(id(1)));
        assertTrue(game.eligibleTargets(id(1), ActionType.INFECT).isEmpty());
        assertFalse(act(game, 1, ActionType.INFECT, id(4)));
        assertFalse(act(game, 2, ActionType.INFECT));
        assertFalse(player(game, 3).infected());
        ActionToken token = game.token();
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.INFECT, List.of(), token));
        assertFalse(game.submit(id(1), ActionType.INFECT, List.of(), token));
        assertNull(game.wolfVictim());
        assertEquals(RoleId.SEER, player(game, 3).role());
        assertEquals(RoleId.SEER, player(game, 3).powerRole());
        assertTrue(player(game, 3).infected());
        assertTrue(player(game, 3).wolfAligned());
        List<GameEvent> accepted = game.drainEvents();
        assertEquals(id(1), events(accepted, "infection-used").getFirst().recipient());
        assertEquals(id(3), events(accepted, "infected").getFirst().recipient());
        assertTrue(accepted.stream().filter(event -> event.key().equals("infection-used")
                || event.key().equals("infected") || event.key().equals("pack"))
                .allMatch(event -> event.recipient() != null));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 3).alive());
        turn(game, 2, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(1)));
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(3)).contains(ActionType.PACK_VOTE));
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(3)));
        assertTrue(game.nightClues(id(4)).stream().noneMatch(clue -> clue.event().key().equals("infected")));
    }

    @Test void infectionAttemptAgainstTheFirstElderBiteIsSpentWithoutAnInfection() {
        GameSession game = game(Map.of(1, RoleId.INFECTED_WOLF, 2, RoleId.WEREWOLF, 3, RoleId.ELDER));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 1, ActionType.INFECT));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 3).alive());
        assertFalse(player(game, 3).infected());
        assertEquals(1, player(game, 3).resistedWolfAttacks());
        assertEquals(id(1), events(game.drainEvents(), "infection-used").getFirst().recipient());
        attack(game, 3);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 3).infected());
        assertTrue(game.availableActions(id(1)).isEmpty());
    }

    @Test void passingInfectionKeepsItAvailableForALaterNight() {
        GameSession game = game(Map.of(1, RoleId.INFECTED_WOLF, 2, RoleId.WEREWOLF));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(game.pass(id(1), game.token()));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        attack(game, 4);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 1, ActionType.INFECT));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 4).alive());
        assertTrue(player(game, 4).infected());
    }

    @Test void servantChoosesBeforeTheVerdictsDeathOrCardIsPublished() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        game.drainEvents();
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(player(game, 3).alive());
        assertTrue(deaths(game.drainEvents(), 3).isEmpty());
        assertEquals(Set.of(ActionType.SERVE), game.availableActions(id(1)));
        assertTrue(game.availableActions(id(3)).isEmpty());
        assertTrue(game.eligibleTargets(id(1), ActionType.SERVE).isEmpty());
        assertFalse(act(game, 1, ActionType.SERVE, id(3)));
        ActionToken token = game.token();
        assertTrue(game.submit(id(1), ActionType.SERVE, List.of(), token));
        assertFalse(game.submit(id(1), ActionType.SERVE, List.of(), token));
        assertFalse(player(game, 3).alive());
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).initialRole());
        assertEquals(RoleId.SEER, player(game, 1).role());
        List<GameEvent> result = game.drainEvents();
        assertEquals(1, deaths(result, 3).size());
        assertEquals(id(1), events(result, "role").getFirst().recipient());
        turn(game, 2, NightTurn.SEER);
        assertTrue(act(game, 1, ActionType.INSPECT, id(2)));
    }

    @Test void servantMayRefuseAndTheOriginalVerdictStillRunsExactlyOnce() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        game.drainEvents();
        assertTrue(game.pass(id(1), game.token()));
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).role());
        assertFalse(player(game, 3).alive());
        assertEquals(1, deaths(game.drainEvents(), 3).size());
    }

    @Test void servantCannotTakeAPublicRevealedVillagerCard() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.REVEALED_VILLAGER, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        until(game, current -> current.phase() == GamePhase.SERVANT_CHOICE || !player(current, 3).alive());
        assertFalse(player(game, 3).alive());
        assertNotEquals(GamePhase.SERVANT_CHOICE, game.phase());
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).role());
        assertFalse(act(game, 1, ActionType.SERVE));
    }

    @Test void anInfectedServantKeepsItsOwnInfectionWhenTakingAVillageCard() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.INFECTED_WOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 2, ActionType.INFECT));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertTrue(player(game, 1).infected());
        assertTrue(player(game, 1).wolfAligned());
        turn(game, 2, NightTurn.SEER);
        assertTrue(act(game, 1, ActionType.INSPECT, id(2)));
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
    }

    @Test void comedianSelectsPrivatelyButOnlyAnEffectivePowerUseConsumesTheCard() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        List<GameEvent> reserves = events(game.drainEvents(), "comedian-reserve");
        assertEquals(1, reserves.size());
        assertEquals(id(1), reserves.getFirst().recipient());
        assertEquals(Set.of(RoleId.SEER, RoleId.GUARD, RoleId.HUNTER), Set.copyOf(game.roleChoices(id(1))));
        assertTrue(game.roleChoices(id(3)).isEmpty());
        assertTrue(game.chooseRole(id(1), RoleId.SEER, game.token()));
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
        assertEquals(RoleId.SEER, player(game, 1).powerRole());
        turn(game, NightTurn.SEER);
        assertFalse(act(game, 1, ActionType.INSPECT, id(1)));
        assertTrue(act(game, 1, ActionType.INSPECT, id(2)));
        assertEquals(id(1), events(game.drainEvents(), "comedian-power").getFirst().recipient());
        turn(game, 2, NightTurn.COMEDIAN);
        assertEquals(RoleId.COMEDIAN, player(game, 1).powerRole());
        assertEquals(Set.of(RoleId.GUARD, RoleId.HUNTER), Set.copyOf(game.roleChoices(id(1))));
        assertFalse(game.chooseRole(id(1), RoleId.SEER, game.token()));
    }

    @Test void passingACopiedNightPowerKeepsItsReserveCardForTheNextNight() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), RoleId.SEER, game.token()));
        turn(game, NightTurn.SEER);
        assertTrue(game.pass(id(1), game.token()));
        assertEquals(RoleId.SEER, player(game, 1).powerRole());
        turn(game, 2, NightTurn.COMEDIAN);
        assertEquals(RoleId.COMEDIAN, player(game, 1).powerRole());
        assertEquals(Set.of(RoleId.SEER, RoleId.GUARD, RoleId.HUNTER), Set.copyOf(game.roleChoices(id(1))));
    }

    @Test void copiedHunterReactsWhileItsLoanIsStillActive() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), RoleId.HUNTER, game.token()));
        attack(game, 1);
        until(game, current -> !player(current, 1).alive());
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        assertTrue(act(game, 1, ActionType.SHOOT, id(2)));
        assertFalse(player(game, 2).alive());
        phase(game, GamePhase.DAWN);
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
    }

    @Test void copiedHunterDoesNotReactAfterItsLoanExpiredAtTheNextNight() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), RoleId.HUNTER, game.token()));
        turn(game, 2, NightTurn.COMEDIAN);
        assertEquals(RoleId.COMEDIAN, player(game, 1).powerRole());
        assertTrue(game.roleChoices(id(1)).contains(RoleId.HUNTER));
        assertTrue(game.pass(id(1), game.token()));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertTrue(game.availableActions(id(1)).isEmpty());
        assertTrue(events(game.drainEvents(), "hunter-turn").isEmpty());
    }
}
