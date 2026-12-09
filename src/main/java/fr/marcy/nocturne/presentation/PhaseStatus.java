package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameSession;
import java.util.UUID;

/** Shared HUD and Journal must not disclose the length of a private decision window. */
public final class PhaseStatus {
    private PhaseStatus() {}

    public static GamePhase publicPhase(GamePhase phase) {
        return switch (phase) {
            case NIGHT_ACTIONS -> GamePhase.NIGHT_TRANSITION;
            case SERVANT_CHOICE -> GamePhase.DEATH_RESOLUTION;
            default -> phase;
        };
    }

    public static boolean privateWindow(GamePhase phase) {
        return phase == GamePhase.NIGHT_TRANSITION || phase == GamePhase.NIGHT_ACTIONS
                || phase == GamePhase.SERVANT_CHOICE || phase == GamePhase.DEATH_RESOLUTION;
    }

    public static boolean publicCountdown(GamePhase phase) {
        return switch (phase) {
            case ROLE_REVEAL, DAWN, MAYOR_ELECTION, DAY_DISCUSSION, DAY_NOMINATION, DAY_DEFENSE, DAY_VOTE, TIE_BREAK, VILLAGE_VERDICT, GAME_END -> true;
            default -> false;
        };
    }

    public static boolean playerCountdown(GameSession game, UUID player) {
        return publicCountdown(game.phase()) || (privateWindow(game.phase())
                && (game.pendingRoleChoice(player) || !game.variantChoices(player).isEmpty() || !game.availableActions(player).isEmpty()));
    }

    public static boolean spectatorPanorama(GamePhase phase) {
        return switch (phase) {
            case DAWN, MAYOR_ELECTION, DAY_DISCUSSION, DAY_NOMINATION, DAY_DEFENSE, DAY_VOTE, TIE_BREAK, VILLAGE_VERDICT, GAME_END -> true;
            default -> false;
        };
    }
}
