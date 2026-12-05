package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhaseAnnouncementsTest {
    private static final UUID VICTIM = new UUID(0, 1);
    private static final UUID LATE_VICTIM = new UUID(0, 2);

    @Test
    void spectatorPanoramasStayOutsidePrivateWindows() {
        assertTrue(PhaseStatus.spectatorPanorama(GamePhase.DAY_NOMINATION));
        assertTrue(PhaseStatus.spectatorPanorama(GamePhase.DAY_DEFENSE));
        assertTrue(PhaseStatus.publicCountdown(GamePhase.DAY_DEFENSE));
        assertTrue(PhaseStatus.spectatorPanorama(GamePhase.GAME_END));
        for (GamePhase phase : List.of(GamePhase.ROLE_REVEAL, GamePhase.NIGHT_TRANSITION, GamePhase.NIGHT_ACTIONS,
                GamePhase.SERVANT_CHOICE, GamePhase.DEATH_RESOLUTION, GamePhase.PAUSED)) {
            assertFalse(PhaseStatus.spectatorPanorama(phase));
        }
    }

    @Test
    void theBlindServantWindowSharesOnlyTheLastWishesPresentation() {
        assertEquals(GamePhase.DEATH_RESOLUTION, PhaseStatus.publicPhase(GamePhase.SERVANT_CHOICE));
        assertTrue(PhaseStatus.privateWindow(GamePhase.SERVANT_CHOICE));
        assertFalse(PhaseStatus.publicCountdown(GamePhase.SERVANT_CHOICE));
    }
    @Test
    void resumingTheSameNightOrVoteDoesNotReplayTheCinematic() {
        PhaseAnnouncements cues = new PhaseAnnouncements();
        cues.observe(1, List.of(phase(GamePhase.NIGHT_TRANSITION)));
        assertTrue(cues.firstAnnouncement(GamePhase.NIGHT_TRANSITION));

        cues.observe(1, List.of(phase(GamePhase.PAUSED), phase(GamePhase.NIGHT_TRANSITION)));
        assertFalse(cues.firstAnnouncement(GamePhase.NIGHT_TRANSITION));
        assertTrue(cues.firstAnnouncement(GamePhase.DAY_VOTE));

        cues.observe(1, List.of(phase(GamePhase.PAUSED), phase(GamePhase.DAY_VOTE)));
        assertFalse(cues.firstAnnouncement(GamePhase.DAY_VOTE));

        cues.observe(2, List.of(phase(GamePhase.NIGHT_TRANSITION)));
        assertTrue(cues.firstAnnouncement(GamePhase.NIGHT_TRANSITION));
        assertTrue(cues.firstAnnouncement(GamePhase.DAY_VOTE));
    }

    @Test
    void aDayDeathBeforeNightfallDoesNotSpoilTheFollowingDawn() {
        PhaseAnnouncements cues = new PhaseAnnouncements();
        cues.observe(1, List.of(phase(GamePhase.NIGHT_TRANSITION)));
        cues.observe(2, List.of(death(), phase(GamePhase.NIGHT_TRANSITION)));
        cues.observe(2, List.of(phase(GamePhase.DAWN)));

        assertTrue(cues.firstAnnouncement(GamePhase.DAWN));
        assertTrue(cues.dawnVictims().isEmpty());
    }

    @Test
    void dawnRemembersDeathsAcrossInterruptedTransitionsAndDoesNotRepeat() {
        PhaseAnnouncements cues = new PhaseAnnouncements();
        cues.observe(1, List.of(phase(GamePhase.NIGHT_TRANSITION), death()));
        cues.observe(1, List.of(phase(GamePhase.PAUSED), phase(GamePhase.NIGHT_TRANSITION)));
        cues.observe(1, List.of(phase(GamePhase.DAWN)));
        assertTrue(cues.firstAnnouncement(GamePhase.DAWN));
        assertEquals(List.of(new PhaseAnnouncements.DawnVictim(VICTIM, "Louise")), cues.dawnVictims());

        cues.observe(1, List.of(phase(GamePhase.PAUSED), phase(GamePhase.DAWN)));
        assertFalse(cues.firstAnnouncement(GamePhase.DAWN));
    }

    @Test
    void dawnKeepsOnlyEarlierPublicVictimsAndDiscardsTheirRolesAndCauses() {
        PhaseAnnouncements cues = new PhaseAnnouncements();
        cues.observe(1, List.of(phase(GamePhase.NIGHT_TRANSITION), phase(GamePhase.DEATH_RESOLUTION),
                new GameEvent("death", LATE_VICTIM, Map.of("uuid", LATE_VICTIM.toString(), "player", "Privé")),
                death(), death(), phase(GamePhase.DAWN),
                new GameEvent("death", null, Map.of("uuid", LATE_VICTIM.toString(), "player", "Tardif"))));
        assertEquals(List.of(new PhaseAnnouncements.DawnVictim(VICTIM, "Louise")), cues.dawnVictims());
        cues.observe(2, List.of(phase(GamePhase.NIGHT_TRANSITION)));
        assertTrue(cues.dawnVictims().isEmpty());
    }

    @Test
    void theCouncilBellsRingOncePerDayEvenWhenTheDebateIsPaused() {
        PhaseAnnouncements cues = new PhaseAnnouncements();
        cues.observe(1, List.of(phase(GamePhase.NIGHT_TRANSITION), phase(GamePhase.DAY_DISCUSSION)));
        assertTrue(cues.firstCouncilCall());
        cues.observe(1, List.of(phase(GamePhase.PAUSED), phase(GamePhase.DAY_DISCUSSION)));
        assertFalse(cues.firstCouncilCall());
        cues.observe(2, List.of(phase(GamePhase.NIGHT_TRANSITION), phase(GamePhase.DAY_DISCUSSION)));
        assertTrue(cues.firstCouncilCall());
    }

    private GameEvent phase(GamePhase phase) {
        return new GameEvent("phase", null, Map.of("phase", phase.name()));
    }

    private GameEvent death() {
        return new GameEvent("death", null, Map.of("uuid", VICTIM.toString(), "player", "Louise",
                "role", "WITCH", "cause", "WOLF_ATTACK"));
    }
}
