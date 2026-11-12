package fr.marcy.nocturne.gui;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for GUI menu presentation and line wrapping utilities.
 */
class GuiMenuTest {

    @Test
    void testGuiMenuWrapLines() {
        String longText = "Vous avez une potion de vie et une potion de mort pour toute la partie. " +
                "Vous pouvez sauver la victime de la meute et empoisonner une autre personne pendant la même nuit.";
        List<String> wrapped = GuiMenu.wrapLines(List.of(longText), 42);
        assertFalse(wrapped.isEmpty());
        assertTrue(wrapped.size() > 1);
        for (String line : wrapped) {
            assertTrue(line.length() <= 42, "Line exceeds max width: " + line);
        }
    }
}
