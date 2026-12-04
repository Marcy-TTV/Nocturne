package fr.marcy.nocturne.presentation;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagePanoramaTest {
    @Test void lookingAroundKeepsTheTourAndFlyingAwayEndsIt() {
        var camera = new Location(null, 0.5, 89, 37.5, 0, 25);
        var spectator = camera.clone();
        spectator.setYaw(180);
        assertTrue(VillagePanorama.atShot(spectator, camera));
        assertTrue(VillagePanorama.atShot(spectator.clone().add(0, 0.25, 0), camera));
        assertFalse(VillagePanorama.atShot(spectator.clone().add(0, 0.8, 0), camera));
    }
}
