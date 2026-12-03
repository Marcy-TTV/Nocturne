package fr.marcy.nocturne.game;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArenaSeatingTest {
    private final Location lobby = new Location(null, 0, 65, 0);
    private final Location seat = new Location(null, 8, 65, 8);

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

    private static Player player(AtomicReference<Location> position, boolean refuse) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    case "getName" -> "Habitant";
                    case "getLocation" -> position.get().clone();
                    case "teleport" -> {
                        if (!refuse) position.set(((Location) arguments[0]).clone());
                        yield !refuse;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
