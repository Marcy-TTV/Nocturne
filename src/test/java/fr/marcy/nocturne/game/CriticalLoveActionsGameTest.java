package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** D04: direct lethal choices reject lovers; informative choices remain available. */
@Tag("critical-interactions")
class CriticalLoveActionsGameTest {
    private UUID id(int seat) { return new UUID(0, seat); }

    private GameSession game(Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 6, 5, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9064);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private Participant player(GameSession game, int seat) { return game.participants().get(id(seat)); }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void turn(GameSession game, int night, NightTurn target) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == target);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void link(GameSession game, int first, int second) {
        turn(game, 1, NightTurn.CUPID);
        assertTrue(act(game, 3, ActionType.CUPID, id(first), id(second)));
    }

    private void attack(GameSession game, int night, int victim) {
        turn(game, night, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(victim)), game.token()));
        }
    }

    private void voteFor(GameSession game, int target) {
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    @Test
    @DisplayName("INT-031 — le Loup Blanc épargne son aimé et garde son choix pour un autre Loup")
    void whiteWolfRejectsItsWolfLoverWithoutConsumingTheLegalKill() {
        GameSession game = game(Map.of(1, RoleId.WHITE_WOLF, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF));
        link(game, 1, 2);
        turn(game, 2, NightTurn.WHITE_WOLF);

        ActionToken token = game.token();
        assertFalse(game.eligibleTargets(id(1), ActionType.WHITE_KILL).contains(id(2)));
        assertTrue(game.eligibleTargets(id(1), ActionType.WHITE_KILL).contains(id(8)));
        assertFalse(game.submit(id(1), ActionType.WHITE_KILL, List.of(id(2)), token));
        assertEquals(token, game.token());
        assertTrue(game.submit(id(1), ActionType.WHITE_KILL, List.of(id(8)), token));
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);

        assertTrue(player(game, 1).alive());
        assertTrue(player(game, 2).alive());
        assertFalse(player(game, 8).alive());
    }

    @Test
    @DisplayName("INT-031 — le Grand Méchant Loup refuse son aimé sans perdre sa seconde victime")
    void bigBadWolfRejectsItsVillageLoverWithoutConsumingTheLegalAttack() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF, 3, RoleId.CUPID));
        link(game, 1, 4);
        attack(game, 1, 10);
        turn(game, 1, NightTurn.BIG_BAD_WOLF);

        ActionToken token = game.token();
        assertFalse(game.eligibleTargets(id(1), ActionType.BIG_BAD_WOLF).contains(id(4)));
        assertFalse(game.submit(id(1), ActionType.BIG_BAD_WOLF, List.of(id(4)), token));
        assertEquals(token, game.token());
        assertTrue(game.submit(id(1), ActionType.BIG_BAD_WOLF, List.of(id(5)), token));
        until(game, current -> current.phase() == GamePhase.DAWN);

        assertTrue(player(game, 1).alive());
        assertTrue(player(game, 4).alive());
        assertFalse(player(game, 5).alive());
        assertFalse(player(game, 10).alive());
    }

    @Test
    @DisplayName("INT-031 — le Colosse refuse son aimé Loup puis riposte sur l'autre Loup")
    void colossusRejectsItsWolfLoverAndCanStillChooseTheOtherAttacker() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF));
        link(game, 1, 2);
        turn(game, 1, NightTurn.PACK);
        assertFalse(act(game, 2, ActionType.PACK_VOTE, id(1)));
        assertTrue(game.pass(id(2), game.token()));
        assertTrue(act(game, 8, ActionType.PACK_VOTE, id(1)));
        turn(game, 1, NightTurn.COLOSSUS);

        ActionToken token = game.token();
        assertEquals(List.of(id(8)), game.eligibleTargets(id(1), ActionType.COLOSSUS_REVENGE));
        assertFalse(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(2)), token));
        assertEquals(token, game.token());
        game.drainEvents();
        assertTrue(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(8)), token));
        until(game, current -> !player(current, 1).alive());

        assertFalse(player(game, 2).alive());
        assertFalse(player(game, 8).alive());
        List<GameEvent> deaths = game.drainEvents().stream().filter(event -> "death".equals(event.key())).toList();
        assertTrue(deaths.stream().anyMatch(event -> id(2).toString().equals(event.values().get("uuid"))
                && "HEARTBREAK".equals(event.values().get("cause"))));
        assertTrue(deaths.stream().anyMatch(event -> id(8).toString().equals(event.values().get("uuid"))
                && "COLOSSUS".equals(event.values().get("cause"))));
    }

    @Test
    @DisplayName("INT-031/032 — le chagrin précède le tir du Chasseur et un refus ne consomme pas le tir")
    void hunterLoverHasAlreadyDiedBeforeTheShotAndAnotherTargetRemainsLegal() {
        GameSession game = game(Map.of(1, RoleId.HUNTER, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF));
        link(game, 1, 4);
        attack(game, 1, 1);
        until(game, current -> current.phase() == GamePhase.DEATH_RESOLUTION);

        assertFalse(player(game, 1).alive());
        assertFalse(player(game, 4).alive());
        assertEquals(Set.of(id(4)), player(game, 1).lovers());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        ActionToken token = game.token();
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(4)), token));
        assertEquals(token, game.token());
        assertTrue(game.submit(id(1), ActionType.SHOOT, List.of(id(8)), token));
        assertFalse(player(game, 8).alive());
        assertFalse(game.submit(id(1), ActionType.SHOOT, List.of(id(2)), token));
        assertTrue(player(game, 2).alive());
    }

    @ParameterizedTest(name = "{0} peut consulter son aimé")
    @EnumSource(value = RoleId.class, names = {"FOX", "SAVANT_MONKEY"})
    @DisplayName("INT-031 — Renard et Singe conservent leurs consultations informatives sur l'aimé")
    void informativeRolesCanInspectTheirLivingLover(RoleId role) {
        GameSession game = game(Map.of(1, role, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF));
        link(game, 1, 4);
        NightTurn turn = role == RoleId.FOX ? NightTurn.FOX : NightTurn.SAVANT_MONKEY;
        ActionType action = role == RoleId.FOX ? ActionType.FOX_SNIFF : ActionType.MONKEY_INSPECT;
        turn(game, 1, turn);
        assertTrue(game.eligibleTargets(id(1), action).contains(id(4)));
        game.drainEvents();

        assertTrue(act(game, 1, action, id(4)));

        assertTrue(player(game, 1).alive());
        assertTrue(player(game, 4).alive());
        String result = role == RoleId.FOX ? "fox-result" : "monkey-inspect";
        List<GameEvent> results = game.drainEvents().stream().filter(event -> result.equals(event.key())).toList();
        assertEquals(1, results.size());
        assertEquals(id(1), results.getFirst().recipient());
    }

    @Test
    @DisplayName("INT-020/031 — un lien amoureux hérité protège toute la composante liée")
    void inheritedCupidLinksExtendTheLethalProtectionTransitively() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 4, RoleId.DEVOTED_SERVANT));
        link(game, 1, 5);
        voteFor(game, 3);
        until(game, current -> current.phase() == GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 4, ActionType.SERVE));
        turn(game, 2, NightTurn.CUPID);
        assertTrue(act(game, 4, ActionType.CUPID, id(5), id(6)));
        turn(game, 2, NightTurn.BIG_BAD_WOLF);

        assertEquals(Set.of(id(5)), player(game, 1).lovers());
        assertEquals(Set.of(id(1), id(6)), player(game, 5).lovers());
        assertFalse(game.eligibleTargets(id(1), ActionType.BIG_BAD_WOLF).contains(id(6)));
        assertFalse(act(game, 1, ActionType.BIG_BAD_WOLF, id(6)));
        assertTrue(act(game, 1, ActionType.BIG_BAD_WOLF, id(7)));
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertTrue(player(game, 5).alive());
        assertTrue(player(game, 6).alive());
        assertFalse(player(game, 7).alive());
    }
}
