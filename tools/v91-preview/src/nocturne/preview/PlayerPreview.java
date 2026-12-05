package nocturne.preview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Displays a player's fictional scenario without reading a Nocturne session. */
final class PlayerPreview {
    private enum Context { LOBBY, VOTE, SECRET_VOTE, NIGHT, EXPIRED, SPECTATOR, ENDED }

    private static final List<String> NAMES = List.of(
            "Agathe", "Alix", "Amaury", "Anselme", "Aubin", "Basile", "Céleste", "Clément",
            "Éloi", "Émilie", "Estelle", "Gaspard", "Héloïse", "Isabeau", "Jehan", "Lina",
            "Maëlle", "Marceau", "Martin", "Ninon", "Odile", "Rosalie", "Théodore", "Ysée");
    private static final String VICTIM = "Ysée";
    private static final String VIEWER = "Agathe";
    private static final Map<String, String> FINAL_ROLES = Map.of(
            "Agathe", "Sorcière", "Alix", "Loup-Garou", "Amaury", "Loup-Garou", "Basile", "Loup-Garou",
            "Céleste", "Voyante", "Éloi", "Salvateur", "Gaspard", "Chasseur", "Jehan", "Cupidon", "Marceau", "Corbeau");
    private static final int PRIMARY = 13;
    private static final int BACK_3_ROWS = 18;
    private static final int BACK_4_ROWS = 27;

    private record Night(boolean lifePotion, boolean deathPotion, List<String> notes) {
        static Night initial() { return new Night(true, true, List.of()); }

        Night use(boolean life, String target) {
            var updated = new ArrayList<>(notes);
            updated.add((life ? "Potion de vie · " : "Potion de mort · ") + target);
            return new Night(!life && lifePotion, life && deathPotion, List.copyOf(updated));
        }

        boolean active() { return lifePotion || deathPotion; }
    }

    private record State(Context context, boolean ready, String ballot, boolean abstained, Night night) {
        static State start(Context context) { return new State(context, false, null, false, Night.initial()); }
        State ready(boolean value) { return new State(context, value, ballot, abstained, night); }
        State ballot(String value, boolean passed) { return new State(context, ready, value, passed, night); }
        State night(Night value) { return new State(context, ready, ballot, abstained, value); }
        State expire() { return new State(Context.EXPIRED, ready, ballot, abstained, night); }
        State refresh() { return new State(context, ready, ballot, abstained, night); }
    }

    private record Preferences(boolean sounds, int volume, boolean reducedMotion) {
        static Preferences initial() { return new Preferences(true, 100, false); }
    }

    private final V91Preview plugin;
    private final Map<UUID, State> viewers = new HashMap<>();
    private final Map<UUID, Preferences> preferences = new HashMap<>();

    PlayerPreview(V91Preview plugin) {
        this.plugin = plugin;
    }

    boolean open(Player player, String page) {
        switch (page) {
            case "journal" -> journal(player, reset(player, Context.LOBBY));
            case "journal-jour" -> journal(player, reset(player, Context.VOTE));
            case "journal-nuit" -> journal(player, reset(player, Context.NIGHT));
            case "vote" -> vote(player, reset(player, Context.VOTE));
            case "vote-secret" -> vote(player, reset(player, Context.SECRET_VOTE));
            case "nuit" -> witch(player, reset(player, Context.NIGHT));
            case "spectateur" -> journal(player, reset(player, Context.SPECTATOR));
            case "bilan" -> result(player, reset(player, Context.ENDED));
            case "expire" -> journal(player, reset(player, Context.EXPIRED));
            case "chronique" -> chronicle(player, currentOrLobby(player));
            case "regles" -> help(player, currentOrLobby(player));
            case "plan" -> plan(player, currentOrLobby(player));
            default -> { return false; }
        }
        return true;
    }

    void forget(UUID viewer) {
        viewers.remove(viewer);
        preferences.remove(viewer);
    }

    private State reset(Player player, Context context) {
        State next = State.start(context);
        viewers.put(player.getUniqueId(), next);
        return next;
    }

    private State currentOrLobby(Player player) {
        return viewers.computeIfAbsent(player.getUniqueId(), ignored -> State.start(Context.LOBBY));
    }

    private boolean apply(Player player, State before, State after) {
        if (viewers.get(player.getUniqueId()) != before) {
            plugin.status(player, "Cette action est terminée.");
            return false;
        }
        viewers.put(player.getUniqueId(), after);
        return true;
    }

    private void journal(Player player, State state) {
        var menu = plugin.menu(player, 3, "Journal");
        switch (state.context()) {
            case LOBBY -> {
                menu.button(10, Material.PLAYER_HEAD, "Le village", () -> roster(player, state));
                menu.selected(PRIMARY, state.ready() ? Material.LIME_DYE : Material.EMERALD,
                        state.ready() ? "Prêt" : "Je suis prêt", () -> {
                            var next = state.ready(!state.ready());
                            if (apply(player, state, next)) journal(player, next);
                        }, state.ready() ? new String[]{"Revenir en préparation."} : new String[0]);
                menu.button(16, Material.MAP, "Plan du village", () -> plan(player, state));
            }
            case VOTE, SECRET_VOTE -> {
                menu.selected(PRIMARY, Material.PAPER, state.context() == Context.SECRET_VOTE ? "Nommer en secret" : "Voter",
                        () -> vote(player, state), ballotLabel(state));
                menu.button(10, Material.PLAYER_HEAD, "Le village", () -> roster(player, state));
                menu.button(16, Material.WRITABLE_BOOK, "Chronique", () -> chronicle(player, state));
            }
            case NIGHT -> {
                menu.button(10, Material.HONEY_BOTTLE, "Mon rôle", () -> role(player, state));
                menu.selected(PRIMARY, Material.POTION, "Choisir une potion", () -> witch(player, state));
                if (!state.night().notes().isEmpty()) {
                    menu.button(16, Material.WRITTEN_BOOK, "Carnet nocturne", () -> notes(player, state));
                }
            }
            case EXPIRED -> {
                menu.button(PRIMARY, Material.CLOCK, "Aucune action", null, "Ce tour est terminé.");
                if (!state.night().notes().isEmpty()) {
                    menu.button(10, Material.WRITTEN_BOOK, "Carnet nocturne", () -> notes(player, state));
                }
                menu.button(16, Material.WRITABLE_BOOK, "Chronique", () -> chronicle(player, state));
            }
            case SPECTATOR -> {
                menu.button(10, Material.PLAYER_HEAD, "Le village", () -> roster(player, state));
                menu.button(PRIMARY, Material.WRITABLE_BOOK, "Chronique", () -> chronicle(player, state));
                menu.button(16, Material.SPYGLASS, "Panorama", null, "Disponible pendant le jour.");
            }
            case ENDED -> {
                menu.selected(PRIMARY, Material.WRITTEN_BOOK, "Bilan", () -> result(player, state));
                menu.button(16, Material.WRITABLE_BOOK, "Chronique", () -> chronicle(player, state));
            }
        }
        menu.button(21, Material.BOOK, "Aide", () -> help(player, state));
        menu.button(23, Material.COMPARATOR, "Préférences", () -> settings(player, state));
        menu.open();
    }

    private void vote(Player player, State state) {
        boolean secret = state.context() == Context.SECRET_VOTE;
        var menu = plugin.menu(player, 4, secret ? "Nomination secrète" : "Vote du village");
        for (int slot = 0; slot < NAMES.size(); slot++) {
            String name = NAMES.get(slot);
            boolean selected = name.equals(state.ballot());
            int otherVotes = slot == 6 ? 3 : slot == 17 ? 2 : slot == 2 ? 1 : 0;
            int total = otherVotes + (selected ? 1 : 0);
            String count = total == 1 ? "1 voix" : total + " voix";
            Runnable choose = () -> {
                var next = state.ballot(selected ? null : name, false);
                if (apply(player, state, next)) {
                    vote(player, next);
                    plugin.status(player, selected ? "Vote retiré." : "Vote pour " + name + ".");
                }
            };
            if (selected) {
                String hint = "Recliquer pour retirer.";
                if (secret) menu.selected(slot, Material.PLAYER_HEAD, name, choose, "Votre bulletin", hint);
                else menu.selected(slot, Material.PLAYER_HEAD, name, choose, "Votre bulletin · " + count, hint);
            } else if (secret || total == 0) {
                menu.button(slot, Material.PLAYER_HEAD, name, choose);
            } else {
                menu.button(slot, Material.PLAYER_HEAD, name, choose, count);
            }
        }
        back(menu, BACK_4_ROWS, player, state);
        menu.button(31, Material.PAPER, ballotLabel(state), null);
        menu.button(35, Material.GRAY_DYE, "S’abstenir", () -> {
            var next = state.ballot(null, true);
            if (apply(player, state, next)) vote(player, next);
        }, "Vous pourrez encore voter.");
        menu.open();
    }

    private static String ballotLabel(State state) {
        if (state.abstained()) return "Abstention";
        if (state.ballot() == null) return "Aucun bulletin";
        return "Votre vote · " + state.ballot();
    }

    private void witch(Player player, State state) {
        var menu = plugin.menu(player, 3, "Votre action");
        Night night = state.night();
        if (night.lifePotion()) {
            int slot = night.deathPotion() ? 11 : PRIMARY;
            menu.button(slot, Material.HONEY_BOTTLE, "Potion de vie",
                    () -> confirmPotion(player, state, true, VICTIM), "Sauver " + VICTIM + ".");
        }
        if (night.deathPotion()) {
            int slot = night.lifePotion() ? 15 : PRIMARY;
            menu.button(slot, Material.POTION, "Potion de mort", () -> poisonTargets(player, state),
                    "Choisir une personne.");
        }
        back(menu, BACK_3_ROWS, player, state);
        menu.button(26, Material.GRAY_DYE, "Passer", () -> expire(player, state), "Terminer votre tour.");
        menu.open();
    }

    private void poisonTargets(Player player, State state) {
        var menu = plugin.menu(player, 4, "Potion de mort");
        int slot = 0;
        for (String name : NAMES) {
            if (name.equals(VIEWER)) continue;
            menu.button(slot++, Material.PLAYER_HEAD, name, () -> confirmPotion(player, state, false, name));
        }
        menu.button(BACK_4_ROWS, Material.ARROW, "Retour", () -> witch(player, state));
        menu.open();
    }

    private void confirmPotion(Player player, State state, boolean life, String name) {
        var waiting = state.refresh();
        if (!apply(player, state, waiting)) return;
        String title = life ? "Sauver " + name + " ?" : "Empoisonner " + name + " ?";
        String body = life ? "Vous utilisez votre potion de vie." : "Vous utilisez votre potion de mort.";
        plugin.confirm(player, title, body, () -> {
            if (viewers.get(player.getUniqueId()) == waiting) {
                if (life) witch(player, waiting); else poisonTargets(player, waiting);
            }
        }, () -> {
            Night night = waiting.night().use(life, name);
            State next = waiting.night(night);
            if (!night.active()) next = next.expire();
            if (apply(player, waiting, next)) {
                if (night.active()) witch(player, next); else journal(player, next);
                plugin.status(player, life ? "Potion de vie utilisée." : "Potion de mort utilisée.");
            }
        });
    }

    private void expire(Player player, State state) {
        var next = state.expire();
        if (apply(player, state, next)) journal(player, next);
    }

    private void role(Player player, State state) {
        var menu = plugin.menu(player, 3, "Mon rôle");
        menu.button(PRIMARY, Material.HONEY_BOTTLE, "Sorcière", null,
                "Une potion de vie et une de mort.", "Votre identité vous est réservée.");
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void notes(Player player, State state) {
        var menu = plugin.menu(player, 3, "Carnet nocturne");
        int slot = 11;
        for (String note : state.night().notes()) {
            menu.button(slot, Material.PAPER, note, null);
            slot += 4;
        }
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void result(Player player, State state) {
        var menu = plugin.menu(player, 3, "Bilan");
        menu.button(PRIMARY, Material.FIREWORK_STAR, "Victoire du Village", null, "3 nuits");
        menu.button(11, Material.WRITABLE_BOOK, "Chronique", () -> chronicle(player, state));
        menu.button(15, Material.PLAYER_HEAD, "Rôles révélés", () -> finalRoles(player, state));
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void finalRoles(Player player, State state) {
        if (state.context() != Context.ENDED || viewers.get(player.getUniqueId()) != state) return;
        var menu = plugin.menu(player, 4, "Rôles révélés");
        for (int slot = 0; slot < NAMES.size(); slot++) {
            String name = NAMES.get(slot);
            menu.button(slot, Material.PLAYER_HEAD, name, null, FINAL_ROLES.getOrDefault(name, "Villageois"));
        }
        menu.button(BACK_4_ROWS, Material.ARROW, "Retour", () -> result(player, state));
        menu.open();
    }

    private void chronicle(Player player, State state) {
        var menu = plugin.menu(player, 3, "Chronique");
        menu.button(11, Material.BELL, "Marceau devient Capitaine", null, "Jour 1");
        menu.button(15, Material.SOUL_LANTERN, "Odile a disparu", null, "Aube 2");
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void roster(Player player, State state) {
        var menu = plugin.menu(player, 4, "Le village");
        for (int slot = 0; slot < NAMES.size(); slot++) {
            String name = NAMES.get(slot);
            String status = state.context() == Context.LOBBY ? "En préparation"
                    : name.equals("Odile") ? "Spectateur" : "En jeu";
            menu.button(slot, Material.PLAYER_HEAD, name, null, status);
        }
        back(menu, BACK_4_ROWS, player, state);
        menu.open();
    }

    private void help(Player player, State state) {
        var menu = plugin.menu(player, 3, "Aide");
        menu.button(10, Material.SUNFLOWER, "Le jour", null, "Débattez, puis votez.", "Un second clic retire le bulletin.");
        menu.button(12, Material.ENDER_EYE, "La nuit", null, "Ouvrez le Journal à votre tour.");
        menu.button(14, Material.BELL, "Le Capitaine", null, "Il départage les égalités.");
        menu.button(16, Material.SPYGLASS, "Après la mort", null, "Le chat des spectateurs est séparé.");
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void plan(Player player, State state) {
        plan(player, state, null);
    }

    private void plan(Player player, State state, String selected) {
        var menu = plugin.menu(player, 3, "Plan du village");
        Material[] icons = {Material.WHEAT, Material.SPRUCE_STAIRS, Material.OAK_SLAB, Material.OAK_LEAVES,
                Material.BARREL, Material.SUNFLOWER, Material.LANTERN};
        String[] labels = {"Le moulin", "Le conseil", "Les gradins", "Les bancs des haies",
                "Le marché", "Le carrefour de l’aube", "Le chemin de veille"};
        for (int index = 0; index < labels.length; index++) {
            String place = labels[index];
            if (place.equals(selected)) {
                menu.selected(10 + index, icons[index], place, () -> plan(player, state, null), "Repère choisi");
            } else {
                menu.button(10 + index, icons[index], place, () -> plan(player, state, place));
            }
        }
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private void settings(Player player, State state) {
        UUID viewer = player.getUniqueId();
        var current = preferences.getOrDefault(viewer, Preferences.initial());
        var menu = plugin.menu(player, 3, "Préférences");
        menu.button(10, Material.NOTE_BLOCK, current.sounds() ? "Sons actifs" : "Sons coupés",
                () -> updatePreferences(player, state, new Preferences(!current.sounds(), current.volume(), current.reducedMotion())));
        menu.button(PRIMARY, Material.JUKEBOX, "Bande-son · " + current.volume() + " %",
                () -> updatePreferences(player, state, new Preferences(current.sounds(), nextVolume(current.volume()), current.reducedMotion())));
        menu.button(16, Material.FEATHER, current.reducedMotion() ? "Mouvement réduit" : "Mouvement normal",
                () -> updatePreferences(player, state, new Preferences(current.sounds(), current.volume(), !current.reducedMotion())));
        back(menu, BACK_3_ROWS, player, state);
        menu.open();
    }

    private static int nextVolume(int current) {
        return switch (current) {
            case 100 -> 70;
            case 70 -> 40;
            case 40 -> 0;
            default -> 100;
        };
    }

    private void updatePreferences(Player player, State state, Preferences next) {
        preferences.put(player.getUniqueId(), next);
        settings(player, state);
    }

    private void back(PreviewMenu menu, int slot, Player player, State state) {
        menu.button(slot, Material.ARROW, "Retour", () -> journal(player, state));
    }
}
