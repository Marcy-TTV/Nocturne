package fr.marcy.nocturne.world;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LobbyPlacementTest {
    @Test void twentyFiveArrivalsAreSafeSeparatedAndKeepTheView() {
        var origin = new Location(null, 107.5, 129, -1296.5, -75, 0);
        var points = LobbyPlacement.find(origin, 25, p -> p.getY() == 130 && p.getX() >= origin.getX());
        assertEquals(25, points.size());
        assertEquals(129, origin.getY());
        for (int i = 0; i < points.size(); i++) {
            assertEquals(130, points.get(i).getY());
            assertEquals(-75, points.get(i).getYaw());
            for (int j = i + 1; j < points.size(); j++) {
                assertTrue(LobbyPlacement.horizontalDistanceSquared(points.get(i), points.get(j)) >= 4);
            }
        }
    }

    @Test void blockedAreaNeverReturnsUnsafeOrDuplicateFallbacks() {
        var origin = new Location(null, 0.5, 90, 0.5);
        assertTrue(LobbyPlacement.find(origin, 25, p -> false).isEmpty());
        assertEquals(1, LobbyPlacement.find(origin, 25, origin::equals).size());
        assertTrue(LobbyPlacement.find(null, 25, p -> true).isEmpty());
    }
}
