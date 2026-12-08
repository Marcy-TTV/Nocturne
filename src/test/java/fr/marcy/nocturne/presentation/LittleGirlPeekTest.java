package fr.marcy.nocturne.presentation;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LittleGirlPeekTest {
    private final UUID girl = UUID.randomUUID();
    private final UUID wolf = UUID.randomUUID();
    private final UUID reconnectingWolf = UUID.randomUUID();
    private final UUID outsider = UUID.randomUUID();
    private final FakeAccess access = new FakeAccess();
    private final FakeScene scene = new FakeScene();
    private final LittleGirlPeek peek = new LittleGirlPeek(access, scene);
    private final LittleGirlPeek.Window window = new LittleGirlPeek.Window(42, girl, Set.of(wolf, reconnectingWolf));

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
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));

        var nextWake = new LittleGirlPeek.Window(43, girl, Set.of(wolf));
        assertTrue(peek.ensurePackWindow(nextWake));
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 43));
        assertEquals(LittleGirlPeek.PeekResult.CLOSED, peek.toggle(girl, 43));
    }

    @Test void aClosedOrExpiredGlimpseCannotBeOpenedAgainDuringTheSameWake() {
        open();
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        assertEquals(LittleGirlPeek.PeekResult.CLOSED, peek.toggle(girl, 42));
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));

        var nextWake = new LittleGirlPeek.Window(43, girl, Set.of(wolf));
        assertTrue(peek.ensurePackWindow(nextWake));
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 43));
        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS; i++) peek.tick();
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 43));
    }

    @Test void pauseAndReconnectKeepTheUsedStateAndRemainingExposure() {
        open();
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        for (int i = 0; i < 12; i++) peek.tick();
        int shown = scene.shown;
        int cleared = scene.cleared;

        peek.suspendWindow(); // A pause hides the scene and freezes its remaining ticks.
        assertEquals(cleared + 1, scene.cleared);
        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS * 2; i++) peek.tick();
        assertEquals(shown, scene.shown);
        assertTrue(peek.ensurePackWindow(window));
        assertEquals(shown + 1, scene.shown);

        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS - 13; i++) peek.tick();
        assertEquals(cleared + 1, scene.cleared);
        assertEquals(shown + 1, scene.shown);
        peek.tick();
        assertEquals(cleared + 2, scene.cleared);
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
    }

    @Test void aWolfRejoiningDuringAnActiveGlimpseReceivesTheExistingClueWithoutResettingIt() {
        open();
        scene.onlineWolves.add(wolf);
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        for (int i = 0; i < 7; i++) peek.tick();

        scene.onlineWolves.add(reconnectingWolf);
        assertTrue(peek.ensurePackWindow(window));
        assertTrue(scene.clueViewers.contains(reconnectingWolf));
        assertEquals(1, scene.shown, "reconnection must not recreate or extend the glimpse");

        int cleared = scene.cleared;
        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS - 8; i++) peek.tick();
        assertEquals(cleared, scene.cleared);
        peek.tick();
        assertEquals(cleared + 1, scene.cleared);
    }

    @Test void disconnectEndsAnActiveGlimpseWithoutRestoringItsUseOrExtendingIt() {
        open();
        assertEquals(LittleGirlPeek.PeekResult.OPENED, peek.toggle(girl, 42));
        for (int i = 0; i < 12; i++) peek.tick();
        int shown = scene.shown;
        int cleared = scene.cleared;

        access.eligible = false;
        peek.participantDisconnected();
        assertEquals(cleared + 1, scene.cleared);
        for (int i = 0; i < LittleGirlPeek.GLIMPSE_TICKS * 2; i++) peek.tick();
        access.eligible = true;

        assertTrue(peek.ensurePackWindow(window));
        assertEquals(shown, scene.shown);
        assertEquals(LittleGirlPeek.PeekResult.REFUSED, peek.toggle(girl, 42));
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

        peek.suspendWindow(); // Paper hides the scene when a participant disconnects.
        assertTrue(peek.ensurePackWindow(window));
        assertEquals(LittleGirlPeek.PeekResult.CLOSED, peek.toggle(girl, 42));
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
        final Set<UUID> onlineWolves = new HashSet<>();
        final Set<UUID> clueViewers = new HashSet<>();
        boolean showSucceeds = true;
        boolean valid = true;
        boolean looking = true;
        int shown;
        int cleared;

        @Override public boolean show(LittleGirlPeek.Window window) {
            shown++;
            if (showSucceeds) clueViewers.addAll(onlineWolves);
            return showSucceeds;
        }
        @Override public boolean valid(LittleGirlPeek.Window window) { return valid; }
        @Override public boolean lookingAtClue(UUID wolf) { return looking; }
        @Override public void refreshConnectedWolves(LittleGirlPeek.Window window) {
            clueViewers.addAll(onlineWolves);
        }
        @Override public void clear() { cleared++; clueViewers.clear(); }
    }
}
