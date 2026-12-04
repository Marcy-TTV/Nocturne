package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import java.util.EnumSet;
import java.util.List;

/** Tracks cues for one match, including deaths that occur between two published phases. */
public final class PhaseAnnouncements {
    private final EnumSet<GamePhase> announced = EnumSet.noneOf(GamePhase.class);
    private int currentNight;
    private boolean nightDeaths;
    private boolean councilCalled;

    public void observe(int night, List<GameEvent> events) {
        for (GameEvent event : events) {
            if (night != currentNight && event.key().equals("phase")
                    && "NIGHT_TRANSITION".equals(event.values().get("phase"))) {
                currentNight = night;
                announced.clear();
                nightDeaths = false;
                councilCalled = false;
            }
            if (event.key().equals("death")) nightDeaths = true;
        }
    }

    public boolean firstAnnouncement(GamePhase phase) {
        return announced.add(phase);
    }

    public boolean peacefulDawn() {
        return !nightDeaths;
    }

    public boolean firstCouncilCall() {
        if (councilCalled) return false;
        councilCalled = true;
        return true;
    }
}
