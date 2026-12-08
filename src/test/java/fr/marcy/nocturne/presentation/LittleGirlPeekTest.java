package fr.marcy.nocturne.presentation;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LittleGirlPeekTest {
    private final UUID girl = UUID.randomUUID();
    private final UUID wolf = UUID.randomUUID();
    private final UUID outsider = UUID.randomUUID();
    private final FakeAccess access = new FakeAccess();
    private final FakeScene scene = new FakeScene();
    private final LittleGirlPeek peek = new LittleGirlPeek(access, scene);
    private final LittleGirlPeek.Window window = new LittleGirlPeek.Window(42, girl, Set.of(wolf));

    @Test void prototypeIsDisabledUntilTheHumanRecipeIsExplicitlyApproved() {
        assertFalse(peek.openPackWindow(window));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
        assertEquals(0, scene.shown);
        assertEquals(0, access.requests);
        open();
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
    }

    @Test void wrongActorsAndStaleTokensCannotOpenOrCloseTheCurrentGlimpse() {
        open();
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(wolf, 42));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(outsider, 42));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 41));
        assertEquals(0, scene.shown);
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        int cleared = scene.cleared;
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 41));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 41));
        assertEquals(cleared, scene.cleared);
        assertTrue(peek.window().isPresent());
    }

    @Test void everyGlimpseHasABoundedExposureAndCanBeClosedVoluntarily() {
        open();
        peek.toggle(girl, 42);
        int before = scene.cleared;
        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS - 1; i++) peek.tick();
        assertEquals(before, scene.cleared);
        peek.tick();
        assertEquals(before + 1, scene.cleared);
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        assertEquals(LittleGirlPeek.PeekResult.CLOSED, peek.toggle(girl, 42));
    }

    @Test void endingPackOrEnteringMotherImmediatelyRevokesTheWholeWindow() {
        open();
        peek.toggle(girl, 42);
        access.eligible = false; // The engine gate excludes every turn other than collective PACK.
        peek.tick();
        assertTrue(peek.window().isEmpty());
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        assertEquals(0, access.requests);
    }

    @Test void discoveryRequiresALivePackMemberAVisibleClueAndTheSameWindow() {
        open();
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        peek.toggle(girl, 42);
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(outsider, 42));
        access.wolfPresent = false;
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        access.wolfPresent = true;
        scene.looking = false;
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        scene.looking = true;
        scene.valid = false;
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        scene.valid = true;
        assertEquals(0, access.requests);
        assertEquals(LittleGirlPeek.Discovery.REPLACEMENT_REQUESTED, peek.discover(wolf, 42));
        assertEquals(1, access.requests);
        assertEquals(wolf, access.discoverer);
        assertEquals(window, access.found);
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
    }

    @Test void discoveryCannotApplyAVictimReplacementItselfOrRetryARefusedOne() {
        open();
        peek.toggle(girl, 42);
        access.acceptRequest = false;
        assertEquals(LittleGirlPeek.Discovery.FOUND, peek.discover(wolf, 42));
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        assertEquals(1, access.requests);
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
    }

    @Test void anActionAfterThePackWindowClosesIsRejectedBeforeTheNextTick() {
        open();
        peek.toggle(girl, 42);
        access.eligible = false;
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        assertEquals(0, access.requests);
        assertTrue(peek.window().isEmpty());
    }

    @Test void sceneFailureAndMovementClearAllTemporaryEntities() {
        open();
        scene.showSucceeds = false;
        int before = scene.cleared;
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
        assertEquals(before + 1, scene.cleared);
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
        scene.showSucceeds = true;
        peek.toggle(girl, 42);
        scene.valid = false;
        peek.tick();
        assertEquals(before + 2, scene.cleared);
        assertEquals(LittleGirlPeek.Discovery.NONE, peek.discover(wolf, 42));
    }

    @Test void aNewWindowRevokesTheOldOneAndAllowsItsOwnVoluntaryPeek() {
        open();
        peek.toggle(girl, 42);
        peek.discover(wolf, 42);
        var next = new LittleGirlPeek.Window(43, girl, Set.of(wolf));
        assertTrue(peek.openPackWindow(next));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 43));
        peek.closeWindow();
        assertTrue(peek.window().isEmpty());
    }

    @Test void reconnectingTheGirlReopensTheSamePackTurnWithoutResettingAnActiveWindow() {
        open();
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        int shown = scene.shown;
        int cleared = scene.cleared;

        assertTrue(peek.ensurePackWindow(window));
        assertEquals(window, peek.window().orElseThrow());
        assertEquals(shown, scene.shown);
        assertEquals(cleared, scene.cleared);

        peek.closeWindow(); // Paper closes its scene when the Little Girl disconnects.
        assertTrue(peek.ensurePackWindow(window));
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        assertEquals(shown + 1, scene.shown);
    }

    @Test void aChangedPackSnapshotStartsAFreshWindowAndRevalidatesEligibility() {
        open();
        var next = new LittleGirlPeek.Window(42, girl, Set.of(wolf, outsider));

        assertTrue(peek.ensurePackWindow(next));
        assertEquals(next, peek.window().orElseThrow());
        assertEquals(0, access.requests);
        access.eligible = false;
        assertFalse(peek.ensurePackWindow(next));
        assertTrue(peek.window().isEmpty());
    }

    @Test void packMembershipIsAnImmutableServerSnapshot() {
        var wolves = new HashSet<>(Set.of(wolf));
        var captured = new LittleGirlPeek.Window(9, girl, wolves);
        wolves.clear();
        assertEquals(Set.of(wolf), captured.wolves());
        assertThrows(UnsupportedOperationException.class, () -> captured.wolves().add(outsider));
        assertThrows(IllegalArgumentException.class, () -> new LittleGirlPeek.Window(9, girl, Set.of(girl)));
    }

    private void open() {
        peek.approveHumanRecipe();
        assertTrue(peek.openPackWindow(window));
    }

    private static final class FakeAccess implements LittleGirlPeek.Access {
        boolean eligible = true;
        boolean wolfPresent = true;
        boolean acceptRequest = true;
        int requests;
        UUID discoverer;
        LittleGirlPeek.Window found;

        @Override public boolean eligible(LittleGirlPeek.Window window) { return eligible; }
        @Override public boolean wolfPresent(LittleGirlPeek.Window window, UUID wolf) { return wolfPresent; }
        @Override public boolean requestVictimReplacement(LittleGirlPeek.Window window, UUID wolf) {
            requests++;
            found = window;
            discoverer = wolf;
            return acceptRequest;
        }
    }

    private static final class FakeScene implements LittleGirlPeek.Scene {
        boolean showSucceeds = true;
        boolean valid = true;
        boolean looking = true;
        int shown;
        int cleared;

        @Override public boolean show(LittleGirlPeek.Window window) { shown++; return showSucceeds; }
        @Override public boolean valid(LittleGirlPeek.Window window) { return valid; }
        @Override public boolean lookingAtClue(UUID wolf) { return looking; }
        @Override public void clear() { cleared++; }
    }
}
