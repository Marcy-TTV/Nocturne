package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.game.village.VillageBuilding;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArenaSeatingTest {
    private final Location lobby = new Location(null, 0, 65, 0);
    private final Location seat = new Location(null, 8, 65, 8);
    private final UUID returning = new UUID(0, 1);

    @Test
    void debateReturnChecksTheActualDestinationAndCanBeRetried() {
        var position = new AtomicReference<>(lobby);
        assertFalse(GameController.returnToSeat(player(position, true), seat));
        assertFalse(GameController.returnToSeat(player(position, false, lobby), seat));
        assertTrue(GameController.returnToSeat(player(position, false), seat));
        assertEquals(seat, position.get());
        assertTrue(GameController.returnToSeat(player(position, true), seat));
    }

    @Test
    void aRefusedSeatRevertsEarlierTeleportsAndAllowsRetry() {
        var first = new AtomicReference<>(lobby);
        var second = new AtomicReference<>(lobby);
        var destinations = new LinkedHashMap<Player, Location>();
        destinations.put(player(first, false), seat);
        var rejected = player(second, true);
        destinations.put(rejected, seat);

        assertThrows(IllegalStateException.class, () -> GameController.teleportToSeats(destinations));
        assertEquals(lobby, first.get());
        assertEquals(lobby, second.get());

        destinations.remove(rejected);
        destinations.put(player(second, false), seat);
        GameController.teleportToSeats(destinations);
        assertEquals(seat, first.get());
        assertEquals(seat, second.get());
    }

    @Test
    void reconnectOnlyReclaimsTheRoleAfterThePlayerReachesTheSeat() {
        var roles = new RoleAssignmentService();
        var game = new GameSession(new GameRules(Map.of(), 6, 5), 41);
        for (int i = 1; i <= 6; i++) {
            UUID id = new UUID(0, i);
            assertTrue(game.join(id, "Habitant " + i));
            game.ready(id, true);
        }
        game.start(roles.preset(6));
        var participant = game.participants().get(returning);
        var assignedRole = participant.role();
        game.disconnect(returning);
        var position = new AtomicReference<>(lobby);

        assertFalse(GameController.rejoinAtSeat(game, player(position, true), seat));
        assertFalse(GameController.rejoinAtSeat(game, player(position, false, lobby), seat));
        assertFalse(participant.connected());
        assertTrue(game.availableActions(returning).isEmpty());
        assertTrue(GameController.rejoinAtSeat(game, player(position, false), seat));
        assertTrue(participant.connected());
        assertEquals(assignedRole, participant.role());
        assertEquals(seat, position.get());
        assertEquals(1, game.drainEvents().stream().filter(event -> event.key().equals("reconnect")).count());
    }

    @Test
    void aConcealedRustDeathKeepsItsSeatAndNightBlindnessUntilDawnIncludingOnReconnect() {
        GameSession game = knightAttack();
        UUID living = new UUID(0, 3), knight = new UUID(0, 5);
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_TRANSITION);

        assertFalse(game.participants().get(returning).alive());
        assertTrue(game.publiclyAlive(returning));
        assertTrue(GameController.seated(game, returning));
        assertTrue(GameController.hiddenFrom(game, returning, living));
        assertFalse(GameController.hiddenFrom(game, knight, living));
        assertTrue(game.availableActions(returning).isEmpty());

        assertTrue(game.pause());
        assertTrue(GameController.seated(game, returning));
        assertTrue(GameController.hiddenFrom(game, returning, living));
        assertTrue(game.resume());

        game.disconnect(returning);
        assertFalse(GameController.seated(game, returning));
        var position = new AtomicReference<>(lobby);
        assertFalse(GameController.rejoinAtSeat(game, player(position, true), seat));
        assertFalse(game.participants().get(returning).connected());
        assertTrue(GameController.rejoinAtSeat(game, player(position, false), seat));
        assertEquals(seat, position.get());
        assertFalse(game.participants().get(returning).alive());
        assertTrue(GameController.seated(game, returning));
        assertTrue(GameController.hiddenFrom(game, returning, living));

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        assertFalse(GameController.seated(game, returning));
        assertFalse(GameController.hiddenFrom(game, returning, living));
        assertTrue(GameController.hiddenFrom(game, living, returning));
    }

    @Test
    void bakerObservationShowsLivingPeopleWithoutASecretFactionFilterAndClosesOnPauseOrTurnEnd() {
        UUID baker = new UUID(0, 1), wolf = new UUID(0, 2), villager = new UUID(0, 3), dead = new UUID(0, 6);
        var game = new GameSession(GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX)
                .withVillageModule(true), 53L);
        var fixed = new LinkedHashMap<UUID, RoleId>();
        for (int index = 1; index <= 6; index++) {
            UUID id = new UUID(0, index);
            game.join(id, "Habitant " + index);
            game.ready(id, true);
            fixed.put(id, index == 2 ? RoleId.WEREWOLF : RoleId.VILLAGER);
        }
        game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5), fixed, Map.of(baker, VillageBuilding.BAKER));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.PACK);
        assertTrue(GameController.hiddenFrom(game, baker, wolf));
        assertTrue(GameController.hiddenFrom(game, baker, villager));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.BAKER);
        assertEquals(java.util.Optional.of(baker), game.bakerObserver());
        assertFalse(GameController.hiddenFrom(game, baker, wolf));
        assertFalse(GameController.hiddenFrom(game, baker, villager));
        assertTrue(GameController.hiddenFrom(game, villager, wolf));
        game.participants().get(dead).die();
        assertTrue(GameController.hiddenFrom(game, baker, dead));
        game.participants().get(baker).connected(false);
        assertTrue(GameController.hiddenFrom(game, baker, wolf));
        game.participants().get(baker).connected(true);
        assertFalse(GameController.hiddenFrom(game, baker, wolf));
        assertTrue(game.pause());
        assertTrue(GameController.hiddenFrom(game, baker, wolf));
        assertTrue(game.resume());
        until(game, current -> current.turn() != NightTurn.BAKER || current.phase() != GamePhase.NIGHT_ACTIONS);
        assertTrue(game.bakerObserver().isEmpty());
    }

    private GameSession knightAttack() {
        var game = new GameSession(GameRules.acceleratedDefaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX), 9041L);
        UUID knight = new UUID(0, 5), otherWolf = new UUID(0, 8);
        for (int index = 1; index <= 10; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
        }
        game.start(Map.of(RoleId.RUSTY_SWORD_KNIGHT, 1, RoleId.WEREWOLF, 2, RoleId.VILLAGER, 7),
                Map.of(knight, RoleId.RUSTY_SWORD_KNIGHT,
                        returning, RoleId.WEREWOLF, otherWolf, RoleId.WEREWOLF));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.PACK);
        for (UUID wolf : List.of(returning, otherWolf)) {
            assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(knight), game.token()));
        }
        return game;
    }

    private static void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 300; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private Player player(AtomicReference<Location> position, boolean refuse) {
        return player(position, refuse, null);
    }

    private Player player(AtomicReference<Location> position, boolean refuse, Location redirect) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    case "getName" -> "Habitant";
                    case "getUniqueId" -> returning;
                    case "getLocation" -> position.get().clone();
                    case "teleport" -> {
                        if (!refuse) position.set((redirect == null ? (Location) arguments[0] : redirect).clone());
                        yield !refuse;
                    }
                    case "setFallDistance" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
