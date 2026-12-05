package fr.marcy.nocturne.presentation;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaperLittleGirlSceneTest {
    @Test void anEmptyNarrowFieldNeverTurnsIntoAnAutomaticPackList() {
        var eye = new Location(null, 0, 64, 0, 0, 0);
        assertTrue(PaperLittleGirlScene.inFrame(eye, new Location(null, 0, 64, 18)));
        assertFalse(PaperLittleGirlScene.inFrame(eye, new Location(null, 4, 64, 18)));
        assertFalse(PaperLittleGirlScene.inFrame(eye, new Location(null, 0, 64, -18)));
        assertFalse(PaperLittleGirlScene.inFrame(eye, new Location(null, 0, 64, 37)));
        assertFalse(PaperLittleGirlScene.inFrame(eye, eye.clone()));
        eye.setYaw(180);
        assertTrue(PaperLittleGirlScene.inFrame(eye, new Location(null, 0, 64, -18)));
    }

    @Test void theDiscoveryGestureMustActuallyAimAtTheSmallClue() {
        var eye = new Location(null, 0, 64, 0, 0, 0);
        assertTrue(PaperLittleGirlScene.aimsAt(eye, new Location(null, 0.30, 64, 18)));
        assertFalse(PaperLittleGirlScene.aimsAt(eye, new Location(null, 0.36, 64, 18)));
        assertFalse(PaperLittleGirlScene.aimsAt(eye, new Location(null, 0, 64, -18)));
        assertFalse(PaperLittleGirlScene.aimsAt(eye, new Location(null, 0, 64, 37)));
        assertFalse(PaperLittleGirlScene.aimsAt(eye, eye.clone()));
    }
}
