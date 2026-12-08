package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdminSessionControlTest {
    @Test void compositionCardsExplainRoleCampPowerAndQuantityControlsInPlace() {
        var registry = new RoleRegistry(RuleProfile.THIERCELIEUX);

        var villager = AdminMenu.compositionRoleLore(registry.get(RoleId.LITTLE_GIRL), "Espionnez la meute.");
        assertEquals("Camp : Village", villager.get(0));
        assertEquals("Pouvoir : Espionnez la meute.", villager.get(1));
        assertTrue(villager.contains("Gauche +1 ; droite −1"));
        assertTrue(villager.contains("Majuscule : pas de 5"));

        var wolf = AdminMenu.compositionRoleLore(registry.get(RoleId.WEREWOLF), "Votez avec la meute.");
        assertEquals("Camp : Loups", wolf.get(0));
        assertTrue(AdminMenu.compositionRoleLore(registry.get(RoleId.ANGEL), "Objectif indépendant.")
                .contains("Camp : Neutre"));
    }

    @Test void compositionStatusShowsEveryCurrentLaunchBlocker() {
        var problems = List.of("Il faut 6 participants.",
                "Petite Fille n’est pas encore disponible pour une partie.",
                "Générez une arène ou configurez ses emplacements.");

        assertEquals(List.of("À corriger avant le départ :", problems.get(0), problems.get(1), problems.get(2)),
                AdminMenu.compositionStatusLore(problems));
        assertEquals(List.of("Prêt à démarrer."), AdminMenu.compositionStatusLore(List.of()));
    }

    @Test void resourcePackStatusReflectsAConfiguredRemotePackAndItsRefusalRule() {
        String url = "https://example.org/nocturne-pack.zip";
        String sha1 = "a".repeat(40);
        assertEquals(List.of("Pack distant prêt et proposé aux joueurs.", "Le refus n’empêche pas de jouer."),
                AdminMenu.resourcePackStatusLore(true, false, url, sha1));
        assertEquals(List.of("URL HTTPS et SHA-1 valides manquantes.", "Le jeu fonctionne sans pack."),
                AdminMenu.resourcePackStatusLore(true, false, "http://example.org/pack.zip", sha1));
        assertEquals("Le refus bloque la connexion.",
                AdminMenu.resourcePackStatusLore(true, true, url, sha1).get(1));
    }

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
