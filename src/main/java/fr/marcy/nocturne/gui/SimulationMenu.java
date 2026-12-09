package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.simulation.engine.SimulationRun;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.simulation.SimulationLab;
import fr.marcy.nocturne.simulation.preset.PresetStore;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.Composition;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.Profile;
import fr.marcy.nocturne.simulation.report.ReportStore;
import fr.marcy.nocturne.simulation.report.SimulationReport;
import fr.marcy.nocturne.simulation.report.SimulationReport.Status;
import fr.marcy.nocturne.simulation.scenario.ScenarioCatalogue;
import fr.marcy.nocturne.simulation.scenario.ScenarioCatalogue.Scenario;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** All actions in the laboratory recheck administrative access. Draft edits never change live rules. */
public final class SimulationMenu implements AutoCloseable {
    private static final int PAGE_SIZE = 36;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final List<String> TIMERS = List.of("role-reveal", "night-transition", "cupid", "guard", "seer",
            "pack", "white-wolf", "witch", "raven", "dawn", "mayor-election", "day-discussion", "day-vote",
            "tie-break", "shoot", "successor", "game-end");
    private final JavaPlugin plugin;
    private final MessageService messages;
    private final SimulationLab lab;
    private final PresetStore presets;
    private final ReportStore reports;
    private final RoleRegistry roles = new RoleRegistry();
    private final Map<UUID, Editor> editors = new HashMap<>();
    private final Map<UUID, GuiMenu> views = new HashMap<>();
    private final Map<UUID, GuiMenu> supervisors = new HashMap<>();
    private final BukkitTask refreshTask;

    private static final class Editor {
        private SimulationPreset draft;
        private final SimulationPreset defaults;
        private String previousName;

        Editor(SimulationPreset preset, SimulationPreset defaults, String previousName) {
            draft = preset;
            this.defaults = defaults;
            this.previousName = previousName;
        }

        void change(Consumer<SimulationPreset.Builder> change) {
            var builder = draft.toBuilder();
            change.accept(builder);
            draft = builder.build();
        }
    }

    public SimulationMenu(JavaPlugin plugin, MessageService messages, SimulationLab lab, PresetStore presets, ReportStore reports) {
        this.plugin = plugin;
        this.messages = messages;
        this.lab = lab;
        this.presets = presets;
        this.reports = reports;
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshSupervisors, 10L, 10L);
    }

    public void open(Player player) {
        if (!permitted(player)) return;
        editors.remove(player.getUniqueId());
        GuiMenu menu = view(player, "NOCTURNE | Laboratoire", null);
        button(menu, 10, Material.FIREWORK_ROCKET, "Simulation rapide", List.of("Lancer une partie accélérée avec des bots."), () -> launch(player, presets.defaults().get(1), () -> open(player)));
        button(menu, 12, Material.CHEST, "Presets de simulation", List.of("Parcourir, modifier ou relancer les configurations."), () -> catalogue(player, 0));
        button(menu, 14, Material.WRITABLE_BOOK, "Créer un preset", List.of("Préparer et enregistrer votre configuration."), () -> create(player, false));
        button(menu, 16, Material.COMPARATOR, "Configuration avancée des bots", List.of("Choisir un comportement et le nombre de bots."), () -> create(player, true));
        button(menu, 28, Material.KNOWLEDGE_BOOK, "Catalogue de scénarios", List.of("Reproduire une situation précise du moteur."), () -> scenarios(player, 0));
        button(menu, 30, Material.REDSTONE_TORCH, "Tests automatisés", List.of("Exécuter tous les scénarios du catalogue."), () -> confirm(player,
                "Exécuter les tests automatisés ?", () -> open(player), () -> startTests(player, ScenarioCatalogue.scenarios(), () -> open(player))));
        button(menu, 32, Material.BOOK, "Historique et rapports", List.of("Réussites, échecs et exécutions interrompues."), () -> history(player, 0));
        if (lab.active()) button(menu, 34, Material.RECOVERY_COMPASS, "Supervision", List.of(lab.currentName()), () -> supervise(player));
        menu.open(player);
    }

    private void create(Player player, boolean botSettings) {
        var defaults = SimulationPreset.builder().build();
        var editor = new Editor(defaults, defaults, null);
        editors.put(player.getUniqueId(), editor);
        if (botSettings) bots(player, editor); else edit(player, editor);
    }

    private void catalogue(Player player, int page) {
        editors.remove(player.getUniqueId());
        List<SimulationPreset> templates = presets.defaults();
        List<SimulationPreset> all = new ArrayList<>(templates);
        all.addAll(presets.custom());
        GuiMenu menu = view(player, "Presets de simulation", () -> open(player));
        page(menu, all, page, next -> catalogue(player, next), (preset, slot) -> {
            boolean builtIn = templates.contains(preset);
            button(menu, slot, builtIn ? Material.CHEST : Material.BOOK, preset.name(), summary(preset,
                    builtIn ? "Modèle · Enregistrer crée une copie." : "Preset personnalisé."), () -> {
                var editor = new Editor(preset, builtIn ? preset : SimulationPreset.builder().build(), builtIn ? null : preset.name());
                editors.put(player.getUniqueId(), editor);
                edit(player, editor);
            });
        });
        menu.open(player);
    }

    private void edit(Player player, Editor editor) {
        if (!editing(player, editor)) return;
        var preset = editor.draft;
        GuiMenu menu = view(player, "Preset · " + preset.name(), () -> catalogue(player, 0));
        number(menu, 10, Material.PLAYER_HEAD, "Participants", preset.participants(), 6, 24, player, editor,
                value -> editor.change(builder -> builder.participants(value)));
        button(menu, 12, Material.COMPASS, "Joueur humain : " + yes(preset.human()), List.of("Votre compte tient une place parmi les participants."), () -> {
            editor.change(builder -> {
                builder.human(!preset.human());
                if (!preset.human()) builder.profile(Profile.GAME);
            });
            edit(player, editor);
        });
        number(menu, 14, Material.SUGAR, "Vitesse", preset.speed(), 1, SimulationPreset.MAX_SPEED, player, editor,
                value -> editor.change(builder -> builder.speed(value)));
        number(menu, 16, Material.PAPER, "Nombre de parties", preset.runs(), 1, SimulationPreset.MAX_RUNS, player, editor,
                value -> editor.change(builder -> builder.runs(value)));
        button(menu, 19, Material.CLOCK, "Durées des phases", List.of("Modifier les compteurs du moteur."), () -> timers(player, editor));
        button(menu, 21, Material.BOOK, "Composition des rôles", List.of(composition(preset.composition())), () -> roleCounts(player, editor));
        button(menu, 23, Material.COMPARATOR, "Comportement des bots", List.of(behavior(preset.behavior())), () -> bots(player, editor));
        button(menu, 25, Material.AMETHYST_SHARD, "Seed : " + (preset.seed() == null ? "aléatoire" : preset.seed()), List.of("Vide : nouvelle seed à chaque lancement."), () ->
                AdminDialogs.text(plugin, player, "Seed de simulation", preset.seed() == null ? "" : preset.seed().toString(), 20,
                        () -> editing(player, editor) && viewing(player, menu), value -> attempt(player, () -> {
                            String text = value.strip();
                            try { editor.change(builder -> builder.seed(text.isEmpty() ? null : Long.valueOf(text))); }
                            catch (NumberFormatException invalid) { throw new IllegalArgumentException("Saisissez un entier signé sur 64 bits ou laissez le champ vide."); }
                            edit(player, editor);
                        }, () -> edit(player, editor)), () -> edit(player, editor)));
        button(menu, 28, Material.LEVER, preset.interactive() ? "Mode interactif" : "Mode automatique",
                List.of("Interactif : ouvre le menu lorsqu’une action est attendue.", "Sans humain, le mode interactif démarre en pause."), () -> {
                    editor.change(builder -> builder.interactive(!preset.interactive()));
                    edit(player, editor);
                });
        button(menu, 30, Material.REDSTONE, preset.stopOnError() ? "Arrêter au premier échec" : "Continuer après un échec", List.of(), () -> {
            editor.change(builder -> builder.stopOnError(!preset.stopOnError()));
            edit(player, editor);
        });
        button(menu, 32, Material.KNOWLEDGE_BOOK, "Suite : " + profile(preset.profile()),
                List.of("Une partie avec vos réglages, puis les scénarios de la suite.", "Les scénarios conservent leurs propres règles."), () -> {
                    if (preset.human()) { notice(player, "Le mode avec joueur utilise la suite Partie.", NamedTextColor.GOLD); return; }
                    editor.change(builder -> builder.profile(next(preset.profile(), Profile.values())));
                    edit(player, editor);
                });
        diagnostics(menu, 34, preset);
        button(menu, 37, Material.NAME_TAG, "Renommer", List.of(preset.name()), () -> name(player, editor, false, false));
        button(menu, 39, Material.BOOKSHELF, "Dupliquer", List.of("Enregistrer une copie distincte."), () -> name(player, editor, true, true));
        button(menu, 41, Material.MILK_BUCKET, "Réinitialiser les paramètres", List.of("Revenir aux valeurs du modèle."), () ->
                confirm(player, "Réinitialiser ce preset ?", () -> edit(player, editor), () -> {
                    editor.draft = editor.defaults.withName(preset.name());
                    edit(player, editor);
                }));
        if (editor.previousName != null) button(menu, 43, Material.LAVA_BUCKET, "Supprimer le preset", List.of("Les modèles prédéfinis restent disponibles."), () ->
                confirm(player, "Supprimer " + editor.previousName + " ?", () -> edit(player, editor), () -> attempt(player, () -> {
                    presets.delete(editor.previousName);
                    catalogue(player, 0);
                }, () -> edit(player, editor))));
        button(menu, 47, Material.EMERALD, "Enregistrer", List.of("Conserver ce preset après un redémarrage."), () -> {
            if (editor.previousName == null) name(player, editor, true, presets.defaults().stream().anyMatch(item -> item.name().equals(preset.name())));
            else save(player, editor, preset, editor.previousName);
        });
        button(menu, 51, Material.EMERALD_BLOCK, "Lancer la simulation", List.of("Utiliser les paramètres affichés."), () -> launch(player, preset, () -> edit(player, editor)));
        menu.open(player);
    }

    private void name(Player player, Editor editor, boolean saveNew, boolean copy) {
        GuiMenu source = views.get(player.getUniqueId());
        String initial = editor.draft.name();
        if (copy) initial = initial.substring(0, Math.min(initial.length(), 30)).stripTrailing() + " copie";
        AdminDialogs.text(plugin, player, copy ? "Nom de la copie" : "Nom du preset", initial, 36,
                () -> editing(player, editor) && viewing(player, source), value -> attempt(player, () -> {
                    SimulationPreset renamed = editor.draft.withName(value);
                    if (saveNew || editor.previousName != null) save(player, editor, renamed, saveNew ? null : editor.previousName);
                    else { editor.draft = renamed; edit(player, editor); }
                }, () -> edit(player, editor)), () -> edit(player, editor));
    }

    private void save(Player player, Editor editor, SimulationPreset preset, String previous) {
        attempt(player, () -> {
            presets.save(preset, previous);
            editor.previousName = preset.name();
            editor.draft = preset;
            notice(player, "Preset enregistré.", NamedTextColor.GREEN);
            edit(player, editor);
        }, () -> edit(player, editor));
    }

    private void bots(Player player, Editor editor) {
        if (!editing(player, editor)) return;
        GuiMenu menu = view(player, "Comportement des bots", () -> edit(player, editor));
        var preset = editor.draft;
        Material[] icons = {Material.ENDER_PEARL, Material.COMPASS, Material.SPYGLASS, Material.WRITABLE_BOOK};
        for (BotBehavior policy : BotBehavior.values()) {
            List<String> lore = new ArrayList<>();
            lore.add(switch (policy) {
                case RANDOM -> "Choisit une action et une cible parmi les possibilités légales.";
                case STANDARD -> "Suit des priorités simples selon son rôle.";
                case STRATEGIC -> "Mémorise les scrutins publics et combine soupçons, alliances et pouvoirs.";
                case SCRIPTED -> "Suit un ordre de choix déterministe et reproductible.";
            });
            if (preset.behavior() == policy) lore.add("✓ Comportement sélectionné");
            button(menu, 10 + policy.ordinal() * 2, icons[policy.ordinal()], behavior(policy), lore, () -> {
                editor.change(builder -> builder.behavior(policy));
                bots(player, editor);
            });
        }
        int humans = preset.human() ? 1 : 0;
        button(menu, 22, Material.PLAYER_HEAD, "Nombre de bots : " + preset.bots(), List.of("Le nombre total de participants est ajusté."), () ->
                AdminDialogs.number(plugin, player, "Nombre de bots", preset.bots(), 6 - humans, 24 - humans,
                        () -> editing(player, editor) && viewing(player, menu), value -> {
                            editor.change(builder -> builder.participants(value + humans));
                            bots(player, editor);
                        }, () -> bots(player, editor)));
        menu.open(player);
    }

    private void roleCounts(Player player, Editor editor) {
        if (!editing(player, editor)) return;
        var preset = editor.draft;
        Map<RoleId, Integer> counts = preset.roleCounts(preset.seed() == null ? 0 : preset.seed());
        GuiMenu menu = view(player, "Composition de simulation", () -> edit(player, editor));
        for (RoleId role : roles.all().stream().map(definition -> definition.id()).toList()) {
            int count = counts.getOrDefault(role, 0);
            int max = roles.get(role).unique() ? 1 : preset.participants();
            menu.button(role.ordinal(), RolePresentation.icon(role), messages.roleName(role) + " · " + count,
                    List.of("Gauche +1, droite −1", "Majuscule : activer ou désactiver", roles.get(role).unique() ? "Rôle unique" : "Plusieurs exemplaires possibles"), event -> {
                        int amount = event.isShiftClick() ? (count > 0 ? 0 : 1) :
                                Math.max(0, Math.min(max, count + (event.isRightClick() ? -1 : 1)));
                        Map<RoleId, Integer> changed = new EnumMap<>(RoleId.class);
                        changed.putAll(counts);
                        changed.put(role, amount);
                        editor.change(builder -> builder.composition(Composition.CUSTOM).roles(changed));
                        roleCounts(player, editor);
                    });
        }
        button(menu, 19, Material.CHEST, "Équilibrée", List.of("Utiliser la présélection Nocturne des effectifs."), () -> {
            editor.change(builder -> builder.composition(Composition.BALANCED));
            roleCounts(player, editor);
        });
        button(menu, 21, Material.ENDER_PEARL, "Aléatoire", List.of("Varier les rôles avec la seed de chaque partie."), () -> {
            editor.change(builder -> builder.composition(Composition.RANDOM));
            roleCounts(player, editor);
        });
        button(menu, 23, Material.WRITABLE_BOOK, "Personnalisée", List.of("Conserver les quantités affichées et les modifier."), () -> {
            editor.change(builder -> builder.composition(Composition.CUSTOM).roles(counts));
            roleCounts(player, editor);
        });
        diagnostics(menu, 31, preset);
        menu.open(player);
    }

    private void timers(Player player, Editor editor) {
        if (!editing(player, editor)) return;
        var preset = editor.draft;
        GuiMenu menu = view(player, "Durées de simulation", () -> edit(player, editor));
        List<String> keys = preset.rules().ruleProfile() == RuleProfile.CLASSIC ? TIMERS
                : AdminMenu.timerKeys(preset.rules().ruleProfile()).stream().map(AdminMenu::timerConfigKey).toList();
        for (int slot = 0; slot < keys.size(); slot++) {
            String key = keys.get(slot);
            int minimum = SimulationPreset.minimalRules().duration(key);
            int maximum = switch (key) {
                case "role-reveal", "night-transition", "dawn", "game-end" -> 30;
                case "day-discussion" -> 300;
                case "day-vote", "mayor-election" -> 180;
                case "baker" -> 5;
                default -> 60;
            };
            int current = preset.rules().duration(key);
            button(menu, slot, Material.CLOCK, timerName(key) + " · " + current + " s", List.of(minimum + " à " + maximum + " s"), () ->
                    AdminDialogs.number(plugin, player, timerName(key), current, minimum, maximum,
                            () -> editing(player, editor) && viewing(player, menu), value -> {
                                Map<String, Integer> updated = new LinkedHashMap<>(preset.rules().timers());
                                updated.put(key, value);
                                editor.change(builder -> builder.rules(withTimers(preset.rules(), updated)));
                                timers(player, editor);
                            }, () -> timers(player, editor)));
        }
        button(menu, keys.size() > 30 ? 37 : 31, Material.CLOCK, "Durées classiques", List.of(), () -> {
            editor.change(builder -> builder.rules(withTimers(preset.rules(), GameRules.defaults().timers())));
            timers(player, editor);
        });
        button(menu, keys.size() > 30 ? 39 : 33, Material.SUGAR, "Durées minimales", List.of(), () -> {
            editor.change(builder -> builder.rules(withTimers(preset.rules(), SimulationPreset.minimalRules().timers())));
            timers(player, editor);
        });
        menu.open(player);
    }

    static GameRules withTimers(GameRules rules, Map<String, Integer> timers) {
        return new GameRules(timers, rules.minimumPlayers(), rules.reconnectGraceSeconds(), rules.accelerated(),
                rules.devMode(), rules.nightTactics(), rules.tribunal(), rules.councilEvents(), rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants());
    }

    private void launch(Player player, SimulationPreset preset, Runnable back) {
        confirm(player, "Lancer " + preset.name() + " ?", back, () -> attempt(player, () -> {
            lab.start(player, preset);
            supervise(player);
        }, back));
    }

    private void scenarios(Player player, int number) {
        GuiMenu menu = view(player, "Catalogue de scénarios", () -> open(player));
        page(menu, ScenarioCatalogue.scenarios(), number, next -> scenarios(player, next), (scenario, slot) ->
                button(menu, slot, Material.KNOWLEDGE_BOOK, scenario.name(), List.of(scenario.description()), () ->
                        confirm(player, "Exécuter " + scenario.name() + " ?", () -> scenarios(player, number),
                                () -> startTests(player, List.of(scenario), () -> scenarios(player, number)))));
        menu.open(player);
    }

    private void startTests(Player player, List<Scenario> tests, Runnable back) {
        attempt(player, () -> {
            var preset = SimulationPreset.builder().name("Tests automatisés").stopOnError(false).build();
            lab.test(player, preset, tests);
            supervise(player);
        }, back);
    }

    private void supervise(Player player) {
        if (!permitted(player)) return;
        GuiMenu menu = view(player, "NOCTURNE | Supervision", () -> open(player));
        supervisors.put(player.getUniqueId(), menu);
        fillSupervisor(player, menu);
        menu.open(player);
    }

    private void fillSupervisor(Player player, GuiMenu menu) {
        for (int slot = 0; slot <= 44; slot++) menu.clear(slot);
        var run = lab.run();
        if (run != null) {
            if (run.human() == null) fillAutomatedRun(player, menu, run);
            else {
                var game = run.session();
                var timing = new ArrayList<>(List.of("Nuit " + game.night()));
                if (PhaseStatus.publicCountdown(game.phase())) timing.add(game.remainingSeconds() + " s simulées");
                menu.button(27, Material.CLOCK, GameController.phaseName(PhaseStatus.publicPhase(game.phase())), timing, null);
                if (player.getUniqueId().equals(run.human())) button(menu, 35, Material.COMPASS, "Votre journal de joueur",
                        List.of(), () -> lab.openJournal(player));
            }
        }
        SimulationReport latest = lab.latest();
        List<String> progress = new ArrayList<>();
        progress.add(lab.completed() + " / " + lab.total() + " exécutions");
        if (lab.stopping()) progress.add("Enregistrement des scénarios non exécutés.");
        if (!lab.currentName().isBlank()) progress.add(lab.currentName());
        if (lab.reportErrors() > 0) progress.add(lab.reportErrors() + " écritures de rapport en échec.");
        if (latest != null) progress.add("Dernier résultat : " + status(latest.status()));
        button(menu, 33, Material.BOOK, "Vérifications et rapports", progress, () -> {
            if (latest == null) history(player, 0); else report(player, latest, () -> supervise(player));
        });
        for (int slot : new int[]{47, 49, 51}) menu.clear(slot);
        if (!lab.active() || lab.stopping()) return;
        long batch = lab.batchNumber();
        button(menu, 47, lab.paused() ? Material.LIME_DYE : Material.CLOCK, lab.paused() ? "Reprendre" : "Mettre en pause", List.of(),
                () -> { if (lab.isBatch(batch)) lab.togglePause(); fillSupervisor(player, menu); });
        button(menu, 49, Material.REPEATER, lab.currentScenario() ? "Exécuter le scénario" : "Avancer une phase",
                lab.currentScenario() ? List.of("Exécute les actions et assertions du scénario.")
                        : List.of("Applique les délais et les règles du moteur.", "Une action humaine en attente peut expirer."), () -> {
                    if (lab.isBatch(batch)) lab.step();
                    fillSupervisor(player, menu);
                });
        button(menu, 51, Material.REDSTONE_BLOCK, "Arrêter", List.of("Marquer les exécutions restantes comme non exécutées."), () ->
                confirm(player, "Arrêter cette simulation ?", () -> supervise(player), () -> {
                    if (lab.isBatch(batch)) lab.stop();
                    else notice(player, "Cette simulation est déjà terminée.", NamedTextColor.GOLD);
                    supervise(player);
                }));
    }

    private void fillAutomatedRun(Player player, GuiMenu menu, SimulationRun run) {
        var game = run.session();
        var actions = run.pendingActions();
        int slot = 0;
        for (var participant : game.participants().values()) {
            List<String> lore = new ArrayList<>();
            if (participant.role() != null) lore.add(messages.roleName(participant.role()));
            lore.add(participant.alive() ? "Vivant" : "Mort");
            var pending = actions.get(participant.id());
            if (pending != null && !pending.isEmpty()) lore.add("En attente : " + pending);
            menu.button(slot++, participant.alive() ? Material.PLAYER_HEAD : Material.SKELETON_SKULL, participant.name(), lore, null);
        }
        menu.button(27, Material.CLOCK, GameController.phaseName(game.phase()), List.of("Nuit " + game.night(),
                game.remainingSeconds() + " s simulées", run.aliveBots() + " bots vivants · " + run.deadBots() + " morts"), null);
        menu.button(29, Material.PAPER, "Actions en attente", List.of(actions.size() + " participants concernés."), null);
        var log = run.log();
        button(menu, 31, Material.WRITABLE_BOOK, "Journal de la simulation", tail(log, 4), () -> {
            if (lab.run() == run) lines(player, "Journal de la simulation", log.reversed(), 0, () -> supervise(player));
            else supervise(player);
        });
    }

    private void refreshSupervisors() {
        var iterator = supervisors.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            GuiMenu menu = entry.getValue();
            if (player == null || player.getOpenInventory().getTopInventory() != menu.getInventory()) iterator.remove();
            else if (!player.hasPermission(SimulationLab.PERMISSION)) {
                iterator.remove();
                player.closeInventory();
            } else fillSupervisor(player, menu);
        }
        for (var entry : views.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && !player.hasPermission(SimulationLab.PERMISSION)
                    && player.getOpenInventory().getTopInventory() == entry.getValue().getInventory()) player.closeInventory();
        }
    }

    private void history(Player player, int page) {
        attempt(player, () -> {
            var entries = reports.history();
            GuiMenu menu = view(player, "Historique et rapports", () -> open(player));
            if (entries.isEmpty()) menu.button(22, Material.BOOK, "Aucun rapport enregistré", List.of(), null);
            page(menu, entries, page, next -> history(player, next), (item, slot) ->
                    button(menu, slot, statusIcon(item.status()), title(item), List.of(status(item.status()), outcome(item.outcome()),
                            DATE.format(item.finishedAt()), "Seed : " + item.seed()), () -> report(player, item, () -> history(player, page))));
            var latest = lab.latest();
            if (latest != null) button(menu, 38, Material.COMPARATOR, "Dernière exécution", List.of(),
                    () -> report(player, latest, () -> history(player, page)));
            button(menu, 42, Material.NAME_TAG, "Ouvrir un rapport par identifiant", List.of("Accéder aussi aux rapports plus anciens."), () ->
                    AdminDialogs.text(plugin, player, "Identifiant du rapport", "", 36,
                            () -> permitted(player) && viewing(player, menu),
                            id -> attempt(player, () -> {
                                UUID reportId;
                                try { reportId = UUID.fromString(id.strip()); }
                                catch (IllegalArgumentException error) { throw new IllegalArgumentException("L’identifiant du rapport est invalide."); }
                                var found = reports.load(reportId).orElseThrow(() -> new IllegalArgumentException("Rapport absent ou illisible."));
                                report(player, found, () -> history(player, page));
                            }, () -> history(player, page)), () -> history(player, page)));
            menu.open(player);
        }, () -> open(player));
    }

    private void report(Player player, SimulationReport report, Runnable back) {
        GuiMenu menu = view(player, title(report), back);
        menu.button(4, statusIcon(report.status()), status(report.status()), List.of(outcome(report.outcome()), DATE.format(report.finishedAt()),
                "Seed : " + report.seed(), "Rapport : " + report.id()), null);
        Runnable returnToReport = () -> report(player, report, back);
        List<String> configuration = new ArrayList<>(summary(report.preset(), "Preset : " + report.preset().name()));
        configuration.add("Composition : " + composition(report.preset().composition()));
        configuration.add("Mode : " + (report.preset().interactive() ? "interactif" : "automatique"));
        configuration.add("Joueur humain : " + yes(report.preset().human()));
        report.configuration().forEach((key, value) -> configuration.add(key + " : " + value));
        reportSection(menu, 10, Material.PAPER, "Configuration", configuration, player, returnToReport);
        reportSection(menu, 12, Material.WRITABLE_BOOK, "Actions", report.actions(), player, returnToReport);
        reportSection(menu, 14, Material.COMPARATOR, "Assertions", report.assertions(), player, returnToReport);
        reportSection(menu, 16, Material.REDSTONE, "Erreurs", report.errors(), player, returnToReport);
        if (report.scenarioId() != null || !report.preset().human()) button(menu, 31, Material.REPEATER, "Relancer avec la même seed",
                List.of("Reproduire la configuration de ce rapport."), () ->
                        confirm(player, "Relancer cette exécution ?", returnToReport, () -> attempt(player, () -> {
                            lab.replay(player, report);
                            supervise(player);
                        }, returnToReport)));
        menu.open(player);
    }

    private void reportSection(GuiMenu menu, int slot, Material icon, String name, List<String> entries, Player player, Runnable back) {
        button(menu, slot, icon, name, List.of(entries.size() + " entrées"), () -> lines(player, name, entries, 0, back));
    }

    private void lines(Player player, String title, List<String> content, int number, Runnable back) {
        GuiMenu menu = view(player, title, back);
        if (content.isEmpty()) menu.button(22, Material.PAPER, "Aucune entrée", List.of(), null);
        page(menu, content, number, next -> lines(player, title, content, next, back),
                (line, slot) -> menu.button(slot, Material.PAPER, "Entrée " + (number * PAGE_SIZE + slot + 1), List.of(line), null));
        menu.open(player);
    }

    private GuiMenu view(Player player, String title, Runnable back) {
        var menu = new GuiMenu(54, title, () -> permitted(player));
        views.put(player.getUniqueId(), menu);
        if (back != null) button(menu, 45, Material.ARROW, "Retour", List.of(), back);
        button(menu, 53, Material.BARRIER, "Fermer", List.of(), player::closeInventory);
        return menu;
    }

    private void confirm(Player player, String title, Runnable back, Runnable yes) {
        GuiMenu menu = view(player, title, back);
        button(menu, 20, Material.LIME_DYE, "Confirmer", List.of(title), yes);
        button(menu, 24, Material.RED_DYE, "Annuler", List.of(), back);
        menu.open(player);
    }

    private void number(GuiMenu menu, int slot, Material material, String title, int value, int min, int max,
                        Player player, Editor editor, IntConsumer save) {
        button(menu, slot, material, title + " : " + value, List.of(min + " à " + max), () ->
                AdminDialogs.number(plugin, player, title, value, min, max, () -> editing(player, editor) && viewing(player, menu), changed -> {
                    save.accept(changed);
                    edit(player, editor);
                }, () -> edit(player, editor)));
    }

    private static <T> void page(GuiMenu menu, List<T> all, int page, IntConsumer browse, java.util.function.ObjIntConsumer<T> row) {
        int start = page * PAGE_SIZE;
        for (int index = start; index < Math.min(all.size(), start + PAGE_SIZE); index++) row.accept(all.get(index), index - start);
        if (page > 0) button(menu, 48, Material.ARROW, "Page précédente", List.of(), () -> browse.accept(page - 1));
        if (start + PAGE_SIZE < all.size()) button(menu, 50, Material.ARROW, "Page suivante", List.of(), () -> browse.accept(page + 1));
    }

    private static void button(GuiMenu menu, int slot, Material material, String name, List<String> lore, Runnable action) {
        menu.button(slot, material, name, lore, event -> action.run());
    }

    private static void diagnostics(GuiMenu menu, int slot, SimulationPreset preset) {
        List<String> errors = preset.validationErrors();
        menu.button(slot, errors.isEmpty() ? Material.LIME_DYE : Material.RED_DYE,
                errors.isEmpty() ? "Configuration valide" : "Configuration à corriger",
                errors.isEmpty() ? List.of(preset.participants() + " participants · " + preset.bots() + " bots")
                        : errors, null);
    }

    private static List<String> summary(SimulationPreset preset, String caption) {
        return List.of(caption, preset.participants() + " participants · " + preset.bots() + " bots",
                "Vitesse ×" + preset.speed() + " · " + behavior(preset.behavior()), "Suite : " + profile(preset.profile()),
                "Règles : " + preset.rules().ruleProfile().displayName()
                        + (preset.rules().villageModule() ? " · Village" : ""));
    }

    private static List<String> tail(List<String> all, int count) {
        return all.subList(Math.max(0, all.size() - count), all.size());
    }

    private boolean editing(Player player, Editor editor) {
        return permitted(player) && editors.get(player.getUniqueId()) == editor;
    }
    private boolean viewing(Player player, GuiMenu menu) {
        return views.get(player.getUniqueId()) == menu;
    }

    private boolean permitted(Player player) {
        if (player.hasPermission(SimulationLab.PERMISSION)) return true;
        messages.send(player, "admin.denied");
        return false;
    }

    private void notice(Player player, String text, NamedTextColor color) {
        messages.send(player, Component.text(text, color));
    }

    private void attempt(Player player, Runnable work, Runnable fallback) {
        try { work.run(); }
        catch (IllegalArgumentException | IllegalStateException error) {
            notice(player, error.getMessage(), NamedTextColor.RED);
            fallback.run();
        }
    }

    private static String title(SimulationReport report) {
        return report.scenarioId() == null ? report.preset().name()
                : ScenarioCatalogue.byId(report.scenarioId()).map(Scenario::name).orElse(report.scenarioId());
    }
    private static String outcome(String value) {
        return switch (value) {
            case "VILLAGE", "WOLVES", "WHITE_WOLF", "LOVERS", "DRAW", "FORCED" -> GameController.outcomeName(value);
            default -> value;
        };
    }
    private static String yes(boolean value) { return value ? "oui" : "non"; }
    private static <T extends Enum<T>> T next(T value, T[] values) { return values[(value.ordinal() + 1) % values.length]; }
    private static String status(Status status) { return switch (status) {
        case PASSED -> "Réussi"; case FAILED -> "Échoué"; case INTERRUPTED -> "Interrompu"; case NOT_RUN -> "Non exécuté";
    }; }
    private static Material statusIcon(Status status) { return switch (status) {
        case PASSED -> Material.LIME_DYE; case FAILED -> Material.RED_DYE;
        case INTERRUPTED -> Material.ORANGE_DYE; case NOT_RUN -> Material.GRAY_DYE;
    }; }
    private static String composition(Composition composition) { return switch (composition) {
        case BALANCED -> "Équilibrée"; case RANDOM -> "Aléatoire"; case CUSTOM -> "Personnalisée";
    }; }
    private static String behavior(BotBehavior behavior) { return switch (behavior) {
        case RANDOM -> "Aléatoire"; case STANDARD -> "Standard"; case STRATEGIC -> "Stratégique"; case SCRIPTED -> "Scénarisé";
    }; }
    private static String profile(Profile profile) { return switch (profile) {
        case GAME -> "Partie"; case ROLES -> "Tous les rôles"; case VICTORY -> "Conditions de victoire"; case EXTREME -> "Scénarios extrêmes";
    }; }
    private static String timerName(String key) { return switch (key) {
        case "role-reveal" -> "Attribution des rôles"; case "night-transition" -> "Arrivée de la nuit"; case "cupid" -> "Cupidon";
        case "guard" -> "Salvateur"; case "seer" -> "Voyante"; case "pack" -> "Vote de la meute";
        case "white-wolf" -> "Loup-Garou Blanc"; case "witch" -> "Sorcière"; case "raven" -> "Corbeau"; case "dawn" -> "Aube";
        case "mayor-election" -> "Élection du Capitaine"; case "day-discussion" -> "Discussion du village"; case "day-vote" -> "Vote du village";
        case "tie-break" -> "Départage"; case "shoot" -> "Dernier tir"; case "successor" -> "Succession du Capitaine";
        case "game-end" -> "Fin de partie";
        default -> AdminMenu.timerLabel(key.toUpperCase(java.util.Locale.ROOT).replace('-', '_'));
    }; }

    public void quit(Player player) {
        var id = player.getUniqueId();
        views.remove(id);
        supervisors.remove(id);
        editors.remove(id);
    }

    @Override public void close() {
        refreshTask.cancel();
        for (var entry : views.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && player.getOpenInventory().getTopInventory() == entry.getValue().getInventory()) player.closeInventory();
        }
        views.clear();
        supervisors.clear();
        editors.clear();
    }
}
