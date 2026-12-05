package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Remaining concrete examples for the critical cross-role obligations. */
@Tag("critical-interactions")
class CriticalCompletionGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameRules rules(RuleProfile profile) {
        return new GameRules(Map.of(), 6, 5, false, false, false, false, false, profile);
    }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
        return game(12, rules(RuleProfile.THIERCELIEUX), seats, reserve);
    }

    private GameSession game(int size, GameRules rules, Map<Integer, RoleId> seats, RoleId... reserve) {
        GameSession game = new GameSession(rules, 9052);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= size; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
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

    private List<GameEvent> deaths(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).toList();
    }

    @Test
    @DisplayName("INT-032 — le Chasseur mort de chagrin tire avant le match nul sans survivant")
    void heartbreakThenHunterShotCanLeaveNoSurvivorWithoutAnEarlyCampWinner() {
        GameRules rules = new GameRules(Map.of(), 3, 5, false, true,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = game(3, rules,
                Map.of(1, RoleId.HUNTER, 2, RoleId.WEREWOLF, 3, RoleId.CUPID));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 3, ActionType.CUPID, id(1), id(3)));
        attack(game, 3);
        game.drainEvents();
        phase(game, GamePhase.DEATH_RESOLUTION);

        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 1).alive());
        assertTrue(player(game, 2).alive());
        assertNull(game.result(), "La victoire attend le tir légal du Chasseur mort de chagrin");
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        ActionToken shot = game.token();
        assertTrue(game.submit(id(1), ActionType.SHOOT, List.of(id(2)), shot));

        assertEquals(GamePhase.GAME_END, game.phase());
        assertTrue(game.alive().isEmpty());
        assertEquals(GameResult.Outcome.DRAW, game.result().outcome());
        assertTrue(game.result().winners().isEmpty());
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(2)), shot));
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 1).size());
        assertEquals("HEARTBREAK", deaths(resolved, 1).getFirst().values().get("cause"));
        assertEquals(1, deaths(resolved, 2).size());
        assertEquals("HUNTER", deaths(resolved, 2).getFirst().values().get("cause"));
        assertEquals(1, deaths(resolved, 3).size());
        assertEquals(1, events(resolved, "hunter-turn").size());
        assertEquals(1, events(resolved, "game-end").size());
    }

    @Test
    @DisplayName("INT-033 — poison : une riposte unique du Chasseur dans les deux profils")
    void poisonGrantsExactlyOneHunterShotInClassicAndOfficialProfiles() {
        for (RuleProfile profile : RuleProfile.values()) {
            GameSession game = game(12, rules(profile), Map.of(1, RoleId.HUNTER,
                    2, RoleId.WEREWOLF, 3, RoleId.WITCH, 8, RoleId.WEREWOLF));
            turn(game, NightTurn.WITCH);
            game.drainEvents();
            assertTrue(act(game, 3, ActionType.POISON, id(1)));
            phase(game, GamePhase.DEATH_RESOLUTION);

            assertFalse(player(game, 1).alive(), profile.name());
            assertFalse(player(game, 3).deathPotion());
            assertNull(game.result());
            assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
            ActionToken shot = game.token();
            assertTrue(game.submit(id(1), ActionType.SHOOT, List.of(id(4)), shot));
            assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(5)), shot));
            assertFalse(player(game, 4).alive());
            assertTrue(player(game, 5).alive());
            assertFalse(game.availableActions(id(1)).contains(ActionType.SHOOT));
            List<GameEvent> resolved = game.drainEvents();
            assertEquals(1, deaths(resolved, 1).size(), profile.name());
            assertEquals("POISON", deaths(resolved, 1).getFirst().values().get("cause"));
            assertEquals(1, events(resolved, "hunter-turn").size(), profile.name());
            assertEquals(1, deaths(resolved, 4).size());
        }
    }

    @Test
    @DisplayName("INT-033 — le Chasseur neutralisé par la Mère meurt du poison sans riposte")
    void motherSuppressionPreventsThePoisonedHuntersShot() {
        GameSession game = game(Map.of(1, RoleId.HUNTER, 2, RoleId.POWERFUL_WOLF_MOTHER,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        assertEquals(RoleId.VILLAGER, player(game, 1).role());
        assertEquals(RoleId.VILLAGER, player(game, 1).powerRole());
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        phase(game, GamePhase.DAWN);

        assertFalse(player(game, 1).alive());
        assertFalse(player(game, 3).deathPotion());
        assertFalse(game.availableActions(id(1)).contains(ActionType.SHOOT));
        assertFalse(act(game, 1, ActionType.SHOOT, id(4)));
        assertTrue(player(game, 4).alive());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 1).size());
        assertEquals("POISON", deaths(resolved, 1).getFirst().values().get("cause"));
        assertTrue(events(resolved, "hunter-turn").isEmpty());
        assertNull(game.result());
    }

    @Test
    @DisplayName("INT-033 — abandon : aucune riposte dans les deux profils")
    void hunterAbandonNeverGrantsAShotInEitherProfile() {
        for (RuleProfile profile : RuleProfile.values()) {
            GameSession game = game(12, rules(profile),
                    Map.of(1, RoleId.HUNTER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
            game.drainEvents();
            game.disconnect(id(1));
            for (int second = 0; second < 5; second++) game.tick();

            assertFalse(player(game, 1).alive(), profile.name());
            assertFalse(game.availableActions(id(1)).contains(ActionType.SHOOT));
            assertFalse(act(game, 1, ActionType.SHOOT, id(4)));
            List<GameEvent> resolved = game.drainEvents();
            assertEquals(1, deaths(resolved, 1).size(), profile.name());
            assertEquals("ABANDON", deaths(resolved, 1).getFirst().values().get("cause"));
            assertTrue(events(resolved, "hunter-turn").isEmpty());
            assertTrue(player(game, 4).alive());
            assertNull(game.result());
        }
    }

    @Test
    @DisplayName("INT-034 — la grâce du Capitaine Idiot abolit la fonction sans succession")
    void revealingTheIdiotCaptainAbolishesTheOfficeWithoutDeathOrSuccession() {
        GameSession game = game(Map.of(1, RoleId.IDIOT, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(1)), game.token()));
        }
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(id(1), game.mayor());
        game.drainEvents();
        voteFor(game, 1);
        until(game, current -> player(current, 1).idiotRevealed());

        assertTrue(player(game, 1).alive());
        assertNull(game.mayor());
        assertFalse(game.availableActions(id(1)).contains(ActionType.SUCCESSOR));
        until(game, current -> {
            assertNotEquals(GamePhase.MAYOR_ELECTION, current.phase());
            assertTrue(current.alive().stream().allMatch(p ->
                    !current.availableActions(p.id()).contains(ActionType.SUCCESSOR)));
            return current.night() == 2 && current.phase() == GamePhase.DAY_VOTE;
        });
        assertNull(game.mayor());
        assertFalse(game.availableActions(id(1)).contains(ActionType.VOTE));
        assertFalse(act(game, 1, ActionType.VOTE, id(2)));
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "captain-abolished").size());
        assertEquals(1, events(resolved, "idiot-revealed").size());
        assertTrue(events(resolved, "successor-turn").isEmpty());
        assertTrue(deaths(resolved, 1).isEmpty());
    }

    @Test
    @DisplayName("INT-036 — la mort du seul électeur désigné impose la journée sans vote")
    void killingTheOnlyChosenElectorDoesNotSilentlyReplaceTheRestrictedElectorate() {
        GameSession game = game(Map.of(1, RoleId.SCAPEGOAT, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertNull(game.mayor());
        List<Participant> voters = game.alive();
        for (int index = 0; index < voters.size(); index++) {
            assertTrue(game.submit(voters.get(index).id(), ActionType.VOTE,
                    List.of(id(index < voters.size() / 2 ? 3 : 5)), game.token()));
        }
        until(game, current -> current.availableActions(id(1)).contains(ActionType.ELECTORATE));
        assertFalse(player(game, 1).alive());
        assertTrue(act(game, 1, ActionType.ELECTORATE, id(4)));
        attack(game, 4);
        phase(game, GamePhase.DAWN);
        assertEquals(2, game.night());
        assertFalse(player(game, 4).alive());
        game.drainEvents();

        until(game, current -> {
            assertTrue(current.alive().stream().allMatch(p ->
                    !current.availableActions(p.id()).contains(ActionType.VOTE)),
                    "Les autres survivants ne remplacent pas l'électeur disparu");
            assertFalse(act(current, 3, ActionType.VOTE, id(2)));
            return current.night() == 3;
        });
        assertTrue(player(game, 3).alive());
        assertTrue(player(game, 5).alive());
        List<GameEvent> skippedDay = game.drainEvents();
        assertEquals(1, events(skippedDay, "no-electorate").size());
        assertTrue(events(skippedDay, "death").isEmpty());
        assertNull(game.result());
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(game.availableActions(id(3)).contains(ActionType.VOTE),
                "La restriction expire après la seule journée prescrite");
    }

    @Test
    @DisplayName("INT-046 — Voleur et Cupidon s'initialisent après le vote initial de l'Ange")
    void angelOpeningVerdictPrecedesThiefAndCupidWithoutRetroactiveChoices() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF,
                3, RoleId.THIEF, 4, RoleId.CUPID, 8, RoleId.WEREWOLF), RoleId.SEER, RoleId.VILLAGER);
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(0, game.night());
        assertFalse(game.pendingRoleChoice(id(3)));
        assertFalse(game.chooseRole(id(3), RoleId.SEER, game.token()));
        assertFalse(act(game, 4, ActionType.CUPID, id(5), id(6)));
        assertTrue(player(game, 5).lovers().isEmpty());
        List<GameEvent> opening = game.drainEvents();
        assertTrue(events(opening, "thief-reserve").isEmpty());
        assertTrue(events(opening, "lovers").isEmpty());
        voteFor(game, 7);
        turn(game, NightTurn.THIEF);

        assertEquals(1, game.night());
        assertFalse(player(game, 7).alive());
        assertTrue(game.chooseRole(id(3), RoleId.SEER, game.token()));
        turn(game, NightTurn.CUPID);
        assertFalse(act(game, 4, ActionType.CUPID, id(7), id(5)),
                "Le verdict initial ne peut être réécrit par un lien tardif");
        assertTrue(act(game, 4, ActionType.CUPID, id(5), id(6)));
        assertEquals(Set.of(id(6)), player(game, 5).lovers());
        assertTrue(player(game, 7).lovers().isEmpty());
        phase(game, GamePhase.DAWN);
        assertEquals(RoleId.VILLAGER, player(game, 1).role());
        voteFor(game, 1);
        until(game, current -> !player(current, 1).alive());
        assertNull(game.result(), "Le décès ultérieur ne rouvre pas l'objectif de l'Ange");
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 7).size());
        assertEquals(1, deaths(resolved, 1).size());
        assertEquals(1, events(resolved, "thief-reserve").size());
        assertEquals(2, events(resolved, "lovers").size());
    }

    @Test
    @DisplayName("INT-046 — la victoire initiale de l'Ange n'appelle ni Voleur ni Cupidon")
    void angelOpeningVictoryStopsBeforeAnyThiefOrCupidInitialization() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF,
                3, RoleId.THIEF, 4, RoleId.CUPID, 8, RoleId.WEREWOLF), RoleId.SEER, RoleId.VILLAGER);
        game.drainEvents();
        voteFor(game, 1);
        phase(game, GamePhase.GAME_END);

        assertEquals(0, game.night());
        assertEquals(GameResult.Outcome.ANGEL, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
        assertEquals(RoleId.THIEF, player(game, 3).role());
        assertTrue(game.participants().values().stream().allMatch(p -> p.lovers().isEmpty()));
        assertFalse(game.chooseRole(id(3), RoleId.SEER, game.token()));
        assertFalse(act(game, 4, ActionType.CUPID, id(5), id(6)));
        List<GameEvent> resolved = game.drainEvents();
        assertTrue(events(resolved, "thief-reserve").isEmpty());
        assertTrue(events(resolved, "lovers").isEmpty());
        assertEquals(1, events(resolved, "game-end").size());
    }
}
