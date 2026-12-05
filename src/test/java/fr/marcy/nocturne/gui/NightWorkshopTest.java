package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.ActionType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NightWorkshopTest {
    @Test
    void theSeerUsesARealPrivateInspectionAndCannotConfirmTwice() {
        var lesson = new NightWorkshop.Lesson(NightWorkshop.Exercise.SEER);
        assertEquals(List.of(ActionType.INSPECT), lesson.actions());
        assertFalse(lesson.confirm(ActionType.INSPECT, new UUID(0, 1)));
        UUID wolf = target(lesson, ActionType.INSPECT, "Marceau");
        assertTrue(lesson.confirm(ActionType.INSPECT, wolf));
        var clue = lesson.feedback().getFirst();
        assertEquals("inspect", clue.key());
        assertEquals("WEREWOLF", clue.values().get("role"));
        assertNotNull(clue.recipient());
        assertFalse(lesson.confirm(ActionType.INSPECT, wolf));
    }

    @Test
    void protectingOrHealingLinaChangesTheScriptedNight() {
        var guard = new NightWorkshop.Lesson(NightWorkshop.Exercise.GUARD);
        assertTrue(guard.confirm(ActionType.PROTECT, target(guard, ActionType.PROTECT, "Lina")));
        assertTrue(guard.linaSurvived());

        var witch = new NightWorkshop.Lesson(NightWorkshop.Exercise.WITCH);
        assertEquals(List.of(ActionType.HEAL, ActionType.POISON), witch.actions());
        assertTrue(witch.confirm(ActionType.HEAL, target(witch, ActionType.HEAL, "Lina")));
        assertTrue(witch.linaSurvived());
        assertTrue(witch.feedback().stream().anyMatch(event -> event.key().equals("potion-life")));

        var passing = new NightWorkshop.Lesson(NightWorkshop.Exercise.WITCH);
        assertTrue(passing.pass());
        assertFalse(passing.linaSurvived());
        assertFalse(passing.pass());
    }

    private static UUID target(NightWorkshop.Lesson lesson, ActionType action, String name) {
        return lesson.targets(action).stream().filter(id -> name.equals(lesson.name(id))).findFirst().orElseThrow();
    }
}
