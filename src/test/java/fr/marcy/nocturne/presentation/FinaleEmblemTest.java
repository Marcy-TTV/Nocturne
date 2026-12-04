package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.presentation.ArenaAtmosphere.Scene;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FinaleEmblemTest {
    @Test void endingScenesHaveDistinctBoundedShapes() {
        var emblems = Set.of(FinaleEmblem.forScene(Scene.VERDICT), FinaleEmblem.forScene(Scene.WOLVES),
                FinaleEmblem.forScene(Scene.WHITE_WOLF), FinaleEmblem.forScene(Scene.LOVERS),
                FinaleEmblem.forScene(Scene.DRAW));
        assertEquals(5, emblems.size());
        assertNull(FinaleEmblem.forScene(Scene.NIGHT));
        assertNull(FinaleEmblem.forScene(Scene.VOTE));
        for (var emblem : emblems) {
            assertFalse(emblem.points().isEmpty());
            assertTrue(emblem.points().size() <= 40);
            assertTrue(emblem.points().stream().allMatch(point -> Math.abs(point.x()) <= 5 && Math.abs(point.y()) <= 3));
        }
    }

    @Test void resultsWaitForTheLastCueOnlyWhenThereIsTimeToReadThem() {
        assertEquals(32, ArenaAtmosphere.finaleResultsDelay(Scene.WOLVES, 3));
        assertEquals(26, ArenaAtmosphere.finaleResultsDelay(Scene.DRAW, 20));
        assertEquals(0, ArenaAtmosphere.finaleResultsDelay(Scene.VERDICT, 2));
        assertEquals(0, ArenaAtmosphere.finaleResultsDelay(Scene.NIGHT, 20));
    }
}
