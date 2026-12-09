package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.config.ConfigService.RoleComposition;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.Role;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.world.ArenaManager;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Configuration and supervision never expose a participant's secret role. */
public final class AdminMenu {
    private static final int COMPOSITIONS_PER_PAGE = 45;
    private final GameController game;
    private final ConfigService config;
    private final ArenaManager arena;
    private final MessageService messages;

    public AdminMenu(GameController game, ConfigService config, ArenaManager arena, MessageService messages) {
        this.game = game; this.config = config; this.arena = arena; this.messages = messages;
    }

    private boolean permitted(Player player) {
        if (player.hasPermission("nocturne.admin")) return true;
        messages.send(player, "admin.denied"); return false;
    }
    private boolean editable(Player player) {
        if (!permitted(player)) return false;
        if (game.session().phase() == GamePhase.IDLE || game.session().phase() == GamePhase.LOBBY) return true;
        messages.send(player, "admin.locked"); return false;
    }
    private Consumer<org.bukkit.event.inventory.InventoryClickEvent> admin(Player player, Runnable action) {
        return event -> { if (permitted(player)) action.run(); };
    }
    private Consumer<org.bukkit.event.inventory.InventoryClickEvent> edit(Player player, Runnable action) {
        return event -> { if (editable(player)) action.run(); };
    }
    GuiMenu createMenu(Player player, String title) {
        return new GuiMenu(54, title, () -> permitted(player));
    }
    private GuiMenu back(Player player, String title, Runnable parent) {
        return createMenu(player, title).button(45, Material.ARROW, "Retour", List.of(), admin(player, parent))
                .button(53, Material.BARRIER, "Fermer", List.of(), event -> player.closeInventory());
    }

    private GuiMenu compact(Player player, String title, Runnable parent) {
        GuiMenu menu = new GuiMenu(27, title, () -> permitted(player));
        if (parent != null) menu.button(18, Material.ARROW, "Retour", List.of(), admin(player, parent));
        return menu;
    }

    public void open(Player player) {
        if (!permitted(player)) return;
        var menu = compact(player, "Administration", null);
        var participants = game.session().participants().values();
        long ready = participants.stream().filter(p -> p.connected() && p.ready()).count();
        menu.button(10, Material.PLAYER_HEAD, "Participants", List.of(participants.size() + " inscrits"),
                admin(player, () -> players(player)));
        sessionAction(menu, player, ready, participants.size());
        menu.button(16, Material.LECTERN, "Préparer la partie", List.of(),
                admin(player, () -> preparation(player)));
        menu.button(26, Material.COMPARATOR, "Essais et diagnostics", List.of(),
                admin(player, () -> tools(player)));
        menu.open(player);
    }

    private enum SessionAction {
        START(Material.BELL, "Démarrer la partie"),
        PAUSE(Material.CLOCK, "Mettre en pause"),
        RESUME(Material.LIME_DYE, "Reprendre"),
        RESULTS(Material.WRITTEN_BOOK, "Bilan en cours");

        private final Material icon;
        private final String label;

        SessionAction(Material icon, String label) {
            this.icon = icon;
            this.label = label;
        }

        static SessionAction forPhase(GamePhase phase) {
            return switch (phase) {
                case IDLE, LOBBY -> START;
                case PAUSED -> RESUME;
                case GAME_END -> RESULTS;
                default -> PAUSE;
            };
        }
    }

    record SessionControl(Material icon, String label, List<String> lore, boolean enabled) {}

    static SessionControl sessionControl(GamePhase phase, List<String> startProblems, long ready, int participants) {
        SessionAction action = SessionAction.forPhase(phase);
        List<String> lore = new ArrayList<>();
        if (action == SessionAction.START) {
            lore.add(ready + " / " + participants + " prêts");
            if (!startProblems.isEmpty()) {
                for (String problem : startProblems) {
                    lore.add(problem.replaceFirst("^Impossible de démarrer : ", ""));
                }
                return new SessionControl(Material.GRAY_DYE, "Départ indisponible", List.copyOf(lore), false);
            }
            lore.add("Cliquez pour lancer la partie.");
        }
        return new SessionControl(action.icon, action.label, List.copyOf(lore), action != SessionAction.RESULTS);
    }

    private void sessionAction(GuiMenu menu, Player player, long ready, int participants) {
        var session = game.session();
        SessionAction displayed = SessionAction.forPhase(session.phase());
        List<String> problems = displayed == SessionAction.START ? game.startProblems() : List.of();
        SessionControl control = sessionControl(session.phase(), problems, ready, participants);
        var item = GuiMenu.item(control.icon(), control.label(), control.lore());
        if (control.enabled()) item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        menu.button(13, item, !control.enabled() ? null : admin(player, () -> {
            if (game.session() == session && displayed == SessionAction.forPhase(session.phase())) {
                if (displayed == SessionAction.START) game.start(player);
                else game.pauseResume(player);
            }
            open(player);
        }));
        if (displayed == SessionAction.START && !control.enabled()) {
            menu.button(22, Material.SUNFLOWER, "Actualiser les conditions", List.of("Après les changements du lobby."),
                    admin(player, () -> open(player)));
        }
        if (displayed != SessionAction.START) {
            menu.button(22, Material.BARRIER, "Arrêter la partie", List.of(), admin(player, () ->
                    confirm(player, "Arrêter la partie ?", "Retour des joueurs à l’accueil.",
                            game::forceStop, () -> open(player))));
        }
    }

    private void preparation(Player player) {
        var menu = compact(player, "Préparer la partie", () -> open(player));
        menu.button(10, Material.WRITABLE_BOOK, "Composition", List.of(), admin(player, () -> roles(player)));
        menu.button(12, Material.MAP, "Arène", List.of(arena.ready() ? "Arène prête" : "Arène à configurer"),
                admin(player, () -> arenas(player)));
        menu.button(14, Material.COMPARATOR, "Règles et durées", List.of(), admin(player, () -> gameSettings(player)));
        menu.button(16, Material.PAINTING, "Présentation", List.of(), admin(player, () -> presentation(player)));
        menu.button(22, Material.RED_BED, "Réinitialiser le lobby", List.of(), admin(player, () ->
                confirm(player, "Réinitialiser le lobby ?", "Retour à la préparation.",
                        game::resetLobby, () -> preparation(player))));
        menu.open(player);
    }

    private void gameSettings(Player player) {
        var menu = compact(player, "Règles et durées", () -> preparation(player));
        menu.button(11, Material.BOOK, "Règles", List.of(), admin(player, () -> rules(player)));
        RuleProfile selected = config.ruleProfile();
        RuleProfile next = selected == RuleProfile.CLASSIC ? RuleProfile.THIERCELIEUX : RuleProfile.CLASSIC;
        menu.button(13, Material.WRITABLE_BOOK, "Profil : " + selected.displayName(),
                List.of("Prochaine partie · cliquez pour choisir " + next.displayName(),
                        "Les distributions restent séparées par profil."), edit(player, () -> {
                    config.setRuleProfile(next);
                    config.saveConfig();
                    game.refreshLobbyRules();
                    gameSettings(player);
                }));
        menu.button(15, Material.CLOCK, "Durées", List.of(), admin(player, () -> timers(player)));
        if (selected == RuleProfile.THIERCELIEUX) {
            menu.button(20, Material.AMETHYST_SHARD, "Variantes Nocturne : " + (config.nocturneVariants() ? "oui" : "non"),
                    List.of("Spiritisme original et 36 événements.", "Active la Gitane et le Garde Champêtre.",
                            "Adaptations Nocturne, pour la prochaine partie."), edit(player, () -> {
                        if (config.ruleProfile() != RuleProfile.THIERCELIEUX) return;
                        config.set("nocturne-variants", !config.nocturneVariants());
                        config.saveConfig(); game.refreshLobbyRules(); gameSettings(player);
                    }));
            menu.button(22, Material.OAK_DOOR, "Village : " + (config.villageModule() ? "oui" : "non"),
                    List.of("Métiers et logements publics pour la prochaine partie."), edit(player, () -> {
                        if (config.ruleProfile() != RuleProfile.THIERCELIEUX) return;
                        config.set("village-module", !config.villageModule());
                        config.saveConfig();
                        game.refreshLobbyRules();
                        gameSettings(player);
                    }));
        }
        menu.open(player);
    }

    private void tools(Player player) {
        var menu = compact(player, "Essais et diagnostics", () -> open(player));
        menu.button(10, Material.ARMOR_STAND, "Parties de test", List.of(),
                admin(player, () -> player.performCommand("nocturne test")));
        menu.button(16, Material.COMPARATOR, "État du serveur", List.of(), admin(player, () -> diagnostics(player)));
        menu.open(player);
    }

    private org.bukkit.inventory.ItemStack participantHead(Participant participant, List<String> lore) {
        return game.genericHead(participant.id()) ? GuiMenu.item(Material.PLAYER_HEAD, participant.name(), lore)
                : GuiMenu.head(participant.id(), participant.name(), lore);
    }

    private void players(Player player) {
        GuiMenu menu = back(player, "Participants", () -> open(player));
        int slot = 0;
        for (Participant participant : game.session().participants().values()) {
            if (slot >= 36) break;
            menu.button(slot++, participantHead(participant, List.of(
                    Bukkit.getPlayer(participant.id()) == null ? "Déconnecté" : "Connecté",
                    participant.ready() ? "Prêt" : "Pas prêt")), null);
        }
        menu.button(49, Material.GOLD_INGOT, "Statistiques", List.of(), admin(player, () -> statistics(player)));
        menu.open(player);
    }

    private void roles(Player player) {
        roles(player, 0);
    }

    static List<List<RoleId>> compositionRolePages(RuleProfile profile, boolean villageModule) {
        return compositionRolePages(profile, villageModule, false);
    }

    static List<List<RoleId>> compositionRolePages(RuleProfile profile, boolean villageModule, boolean variants) {
        var roles = new RoleRegistry(profile, villageModule, variants).all().stream().map(role -> role.id()).toList();
        var pages = new ArrayList<List<RoleId>>();
        for (int first = 0; first < roles.size(); first += 21) {
            pages.add(List.copyOf(roles.subList(first, Math.min(first + 21, roles.size()))));
        }
        return List.copyOf(pages);
    }

    private void roles(Player player, int page) {
        GuiMenu menu = back(player, "Composition", () -> preparation(player));
        int slot = 0;
        RoleRegistry activeRegistry = new RoleRegistry(config.ruleProfile(), config.villageModule(), config.nocturneVariants());
        var pages = compositionRolePages(activeRegistry.profile(), activeRegistry.villageModule(), config.nocturneVariants());
        int currentPage = Math.clamp(page, 0, pages.size() - 1);
        for (RoleId role : pages.get(currentPage)) {
            int value = config.roleCounts().getOrDefault(role.name(), 0);
            var definition = activeRegistry.get(role);
            menu.button(slot++, RolePresentation.icon(role), messages.roleName(role) + " : " + value,
                    compositionRoleLore(definition, messages.roleDescription(role)), event -> {
                        if (!editable(player)) return;
                        RoleRegistry currentRegistry = new RoleRegistry(config.ruleProfile(), config.villageModule(), config.nocturneVariants());
                        if (currentRegistry.profile() != activeRegistry.profile()
                                || currentRegistry.villageModule() != activeRegistry.villageModule()
                                || !currentRegistry.playable(role)) {
                            messages.send(player, Component.text("Les règles ont changé. Rouvrez la composition des rôles."));
                            roles(player);
                            return;
                        }
                        int delta = event.isShiftClick() ? 5 : 1;
                        if (event.isRightClick()) delta = -delta;
                        else if (!event.isLeftClick()) return;
                        int max = activeRegistry.get(role).unique() ? 1 : 24;
                        config.setRoleCount(role.name(), Math.max(0, Math.min(max, config.roleCounts().getOrDefault(role.name(), 0) + delta)));
                        config.saveRoles(); roles(player, currentPage);
                    });
        }
        int count = game.session().participants().size();
        int total = config.roleCounts().values().stream().mapToInt(Integer::intValue).sum();
        menu.button(22, Material.COMPARATOR, total + " rôles / " + count + " participants",
                compositionStatusLore(game.startProblems()), null);
        int presetSlot = 27;
        for (int size : new int[]{6, 8, 12, 16, 20, 24}) {
            menu.button(presetSlot++, Material.CHEST, "Présélection " + size, List.of("Remplace la distribution configurée."), edit(player, () -> {
                preset(size); roles(player);
            }));
        }
        menu.button(34, Material.BOOKSHELF, "Compositions nommées",
                List.of("Mémorisez et réutilisez vos distributions de rôles."), admin(player, () -> compositions(player, 0)));
        menu.button(35, Material.CRAFTING_TABLE, "Ajuster aux présents", List.of("Complète le palier précédent avec des Villageois."), edit(player, () -> {
            if (count < 6 || count > 24) { messages.send(player, Component.text("Il faut de 6 à 24 participants.")); return; }
            preset(count); roles(player);
        }));
        if (currentPage > 0) menu.button(47, Material.ARROW, "Page précédente", List.of(),
                admin(player, () -> roles(player, currentPage - 1)));
        if (currentPage + 1 < pages.size()) menu.button(51, Material.ARROW, "Page suivante", List.of(),
                admin(player, () -> roles(player, currentPage + 1)));
        menu.open(player);
    }

    static List<String> compositionRoleLore(Role definition, String description) {
        Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(description, "description");
        String camp = switch (definition.camp()) {
            case VILLAGE -> "Village";
            case WOLVES -> "Loups";
            case NEUTRAL -> "Neutre";
        };
        return List.of("Camp : " + camp,
                "Pouvoir : " + description,
                "Gauche +1 ; droite −1",
                "Majuscule : pas de 5",
                definition.unique() ? "Rôle unique" : "Plusieurs exemplaires possibles");
    }

    static List<String> compositionStatusLore(List<String> startProblems) {
        if (startProblems.isEmpty()) return List.of("Prêt à démarrer.");
        var lore = new ArrayList<String>(startProblems.size() + 1);
        lore.add("À corriger avant le départ :");
        lore.addAll(startProblems);
        return List.copyOf(lore);
    }

    private void compositions(Player player, int page) {
        var menu = createMenu(player, "Compositions nommées");
        var saved = config.roleCompositions();
        int lastPage = Math.max(0, (saved.size() - 1) / COMPOSITIONS_PER_PAGE);
        int currentPage = Math.clamp(page, 0, lastPage);
        int first = currentPage * COMPOSITIONS_PER_PAGE;
        int end = Math.min(first + COMPOSITIONS_PER_PAGE, saved.size());
        for (int index = first; index < end; index++) {
            var composition = saved.get(index);
            var lore = new ArrayList<String>();
            lore.add(composition.size() + " rôles");
            if (composition.ruleProfile() == RuleProfile.THIERCELIEUX) {
                lore.add("Profil : Thiercelieux");
                lore.add("Village : " + (composition.villageModule() ? "oui" : "non"));
                lore.add("Variantes Nocturne : " + (composition.nocturneVariants() ? "oui" : "non"));
            } else {
                lore.add("Profil : Classique");
            }
            for (RoleId role : RoleId.values()) {
                int count = composition.counts().getOrDefault(role, 0);
                if (count > 0) lore.add(count + " × " + messages.roleName(role));
            }
            lore.add("Clic gauche pour charger. Clic droit pour supprimer.");
            menu.button(index - first, Material.WRITABLE_BOOK, composition.name(), lore, event -> {
                if (!editable(player)) return;
                if (event.isLeftClick()) loadComposition(player, composition, currentPage);
                else if (event.isRightClick()) removeComposition(player, composition, currentPage);
            });
        }
        if (saved.isEmpty()) menu.button(22, Material.BOOK, "Aucune composition mémorisée",
                List.of("Vous pouvez enregistrer la distribution actuelle du lobby."), null);
        menu.button(45, Material.ARROW, "Distribution des rôles", List.of(), admin(player, () -> roles(player)));
        if (currentPage > 0) menu.button(47, Material.ARROW, "Page précédente", List.of(),
                admin(player, () -> compositions(player, currentPage - 1)));
        menu.button(49, Material.WRITABLE_BOOK, "Mémoriser la distribution",
                List.of("Enregistre les rôles configurés pour la prochaine partie."), edit(player, () -> saveComposition(player, currentPage)));
        if (currentPage < lastPage) menu.button(51, Material.ARROW, "Page suivante", List.of(),
                admin(player, () -> compositions(player, currentPage + 1)));
        menu.button(53, Material.BARRIER, "Fermer", List.of(), event -> player.closeInventory());
        menu.open(player);
    }

    private void saveComposition(Player player, int page) {
        RuleProfile capturedProfile = config.ruleProfile();
        Map<RoleId, Integer> snapshot;
        try { snapshot = config.compositionSnapshot(); }
        catch (IllegalArgumentException error) {
            sendCompositionError(player, error);
            return;
        }
        int size = snapshot.values().stream().mapToInt(Integer::intValue).sum();
        AdminDialogs.text(game.plugin(), player, "Nom de la composition (" + size + " rôles)", "",
                ConfigService.MAX_COMPOSITION_NAME_LENGTH, compositionDialogGuard(player), name -> {
                    try {
                        var saved = config.saveRoleComposition(name, snapshot, capturedProfile);
                        messages.send(player, Component.text("Composition « " + saved.name() + " » mémorisée."));
                    } catch (IllegalArgumentException error) {
                        sendCompositionError(player, error);
                    }
                    compositions(player, page);
                }, () -> compositions(player, page));
    }

    private void loadComposition(Player player, RoleComposition composition, int page) {
        try { config.applyRoleComposition(composition); }
        catch (IllegalArgumentException error) {
            sendCompositionError(player, error);
            compositions(player, page);
            return;
        }
        game.refreshLobbyRules();
        String modules = composition.ruleProfile() == RuleProfile.THIERCELIEUX
                ? " · Village " + (composition.villageModule() ? "oui" : "non")
                    + " · Variantes Nocturne " + (composition.nocturneVariants() ? "oui" : "non") : "";
        messages.send(player, Component.text("Composition « " + composition.name() + " » chargée ("
                + composition.ruleProfile().displayName() + modules + ")."));
        int present = game.session().participants().size();
        int minimum = config.integer("minimum-players", 6);
        if (present != composition.size()) {
            messages.send(player, Component.text(composition.size() + " rôles pour " + present + " participants présents."));
        }
        if (composition.size() < minimum) {
            messages.send(player, Component.text("Le minimum actuel est de " + minimum + " participants."));
        }
        roles(player);
    }

    private void removeComposition(Player player, RoleComposition composition, int page) {
        AdminDialogs.confirm(game.plugin(), player, "Supprimer « " + composition.name() + " » ?", "", compositionDialogGuard(player), () -> {
            try {
                config.removeRoleComposition(composition);
                messages.send(player, Component.text("Composition « " + composition.name() + " » supprimée."));
            } catch (IllegalArgumentException error) {
                sendCompositionError(player, error);
            }
            compositions(player, page);
        }, () -> compositions(player, page));
    }

    private BooleanSupplier compositionDialogGuard(Player player) {
        var session = game.session();
        var token = session.token();
        return () -> {
            if (!editable(player)) return false;
            if (game.current(session, token)) return true;
            messages.send(player, Component.text("Le lobby a changé. Rouvrez le menu des compositions."));
            return false;
        };
    }

    private void sendCompositionError(Player player, IllegalArgumentException error) {
        error.getMessage().lines().forEach(line -> messages.send(player, Component.text(line)));
    }

    private void eveningProfiles(Player player) {
        var menu = back(player, "Profils de soirée", () -> rules(player));
        menu.button(10, Material.BOOK, "Classique", List.of("Scrutin direct et règles d’origine."),
                edit(player, () -> applyEvening(player, false, false, false, false)));
        menu.button(12, Material.GOLDEN_AXE, "Tribunal", List.of("Nominations anonymes puis scrutin entre finalistes."),
                edit(player, () -> applyEvening(player, true, false, false, false)));
        menu.button(14, Material.SOUL_LANTERN, "Veillées du Val",
                List.of("Tribunal avec plaidoiries, interactions nocturnes et sceau du Capitaine.",
                        "Chandelles, Grâce et débat ouvert dans le Val."),
                edit(player, () -> applyEvening(player, true, true, true, false)));
        menu.button(16, Material.CLOCK, "Nuit express",
                List.of("Scrutin direct, interactions nocturnes et temps forts resserrés."),
                edit(player, () -> applyEvening(player, false, true, false, true)));
        menu.open(player);
    }

    private void applyEvening(Player player, boolean tribunal, boolean nightTactics, boolean councilEvents, boolean express) {
        config.set("tribunal", tribunal);
        config.set("night-tactics", nightTactics);
        config.set("council-events", councilEvents);
        config.set("express-pace", express);
        config.set("debate-roaming", councilEvents);
        config.saveConfig();
        messages.send(player, "admin.saved");
        rules(player);
    }
    private void preset(int size) {
        config.presetRoles(size).forEach((role, count) -> config.setRoleCount(role.name(), count));
        config.saveRoles();
    }

    private void timers(Player player) {
        GuiMenu menu = back(player, "Durées", () -> gameSettings(player));
        String[] keys = timerKeys(config.ruleProfile()).toArray(String[]::new);
        var defaults = GameRules.defaults();
        for (int i = 0; i < keys.length; i++) {
            String key = keys[i]; String label = timerLabel(key); String configKey = timerConfigKey(key); int fallback = defaults.duration(configKey);
            boolean discussion = key.equals("DAY_DISCUSSION");
            boolean vote = key.equals("DAY_VOTE") || key.equals("MAYOR_ELECTION");
            boolean transition = List.of("ROLE_REVEAL", "NIGHT_TRANSITION", "DAWN", "GAME_END").contains(key);
            int min = key.equals("BAKER") ? 1 : discussion ? 30 : vote ? 20 : transition ? 3 : 5;
            int max = key.equals("BAKER") ? 5 : discussion ? 300 : vote ? 180 : transition ? 30 : 60;
            int step = discussion || vote ? 5 : 1;
            int value = config.integer("timers." + configKey, fallback);
            int displaySlot = i;
            menu.button(displaySlot, Material.CLOCK, label + " : " + value + " s", List.of("Gauche + · droite −", "Maj. + clic : curseur"), event -> {
                if (!editable(player) || (!event.isLeftClick() && !event.isRightClick())) return;
                if (event.isShiftClick()) {
                    UUID sessionId = game.session().sessionId();
                    AdminDialogs.number(game.plugin(), player, label, config.integer("timers." + configKey, fallback), min, max,
                        () -> editable(player) && game.session().sessionId().equals(sessionId), selected -> {
                            config.set("timers." + configKey, selected); config.saveConfig(); timers(player);
                        }, () -> timers(player)); return;
                }
                int delta = step * (event.isRightClick() ? -1 : 1);
                config.set("timers." + configKey, Math.max(min, Math.min(max, config.integer("timers." + configKey, fallback) + delta)));
                config.saveConfig(); timers(player);
            });
        }
        menu.open(player);
    }

    static List<String> timerKeys(RuleProfile profile) {
        var keys = new ArrayList<>(List.of("ROLE_REVEAL", "NIGHT_TRANSITION", "CUPID", "GUARD", "SEER", "PACK",
                "WHITE_WOLF", "WITCH", "RAVEN", "DAWN", "MAYOR_ELECTION", "DAY_DISCUSSION", "DAY_VOTE",
                "TIE_BREAK", "HUNTER", "SUCCESSOR", "GAME_END"));
        if (profile == RuleProfile.THIERCELIEUX) {
            keys.addAll(2, List.of("THIEF", "COMEDIAN", "WOLF_DOG", "WILD_CHILD"));
            keys.add(keys.indexOf("COMEDIAN") + 1, "SAVANT_MONKEY");
            keys.add(keys.indexOf("SEER") + 1, "FOX");
            keys.addAll(keys.indexOf("PACK") + 1, List.of("BAKER", "BIG_BAD_WOLF", "INFECTED_WOLF"));
            keys.add(keys.indexOf("WITCH"), "POWERFUL_WOLF_MOTHER");
            keys.add(keys.indexOf("WITCH") + 1, "COLOSSUS");
            keys.add(keys.indexOf("RAVEN"), "FLUTE_PLAYER");
            keys.add(keys.indexOf("RAVEN") + 1, "PYROMANIAC");
            keys.add(keys.indexOf("DAWN"), "GYPSY");
            keys.add(keys.indexOf("TIE_BREAK") + 1, "VILLAGE_VERDICT");
            keys.addAll(keys.size() - 1, List.of("SCAPEGOAT", "SERVANT"));
        }
        return List.copyOf(keys);
    }

    static String timerConfigKey(String key) {
        return key.equals("HUNTER") ? "shoot" : key.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }

    static String timerLabel(String key) {
        return switch (key) {
            case "ROLE_REVEAL" -> "Attribution"; case "NIGHT_TRANSITION" -> "Transition nocturne";
            case "THIEF" -> "Voleur"; case "COMEDIAN" -> "Comédien";
            case "SAVANT_MONKEY" -> "Singe Savant";
            case "WOLF_DOG" -> "Chien-Loup"; case "WILD_CHILD" -> "Enfant Sauvage";
            case "CUPID" -> "Cupidon"; case "GUARD" -> "Salvateur"; case "SEER" -> "Voyante";
            case "FOX" -> "Renard"; case "PACK" -> "Meute"; case "BIG_BAD_WOLF" -> "Grand-Méchant-Loup";
            case "BAKER" -> "Boulanger"; case "PYROMANIAC" -> "Pyromane"; case "VILLAGE_VERDICT" -> "Grâce du Châtelain";
            case "INFECTED_WOLF" -> "Infection"; case "WHITE_WOLF" -> "Loup Blanc";
            case "POWERFUL_WOLF_MOTHER" -> "Puissante Mère des Loups"; case "COLOSSUS" -> "Colosse";
            case "WITCH" -> "Sorcière"; case "FLUTE_PLAYER" -> "Joueur de Flûte"; case "RAVEN" -> "Corbeau";
            case "GYPSY" -> "Gitane (variante Nocturne)";
            case "DAWN" -> "Aube"; case "MAYOR_ELECTION" -> "Élection";
            case "DAY_DISCUSSION" -> "Discussion"; case "DAY_VOTE" -> "Vote du village";
            case "TIE_BREAK" -> "Départage"; case "HUNTER" -> "Chasseur"; case "SUCCESSOR" -> "Succession";
            case "SCAPEGOAT" -> "Électorat du Bouc"; case "SERVANT" -> "Servante"; case "GAME_END" -> "Fin de partie";
            default -> throw new IllegalArgumentException("Durée inconnue : " + key);
        };
    }

    private void toggle(GuiMenu menu, Player player, int slot, String key, String label, boolean fallback, Runnable reopen) {
        boolean value = config.bool(key, fallback);
        menu.button(slot, value ? Material.LIME_DYE : Material.GRAY_DYE, label + " : " + (value ? "oui" : "non"), List.of(), edit(player, () -> {
            config.set(key, !config.bool(key, fallback)); config.saveConfig(); reopen.run();
        }));
    }
    private void rules(Player player) {
        var menu = back(player, "Règles", () -> gameSettings(player));
        boolean votesPublic = config.bool("public-vote", true);
        boolean revealDeadRoles = config.bool("reveal-dead-roles", true);
        menu.button(10, Material.WRITABLE_BOOK, "Votes et révélations",
                List.of(votesPublic ? "Votes publics" : "Votes secrets",
                        revealDeadRoles ? "Rôles des morts révélés" : "Rôles des morts masqués"),
                edit(player, () -> {
                    UUID sessionId = game.session().sessionId();
                    AdminDialogs.rules(game.plugin(), player, config.bool("public-vote", true), config.bool("reveal-dead-roles", true),
                            () -> editable(player) && game.session().sessionId().equals(sessionId), (ballots, reveals) -> {
                                config.set("public-vote", ballots);
                                config.set("reveal-dead-roles", reveals);
                                config.saveConfig();
                                rules(player);
                            }, () -> rules(player));
                }));
        number(menu, player, 12, "minimum-players", "Minimum de joueurs", 6, 6, 24, () -> rules(player));
        number(menu, player, 14, "reconnect-grace-seconds", "Reconnexion (s)", 60, 5, 600, () -> rules(player));
        menu.button(16, Material.BOOKSHELF, "Profils de soirée", List.of(), edit(player, () -> eveningProfiles(player)));
        toggle(menu, player, 28, "tribunal", "Tribunal", false, () -> rules(player));
        toggle(menu, player, 29, "night-tactics", "Interactions nocturnes", false, () -> rules(player));
        toggle(menu, player, 30, "council-events", "Veillées du Val", false, () -> rules(player));
        toggle(menu, player, 31, "express-pace", "Tempo express", false, () -> rules(player));
        toggle(menu, player, 32, "debate-roaming", "Débat en promenade", false, () -> rules(player));
        menu.open(player);
    }

    private void number(GuiMenu menu, Player player, int slot, String key, String label, int fallback, int min, int max, Runnable reopen) {
        menu.button(slot, Material.COMPARATOR, label + " : " + config.integer(key, fallback), List.of("Gauche +1 · droite −1", "Maj. + clic : curseur"), event -> {
            if (!editable(player) || (!event.isLeftClick() && !event.isRightClick())) return;
            if (event.isShiftClick()) {
                UUID sessionId = game.session().sessionId();
                AdminDialogs.number(game.plugin(), player, label, config.integer(key, fallback), min, max,
                    () -> editable(player) && game.session().sessionId().equals(sessionId), value -> { config.set(key, value); config.saveConfig(); reopen.run(); }, reopen); return;
            }
            int delta = event.isRightClick() ? -1 : 1;
            config.set(key, Math.max(min, Math.min(max, config.integer(key, fallback) + delta)));
            config.saveConfig(); reopen.run();
        });
    }
    private void presentation(Player player) {
        GuiMenu menu = back(player, "Présentation", () -> preparation(player));
        toggle(menu, player, 10, "sounds", "Sons", true, () -> presentation(player));
        number(menu, player, 12, "effects-intensity", "Intensité des effets", 1, 0, 3, () -> presentation(player));
        boolean packEnabled = config.bool("resource-pack.enabled", false);
        boolean packRequired = config.bool("resource-pack.required", false);
        menu.button(14, Material.PAINTING, "Pack de ressources : " + (packEnabled ? "activé" : "désactivé"),
                resourcePackStatusLore(packEnabled, packRequired,
                        config.config().getString("resource-pack.url", ""),
                        config.config().getString("resource-pack.sha1", "")), edit(player, () -> {
            if (!config.bool("resource-pack.enabled", false)) {
                String url = config.config().getString("resource-pack.url", "");
                String sha1 = config.config().getString("resource-pack.sha1", "");
                if (!url.startsWith("https://") || !sha1.matches("[a-fA-F0-9]{40}")) {
                    messages.send(player, Component.text("Renseignez d'abord une URL HTTPS et une empreinte SHA-1 valide dans config.yml.")); return;
                }
            }
            config.set("resource-pack.enabled", !config.bool("resource-pack.enabled", false)); config.saveConfig(); presentation(player);
        }));
        toggle(menu, player, 16, "resource-pack.required", "Exclure en cas de refus du pack", false, () -> presentation(player));
        number(menu, player, 22, "soundtrack-volume", "Volume de la bande-son", 75, 0, 100, () -> presentation(player));
        menu.open(player);
    }

    static List<String> resourcePackStatusLore(boolean enabled, boolean required, String url, String sha1) {
        boolean configured = url != null && url.startsWith("https://")
                && sha1 != null && sha1.matches("[a-fA-F0-9]{40}");
        if (!configured) return List.of("URL HTTPS et SHA-1 valides manquantes.", "Le jeu fonctionne sans pack.");
        return List.of(enabled ? "Pack distant prêt et proposé aux joueurs." : "Pack distant configuré, mais désactivé.",
                enabled && required ? "Le refus bloque la connexion." : "Le refus n’empêche pas de jouer.");
    }

    private void arenas(Player player) {
        GuiMenu menu = back(player, "Arène", () -> preparation(player));
        menu.button(22, Material.BARRIER, "Sécuriser le village existant",
                List.of("Pose des barrières dans les espaces libres.", "Conserve les constructions et les emplacements."),
                edit(player, () -> confirm(player, "Sécuriser le village ?", () -> {
                    if (editable(player)) arena.repairProtection(error -> {
                        messages.send(player, Component.text(error == null ? "Protection du village enregistrée." : error));
                        if (player.isOnline()) arenas(player);
                    });
                })));
        menu.button(10, Material.AMETHYST_SHARD, "Ouvrir l’Observatoire", List.of("24 sièges sous la lune de cuivre.", "Votre carte actuelle reste disponible."), edit(player, () -> confirm(player, "Ouvrir l’Observatoire ?", () -> {
            if (!editable(player)) return;
            arena.generate(error -> { messages.send(player, Component.text(error == null ? "Arène terminée." : error)); if (player.isOnline()) arenas(player); });
        })));
        menu.button(20, Material.DEEPSLATE_BRICKS, "Ouvrir le Val de la Lune",
                List.of("Grand village, cathédrale, manoir et cryptes.", "La génération conserve vos autres cartes."),
                edit(player, () -> confirm(player, "Ouvrir le Val de la Lune ?", () ->
                        arena.generateVillage(error -> {
                            messages.send(player, Component.text(error == null ? "Le Val de la Lune est ouvert." : error));
                            if (player.isOnline()) arenas(player);
                        }))));
        menu.button(24, Material.POLISHED_BLACKSTONE_BRICKS, "Ouvrir le Val fortifié",
                List.of("Deux tours, un chemin de ronde et des poternes.", "La génération conserve vos autres cartes."),
                edit(player, () -> confirm(player, "Ouvrir le Val fortifié ?", () -> {
                    if (!editable(player)) return;
                    arena.generateFortifiedVillage(error -> {
                        messages.send(player, Component.text(error == null ? "Le Val fortifié est ouvert." : error));
                        if (player.isOnline()) arenas(player);
                    });
                })));
        int slot = 27;
        for (String alternative : arena.archivedWorlds()) {
            if (slot > 35) break;
            menu.button(slot++, Material.MAP, "Choisir " + arenaName(alternative), List.of("Retrouver les emplacements sauvegardés."),
                    edit(player, () -> confirm(player, "Changer d’arène ?", () ->
                            arena.selectArchived(alternative, error -> {
                                messages.send(player, Component.text(error == null ? "Carte active mise à jour." : error));
                                if (player.isOnline()) arenas(player);
                            }))));
        }
        menu.button(12, Material.ENDER_PEARL, "Visiter le centre", List.of(), admin(player, () -> {
            if (!editable(player)) return;
            if (arena.ready()) { player.closeInventory(); player.teleport(arena.center()); }
            else messages.send(player, Component.text("Aucune arène utilisable n'est configurée."));
        }));
        if (!arena.importedVillage()) {
            menu.button(14, Material.OAK_SIGN, "Ajouter ma position comme emplacement", List.of("Carte personnalisée : regardez vers le centre.", arena.spawns().size() + " emplacements actuellement configurés."), edit(player, () -> {
                if (arena.generating()) { messages.send(player, Component.text("La génération est en cours.")); return; }
                try { arena.addSpawn(player.getLocation()); arenas(player); }
                catch (IllegalArgumentException error) { messages.send(player, Component.text(error.getMessage())); }
            }));
            menu.button(16, Material.TNT, "Effacer les emplacements", List.of("Ne supprime aucun bloc."), edit(player, () -> confirm(player, "Effacer les emplacements ?", () -> {
                if (editable(player)) { arena.clearSpawns(); arenas(player); }
            })));
        }
        menu.open(player);
    }
    private static String arenaName(String world) {
        return switch (world) {
            case ArenaManager.OBSERVATORY_NAME -> "l’Observatoire";
            case ArenaManager.VILLAGE_NAME -> "le Val de la Lune";
            case ArenaManager.FORTIFIED_VILLAGE_NAME -> "le Val fortifié";
            case ArenaManager.EPIC_VILLAGE_NAME -> "Epic Medieval Village";
            case ArenaManager.WORLD_NAME -> "le village d’origine";
            default -> world;
        };
    }
    private void statistics(Player player) {
        GuiMenu menu = back(player, "Statistiques", () -> players(player));
        int slot = 0;
        for (var entry : game.stats().listAll(game.session().participants().values())) {
            if (slot >= 36) break;
            List<String> lore = List.of(
                    entry.onlineInLobby() ? "Dans le lobby" : "Hors ligne",
                    "Parties : " + entry.played(),
                    "Victoires : " + entry.wins(),
                    "Village : " + entry.villageWins(),
                    "Meute : " + entry.wolfWins(),
                    "Individuelles : " + entry.individualWins(),
                    "Votes : " + entry.votes());
            var icon = game.genericHead(entry.id()) || !entry.onlineInLobby() || Bukkit.getPlayer(entry.id()) == null
                    ? GuiMenu.item(Material.PLAYER_HEAD, entry.name(), lore)
                    : GuiMenu.head(entry.id(), entry.name(), lore);
            menu.button(slot++, icon, null);
        }
        menu.open(player);
    }
    private void diagnostics(Player player) {
        List<String> lines = new ArrayList<>();
        var session = game.session();
        GamePhase publicPhase = PhaseStatus.publicPhase(session.phase());
        lines.add("Phase : " + GameController.phaseName(publicPhase));
        lines.add("Session : " + session.sessionId());
        if (PhaseStatus.publicCountdown(session.phase())) lines.add("Temps restant : " + session.remainingSeconds() + " s");
        lines.add("Emplacements : " + arena.spawns().size());
        lines.add("Génération : " + arena.generating());
        lines.add("Java : " + System.getProperty("java.version"));
        lines.add("Serveur : " + Bukkit.getVersion());
        Map<RoleId, Integer> counts = new java.util.EnumMap<>(RoleId.class);
        RoleRegistry activeRegistry = new RoleRegistry(config.ruleProfile(), config.villageModule(), config.nocturneVariants());
        for (var role : activeRegistry.all()) counts.put(role.id(), config.roleCounts().getOrDefault(role.id().name(), 0));
        lines.addAll(new RoleAssignmentService(activeRegistry).validate(counts, game.session().participants().size(), config.integer("minimum-players", 6)));
        GuiMenu menu = back(player, "État du serveur", () -> tools(player));
        menu.button(13, Material.COMPARATOR, "État du serveur", lines, null);
        menu.open(player);
    }

    private void confirm(Player player, String title, Runnable action) {
        confirm(player, title, "", action, () -> arenas(player));
    }

    private void confirm(Player player, String title, String impact, Runnable action, Runnable cancel) {
        if (!permitted(player)) return;
        UUID sessionId = game.session().sessionId();
        AdminDialogs.confirm(game.plugin(), player, title, impact,
                () -> permitted(player) && game.session().sessionId().equals(sessionId), action, cancel);
    }
}
