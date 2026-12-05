package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerMenuLayoutTest {
    @Test void theJournalSkipsTheActionChooserOnlyForASingleAuthorizedAction() {
        assertNull(PlayerMenu.singleAction(Set.of()));
        assertEquals(ActionType.VOTE, PlayerMenu.singleAction(Set.of(ActionType.VOTE)));
        assertEquals(ActionType.INSPECT, PlayerMenu.singleAction(Set.of(ActionType.INSPECT)));
        assertNull(PlayerMenu.singleAction(Set.of(ActionType.HEAL, ActionType.POISON)));
        assertNull(PlayerMenu.singleAction(Set.of(ActionType.VOTE, ActionType.DEFY_RAVEN)));
    }

    @Test void aSecretBallotShowsOnlyTheViewersSelection() {
        assertEquals(List.of(), PlayerMenu.ballotLore(false, null, true));
        assertEquals(List.of("Votre bulletin", "Recliquer pour retirer."), PlayerMenu.ballotLore(true, null, true));
        assertEquals(List.of("Votre bulletin"), PlayerMenu.ballotLore(true, null, false));
    }

    @Test void aPublicBallotShowsRelevantCountsAndUsesSingularWhenNeeded() {
        assertEquals(List.of(), PlayerMenu.ballotLore(false, 0, true));
        assertEquals(List.of("1 voix"), PlayerMenu.ballotLore(false, 1, true));
        assertEquals(List.of("3 voix", "Votre bulletin", "Recliquer pour retirer."), PlayerMenu.ballotLore(true, 3, true));
    }

    @Test void castingAVerdictNeverSuggestsAReversibleBallot() {
        assertFalse(PlayerMenu.reversibleBallot(GamePhase.TIE_BREAK, ActionType.VOTE, false));
        assertTrue(PlayerMenu.reversibleBallot(GamePhase.TIE_BREAK, ActionType.VOTE, true));
        assertTrue(PlayerMenu.reversibleBallot(GamePhase.DAY_VOTE, ActionType.VOTE, false));
        assertTrue(PlayerMenu.reversibleBallot(GamePhase.DAY_NOMINATION, ActionType.VOTE, false));
        assertTrue(PlayerMenu.reversibleBallot(GamePhase.NIGHT_ACTIONS, ActionType.PACK_VOTE, false));
        assertFalse(PlayerMenu.reversibleBallot(GamePhase.NIGHT_ACTIONS, ActionType.INSPECT, false));
    }
}
