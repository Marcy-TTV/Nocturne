package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleAssignmentService;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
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
