package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tracks cues for one match, including deaths that occur between two published phases. */
public final class PhaseAnnouncements {
    public record DawnVictim(UUID id, String name) {}

    private final EnumSet<GamePhase> announced = EnumSet.noneOf(GamePhase.class);
    private final Map<UUID, DawnVictim> dawnVictims = new LinkedHashMap<>();
    private int currentNight;
    private boolean collectingNightDeaths;
    private boolean councilCalled;

    public void observe(int night, List<GameEvent> events) {
        for (GameEvent event : events) {
            if (event.recipient() != null) continue;
            if (event.key().equals("phase")) {
                String phase = event.values().get("phase");
                if (night != currentNight && "NIGHT_TRANSITION".equals(phase)) {
                    currentNight = night;
                    announced.clear();
                    dawnVictims.clear();
                    collectingNightDeaths = true;
                    councilCalled = false;
                }
                if ("DAWN".equals(phase)) collectingNightDeaths = false;
            } else if (collectingNightDeaths && event.key().equals("death")) {
                var id = UUID.fromString(event.values().get("uuid"));
                dawnVictims.putIfAbsent(id, new DawnVictim(id, event.values().get("player")));
            }
        }
    }

    public boolean firstAnnouncement(GamePhase phase) {
        return announced.add(phase);
    }

    public List<DawnVictim> dawnVictims() {
        return List.copyOf(dawnVictims.values());
    }

    public boolean firstCouncilCall() {
        if (councilCalled) return false;
        councilCalled = true;
        return true;
    }
}
