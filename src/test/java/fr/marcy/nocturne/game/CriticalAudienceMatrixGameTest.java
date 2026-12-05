package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Cross-effects, resources and information boundaries for the INT-044 obligations. */
@Tag("critical-interactions")
class CriticalAudienceMatrixGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9044);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 10; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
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
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn());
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

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private void oneDeath(List<GameEvent> source, int seat, String cause, RoleId role) {
        List<GameEvent> deaths = source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).toList();
        assertEquals(1, deaths.size());
        assertNull(deaths.getFirst().recipient());
        assertEquals(cause, deaths.getFirst().values().get("cause"));
        assertEquals(role.name(), deaths.getFirst().values().get("role"));
    }

    private void privateEvent(List<GameEvent> source, String key, int seat) {
        List<GameEvent> matching = events(source, key);
        assertEquals(1, matching.size(), key);
        assertEquals(id(seat), matching.getFirst().recipient(), key);
    }

    private void dawnWithoutColossus(GameSession game) {
        until(game, current -> {
            assertFalse(current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.COLOSSUS);
            return current.phase() == GamePhase.DAWN;
        });
    }

    private void noColossusInformation(GameSession game, List<GameEvent> source) {
        assertTrue(events(source, "colossus-turn").isEmpty());
        assertTrue(events(source, "colossus-choice").isEmpty());
        for (Participant viewer : game.participants().values()) {
            assertTrue(game.nightClues(viewer.id()).stream().noneMatch(clue ->
                    Set.of("colossus-turn", "colossus-choice").contains(clue.event().key())));
        }
    }

    private void assertSuppressed(GameSession game, RoleId initialRole) {
        assertEquals(initialRole, player(game, 1).initialRole());
        assertEquals(RoleId.VILLAGER, player(game, 1).role());
        assertEquals(RoleId.VILLAGER, player(game, 1).powerRole());
    }

    @Test
    @DisplayName("INT-044 — le Singe mort est exclu des potions sans consommer leurs charges")
    void deadMonkeyRejectsLateTargetsWithoutSpendingEitherPotionOrLeakingInspection() {
        GameSession game = game(Map.of(1, RoleId.SAVANT_MONKEY, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.WITCH));
        turn(game, NightTurn.SAVANT_MONKEY);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.MONKEY_INSPECT, id(2)));
        assertFalse(player(game, 1).alive());
        assertTrue(game.publiclyAlive(id(1)));
        List<GameEvent> resolved = new ArrayList<>(game.drainEvents());
        privateEvent(resolved, "monkey-inspect", 1);
        List<GameEvent> screams = events(resolved, "monkey-scream");
        assertEquals(1, screams.size());
        assertNull(screams.getFirst().recipient());
        assertTrue(screams.getFirst().values().isEmpty());
        assertTrue(events(resolved, "death").isEmpty());

        attack(game, 5);
        turn(game, NightTurn.WITCH);
        assertFalse(game.eligibleTargets(id(4), ActionType.POISON).contains(id(1)));
        assertFalse(act(game, 4, ActionType.POISON, id(1)));
        assertFalse(act(game, 4, ActionType.HEAL, id(1)));
        assertTrue(player(game, 4).lifePotion());
        assertTrue(player(game, 4).deathPotion());
        List<GameEvent> refused = game.drainEvents();
        assertTrue(events(refused, "potion-life").isEmpty());
        assertTrue(events(refused, "potion-death").isEmpty());
        resolved.addAll(refused);

        assertTrue(act(game, 4, ActionType.HEAL));
        assertTrue(act(game, 4, ActionType.POISON, id(6)));
        assertFalse(player(game, 4).lifePotion());
        assertFalse(player(game, 4).deathPotion());
        until(game, current -> current.phase() == GamePhase.DAWN);
        resolved.addAll(game.drainEvents());
        oneDeath(resolved, 1, "MONKEY", RoleId.SAVANT_MONKEY);
        oneDeath(resolved, 6, "POISON", RoleId.VILLAGER);
        assertTrue(player(game, 5).alive());
        privateEvent(resolved, "potion-life", 4);
        privateEvent(resolved, "potion-death", 4);
        for (Participant viewer : game.participants().values()) {
            if (viewer.id().equals(id(1))) continue;
            assertTrue(game.nightClues(viewer.id()).stream().noneMatch(clue ->
                    Set.of("monkey-inspect", "monkey-continue").contains(clue.event().key())));
        }
    }

    @Test
    @DisplayName("INT-044 — morsure et poison du Colosse gardent une riposte aux audiences strictes")
    void bittenAndPoisonedColossusRetaliatesOnceWithPrivateChoiceAndExactPackAudience() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        assertFalse(player(game, 3).deathPotion());
        assertTrue(player(game, 3).lifePotion());
        assertTrue(game.pass(id(3), game.token()));
        turn(game, NightTurn.COLOSSUS);
        List<GameEvent> resolved = new ArrayList<>(game.drainEvents());
        List<GameEvent> awakening = events(resolved, "colossus-turn");
        assertEquals(3, awakening.size());
        assertEquals(Set.of(id(1), id(2), id(8)), awakening.stream()
                .map(GameEvent::recipient).collect(Collectors.toSet()));
        ActionToken choice = game.token();
        assertTrue(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(2)), choice));
        assertFalse(game.submit(id(1), ActionType.COLOSSUS_REVENGE, List.of(id(8)), choice));
        until(game, current -> current.phase() == GamePhase.DAWN);
        resolved.addAll(game.drainEvents());
        privateEvent(resolved, "colossus-choice", 1);
        privateEvent(resolved, "potion-death", 3);
        oneDeath(resolved, 1, "POISON", RoleId.COLOSSUS);
        oneDeath(resolved, 2, "COLOSSUS", RoleId.WEREWOLF);
        assertTrue(player(game, 8).alive());
        assertTrue(game.nightClues(id(4)).stream().noneMatch(clue ->
                Set.of("colossus-turn", "colossus-choice").contains(clue.event().key())));
    }

    @Test
    @DisplayName("INT-044 — soin et poison du Colosse consomment les potions sans dévoiler la meute")
    void healedBiteAndPoisonSpendBothPotionsWithoutRestoringRetaliationOrDisclosure() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.HEAL));
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        assertFalse(player(game, 3).lifePotion());
        assertFalse(player(game, 3).deathPotion());
        dawnWithoutColossus(game);
        List<GameEvent> resolved = game.drainEvents();
        oneDeath(resolved, 1, "POISON", RoleId.COLOSSUS);
        privateEvent(resolved, "potion-life", 3);
        privateEvent(resolved, "potion-death", 3);
        noColossusInformation(game, resolved);
        assertTrue(player(game, 2).alive());
        assertTrue(player(game, 8).alive());
    }

    @Test
    @DisplayName("INT-044 — la Mère neutralise le Colosse avant morsure et poison sans fuite de meute")
    void suppressionOfBittenAndPoisonedColossusPreventsRetaliationAndKeepsMotherNoticesPrivate() {
        GameSession game = game(Map.of(1, RoleId.COLOSSUS, 2, RoleId.POWERFUL_WOLF_MOTHER,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        game.drainEvents();
        assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        assertSuppressed(game, RoleId.COLOSSUS);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        assertFalse(player(game, 3).deathPotion());
        assertTrue(player(game, 3).lifePotion());
        assertTrue(game.pass(id(3), game.token()));
        dawnWithoutColossus(game);
        List<GameEvent> resolved = game.drainEvents();
        oneDeath(resolved, 1, "POISON", RoleId.VILLAGER);
        privateEvent(resolved, "mother-choice", 2);
        privateEvent(resolved, "mother-targeted", 1);
        privateEvent(resolved, "potion-death", 3);
        noColossusInformation(game, resolved);
        assertTrue(player(game, 2).alive());
        assertTrue(player(game, 8).alive());
    }

    @Test
    @DisplayName("INT-044 — le Marionnettiste résiste à la morsure, révèle sa carte puis meurt du poison")
    void bittenAndPoisonedPuppetRevealsOnceBeforeItsUniquePoisonDeath() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.WEREWOLF, 3, RoleId.WITCH));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        assertFalse(player(game, 3).deathPotion());
        assertTrue(player(game, 3).lifePotion());
        assertTrue(game.pass(id(3), game.token()));
        until(game, current -> current.phase() == GamePhase.DAWN);
        List<GameEvent> resolved = game.drainEvents();
        List<GameEvent> revealed = events(resolved, "puppet-revealed");
        assertEquals(1, revealed.size());
        assertNull(revealed.getFirst().recipient());
        assertFalse(game.canSpeak(id(1)));
        oneDeath(resolved, 1, "POISON", RoleId.PUPPET_MASTER);
        assertTrue(resolved.indexOf(revealed.getFirst()) < resolved.indexOf(events(resolved, "death").getFirst()));
        privateEvent(resolved, "potion-death", 3);
        assertTrue(player(game, 2).alive());
    }

    @Test
    @DisplayName("INT-044 — le Marionnettiste neutralisé meurt sans révélation malgré morsure et poison")
    void suppressionOfBittenAndPoisonedPuppetPreventsItsRevelationWithoutChangingPotionCharges() {
        GameSession game = game(Map.of(1, RoleId.PUPPET_MASTER, 2, RoleId.POWERFUL_WOLF_MOTHER,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        game.drainEvents();
        assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        assertSuppressed(game, RoleId.PUPPET_MASTER);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        assertFalse(player(game, 3).deathPotion());
        assertTrue(player(game, 3).lifePotion());
        assertTrue(game.pass(id(3), game.token()));
        until(game, current -> current.phase() == GamePhase.DAWN);
        List<GameEvent> resolved = game.drainEvents();
        oneDeath(resolved, 1, "POISON", RoleId.VILLAGER);
        assertTrue(events(resolved, "puppet-revealed").isEmpty());
        privateEvent(resolved, "mother-choice", 2);
        privateEvent(resolved, "mother-targeted", 1);
        privateEvent(resolved, "potion-death", 3);
        assertTrue(player(game, 2).alive());
        assertTrue(player(game, 8).alive());
    }
}
