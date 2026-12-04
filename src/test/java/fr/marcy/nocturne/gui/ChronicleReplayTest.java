package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.GameSession.ChronicleEntry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronicleReplayTest {
    @Test
    void theTimelineUsesRecordedOrderAndOnlyPublicFields() {
        var death = new ChronicleEntry(1, "death.announced", Map.of("player", "Ana", "role", "WITCH"));
        var privateClue = new ChronicleEntry(1, "events.inspect", Map.of("target", "Ana", "role", "WITCH"));
        var malformed = new ChronicleEntry(1, "events.raven", Map.of("role", "RAVEN"));
        var vote = new ChronicleEntry(1, "chronicle.vote-result", Map.of("result", "Égalité", "voter", "Sam"));
        var forced = new ChronicleEntry(1, "end.forced", Map.of());
        var ending = new ChronicleEntry(1, "end.lovers", Map.of("player", "Sam", "role", "WITCH"));

        var timeline = new ChronicleReplay.Timeline(List.of(death, privateClue, malformed, vote, forced, ending));

        assertEquals(3, timeline.size());
        assertEquals(Map.of("player", "Ana"), timeline.entry().values());
        assertTrue(timeline.advance(ChronicleReplay.SCENE_TICKS));
        assertEquals(Map.of("result", "Égalité"), timeline.entry().values());
        assertTrue(timeline.advance(ChronicleReplay.SCENE_TICKS));
        assertEquals(new ChronicleEntry(1, "end.lovers", Map.of()), timeline.entry());
        assertFalse(timeline.hasNext());
    }

    @Test
    void seekingRestartsTheSceneDurationAndAutoplayStopsAtTheEnd() {
        var scene = new ChronicleEntry(1, "events.tribunal-open", Map.of());
        var timeline = new ChronicleReplay.Timeline(List.of(scene, scene, scene));

        assertFalse(timeline.advance(ChronicleReplay.SCENE_TICKS - 1));
        timeline.seek(1);
        assertFalse(timeline.advance(ChronicleReplay.SCENE_TICKS - 1));
        assertEquals(1, timeline.index());
        assertTrue(timeline.advance(1));
        assertEquals(2, timeline.index());
        assertFalse(timeline.advance(ChronicleReplay.SCENE_TICKS));
        timeline.seek(-1);
        assertEquals(0, timeline.index());
    }
}
