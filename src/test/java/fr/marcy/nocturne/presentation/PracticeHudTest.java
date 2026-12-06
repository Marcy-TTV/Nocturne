package fr.marcy.nocturne.presentation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PracticeHudTest {
    private static final class Viewer implements Audience {
        final Set<BossBar> visible = new HashSet<>();
        final List<BossBar> shown = new ArrayList<>();
        final List<BossBar> hidden = new ArrayList<>();
        int actionBars;
        @Override public void showBossBar(BossBar bar) { visible.add(bar); shown.add(bar); }
        @Override public void hideBossBar(BossBar bar) { visible.remove(bar); hidden.add(bar); }
        @Override public void sendActionBar(Component message) { actionBars++; }
    }

    private BossBar lobby() {
        return BossBar.bossBar(Component.text("Préparation"), 1, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    }

    @Test void replacesOnlyThePracticingViewersLobbyClockAndRestoresItOnce() {
        var viewer = new Viewer();
        var neighbour = new Viewer();
        var lobby = lobby();
        viewer.showBossBar(lobby);
        neighbour.showBossBar(lobby);

        var hud = new PracticeHud(viewer, lobby, () -> true);
        assertEquals(1, viewer.visible.size());
        assertFalse(viewer.visible.contains(lobby));
        assertEquals(Set.of(lobby), neighbour.visible);
        var practice = viewer.visible.iterator().next();
        var label = Component.text("Simulation · Débat · 120 s");
        hud.status(label);
        assertEquals(label, practice.name());
        assertEquals(Component.text("Préparation"), lobby.name());
        assertEquals(0, viewer.actionBars);

        hud.close();
        hud.close();
        assertEquals(Set.of(lobby), viewer.visible);
        assertEquals(List.of(lobby, practice, lobby), viewer.shown);
        assertEquals(List.of(lobby, practice), viewer.hidden);
        hud.status(Component.text("ancien message"));
        assertEquals(label, practice.name());
    }

    @Test void doesNotRestoreAnObsoleteLobbyForADisconnectedOrReleasedViewer() {
        var connected = new AtomicBoolean(true);
        var viewer = new Viewer();
        var lobby = lobby();
        viewer.showBossBar(lobby);
        var hud = new PracticeHud(viewer, lobby, connected::get);
        connected.set(false);
        hud.close();
        assertTrue(viewer.visible.isEmpty());
        assertEquals(2, viewer.shown.size());
        assertEquals(0, viewer.actionBars);
    }
}
