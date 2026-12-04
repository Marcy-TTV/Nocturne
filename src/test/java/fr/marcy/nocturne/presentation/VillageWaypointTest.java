package fr.marcy.nocturne.presentation;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillageWaypointTest {
    @Test void theArrowUsesThePlayersHeadingAndTheDistanceStaysHorizontal() {
        var origin = new Location(null, 0, 64, 0, -90, 0);
        var east = new Location(null, 7.2, 65, 0);
        var southwest = new Location(null, -5, 70, 5);
        assertEquals("↑", VillageWaypoint.arrowTo(origin, east));
        assertEquals("↘", VillageWaypoint.arrowTo(origin, southwest));
        assertEquals(8, VillageWaypoint.blocksTo(origin, east));
        origin.setYaw(0);
        assertEquals("↗", VillageWaypoint.arrowTo(origin, southwest));
        assertEquals(8, VillageWaypoint.blocksTo(origin, southwest));
    }
}
