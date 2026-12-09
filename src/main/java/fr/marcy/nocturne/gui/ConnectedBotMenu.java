package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.connected.preset.ConnectedPreset;
import fr.marcy.nocturne.connected.preset.ConnectedPreset.BotSlot;
import fr.marcy.nocturne.connected.preset.ConnectedPresetStore;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.ObjIntConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Administration for test matches played by connected Minecraft clients. */
public final class ConnectedBotMenu implements AutoCloseable {
    public static final String PERMISSION = "nocturne.admin";

    /** All operations are called on the Paper thread. The runtime validates permission and match identity again. */
    public interface Runtime {
        void launch(Player actor, ConnectedPreset preset);
        default void launchLittleGirlRecipe(Player actor, ConnectedPreset preset) {
            throw new IllegalStateException("La recette D06 n’est pas disponible dans ce runtime.");
        }
        MatchView view();
        default MatchView view(Player viewer) { return view(); }
        List<String> accounts();
        default List<String> connectedHumans() { return List.of(); }
        default GameRules rules() { return GameRules.defaults(); }
        default int minimumPlayers() { return 6; }
        void pause(Player actor, UUID match, boolean paused);
        void stop(Player actor, UUID match);
        void automatic(Player actor, UUID match, String bot, boolean automatic);
        List<Target> targets(Player viewer, UUID match, String bot, ActionType action, ActionToken token);
        void force(Player actor, UUID match, String bot, ActionType action, List<UUID> targets, ActionToken token);
    }

    public record Target(UUID id, String name) {}
    public record BotView(String account, boolean connected, boolean ready, boolean alive, RoleId role,
                          boolean automatic, Set<ActionType> actions, String lastAction) {
        public BotView { actions = Set.copyOf(actions); }
    }
    public record MatchView(UUID id, String preset, String phase, int seconds, int night, boolean automationPaused,
                            boolean gamePaused, boolean littleGirlHumanRecipe, ActionToken token,
                            List<BotView> bots, List<String> events, List<String> waiting) {
        public MatchView {
            bots = List.copyOf(bots);
            events = List.copyOf(events);
            waiting = List.copyOf(waiting);
        }
    }

    private static final int PAGE_SIZE = 36;
    private final JavaPlugin plugin;
    private final MessageService messages;
    private final ConnectedPresetStore presets;
    private final Runtime runtime;
    private final Consumer<Player> laboratory;
    private final Map<UUID, GuiMenu> views = new HashMap<>();
    private final Map<UUID, GuiMenu> supervisors = new HashMap<>();
    private final BukkitTask refresh;

    private static final class Editor {
        private ConnectedPreset draft;
        private String storedName;
        private final boolean littleGirlHumanRecipe;
        private Editor(ConnectedPreset draft, String storedName) { this(draft, storedName, false); }
        private Editor(ConnectedPreset draft, String storedName, boolean littleGirlHumanRecipe) {
            this.draft = draft;
            this.storedName = storedName;
            this.littleGirlHumanRecipe = littleGirlHumanRecipe;
        }
    }

    public ConnectedBotMenu(JavaPlugin plugin, MessageService messages, ConnectedPresetStore presets,
                            Runtime runtime, Consumer<Player> laboratory) {
        this.plugin = plugin;
        this.messages = messages;
        this.presets = presets;
        this.runtime = runtime;
        this.laboratory = laboratory;
        refresh = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshViews, 10L, 10L);
    }

    public void open(Player player) {
        if (!permitted(player)) return;
        GuiMenu menu = view(player, "NOCTURNE | Parties avec bots", null);
        button(menu, 10, Material.EMERALD_BLOCK, "Partie classique", List.of("11 bots et votre compte dans le vrai lobby."),
                () -> edit(player, new Editor(presets.defaults().getFirst(), null)));
        button(menu, 12, Material.CHEST, "Presets de partie", List.of("Configurer et enregistrer les participants, rôles et comportements."),
                () -> catalogue(player, 0));
        button(menu, 14, Material.WRITABLE_BOOK, "Créer un preset", List.of("Préparer votre propre partie avec bots."),
                () -> edit(player, new Editor(ConnectedPreset.balanced("Mon preset", 1, 11), null)));
        button(menu, 16, Material.SPYGLASS, "Recette humaine · Petite Fille", List.of(
                "Essai temporaire réservé à six personnes connectées.",
                "Vous jouez la Petite Fille ; l’administrateur attribue les cinq autres rôles.",
                "Cette recette ne peut pas être enregistrée comme preset."),
                () -> edit(player, new Editor(ConnectedPreset.littleGirlHumanRecipe(), null, true)));
        button(menu, 28, Material.PLAYER_HEAD, "Comptes de bots", List.of(runtime.accounts().size() + " comptes annoncés par le lanceur."),
                () -> accounts(player, 0));
        button(menu, 30, Material.RECOVERY_COMPASS, "Supervision", List.of(runtime.view(player) == null ? "Aucune partie de test en cours." : "Consulter la partie et contrôler les bots."),
                () -> supervise(player));
        button(menu, 34, Material.COMPARATOR, "Diagnostics du moteur", List.of("Scénarios et rapports du moteur de règles."),
                () -> laboratory.accept(player));
        menu.open(player);
    }

    private void accounts(Player player, int page) {
        GuiMenu menu = view(player, "Comptes de bots", () -> open(player));
        List<String> accounts = runtime.accounts();
        page(menu, accounts, page, next -> accounts(player, next), (account, slot) ->
                menu.button(slot, Material.PLAYER_HEAD, account, List.of("Profil fourni par le lanceur de clients."), null));
        if (accounts.isEmpty()) menu.button(22, Material.PAPER, "Aucun compte disponible",
                List.of("Démarrez le lanceur de bots et authentifiez les comptes Minecraft."), null);
        button(menu, 49, Material.COMPASS, "Actualiser", List.of(), () -> accounts(player, 0));
        menu.open(player);
    }

    private void catalogue(Player player, int number) {
        List<ConnectedPreset> defaults = presets.defaults();
        List<ConnectedPreset> entries = new ArrayList<>(defaults);
        entries.addAll(presets.custom());
        GuiMenu menu = view(player, "Presets de partie avec bots", () -> open(player));
        page(menu, entries, number, next -> catalogue(player, next), (preset, slot) -> {
            boolean builtIn = defaults.contains(preset);
            button(menu, slot, builtIn ? Material.CHEST : Material.BOOK, preset.name(), List.of(summary(preset),
                    builtIn ? "Modèle · Enregistrer crée une copie." : "Preset personnalisé."),
                    () -> edit(player, new Editor(preset, builtIn ? null : preset.name())));
        });
        menu.open(player);
    }

    private void edit(Player player, Editor editor) {
        ConnectedPreset preset = editor.draft;
        boolean recipe = editor.littleGirlHumanRecipe;
        GuiMenu menu = view(player, (recipe ? "Recette D06 · " : "Preset · ") + preset.name(),
                () -> {
                    if (recipe) open(player);
                    else catalogue(player, 0);
                });
        if (recipe) {
            button(menu, 10, Material.COMPASS, "Joueurs humains · 6", List.of(
                    "Connectés dans le lobby : " + runtime.connectedHumans().size() + "/6",
                    "Vous devez tous rejoindre le lobby et vous déclarer prêts."), null);
            button(menu, 12, Material.ENDER_EYE, "Votre rôle · Petite Fille", List.of(
                    "Fixé pour l’administrateur pendant cet essai."), null);
        } else {
        int maximumHumans = Math.min(23, 24 - preset.bots().size());
        if (maximumHumans == 0) menu.button(10, Material.COMPASS, "Joueurs humains · 0",
                List.of("Retirez d’abord un bot pour libérer une place humaine."), null);
        else button(menu, 10, Material.COMPASS, "Joueurs humains · " + preset.humans(),
                List.of("Votre compte est inclus si vous réservez au moins une place."), () ->
                        AdminDialogs.number(plugin, player, "Nombre de joueurs humains", preset.humans(),
                                0, maximumHumans, () -> current(player, menu),
                                value -> { editor.draft = preset.withHumans(value); edit(player, editor); }, () -> edit(player, editor)));
        button(menu, 12, Material.PLAYER_HEAD, "Bots · " + preset.bots().size(),
                List.of("Configurer les comptes, effectifs et rôles des bots."), () -> botSlots(player, editor));
        button(menu, 14, Material.BOOK, "Composition des rôles",
                List.of(preset.roles().isEmpty() ? "Équilibrée selon les effectifs." : "Composition personnalisée."), () -> roles(player, editor));
        button(menu, 16, Material.ENDER_EYE, "Votre rôle · " + roleName(preset.hostRole()),
                List.of("Imposer un rôle ou participer au tirage."), () -> selectRole(player, editor, "Votre rôle",
                        () -> edit(player, editor), role -> { editor.draft = preset.withHostRole(role); edit(player, editor); }));
        }
        button(menu, 19, Material.NAME_TAG, "Rôles des autres joueurs",
                List.of(preset.humanRoles().size() + " attributions explicites."), () -> humanRoles(player, editor));
        if (!recipe) {
        button(menu, 21, Material.COMPARATOR, "Comportement · " + behaviorName(preset.behavior()),
                List.of("Choisir comment les bots automatiques prennent leurs décisions."), () -> behaviors(player, editor));
        button(menu, 23, Material.AMETHYST_SHARD, preset.seed() == null ? "Seed aléatoire" : "Seed · " + preset.seed(),
                List.of("Fixer le tirage et les décisions reproductibles."), () ->
                        AdminDialogs.text(plugin, player, "Seed de partie", preset.seed() == null ? "" : preset.seed().toString(), 20,
                                () -> current(player, menu), input -> attempt(player, () -> {
                                    String value = input.strip();
                                    try { editor.draft = preset.withSeed(value.isEmpty() ? null : Long.valueOf(value)); }
                                    catch (NumberFormatException error) { throw new IllegalArgumentException("Saisissez un entier signé sur 64 bits ou laissez le champ vide."); }
                                    edit(player, editor);
                                }, () -> edit(player, editor)), () -> edit(player, editor)));
        }
        List<String> errors = validationErrors(editor);
        menu.button(25, errors.isEmpty() ? Material.LIME_DYE : Material.RED_DYE,
                errors.isEmpty() ? "Configuration valide" : "Configuration à corriger",
                errors.isEmpty() ? List.of(summary(preset), "Les phases utilisent les durées du serveur.") : errors, null);
        if (!recipe && editor.storedName != null) {
            button(menu, 37, Material.NAME_TAG, "Renommer", List.of(), () -> saveAs(player, editor, false));
            button(menu, 43, Material.LAVA_BUCKET, "Supprimer", List.of(), () ->
                    confirm(player, "Supprimer " + preset.name() + " ?", () -> edit(player, editor), () ->
                            attempt(player, () -> { presets.delete(editor.storedName); catalogue(player, 0); }, () -> edit(player, editor))));
        }
        if (!recipe) {
            button(menu, 39, Material.BOOKSHELF, "Dupliquer", List.of("Enregistrer une autre copie."), () -> saveAs(player, editor, true));
            button(menu, 47, Material.EMERALD, "Enregistrer", List.of(), () -> {
                if (editor.storedName == null) saveAs(player, editor, false);
                else save(player, editor, preset, editor.storedName);
            });
        }
        button(menu, 51, Material.EMERALD_BLOCK, recipe ? "Démarrer l’essai humain" : "Lancer",
                List.of(recipe ? "Attendre six humains prêts dans le lobby." : "Connecter les clients et attendre les joueurs prêts."), () ->
                confirm(player, "Lancer " + preset.name() + " ?", () -> edit(player, editor), () ->
                        attempt(player, () -> {
                            if (recipe) runtime.launchLittleGirlRecipe(player, preset);
                            else runtime.launch(player, preset);
                            supervise(player);
                        }, () -> edit(player, editor))));
        menu.open(player);
    }

    private void saveAs(Player player, Editor editor, boolean copy) {
        GuiMenu source = views.get(player.getUniqueId());
        String name = editor.draft.name();
        boolean reserved = presets.defaults().stream().anyMatch(preset -> preset.name().equalsIgnoreCase(editor.draft.name()));
        if (copy || reserved) name = name.substring(0, Math.min(name.length(), 30)).stripTrailing() + " copie";
        AdminDialogs.text(plugin, player, "Nom du preset", name, 36, () -> current(player, source),
                input -> attempt(player, () -> save(player, editor, editor.draft.withName(input), copy ? null : editor.storedName),
                        () -> edit(player, editor)), () -> edit(player, editor));
    }

    private void save(Player player, Editor editor, ConnectedPreset candidate, String previous) {
        attempt(player, () -> {
            presets.save(candidate, previous);
            editor.draft = candidate;
            editor.storedName = candidate.name();
            messages.send(player, Component.text("Preset enregistré.", NamedTextColor.GREEN));
            edit(player, editor);
        }, () -> edit(player, editor));
    }

    private void botSlots(Player player, Editor editor) {
        var preset = editor.draft;
        GuiMenu menu = view(player, "Bots · " + preset.name(), () -> edit(player, editor));
        for (int index = 0; index < preset.bots().size(); index++) {
            int bot = index;
            var settings = preset.bots().get(bot);
            button(menu, bot, Material.PLAYER_HEAD, slotName(bot, settings), List.of(roleName(settings.role()),
                    settings.automatic() ? "Contrôle automatique" : "Contrôle manuel"), () -> botSlot(player, editor, bot));
        }
        int limit = 24 - preset.humans();
        if (preset.bots().size() < limit) {
            button(menu, 37, Material.LIME_DYE, "Ajouter un bot", List.of("Le compte peut être choisi automatiquement."), () -> {
                var slots = new ArrayList<>(preset.bots());
                slots.add(new BotSlot());
                editor.draft = preset.withBots(slots);
                botSlots(player, editor);
            });
        }
        button(menu, 40, Material.REPEATER, "Nombre de bots · " + preset.bots().size(), List.of("Réduire retire les dernières places."), () ->
                AdminDialogs.number(plugin, player, "Nombre de bots", preset.bots().size(), 0, limit,
                        () -> current(player, menu), value -> {
                            var bots = new ArrayList<>(preset.bots().subList(0, Math.min(value, preset.bots().size())));
                            bots.addAll(Collections.nCopies(value - bots.size(), new BotSlot()));
                            editor.draft = preset.withBots(bots);
                            botSlots(player, editor);
                        }, () -> botSlots(player, editor)));
        menu.open(player);
    }

    private void botSlot(Player player, Editor editor, int index) {
        var preset = editor.draft;
        var bot = preset.bots().get(index);
        GuiMenu menu = view(player, slotName(index, bot), () -> botSlots(player, editor));
        button(menu, 10, Material.NAME_TAG, bot.account().isBlank() ? "Compte choisi par le lanceur" : bot.account(),
                List.of("Saisissez le pseudo Minecraft authentifié.", "Laissez vide pour réserver automatiquement un compte."), () ->
                        AdminDialogs.text(plugin, player, "Compte Minecraft du bot", bot.account(), 16, () -> current(player, menu),
                                account -> attempt(player, () -> {
                                    setBot(editor, index, new BotSlot(account, bot.role(), bot.automatic()));
                                    botSlot(player, editor, index);
                                }, () -> botSlot(player, editor, index)), () -> botSlot(player, editor, index)));
        button(menu, 12, Material.PLAYER_HEAD, "Choisir parmi les comptes", List.of(), () -> selectAccount(player, editor, index, 0));
        button(menu, 14, Material.ENDER_EYE, "Rôle · " + roleName(bot.role()), List.of(), () ->
                selectRole(player, editor, "Rôle de " + slotName(index, bot), () -> botSlot(player, editor, index), role -> {
                    setBot(editor, index, new BotSlot(bot.account(), role, bot.automatic()));
                    botSlot(player, editor, index);
                }));
        button(menu, 16, Material.LEVER, bot.automatic() ? "Contrôle automatique" : "Contrôle manuel",
                List.of("Le contrôle pourra être modifié pendant la partie."), () -> {
                    setBot(editor, index, new BotSlot(bot.account(), bot.role(), !bot.automatic()));
                    botSlot(player, editor, index);
                });
        button(menu, 24, Material.RED_DYE, "Retirer le bot", List.of(), () -> {
            var bots = new ArrayList<>(preset.bots());
            bots.remove(index);
            editor.draft = preset.withBots(bots);
            botSlots(player, editor);
        });
        menu.open(player);
    }

    private void selectAccount(Player player, Editor editor, int index, int page) {
        GuiMenu menu = view(player, "Choisir le compte du bot", () -> botSlot(player, editor, index));
        var accounts = runtime.accounts();
        page(menu, accounts, page, next -> selectAccount(player, editor, index, next), (account, slot) ->
                button(menu, slot, Material.PLAYER_HEAD, account, List.of(), () -> {
                    var bot = editor.draft.bots().get(index);
                    setBot(editor, index, new BotSlot(account, bot.role(), bot.automatic()));
                    botSlot(player, editor, index);
                }));
        if (accounts.isEmpty()) menu.button(22, Material.PAPER, "Aucun compte annoncé par le lanceur", List.of(), null);
        menu.open(player);
    }

    private static void setBot(Editor editor, int index, BotSlot bot) {
        var bots = new ArrayList<>(editor.draft.bots());
        bots.set(index, bot);
        editor.draft = editor.draft.withBots(bots);
    }

    private void roles(Player player, Editor editor) {
        var preset = editor.draft;
        GuiMenu menu = view(player, "Composition des rôles", () -> edit(player, editor));
        var counts = preset.roleCounts();
        RoleRegistry roles = registry(editor);
        for (RoleId role : roles.all().stream().map(definition -> definition.id()).toList()) {
            int count = counts.getOrDefault(role, 0);
            int max = roles.get(role).unique() ? 1 : preset.participants();
            menu.button(role.ordinal(), RolePresentation.icon(role), roleName(role) + " · " + count,
                    List.of("Gauche +1, droite −1", "Majuscule : activer ou désactiver"), event -> {
                        var changed = new EnumMap<RoleId, Integer>(RoleId.class);
                        changed.putAll(counts);
                        int amount = event.isShiftClick() ? (count > 0 ? 0 : Math.min(1, max))
                                : Math.max(0, Math.min(max, count + (event.isRightClick() ? -1 : 1)));
                        changed.put(role, amount);
                        editor.draft = preset.withRoles(changed);
                        roles(player, editor);
                    });
        }
        menu.button(22, Material.PAPER, counts.values().stream().mapToInt(Integer::intValue).sum() + " rôles pour " + preset.participants() + " places",
                validationErrors(editor), null);
        button(menu, 31, Material.CHEST, "Composition équilibrée", List.of("Utiliser les présélections de Nocturne."), () -> {
            editor.draft = preset.withRoles(Map.of());
            roles(player, editor);
        });
        menu.open(player);
    }

    private void selectRole(Player player, Editor editor, String title, Runnable back, Consumer<RoleId> set) {
        GuiMenu menu = view(player, title, back);
        var counts = editor.draft.roleCounts();
        RoleRegistry roles = registry(editor);
        for (RoleId role : roles.all().stream().map(definition -> definition.id()).toList()) {
            int count = counts.getOrDefault(role, 0);
            button(menu, role.ordinal(), RolePresentation.icon(role), roleName(role),
                    List.of(count + " place(s) dans la composition."), () -> set.accept(role));
        }
        button(menu, 22, Material.COMPASS, "Attribution aléatoire", List.of(), () -> set.accept(null));
        menu.open(player);
    }

    private void humanRoles(Player player, Editor editor) {
        var preset = editor.draft;
        GuiMenu menu = view(player, editor.littleGirlHumanRecipe ? "Rôles des cinq autres joueurs" : "Rôles des joueurs humains",
                () -> edit(player, editor));
        int slot = 0;
        if (editor.littleGirlHumanRecipe) {
            var accounts = new LinkedHashMap<String, String>();
            runtime.connectedHumans().stream().filter(name -> !name.equalsIgnoreCase(player.getName()))
                    .sorted(String.CASE_INSENSITIVE_ORDER).forEach(name -> accounts.put(name.toLowerCase(Locale.ROOT), name));
            preset.humanRoles().keySet().forEach(name -> accounts.putIfAbsent(name, name));
            for (var account : accounts.entrySet()) {
                RoleId assigned = preset.humanRoles().get(account.getKey());
                button(menu, slot++, assigned == null ? Material.PLAYER_HEAD : RolePresentation.icon(assigned), account.getValue(),
                        List.of(assigned == null ? "Choisir un rôle pour cet humain." : roleName(assigned),
                                "Cliquez pour attribuer ou retirer un rôle."), () -> humanRole(player, editor, account.getValue()));
            }
            if (accounts.isEmpty()) menu.button(22, Material.PAPER, "Aucun autre joueur connecté",
                    List.of("Les cinq participants doivent rejoindre le lobby avant le lancement."), null);
        } else for (var pinned : preset.humanRoles().entrySet()) {
            button(menu, slot++, RolePresentation.icon(pinned.getValue()), pinned.getKey(),
                    List.of(roleName(pinned.getValue())), () -> humanRole(player, editor, pinned.getKey()));
        }
        button(menu, 31, Material.NAME_TAG, "Attribuer un rôle à un joueur", List.of("Le joueur doit rejoindre le vrai lobby."), () ->
                AdminDialogs.text(plugin, player, "Pseudo du joueur humain", "", 16, () -> current(player, menu),
                        name -> attempt(player, () -> {
                            String account = ConnectedPreset.accountName(name);
                            if (account.equalsIgnoreCase(player.getName())) throw new IllegalArgumentException("Utilisez « Votre rôle » pour choisir votre rôle.");
                            humanRole(player, editor, account);
                        }, () -> humanRoles(player, editor)), () -> humanRoles(player, editor)));
        menu.open(player);
    }

    private void humanRole(Player player, Editor editor, String account) {
        selectRole(player, editor, "Rôle de " + account, () -> humanRoles(player, editor), role -> {
            var roles = new LinkedHashMap<>(editor.draft.humanRoles());
            String key = account.toLowerCase(Locale.ROOT);
            if (role == null) roles.remove(key); else roles.put(key, role);
            editor.draft = editor.draft.withHumanRoles(roles);
            humanRoles(player, editor);
        });
    }

    private RoleRegistry registry(Editor editor) {
        var rules = runtime.rules();
        return editor.littleGirlHumanRecipe ? RoleRegistry.forLittleGirlHumanRecipe()
                : new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants());
    }

    private List<String> validationErrors(Editor editor) {
        return editor.littleGirlHumanRecipe
                ? editor.draft.littleGirlHumanRecipeErrors(runtime.minimumPlayers())
                : editor.draft.validationErrors(runtime.rules());
    }

    private void behaviors(Player player, Editor editor) {
        GuiMenu menu = view(player, "Comportement des bots", () -> edit(player, editor));
        Material[] icons = {Material.ENDER_PEARL, Material.COMPASS, Material.SPYGLASS, Material.WRITABLE_BOOK};
        for (BotBehavior policy : BotBehavior.values()) {
            String description = switch (policy) {
                case RANDOM -> "Varie les décisions parmi les actions et cibles légales.";
                case STANDARD -> "Suit les priorités de son rôle.";
                case STRATEGIC -> "Mémorise les scrutins publics et adapte ses choix à son rôle et à son tempérament.";
                case SCRIPTED -> "Suit une stratégie déterministe.";
            };
            button(menu, 10 + 2 * policy.ordinal(), icons[policy.ordinal()], behaviorName(policy),
                    policy == editor.draft.behavior() ? List.of(description, "✓ Sélectionné") : List.of(description), () -> {
                        editor.draft = editor.draft.withBehavior(policy);
                        behaviors(player, editor);
                    });
        }
        menu.open(player);
    }

    private void supervise(Player player) {
        GuiMenu menu = view(player, "NOCTURNE | Contrôle des bots", () -> open(player));
        supervisors.put(player.getUniqueId(), menu);
        fillSupervisor(player, menu);
        menu.open(player);
    }

    private void fillSupervisor(Player player, GuiMenu menu) {
        for (int index = 0; index < 45; index++) menu.clear(index);
        for (int slot : new int[]{47, 49, 51}) menu.clear(slot);
        MatchView match = runtime.view(player);
        if (match == null) {
            menu.button(22, Material.PAPER, "Aucune partie de test en cours", List.of(), null);
            return;
        }
        int slot = 0;
        for (var bot : match.bots()) {
            List<String> lore = new ArrayList<>();
            lore.add(state(bot));
            if (bot.role() != null) lore.add(roleName(bot.role()));
            lore.add(bot.automatic() ? "Automatique" : "Manuel");
            if (!bot.actions().isEmpty()) lore.add("Actions : " + bot.actions().size());
            if (bot.lastAction() != null && !bot.lastAction().isBlank()) lore.add(bot.lastAction());
            button(menu, slot++, bot.connected() ? Material.PLAYER_HEAD : Material.SKELETON_SKULL, bot.account(), lore,
                    () -> control(player, match.id(), bot.account()));
        }
        var timing = new ArrayList<>(List.of(match.preset(), "Nuit " + match.night()));
        if (match.seconds() >= 0) timing.add(match.seconds() + " s");
        menu.button(27, Material.CLOCK, match.phase(), timing, null);
        if (!match.waiting().isEmpty()) {
            button(menu, 29, Material.PAPER, "Préparation du vrai lobby",
                    List.of(match.waiting().size() + " éléments en attente", "Cliquer pour voir les détails"),
                    () -> waiting(player, match.id(), 0));
        }
        button(menu, 31, Material.WRITABLE_BOOK, "Événements", match.events().reversed().stream().limit(3).toList(),
                () -> events(player, match.id(), 0));
        boolean paused = match.littleGirlHumanRecipe() ? match.gamePaused() : match.automationPaused();
        String pauseAction = match.littleGirlHumanRecipe()
                ? paused ? "Reprendre la partie" : "Mettre la partie en pause"
                : paused ? "Reprendre l’automatisation" : "Suspendre l’automatisation";
        String pauseHint = match.littleGirlHumanRecipe()
                ? "Le temps et les actions de la partie sont suspendus."
                : "Les délais de la partie continuent.";
        button(menu, 47, paused ? Material.LIME_DYE : Material.CLOCK, pauseAction,
                List.of(pauseHint), () ->
                        attempt(player, () -> { runtime.pause(player, match.id(), !paused); fillSupervisor(player, menu); }, () -> supervise(player)));
        button(menu, 51, Material.REDSTONE_BLOCK, "Arrêter la partie de test", List.of(), () ->
                confirm(player, "Arrêter cette partie de test ?", () -> supervise(player), () ->
                        attempt(player, () -> { runtime.stop(player, match.id()); supervise(player); }, () -> supervise(player))));
    }

    private void control(Player player, UUID id, String name) {
        attempt(player, () -> {
            MatchView match = match(player, id);
            BotView bot = bot(match, name);
            GuiMenu menu = view(player, "Contrôle · " + name, () -> supervise(player));
            var identity = bot.role() == null ? List.of(state(bot)) : List.of(state(bot), roleName(bot.role()));
            menu.button(4, Material.PLAYER_HEAD, bot.account(), identity, null);
            button(menu, 29, Material.LEVER, bot.automatic() ? "Passer en manuel" : "Passer en automatique",
                    List.of("Les délais et les possibilités de jeu restent les mêmes."), () ->
                            attempt(player, () -> {
                                runtime.automatic(player, id, name, !bot.automatic());
                                control(player, id, name);
                            }, () -> supervise(player)));
            int slot = 9;
            for (ActionType action : bot.actions().stream().sorted().toList()) {
                if (action.targetCount() == 0) {
                    String detail = action == ActionType.DEFY_RAVEN
                            ? "Échanger son bulletin contre l’annulation de la marque."
                            : "Sauver la victime de la meute.";
                    button(menu, slot++, PlayerMenu.icon(action), PlayerMenu.label(action), List.of(detail), () ->
                            confirmAction(player, match, name, action, List.of(), () -> control(player, id, name)));
                } else {
                    button(menu, slot++, PlayerMenu.icon(action), PlayerMenu.label(action), List.of("Sélectionner une cible légale."), () ->
                            targets(player, match, name, action, List.of()));
                }
            }
            if (!bot.actions().isEmpty()) button(menu, 33, Material.GRAY_DYE, "Passer son tour", List.of(), () ->
                    confirmAction(player, match, name, null, List.of(), () -> control(player, id, name)));
            button(menu, 49, Material.COMPASS, "Actualiser", List.of(), () -> control(player, id, name));
            menu.open(player);
        }, () -> supervise(player));
    }

    private void targets(Player player, MatchView match, String bot, ActionType action, List<Target> selected) {
        attempt(player, () -> {
            GuiMenu menu = view(player, PlayerMenu.label(action), () -> control(player, match.id(), bot));
            int slot = 0;
            for (Target target : runtime.targets(player, match.id(), bot, action, match.token())) {
                if (selected.contains(target)) continue;
                button(menu, slot++, Material.PLAYER_HEAD, target.name(),
                        List.of(selected.isEmpty() ? "Choisir cette cible." : "Choisir le second Amoureux."), () -> {
                            List<Target> choices = new ArrayList<>(selected);
                            choices.add(target);
                            if (action == ActionType.CUPID && choices.size() == 1) targets(player, match, bot, action, List.copyOf(choices));
                            else confirmAction(player, match, bot, action, choices, () -> control(player, match.id(), bot));
                        });
            }
            if (slot == 0) menu.button(22, Material.PAPER, "Aucune cible légale", List.of(), null);
            menu.open(player);
        }, () -> control(player, match.id(), bot));
    }

    private void confirmAction(Player player, MatchView match, String bot, ActionType action, List<Target> targets, Runnable back) {
        String label = action == null ? "Passer son tour" : PlayerMenu.label(action);
        GuiMenu menu = view(player, "Confirmer · " + label, back);
        button(menu, 20, Material.LIME_DYE, label, targets.stream().map(Target::name).toList(), () ->
                attempt(player, () -> {
                    runtime.force(player, match.id(), bot, action, targets.stream().map(Target::id).toList(), match.token());
                    messages.send(player, Component.text("Décision envoyée au client du bot.", NamedTextColor.GOLD));
                    control(player, match.id(), bot);
                }, back));
        button(menu, 24, Material.RED_DYE, "Annuler", List.of(), back);
        menu.open(player);
    }

    private void events(Player player, UUID matchId, int page) {
        attempt(player, () -> {
            GuiMenu menu = view(player, "Événements de la partie", () -> supervise(player));
            page(menu, match(player, matchId).events().reversed(), page, next -> events(player, matchId, next),
                    (line, slot) -> menu.button(slot, Material.PAPER, "Événement " + (page * PAGE_SIZE + slot + 1), List.of(line), null));
            menu.open(player);
        }, () -> supervise(player));
    }

    private MatchView match(Player player, UUID id) {
        MatchView current = runtime.view(player);
        if (current == null || !current.id().equals(id)) throw new IllegalStateException("Cette partie de test est terminée.");
        return current;
    }

    private void waiting(Player player, UUID matchId, int page) {
        attempt(player, () -> {
            GuiMenu menu = view(player, "Préparation du lobby", () -> supervise(player));
            List<String> pending = match(player, matchId).waiting();
            if (pending.isEmpty()) menu.button(22, Material.LIME_DYE, "Aucun élément en attente", List.of(), null);
            page(menu, pending, page, next -> waiting(player, matchId, next),
                    (line, slot) -> button(menu, slot, Material.PAPER, "Élément en attente", List.of(line),
                            () -> messages.send(player, Component.text(line, NamedTextColor.GRAY))));
            menu.open(player);
        }, () -> supervise(player));
    }

    private static BotView bot(MatchView match, String name) {
        return match.bots().stream().filter(bot -> bot.account().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Ce bot n’est plus géré."));
    }

    private GuiMenu view(Player player, String title, Runnable back) {
        GuiMenu menu = new GuiMenu(54, title, () -> permitted(player));
        views.put(player.getUniqueId(), menu);
        if (back != null) button(menu, 45, Material.ARROW, "Retour", List.of(), back);
        button(menu, 53, Material.BARRIER, "Fermer", List.of(), player::closeInventory);
        return menu;
    }

    private boolean current(Player player, GuiMenu menu) {
        return permitted(player) && views.get(player.getUniqueId()) == menu;
    }

    private boolean permitted(Player player) {
        if (player.hasPermission(PERMISSION)) return true;
        messages.send(player, "admin.denied");
        return false;
    }

    private void confirm(Player player, String title, Runnable back, Runnable confirm) {
        GuiMenu menu = view(player, title, back);
        button(menu, 20, Material.LIME_DYE, "Confirmer", List.of(title), confirm);
        button(menu, 24, Material.RED_DYE, "Annuler", List.of(), back);
        menu.open(player);
    }

    private static void button(GuiMenu menu, int slot, Material icon, String name, List<String> lore, Runnable click) {
        menu.button(slot, icon, name, lore, event -> click.run());
    }

    private static <T> void page(GuiMenu menu, List<T> entries, int page, IntConsumer change, ObjIntConsumer<T> draw) {
        int start = page * PAGE_SIZE;
        for (int index = start; index < Math.min(entries.size(), start + PAGE_SIZE); index++) draw.accept(entries.get(index), index - start);
        if (page > 0) button(menu, 48, Material.ARROW, "Page précédente", List.of(), () -> change.accept(page - 1));
        if (start + PAGE_SIZE < entries.size()) button(menu, 50, Material.ARROW, "Page suivante", List.of(), () -> change.accept(page + 1));
    }

    private void attempt(Player player, Runnable task, Runnable fallback) {
        try { task.run(); }
        catch (IllegalArgumentException | IllegalStateException error) {
            messages.send(player, Component.text(error.getMessage(), NamedTextColor.RED));
            fallback.run();
        }
    }

    private static String state(BotView bot) {
        if (!bot.connected()) return "Déconnecté";
        if (bot.role() != null) return bot.alive() ? "Vivant" : "Éliminé";
        return bot.ready() ? "Prêt" : "En préparation";
    }

    private String roleName(RoleId role) { return role == null ? "Aléatoire" : messages.roleName(role); }
    private static String summary(ConnectedPreset preset) { return preset.humans() + " humains · " + preset.bots().size() + " bots"; }
    private static String slotName(int index, BotSlot bot) { return bot.account().isBlank() ? "Bot " + (index + 1) + " · compte automatique" : bot.account(); }
    private static String behaviorName(BotBehavior behavior) {
        return switch (behavior) {
            case RANDOM -> "Aléatoire"; case STANDARD -> "Standard"; case STRATEGIC -> "Stratégique"; case SCRIPTED -> "Scénarisé";
        };
    }

    private void refreshViews() {
        var iterator = supervisors.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            GuiMenu menu = entry.getValue();
            if (player == null || player.getOpenInventory().getTopInventory() != menu.getInventory()) iterator.remove();
            else if (player.hasPermission(PERMISSION)) fillSupervisor(player, menu);
        }
        for (var entry : views.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && !player.hasPermission(PERMISSION) &&
                    player.getOpenInventory().getTopInventory() == entry.getValue().getInventory()) player.closeInventory();
        }
    }

    public void quit(Player player) {
        views.remove(player.getUniqueId());
        supervisors.remove(player.getUniqueId());
    }

    @Override public void close() {
        refresh.cancel();
        for (var entry : views.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && player.getOpenInventory().getTopInventory() == entry.getValue().getInventory()) player.closeInventory();
        }
        views.clear();
        supervisors.clear();
    }
}
