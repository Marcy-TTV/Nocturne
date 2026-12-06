package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.GamePhase;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdminSessionControlTest {
    @Test void unavailableLaunchExplainsEveryRequirementAndHasADisabledAppearance() {
        var problems = List.of("Impossible de démarrer : il faut entre 6 et 24 participants, 1 sont présents.",
                "Tous les participants doivent être connectés et prêts.",
                "Générez une arène ou configurez ses emplacements.",
                "Terminez la préparation ou le test en cours.",
                "Petite Fille n’est pas encore disponible pour une partie.");
        for (GamePhase phase : List.of(GamePhase.IDLE, GamePhase.LOBBY)) {
            var button = AdminMenu.sessionControl(phase, problems, 0, 1);
            assertFalse(button.enabled());
            assertEquals(Material.GRAY_DYE, button.icon());
            assertEquals("Départ indisponible", button.label());
            assertEquals("0 / 1 prêts", button.lore().getFirst());
            assertEquals(problems.size() + 1, button.lore().size());
            assertEquals("il faut entre 6 et 24 participants, 1 sont présents.", button.lore().get(1));
            assertEquals(problems.subList(1, problems.size()), button.lore().subList(2, button.lore().size()));
            assertFalse(button.lore().contains("Cliquez pour lancer la partie."));
        }
    }

    @Test void validLaunchNamesTheActionAndPauseAndResumeRemainAvailable() {
        var launch = AdminMenu.sessionControl(GamePhase.LOBBY, List.of(), 6, 6);
        assertTrue(launch.enabled());
        assertEquals(Material.BELL, launch.icon());
        assertEquals("Démarrer la partie", launch.label());
        assertEquals(List.of("6 / 6 prêts", "Cliquez pour lancer la partie."), launch.lore());
        assertTrue(AdminMenu.sessionControl(GamePhase.DAY_VOTE, List.of(), 6, 6).enabled());
        var resume = AdminMenu.sessionControl(GamePhase.PAUSED, List.of(), 6, 6);
        assertTrue(resume.enabled());
        assertEquals("Reprendre", resume.label());
        assertFalse(AdminMenu.sessionControl(GamePhase.GAME_END, List.of(), 6, 6).enabled());
    }
}
