package fr.marcy.nocturne.presentation;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Server-side lifecycle for the D06 prototype; no role or target result is sent to a client. */
public final class LittleGirlPeek {
    public static final int GLIMPSE_TICKS = 40;

    public record Window(long token, UUID girl, Set<UUID> wolves) {
        public Window {
            Objects.requireNonNull(girl, "girl");
            wolves = Set.copyOf(wolves);
            if (wolves.contains(girl)) throw new IllegalArgumentException("The observer is not a pack member");
        }
    }

    /** Every method is called on the server thread and must revalidate the captured game identity. */
    public interface Access {
        /** True only for an eligible, connected girl during this exact collective PACK window. Never MOTHER. */
        boolean eligible(Window window);
        boolean wolfPresent(Window window, UUID wolf);
        /** Ask the engine to offer/apply its legal victim replacement; presentation never changes a death. */
        boolean requestVictimReplacement(Window window, UUID discoveringWolf);
    }

    public interface Scene {
        /** An optically empty glimpse is permitted; a failed setup must return false. */
        boolean show(Window window);
        boolean valid(Window window);
        boolean lookingAtClue(UUID wolf);
        void clear();
    }

    public enum PeekResult { REFUSED, OPENED, CLOSED }
    public enum Discovery { NONE, FOUND, REPLACEMENT_REQUESTED }

    private final Access access;
    private final Scene scene;
    private boolean humanRecipeApproved;
    private Window window;
    private int remaining;
    private boolean discovered;

    /** Deliberately disabled until an explicit human recipe approves the optical experience. */
    public LittleGirlPeek(Access access, Scene scene) {
        this.access = Objects.requireNonNull(access, "access");
        this.scene = Objects.requireNonNull(scene, "scene");
    }

    public void approveHumanRecipe() { humanRecipeApproved = true; }

    public boolean openPackWindow(Window next) {
        Objects.requireNonNull(next, "next");
        closeWindow();
        if (!humanRecipeApproved || !access.eligible(next)) return false;
        window = next;
        return true;
    }

    /** Reuses the same live turn across a reconnect without extending or resetting an active glimpse. */
    public boolean ensurePackWindow(Window next) {
        Objects.requireNonNull(next, "next");
        if (window != null && window.token() == next.token() && window.girl().equals(next.girl())
                && window.wolves().equals(next.wolves()) && access.eligible(window)) return true;
        return openPackWindow(next);
    }

    public Optional<Window> window() { return Optional.ofNullable(window); }

    public PeekResult toggle(UUID actor, long token) {
        if (!matches(token) || !window.girl().equals(actor) || discovered) return PeekResult.REFUSED;
        if (!access.eligible(window)) {
            closeWindow();
            return PeekResult.REFUSED;
        }
        if (remaining > 0) {
            endPeek();
            return PeekResult.CLOSED;
        }
        if (!scene.show(window)) {
            scene.clear();
            return PeekResult.REFUSED;
        }
        remaining = GLIMPSE_TICKS;
        return PeekResult.OPENED;
    }

    public Discovery discover(UUID wolf, long token) {
        if (!matches(token) || remaining == 0 || discovered || !window.wolves().contains(wolf)) {
            return Discovery.NONE;
        }
        if (!access.eligible(window)) {
            closeWindow();
            return Discovery.NONE;
        }
        if (!access.wolfPresent(window, wolf) || !scene.valid(window) || !scene.lookingAtClue(wolf)) {
            return Discovery.NONE;
        }
        Window found = window;
        discovered = true;
        endPeek();
        return access.requestVictimReplacement(found, wolf)
                ? Discovery.REPLACEMENT_REQUESTED : Discovery.FOUND;
    }

    public void tick() {
        if (window == null) return;
        if (!access.eligible(window)) {
            closeWindow();
        } else if (remaining > 0 && (!scene.valid(window) || --remaining == 0)) {
            endPeek();
        }
    }

    public void endPeek() {
        remaining = 0;
        scene.clear();
    }

    public void closeWindow() {
        window = null;
        discovered = false;
        endPeek();
    }

    private boolean matches(long token) { return window != null && window.token() == token; }
}
