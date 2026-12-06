package fr.marcy.nocturne.presentation;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;

/** Temporarily replaces one viewer's lobby clock without writing into the chat/action bar area. */
public final class PracticeHud implements AutoCloseable {
    private final Audience viewer;
    private final BossBar lobby;
    private final BooleanSupplier restoreLobby;
    private final BossBar clock = BossBar.bossBar(Component.text("Simulation"), 1,
            BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private boolean closed;

    public PracticeHud(Audience viewer, BossBar lobby, BooleanSupplier restoreLobby) {
        this.viewer = Objects.requireNonNull(viewer);
        this.lobby = Objects.requireNonNull(lobby);
        this.restoreLobby = Objects.requireNonNull(restoreLobby);
        viewer.hideBossBar(lobby);
        viewer.showBossBar(clock);
    }

    public void status(Component label) {
        if (!closed) clock.name(Objects.requireNonNull(label));
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        viewer.hideBossBar(clock);
        if (restoreLobby.getAsBoolean()) viewer.showBossBar(lobby);
    }
}
