package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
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

/** Reconnection preserves acquired cards, spent resources and pending last wishes. */
@Tag("critical-interactions")
class CriticalReconnectionGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9053);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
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

    private void reconnect(GameSession game, int seat) {
        Participant original = player(game, seat);
        ActionToken token = game.token();
        game.disconnect(id(seat));
        assertFalse(original.connected());
        assertTrue(game.availableActions(id(seat)).isEmpty());
        assertFalse(game.pendingRoleChoice(id(seat)));
        assertTrue(game.join(id(seat), "Joueur" + seat));
        assertSame(original, player(game, seat));
        assertTrue(original.connected());
        assertEquals(token, game.token(), "Une reconnexion seule ne recrée pas l'occasion de jouer");
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private long deaths(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).count();
    }

    @Test
    @DisplayName("INT-050 — Voleur reconnecté avant et après acquisition, sans nouveau choix ni inspection")
    void reconnectingBeforeAndAfterThiefAcquisitionPreservesItsPrivateCardAndSpentInspection() {
        GameSession game = game(Map.of(1, RoleId.THIEF, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.VILLAGER);
        game.drainEvents();
        turn(game, NightTurn.THIEF);
        ActionToken choice = game.token();
        reconnect(game, 1);
        assertEquals(Set.of(RoleId.SEER, RoleId.VILLAGER), Set.copyOf(game.roleChoices(id(1))));
        assertTrue(game.roleChoices(id(3)).isEmpty());
        assertTrue(game.chooseRole(id(1), RoleId.SEER, choice));
        reconnect(game, 1);
        assertEquals(RoleId.THIEF, player(game, 1).initialRole());
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(game.pendingRoleChoice(id(1)));
        assertFalse(game.chooseRole(id(1), RoleId.VILLAGER, choice));

        turn(game, NightTurn.SEER);
        ActionToken inspection = game.token();
        assertTrue(game.submit(id(1), ActionType.INSPECT, List.of(id(2)), inspection));
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.INSPECT, List.of(id(8)), inspection));
        assertFalse(game.availableActions(id(1)).contains(ActionType.INSPECT));
        assertEquals(1, game.nightClues(id(1)).stream()
                .filter(clue -> "inspect".equals(clue.event().key())).count());
        assertTrue(game.nightClues(id(3)).stream().noneMatch(clue ->
                Set.of("thief-reserve", "thief-role", "inspect").contains(clue.event().key())));
        List<GameEvent> accepted = game.drainEvents();
        for (String key : List.of("thief-reserve", "thief-role", "inspect")) {
            assertEquals(1, events(accepted, key).size(), key);
            assertEquals(id(1), events(accepted, key).getFirst().recipient(), key);
        }
    }

    @Test
    @DisplayName("INT-050 — Servante reconnectée pendant le choix puis après consommation des potions héritées")
    void reconnectingTheServantKeepsItsPendingChoiceAndNeverRestoresInheritedSpentPotions() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        game.drainEvents();
        phase(game, GamePhase.SERVANT_CHOICE);
        ActionToken choice = game.token();
        reconnect(game, 1);
        assertTrue(player(game, 3).alive());
        assertEquals(Set.of(ActionType.SERVE), game.availableActions(id(1)));
        assertTrue(game.submit(id(1), ActionType.SERVE, List.of(), choice));
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.SERVE, List.of(), choice));
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).initialRole());
        assertEquals(RoleId.WITCH, player(game, 1).role());
        assertFalse(player(game, 3).alive());

        attack(game, 4);
        turn(game, NightTurn.WITCH);
        ActionToken potion = game.token();
        assertTrue(game.submit(id(1), ActionType.HEAL, List.of(), potion));
        reconnect(game, 1);
        assertFalse(player(game, 1).lifePotion());
        assertTrue(player(game, 1).deathPotion());
        assertFalse(game.submit(id(1), ActionType.HEAL, List.of(), potion));
        assertTrue(game.submit(id(1), ActionType.POISON, List.of(id(5)), potion));
        reconnect(game, 1);
        assertFalse(player(game, 1).lifePotion());
        assertFalse(player(game, 1).deathPotion());
        assertFalse(game.submit(id(1), ActionType.POISON, List.of(id(6)), potion));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 4).alive());
        assertFalse(player(game, 5).alive());
        assertTrue(player(game, 6).alive());
        List<GameEvent> accepted = game.drainEvents();
        assertEquals(1, events(accepted, "servant-used").size());
        assertEquals(1, events(accepted, "servant-role").size());
        assertEquals(id(1), events(accepted, "servant-role").getFirst().recipient());
        assertEquals(1, events(accepted, "potion-life").size());
        assertEquals(1, events(accepted, "potion-death").size());
        assertEquals(1, deaths(accepted, 3));
        assertEquals(1, deaths(accepted, 5));
        assertTrue(game.nightClues(id(6)).stream().noneMatch(clue ->
                Set.of("servant-role", "potion-life", "potion-death").contains(clue.event().key())));
    }

    @Test
    @DisplayName("INT-050 — Infect et converti reconnectés : camp privé et charge unique conservés")
    void reconnectingTheInfectorAndConvertedSeerPreservesPrivateKnowledgeWithoutASecondInfection() {
        GameSession game = game(Map.of(1, RoleId.INFECTED_WOLF, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        ActionToken infection = game.token();
        reconnect(game, 1);
        reconnect(game, 3);
        assertFalse(player(game, 3).infected());
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.INFECT, List.of(), infection));
        reconnect(game, 1);
        reconnect(game, 3);
        assertFalse(game.submit(id(1), ActionType.INFECT, List.of(), infection));
        assertEquals(RoleId.SEER, player(game, 3).initialRole());
        assertEquals(RoleId.SEER, player(game, 3).role());
        assertEquals(RoleId.SEER, player(game, 3).powerRole());
        assertEquals(Camp.WOLVES, player(game, 3).activeCamp());
        assertTrue(player(game, 3).infected());
        assertEquals(1, game.nightClues(id(1)).stream()
                .filter(clue -> "infection-used".equals(clue.event().key())).count());
        assertEquals(1, game.nightClues(id(3)).stream()
                .filter(clue -> "infected".equals(clue.event().key())).count());
        assertTrue(game.nightClues(id(4)).stream().noneMatch(clue ->
                Set.of("infected", "infection-used").contains(clue.event().key())));
        List<GameEvent> accepted = game.drainEvents();
        assertEquals(1, events(accepted, "infection-used").size());
        assertEquals(id(1), events(accepted, "infection-used").getFirst().recipient());
        assertEquals(1, events(accepted, "infected").size());
        assertEquals(id(3), events(accepted, "infected").getFirst().recipient());
        assertEquals(Set.of(id(1), id(2), id(3), id(8)), events(accepted, "pack").stream()
                .map(GameEvent::recipient).collect(java.util.stream.Collectors.toSet()));

        phase(game, GamePhase.DAWN);
        turn(game, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(1)));
        attack(game, 4);
        until(game, current -> {
            assertFalse(current.availableActions(id(1)).contains(ActionType.INFECT));
            return current.night() == 2 && current.phase() == GamePhase.DAWN;
        });
        assertTrue(player(game, 3).alive());
        assertFalse(player(game, 4).alive());
        assertFalse(player(game, 4).infected());
        assertTrue(events(game.drainEvents(), "infected").isEmpty());
    }

    @Test
    @DisplayName("INT-050 — Chasseur mort reconnecté : tir posthume conservé et unique")
    void reconnectingTheDeadHunterPreservesExactlyOnePendingShotAndOneDeathPerTarget() {
        GameSession game = game(Map.of(1, RoleId.HUNTER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        attack(game, 1);
        game.drainEvents();
        phase(game, GamePhase.DEATH_RESOLUTION);
        assertFalse(player(game, 1).alive());
        ActionToken shot = game.token();
        game.disconnect(id(1));
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(4)), shot));
        game.tick();
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertTrue(game.join(id(1), "Joueur1"));
        assertEquals(shot, game.token());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        assertTrue(game.submit(id(1), ActionType.SHOOT, List.of(id(4)), shot));
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(5)), shot));
        assertFalse(game.availableActions(id(1)).contains(ActionType.SHOOT));
        assertFalse(player(game, 4).alive());
        assertTrue(player(game, 5).alive());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "hunter-turn").size());
        assertEquals(1, deaths(resolved, 1));
        assertEquals(1, deaths(resolved, 4));
        assertNull(game.result());
    }

    @Test
    @DisplayName("INT-050 — Capitaine mort reconnecté : succession obligatoire conservée sans double nomination")
    void reconnectingTheDeadCaptainPreservesTheMandatorySuccessionWithoutAnotherNomination() {
        GameSession game = game(Map.of(2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(1)), game.token()));
        }
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(id(1), game.mayor());
        game.drainEvents();
        voteFor(game, 1);
        phase(game, GamePhase.DEATH_RESOLUTION);
        ActionToken succession = game.token();
        game.disconnect(id(1));
        assertFalse(game.submit(id(1), ActionType.SUCCESSOR, List.of(id(4)), succession));
        game.tick();
        assertTrue(game.join(id(1), "Joueur1"));
        assertEquals(succession, game.token());
        assertEquals(Set.of(ActionType.SUCCESSOR), game.availableActions(id(1)));
        assertFalse(game.pass(id(1), succession));
        assertTrue(game.submit(id(1), ActionType.SUCCESSOR, List.of(id(4)), succession));
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.SUCCESSOR, List.of(id(5)), succession));
        assertEquals(id(4), game.mayor());
        assertFalse(player(game, 1).alive());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "successor-turn").size());
        assertEquals(1, events(resolved, "mayor").size());
        assertEquals(1, deaths(resolved, 1));
    }

    @Test
    @DisplayName("INT-050 — Bouc mort reconnecté : électorat obligatoire conservé puis non réarmé")
    void reconnectingTheDeadScapegoatKeepsItsMandatoryElectorateAndCannotReplaceItAfterConfirmation() {
        GameSession game = game(Map.of(1, RoleId.SCAPEGOAT, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        game.drainEvents();
        List<Participant> voters = game.alive();
        for (int index = 0; index < voters.size(); index++) {
            assertTrue(game.submit(voters.get(index).id(), ActionType.VOTE,
                    List.of(id(index < voters.size() / 2 ? 3 : 5)), game.token()));
        }
        until(game, current -> current.availableActions(id(1)).contains(ActionType.ELECTORATE));
        assertFalse(player(game, 1).alive());
        ActionToken electorate = game.token();
        game.disconnect(id(1));
        assertFalse(game.submit(id(1), ActionType.ELECTORATE, List.of(id(3), id(5)), electorate));
        game.tick();
        assertTrue(game.join(id(1), "Joueur1"));
        assertEquals(electorate, game.token());
        assertEquals(Set.of(ActionType.ELECTORATE), game.availableActions(id(1)));
        assertFalse(game.pass(id(1), electorate));
        assertTrue(game.submit(id(1), ActionType.ELECTORATE, List.of(id(3), id(5)), electorate));
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.ELECTORATE, List.of(id(2), id(8)), electorate));
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(2, game.night());
        assertEquals(Set.of(id(3), id(5)), game.alive().stream()
                .filter(p -> game.availableActions(p.id()).contains(ActionType.VOTE))
                .map(Participant::id).collect(java.util.stream.Collectors.toSet()));
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "electorate-chosen").size());
        assertEquals(1, deaths(resolved, 1));
    }
}
