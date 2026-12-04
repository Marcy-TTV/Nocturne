
package nocturne.preview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Admin navigation experiments, backed by private, fictional state. */
final class AdminPreview {
    private enum Stage { LOBBY, PLAYING, PAUSED }
    private final V91Preview plugin;
    private final Map<UUID, Stage> stages = new HashMap<>();

    AdminPreview(V91Preview plugin) { this.plugin = plugin; }

    boolean open(Player player, String page) {
        switch (page) {
            case "admin" -> dashboard(player);
            case "configuration" -> settings(player);
            case "essai" -> testing(player);
            case "diagnostics" -> section(player, "Diagnostics", Material.COMPARATOR,
                    "Scénarios", "Rapports", "Bacs à sable", () -> testing(player));
            default -> { return false; }
        }
        return true;
    }

    void forget(UUID id) { stages.remove(id); }

    private void dashboard(Player player) {
        var menu = plugin.menu(player, 3, "Administration");
        Stage stage = stages.getOrDefault(player.getUniqueId(), Stage.LOBBY);
        if (stage == Stage.LOBBY) {
            menu.selected(13, Material.BELL, "Démarrer la partie", () ->
                    confirm(player, stage, Stage.PLAYING, "Démarrer la partie ?", "6 joueurs prêts."),
                    "6 joueurs prêts");
        } else {
            menu.selected(13, stage == Stage.PAUSED ? Material.LIME_DYE : Material.CLOCK,
                    stage == Stage.PAUSED ? "Reprendre" : "Mettre en pause", () -> {
                        stages.put(player.getUniqueId(), stage == Stage.PAUSED ? Stage.PLAYING : Stage.PAUSED);
                        dashboard(player);
                    });
            menu.button(22, Material.BARRIER, "Arrêter la partie", () ->
                    confirm(player, stage, Stage.LOBBY, "Arrêter la partie ?", "Retour des joueurs à l’accueil."));
        }
        menu.button(10, Material.PLAYER_HEAD, "Participants", () ->
                section(player, "Participants", Material.PLAYER_HEAD, "Joueurs prêts", "Spectateurs", "Reconnexions",
                        () -> dashboard(player)));
        menu.button(16, Material.LECTERN, "Préparer la partie", () -> settings(player));
        menu.button(18, Material.ARROW, "Comparaison", () -> plugin.compare(player));
        menu.button(26, Material.COMPARATOR, "Essais et diagnostics", () -> testing(player));
        menu.open();
    }

    private void confirm(Player player, Stage current, Stage next, String title, String body) {
        plugin.confirm(player, title, body, () -> dashboard(player), () -> {
            if (stages.getOrDefault(player.getUniqueId(), Stage.LOBBY) != current) {
                plugin.status(player, "L’état de la session a changé.");
                return;
            }
            stages.put(player.getUniqueId(), next);
            dashboard(player);
        });
    }

    private void settings(Player player) {
        var menu = plugin.menu(player, 3, "Préparer la partie");
        menu.button(10, Material.WRITABLE_BOOK, "Composition", () ->
                section(player, "Composition", Material.BOOK, "Modèles", "Rôles", "Validation",
                        () -> settings(player)));
        menu.button(12, Material.MAP, "Arène", () ->
                section(player, "Arène", Material.MAP, "Epic Medieval Village", "Cartes locales", "Visite",
                        () -> settings(player)));
        menu.button(14, Material.COMPARATOR, "Règles et durées", () ->
                section(player, "Règles et durées", Material.CLOCK, "Règles", "Chronos", "Variantes",
                        () -> settings(player)));
        menu.button(16, Material.PAINTING, "Présentation", () ->
                section(player, "Présentation", Material.PAINTING, "Pack", "Ambiance", "Effets",
                        () -> settings(player)));
        menu.button(18, Material.ARROW, "Retour", () -> dashboard(player));
        menu.open();
    }

    private void testing(Player player) {
        var menu = plugin.menu(player, 3, "Essais et diagnostics");
        menu.button(10, Material.ARMOR_STAND, "Partie avec bots", () ->
                section(player, "Partie avec bots", Material.ARMOR_STAND, "Modèles", "Comptes", "Supervision isolée",
                        () -> testing(player)));
        menu.button(13, Material.LANTERN, "Atelier joueur", () ->
                section(player, "Atelier joueur", Material.LANTERN, "Vote", "Rôle de nuit", "Chronique",
                        () -> testing(player)));
        menu.button(16, Material.COMPARATOR, "Diagnostics", () -> open(player, "diagnostics"));
        menu.button(18, Material.ARROW, "Retour", () -> dashboard(player));
        menu.open();
    }

    private void section(Player player, String title, Material icon, String first, String second, String third, Runnable back) {
        var menu = plugin.menu(player, 3, title);
        menu.button(11, icon, first, null);
        menu.button(13, icon, second, null);
        menu.button(15, icon, third, null);
        menu.button(18, Material.ARROW, "Retour", back);
        menu.open();
    }
}
