package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.vote.VoteManager;
import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.game.village.VillageProfession;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.persistence.StatsService.Distinction;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.world.ArenaManager.Landmark;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.HashMap;
import java.util.Set;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Player interactions never require a command. Every action reaches the rules validator. */
public final class PlayerMenu {
    private static final int CLUES_PER_PAGE = 18;
    /** Presentation port shared by a real party and a human in an isolated simulation. */
    public interface Context {
        GameSession session();
        String phaseName();
        MessageService messages();
        ConfigService config();
        boolean current(GameSession game, ActionToken token);
        boolean lobby();
        boolean packLoaded(Player player);
        boolean submit(Player player, ActionType action, List<UUID> targets, ActionToken token);
        default boolean submitBuilding(Player player, ActionType action, VillageBuilding building,
                                       UUID applicant, ActionToken token) {
            boolean accepted = session().submitBuilding(player.getUniqueId(), action, building, applicant, token);
            flush();
            return accepted;
        }
        default boolean chooseRole(Player player, RoleId role, ActionToken token) {
            boolean accepted = session().chooseRole(player.getUniqueId(), role, token);
            flush();
            return accepted;
        }
        void flush();
        default boolean practice() { return false; }
        default boolean clientBot(Player player) { return false; }
        default JavaPlugin dialogPlugin() { return null; }
        default boolean genericHead(UUID id) { return false; }
        default StatsService stats() { return null; }
        default boolean canVisitPanorama(Player player) { return false; }
        default void visitPanorama(Player player) { }
        default boolean canExploreVillage(Player player) { return false; }
        default List<Landmark> landmarks() { return List.of(); }
        default boolean selectLandmark(Player player, Landmark landmark) { return false; }
        default void clearLandmark(Player player) { }
        default GuiMenu inventory(int size, String title) { return new GuiMenu(size, title); }
        default void pass(Player player, ActionToken token) {
            session().pass(player.getUniqueId(), token);
            player.closeInventory();
            flush();
        }
    }
    private final Context controller;
    private final Map<UUID, UUID> actionDialogs = new HashMap<>();
    public PlayerMenu(Context controller) { this.controller = controller; }
    public void open(Player player) {
        closeActionDialog(player);
        GameSession game = controller.session();
        Participant participant = game.participants().get(player.getUniqueId());
        var menu = controller.inventory(27, "Journal").botView("journal");
        if (game.phase() == GamePhase.LOBBY || game.phase() == GamePhase.IDLE) {
            lobbyJournal(player, game, participant, menu);
        } else {
            gameJournal(player, game, participant, menu);
        }
        menu.button(21, Material.BOOK, "Aide", List.of(), e -> rules(player));
        if (!controller.practice()) menu.button(23, Material.COMPARATOR, "Préférences", List.of(), e -> preferences(player));
        if (controller.stats() != null) menu.button(26, Material.ENCHANTED_BOOK, "Archives", List.of(), e -> dossier(player));
        menu.open(player);
    }

    private void lobbyJournal(Player player, GameSession game, Participant participant, GuiMenu menu) {
        menu.button(10, Material.PLAYER_HEAD, "Le village", List.of(), e -> participants(player));
        if (participant == null) {
            menu.button(13, Material.CLOCK, "Préparation", List.of(), null);
        } else {
            boolean ready = participant.ready();
            menu.button(13, accent(GuiMenu.item(ready ? Material.LIME_DYE : Material.EMERALD,
                    ready ? "Prêt" : "Je suis prêt", ready ? List.of("Revenir en préparation.") : List.of())), e -> {
                if (controller.session() != game || !controller.lobby()) return;
                if (game.ready(player.getUniqueId(), !participant.ready())) {
                    controller.messages().send(player, participant.ready() ? "lobby.ready" : "lobby.unready");
                }
                open(player);
            }).botControl("ready", 13);
        }
        if (controller.canExploreVillage(player)) planButton(player, menu, 16);
    }

    private void gameJournal(Player player, GameSession game, Participant participant, GuiMenu menu) {
        UUID id = player.getUniqueId();
        var available = game.availableActions(id);
        boolean hasLivingRole = participant != null && participant.alive() && participant.role() != null;
        if (showingResults(game)) {
            menu.button(13, accent(GuiMenu.item(Material.WRITTEN_BOOK, "Bilan", List.of())), e -> results(player));
        } else if (game.pendingRoleChoice(id)) {
            ActionToken token = game.token();
            menu.button(13, accent(GuiMenu.item(Material.BOOK, "Choisir une carte", roleChoiceLore(game, id))),
                    e -> roleChoices(player, game, token)).botControl("actions", 13);
        } else if (!available.isEmpty()) {
            journalAction(player, game, menu, available);
        } else if (!game.variantChoices(id).isEmpty()) {
            menu.button(13, Material.AMETHYST_SHARD, "Votre action", List.of("Variantes Nocturne"),
                    e -> actions(player)).botControl("actions", 13);
        } else if (!hasLivingRole) {
            menu.button(13, Material.WRITABLE_BOOK, "Chronique", List.of(), e -> publicChronicle(player, game, 0, ChronicleFilter.ALL));
        } else if (game.phase() == GamePhase.DAY_DEFENSE) {
            menu.button(13, Material.BELL, "Plaidoiries", List.of(game.canPlead(id)
                    ? "Vous avez la parole." : "Les finalistes ont la parole."), null);
        } else {
            menu.button(13, Material.CLOCK, "Aucune action", statusLore(game, id, controller.phaseName()), null);
        }
        menu.button(10, Material.PLAYER_HEAD, "Le village", List.of(), e -> participants(player));
        if (controller.canVisitPanorama(player)) {
            menu.button(16, Material.SPYGLASS, "Panorama", List.of(), e -> controller.visitPanorama(player));
        } else if (hasLivingRole || !available.isEmpty() || game.phase() == GamePhase.GAME_END) {
            menu.button(16, Material.WRITABLE_BOOK, "Chronique", List.of(), e -> publicChronicle(player, game, 0, ChronicleFilter.ALL));
        }
        if (controller.canExploreVillage(player)) planButton(player, menu, 25);
        if (hasLivingRole) menu.button(18, roleItem(player, participant, List.of(), "Mon rôle"), e -> ownRole(player, game));
        if (game.villageEnabled()) {
            menu.button(20, Material.OAK_DOOR, "Métiers et logements", List.of(), e -> villageHousing(player, game));
        }
        if (game.rules().nocturneVariants()) {
            List<String> lore = new ArrayList<>();
            lore.add("Garde Champêtre : " + game.townCrier().map(game::name).orElse("à nommer par le Capitaine"));
            game.activeNocturneEvent().ifPresent(value -> { lore.add(value.title()); lore.add(value.description()); });
            menu.button(22, Material.BELL, "Variantes Nocturne", lore, e -> actions(player));
        }
    }

    private void villageHousing(Player player, GameSession game) {
        if (controller.session() != game || !game.villageEnabled()) return;
        var menu = controller.inventory(27, "Métiers et logements").phaseBound();
        int slot = 0;
        for (var snapshot : game.villageBuildings()) {
            VillageBuilding building = snapshot.building();
            var lore = new ArrayList<String>();
            lore.add(building.profession().displayName());
            lore.add(snapshot.destroyed() ? "Détruit" : snapshot.occupant().map(game::name).orElse("Logement vacant"));
            menu.button(slot++, snapshot.destroyed() ? Material.COAL : Material.OAK_DOOR,
                    building.displayName(), lore, null);
        }
        String profession = game.villageProfession(player.getUniqueId()).map(VillageProfession::displayName).orElse("Vagabond");
        menu.button(22, Material.NAME_TAG, "Votre métier · " + profession, List.of("Le métier est public ; votre carte reste secrète."), null);
        game.pendingHousingOffer(player.getUniqueId()).ifPresent(offer ->
                menu.button(24, Material.WRITABLE_BOOK, "Un logement vous est proposé",
                        List.of(offer.building().displayName(), "Consultez vos actions pour répondre."), e -> actions(player)));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void journalAction(Player player, GameSession game, GuiMenu menu, Set<ActionType> available) {
        ActionToken token = game.token();
        ActionType single = controller.clientBot(player) ? null : singleAction(available);
        ItemStack primary = single == null
                ? GuiMenu.item(Material.ENDER_EYE, "Votre action", List.of())
                : actionItem(player, game, single, isBallot(single) ? List.of(ballotLabel(game, player.getUniqueId()))
                        : actionLore(game, single));
        menu.button(13, accent(primary), e -> {
            if (!controller.current(game, token)) return;
            if (single == null) actions(player);
            else openAction(player, game, token, single);
        }).botControl("actions", 13);
    }

    static ActionType singleAction(Set<ActionType> available) {
        return available.size() == 1 ? available.iterator().next() : null;
    }

    private void ownRole(Player player, GameSession game) {
        if (controller.session() != game) return;
        UUID id = player.getUniqueId();
        Participant participant = game.participants().get(id);
        if (participant == null || !participant.alive() || participant.role() == null) return;
        var menu = controller.inventory(27, "Mon rôle");
        var lore = roleLore(game, participant, controller.messages().roleDescription(participant.role()));
        RoleId power = participant.powerRole();
        if (power != null && power != participant.role()) {
            lore.add("Pouvoir emprunté : " + controller.messages().roleName(power));
            lore.add(controller.messages().roleDescription(power));
        }
        menu.button(13, roleItem(player, participant, lore, controller.messages().roleName(participant.role())), null);
        int noteCount = game.nightClues(id).size();
        if (noteCount > 0) menu.button(16, Material.WRITTEN_BOOK, "Carnet nocturne",
                List.of(noteCount == 1 ? "1 note privée" : noteCount + " notes privées"), e -> openClues(player, game, 0));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void preferences(Player player) {
        String prefix = "personal." + player.getUniqueId() + ".";
        String sounds = prefix + "sounds";
        String volume = prefix + "soundtrack-volume";
        String motion = prefix + "reduced-motion";
        boolean enabled = controller.config().bool(sounds, true);
        boolean reduced = controller.config().bool(motion, false);
        int level = Math.clamp(controller.config().integer(volume, 100), 0, 100);
        var menu = controller.inventory(27, "Préférences");
        menu.button(10, Material.NOTE_BLOCK, enabled ? "Sons actifs" : "Sons coupés", List.of(),
                e -> changePreference(player, sounds, !enabled));
        int nextVolume = level > 70 ? 70 : level > 40 ? 40 : level > 0 ? 0 : 100;
        menu.button(13, Material.JUKEBOX, "Bande-son · " + level + " %", List.of(),
                e -> changePreference(player, volume, nextVolume));
        menu.button(16, Material.FEATHER, reduced ? "Mouvement réduit" : "Mouvement normal", List.of(),
                e -> changePreference(player, motion, !reduced));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void changePreference(Player player, String key, Object value) {
        controller.config().set(key, value);
        controller.config().saveConfig();
        preferences(player);
    }

    private void planButton(Player player, GuiMenu menu, int slot) {
        boolean imported = controller.landmarks().contains(Landmark.MILL);
        var plan = GuiMenu.item(Material.MAP, imported ? "Plan du village" : "Plan du Val", List.of());
        String model = controller.landmarks().contains(Landmark.RAMPART) ? "fort_map" : "val_map";
        menu.button(slot, imported ? plan : illustratedItem(player, plan, model), e -> villageMap(player));
    }

    private void villageMap(Player player) {
        if (!controller.canExploreVillage(player)) return;
        var menu = controller.inventory(27, controller.landmarks().contains(Landmark.MILL) ? "Plan du village" : "Plan du Val");
        boolean lobby = controller.lobby();
        int slot = 9;
        for (var landmark : controller.landmarks()) {
            Material item = switch (landmark) {
                case SQUARE -> Material.LODESTONE;
                case CATHEDRAL -> Material.BELL;
                case MANOR -> Material.BOOKSHELF;
                case CRYPT -> Material.SOUL_LANTERN;
                case BRIDGE -> Material.DARK_OAK_FENCE;
                case PINES -> Material.SPRUCE_SAPLING;
                case RAMPART -> Material.DEEPSLATE_BRICKS;
                case MILL -> Material.WHEAT;
                case COUNCIL -> Material.SPRUCE_STAIRS;
                case STANDS -> Material.OAK_SLAB;
                case HEDGES -> Material.OAK_LEAVES;
                case MARKET -> Material.BARREL;
                case DAWN -> Material.SUNFLOWER;
                case VIGIL -> Material.LANTERN;
            };
            menu.button(slot++, item, landmark.title, List.of(lobby ? "Visiter ce lieu" : "Afficher la direction et la distance"), e -> {
                if (controller.selectLandmark(player, landmark)) player.closeInventory();
            });
        }
        if (!lobby) menu.button(22, Material.COMPASS, "Effacer le repère", List.of(), e -> {
            controller.clearLandmark(player);
            player.closeInventory();
        });
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void dossier(Player player) {
        StatsService stats = controller.stats();
        if (stats == null) return;
        UUID id = player.getUniqueId();
        var me = stats.personal(id, player.getName());
        var menu = controller.inventory(36, "Archives");
        menu.button(1, Material.ENCHANTED_BOOK, "Parties terminées", List.of(
                "Parties · " + me.played(), "Victoires · " + me.wins(), "Bulletins · " + me.votes()), null);
        award(player, menu, 3, Material.COPPER_INGOT, Distinction.COPPER, me);
        award(player, menu, 4, Material.LANTERN, Distinction.VILLAGE, me);
        award(player, menu, 5, Material.AMETHYST_SHARD, Distinction.WOLVES, me);
        award(player, menu, 6, Material.ENDER_EYE, Distinction.DESTINY, me);
        menu.button(7, Material.SPYGLASS, "Statistiques par rôle",
                List.of("Consultez vos parties terminées et vos victoires."), e -> roleStats(player, stats));
        var history = stats.recentGames(id);
        for (int i = 0; i < history.size(); i++) {
            var entry = history.get(i);
            String date = java.time.LocalDate.ofInstant(entry.finishedAt(), java.time.ZoneOffset.UTC).toString();
            var lore = new ArrayList<>(List.of(
                    date + " UTC", GameController.outcomeName(entry.outcome().name()),
                    entry.won() ? "Vous avez gagné." : "Partie terminée.", entry.nights() + " nuit(s)"));
            if (entry.match() != null) lore.add("Ouvrir la chronique.");
            menu.button(9 + i, RolePresentation.icon(entry.role()), controller.messages().roleName(entry.role()), lore,
                    entry.match() == null ? null : e -> replayChronicle(player, entry.match(), 0, ChronicleFilter.ALL));
        }
        if (history.isEmpty()) menu.button(13, Material.PAPER, "Aucune partie récente", List.of(), null);
        menu.button(27, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void roleStats(Player player, StatsService stats) {
        roleStats(player, stats, 0);
    }

    private void roleStats(Player player, StatsService stats, int page) {
        var totals = stats.roleStats(player.getUniqueId());
        var roles = statRoleIds(controller.session().rules().ruleProfile());
        int pageSize = 15;
        int pageCount = Math.max(1, (roles.size() + pageSize - 1) / pageSize);
        int currentPage = Math.clamp(page, 0, pageCount - 1);
        var menu = controller.inventory(pageCount > 1 ? 54 : 36, "Vos statistiques par rôle");
        int first = currentPage * pageSize;
        int end = Math.min(first + pageSize, roles.size());
        for (int index = first; index < end; index++) {
            RoleId role = roles.get(index);
            int pageIndex = index - first;
            var result = totals.getOrDefault(role, new StatsService.RoleStats(0, 0));
            var icon = GuiMenu.item(RolePresentation.icon(role), controller.messages().roleName(role),
                    List.of("Parties terminées · " + result.played(), "Victoires · " + result.wins()));
            menu.button(10 + pageIndex / 5 * 9 + pageIndex % 5,
                    illustratedItem(player, icon, role.name().toLowerCase(java.util.Locale.ROOT)), null);
        }
        if (pageCount == 1) {
            menu.button(27, Material.ARROW, "Archives", List.of(), e -> dossier(player));
        } else {
            menu.button(49, Material.ARROW, "Archives", List.of(), e -> dossier(player));
            if (currentPage > 0) menu.button(45, Material.ARROW, "Page précédente", List.of(),
                    e -> roleStats(player, stats, currentPage - 1));
            if (currentPage + 1 < pageCount) menu.button(53, Material.ARROW, "Page suivante", List.of(),
                    e -> roleStats(player, stats, currentPage + 1));
        }
        menu.open(player);
    }

    private void award(Player player, GuiMenu menu, int slot, Material icon, Distinction distinction, StatsService.PlayerStats stats) {
        String configKey = "personal." + player.getUniqueId() + ".distinction";
        boolean equipped = controller.config().config().getString(configKey, "").equals(distinction.name());
        boolean unlocked = distinction.unlocked(stats);
        String hint = unlocked ? (equipped ? "Titre affiché · cliquer pour retirer" : "Cliquer pour afficher dans le chat du village")
                : distinction.progress(stats) + " / " + distinction.threshold + " " + distinction.requirement;
        menu.button(slot, unlocked ? icon : Material.GRAY_DYE, distinction.title, List.of(hint), unlocked ? click -> {
            controller.config().set(configKey, equipped ? null : distinction.name());
            controller.config().saveConfig();
            dossier(player);
        } : null);
    }
    enum ChronicleFilter {
        ALL("Tous les événements", Material.BOOK),
        DEATHS("Décès annoncés", Material.SOUL_LANTERN),
        COUNCIL("Conseil et scrutins", Material.BELL);

        final String label;
        final Material icon;

        ChronicleFilter(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }

        boolean includes(GameSession.ChronicleEntry entry) {
            return switch (this) {
                case ALL -> true;
                case DEATHS -> entry.key().equals("death.announced");
                case COUNCIL -> !entry.isEnding() && !entry.key().equals("death.announced")
                        && !entry.key().equals("events.individual");
            };
        }
    }
    private void publicChronicle(Player player, GameSession game, int page, ChronicleFilter filter) {
        if (controller.session() != game) return;
        chroniclePage(player, "Chronique", game.chronicle(), page, filter, "Plus récent", "Plus ancien",
                "La chronique commence", (next, selection) -> publicChronicle(player, game, next, selection),
                "Retour", () -> { if (showingResults(game)) results(player); else open(player); }, null);
    }

    private void replayChronicle(Player player, UUID match, int page, ChronicleFilter filter) {
        StatsService stats = controller.stats();
        if (stats == null) return;
        var history = stats.replay(player.getUniqueId(), match);
        chroniclePage(player, "Chronique archivée", history, page, filter, "Page précédente", "Page suivante",
                "Cette chronique a expiré.", (next, selection) -> replayChronicle(player, match, next, selection),
                "Archives", () -> dossier(player),
                () -> openChronicleReplay(player, match, page, filter));
    }

    private void openChronicleReplay(Player player, UUID match, int page, ChronicleFilter filter) {
        var stats = controller.stats();
        if (stats == null) return;
        var history = stats.replay(player.getUniqueId(), match);
        var game = controller.session();
        var token = game.token();
        if (history.isEmpty()) {
            replayChronicle(player, match, page, filter);
            return;
        }
        ChronicleReplay.open(controller, player, history, () -> controller.current(game, token),
                () -> replayChronicle(player, match, page, filter));
    }

    private void chroniclePage(Player player, String title, List<GameSession.ChronicleEntry> history, int page,
                               ChronicleFilter filter, String previous, String next, String empty,
                               java.util.function.BiConsumer<Integer, ChronicleFilter> turnPage,
                               String backLabel, Runnable back, Runnable replay) {
        var menu = controller.inventory(27, title);
        var entries = history.stream().filter(filter::includes).toList();
        int currentPage = Math.clamp(page, 0, Math.max(0, (entries.size() - 1) / CLUES_PER_PAGE));
        int first = currentPage * CLUES_PER_PAGE;
        int end = Math.min(first + CLUES_PER_PAGE, entries.size());
        for (int index = first; index < end; index++) {
            var entry = entries.get(index);
            var icon = switch (entry.key()) {
                case "death.announced" -> Material.SOUL_LANTERN;
                case "events.mayor" -> Material.BELL;
                case "events.raven" -> Material.FEATHER;
                case "end.village", "end.wolves", "end.white-wolf", "end.lovers", "end.draw" -> Material.FIREWORK_STAR;
                default -> Material.PAPER;
            };
            var text = controller.messages().text(entry.key(), entry.values());
            var plain = PlainTextComponentSerializer.plainText().serialize(text);
            String heading = switch (entry.key()) {
                case "death.announced" -> "Décès";
                case "events.raven" -> "Présage";
                case "events.mayor" -> "Capitaine";
                case "events.tribunal-open", "events.tribunal-finalists" -> "Tribunal";
                case "chronicle.vote-result" -> "Scrutin";
                case "end.village", "end.wolves", "end.white-wolf", "end.lovers", "end.draw" -> "Résultat final";
                default -> "Annonce";
            };
            menu.button(index - first, icon, heading + " · cycle " + entry.night(), List.of(plain), null);
        }
        if (entries.isEmpty()) menu.button(13, Material.PAPER, history.isEmpty() ? empty : "Aucune entrée dans ce filtre", List.of(), null);
        if (currentPage > 0) menu.button(21, Material.ARROW, previous, List.of(), e -> turnPage.accept(currentPage - 1, filter));
        if (end < entries.size()) menu.button(23, Material.ARROW, next, List.of(), e -> turnPage.accept(currentPage + 1, filter));
        ChronicleFilter nextFilter = switch (filter) {
            case ALL -> ChronicleFilter.DEATHS;
            case DEATHS -> ChronicleFilter.COUNCIL;
            case COUNCIL -> ChronicleFilter.ALL;
        };
        menu.button(22, filter.icon, filter.label, List.of("Afficher " + nextFilter.label.toLowerCase(java.util.Locale.ROOT)),
                e -> turnPage.accept(0, nextFilter));
        if (replay != null && !history.isEmpty()) {
            menu.button(24, Material.SPYGLASS, "Revoir les annonces",
                    List.of("Mise en scène des événements publics archivés."), e -> replay.run());
        }
        menu.button(18, Material.ARROW, backLabel, List.of(), e -> back.run());
        menu.open(player);
    }

    private void openClues(Player player, GameSession game, int page) {
        if (controller.session() != game) return;
        var clues = game.nightClues(player.getUniqueId());
        var menu = controller.inventory(27, "Carnet nocturne").phaseBound();
        int first = page * CLUES_PER_PAGE;
        int end = Math.min(clues.size(), first + CLUES_PER_PAGE);
        for (int index = first; index < end; index++) {
            var clue = clues.get(index);
            var event = clue.event();
            var values = new LinkedHashMap<>(event.values());
            if (values.containsKey("role")) {
                values.put("role", controller.messages().roleName(RoleId.valueOf(values.get("role"))));
            }
            var marker = clueIcon(event.key());
            var message = controller.messages().text("events." + event.key(), values);
            var plain = PlainTextComponentSerializer.plainText().serialize(message);
            menu.button(index - first, marker, "Nuit " + clue.night(), List.of(plain), null);
        }
        if (clues.isEmpty()) {
            menu.button(13, Material.PAPER, "Aucune note", List.of("Vos indices privés apparaîtront ici pendant cette partie."), null);
        }
        if (page > 0) menu.button(21, Material.ARROW, "Notes plus récentes", List.of(), e -> openClues(player, game, page - 1));
        if (end < clues.size()) menu.button(23, Material.ARROW, "Notes plus anciennes", List.of(), e -> openClues(player, game, page + 1));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    static Material clueIcon(String event) {
        return switch (event) {
            case "inspect" -> Material.ENDER_EYE;
            case "lovers" -> Material.PINK_DYE;
            case "guard-intercepted" -> Material.SHIELD;
            case "potion-life", "witch-warded" -> Material.HONEY_BOTTLE;
            case "potion-death" -> Material.POTION;
            case "raven-marked", "raven-warning" -> Material.FEATHER;
            case "fox-result" -> Material.SWEET_BERRIES;
            case "siblings" -> Material.OAK_SAPLING;
            default -> Material.PAPER;
        };
    }

    static List<String> statusLore(GameSession game, UUID viewer, String phaseName) {
        var lore = new ArrayList<String>();
        lore.add(PhaseStatus.publicPhase(game.phase()) == GamePhase.NIGHT_TRANSITION
                ? "Le village dort." : "Phase : " + phaseName);
        if (game.night() > 0) lore.add("Nuit " + game.night());
        if (PhaseStatus.playerCountdown(game, viewer)) lore.add("Temps restant : " + game.remainingSeconds() + " s");
        if (game.phase() == GamePhase.GAME_END) lore.add("Ouvrir le récapitulatif des rôles et victoires.");
        return lore;
    }

    static List<String> roleLore(GameSession game, Participant player, String description) {
        List<String> lore = new ArrayList<>();
        lore.add(description);
        lore.add(player.alive() ? "Vous êtes vivant." : "Vous êtes spectateur.");
        if (player.alive() && !game.canSpeak(player.id())) {
            lore.add("Votre carte est révélée. Vous ne pouvez plus parler dans les chats de Nocturne.");
            lore.add("Vous conservez votre vote et vos gestes.");
        }
        if (player.powerRole() == RoleId.WITCH) {
            lore.add("Potion de vie : " + (player.lifePotion() ? "disponible" : "épuisée"));
            lore.add("Potion de mort : " + (player.deathPotion() ? "disponible" : "épuisée"));
        }
        if (player.lover() != null) lore.add("Votre partenaire : " + game.name(player.lover()));
        if (player.wolfAligned()) {
            // Only the active pack is shared; neither original cards nor special wolf identities are exposed.
            var allies = game.participants().values().stream()
                    .filter(other -> !other.id().equals(player.id()) && other.wolfAligned())
                    .map(Participant::name).toList();
            if (!allies.isEmpty()) lore.add("Votre meute : " + String.join(", ", allies));
        }
        return lore;
    }

    private ItemStack roleItem(Player player, Participant participant, List<String> lore, String title) {
        var item = GuiMenu.item(RolePresentation.icon(participant.role()), title, lore);
        return illustratedItem(player, item, participant.role().name().toLowerCase(java.util.Locale.ROOT));
    }
    private ItemStack illustratedItem(Player player, ItemStack item, String model) {
        if (controller.packLoaded(player)) {
            var meta = item.getItemMeta();
            meta.setItemModel(new NamespacedKey("nocturne", model));
            item.setItemMeta(meta);
        }
        return item;
    }
    public void participants(Player player) {
        GuiMenu menu = controller.inventory(36, "Le village"); int slot = 0;
        GameSession game = controller.session();
        for (Participant participant : game.participants().values()) {
            menu.button(slot++, head(participant.id(), participant.name(),
                    participantLore(game, participant, controller.lobby(), controller.messages()::roleName)), null);
        }
        menu.button(27, Material.ARROW, "Retour", List.of(), e -> open(player));

        menu.open(player);
    }
    static String participantStatus(GameSession game, Participant participant, boolean lobby) {
        if (lobby) return participant.ready() ? "Prêt" : "En préparation";
        return game.publiclyAlive(participant.id()) ? "Vivant" : "Spectateur";
    }

    static List<String> participantLore(GameSession game, Participant participant, boolean lobby,
                                        java.util.function.Function<RoleId, String> roleName) {
        var lore = new ArrayList<>(List.of(participantStatus(game, participant, lobby),
                participant.connected() ? "Connecté" : "Emplacement réservé"));
        if (!lobby) game.revealedRole(participant.id()).ifPresent(role -> {
            lore.add("Carte révélée : " + roleName.apply(role));
            if (role == RoleId.PUPPET_MASTER && game.publiclyAlive(participant.id())) {
                lore.add("Sans parole · vote et gestes conservés");
            }
        });
        return List.copyOf(lore);
    }
    public void rules(Player player) {
        GuiMenu menu = controller.inventory(27, "Les règles de Nocturne");
        menu.button(10, Material.SUNFLOWER, "Le jour", List.of("Discutez dans le chat du village.",
                "En débat ouvert dans le Val, tapez ~ suivi d’un espace pour chuchoter à 12 blocs.",
                "Votez d'un clic gauche sur un avatar.", "Recliquez pour annuler votre choix.",
                "Le Journal propose aussi toutes les cibles."), null);
        menu.button(12, Material.ENDER_EYE, "La nuit", List.of("Ouvrez le Journal à votre tour.", "Le chat du village ferme la nuit."), null);
        menu.button(14, Material.SHIELD, "Le Capitaine", List.of("Il départage les votes à égalité.", "Il n'a pas de voix supplémentaire.", "À sa mort, il désigne son successeur."), null);
        menu.button(16, Material.SPECTRAL_ARROW, "Après la mort", List.of("Observez le village en spectateur.", "Votre chat reste réservé aux morts.", "Ne révélez aucun secret aux vivants."), null);
        menu.button(19, Material.WRITTEN_BOOK, "Almanach des rôles",
                List.of(roleHelp(controller.session().rules().ruleProfile())), e -> roles(player));
        if (controller.lobby()) menu.button(21, Material.PAPER, "Atelier du vote",
                List.of("Apprenez à poser, déplacer et retirer un bulletin."), e -> startVoteLesson(player));
        if (controller.lobby() && !controller.practice()) menu.button(23, Material.SPYGLASS, "Atelier de nuit",
                List.of("Essayez les pouvoirs de la Voyante, du Salvateur et de la Sorcière."),
                e -> new NightWorkshop(controller, () -> rules(player)).open(player));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player)); menu.open(player);
    }

    static List<RoleId> statRoleIds(RuleProfile profile) {
        // Historical Village results stay accessible when the module is switched off.
        return new RoleRegistry(profile, true).all().stream().map(role -> role.id()).toList();
    }

    static List<RoleId> almanacRoleIds(fr.marcy.nocturne.game.GameRules rules) {
        return new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants()).all().stream()
                .map(role -> role.id()).toList();
    }

    static String roleHelp(RuleProfile profile) {
        return profile == RuleProfile.CLASSIC ? "Consulter les dix rôles et leurs pouvoirs."
                : "Consulter les rôles disponibles et leurs pouvoirs.";
    }
    private void startVoteLesson(Player player) {
        if (!controller.lobby()) return;
        Map<UUID, String> names = new LinkedHashMap<>();
        names.put(new UUID(1, 1), "Lina");
        names.put(new UUID(1, 2), "Marceau");
        names.put(new UUID(1, 3), "Ysée");
        voteLesson(player, new VoteManager(List.of(player.getUniqueId()), names.keySet()), names);
    }

    private void voteLesson(Player player, VoteManager ballots, Map<UUID, String> names) {
        if (!controller.lobby()) return;
        var menu = controller.inventory(27, "Atelier du vote");
        UUID id = player.getUniqueId();
        int slot = 10;
        for (var candidate : names.entrySet()) {
            UUID target = candidate.getKey();
            boolean selected = target.equals(ballots.choice(id));
            menu.button(slot, selected ? Material.LIME_DYE : Material.PLAYER_HEAD, candidate.getValue(),
                    List.of(selected ? "Votre bulletin · recliquez pour retirer" : "Cliquer pour choisir"), e -> {
                        if (controller.lobby()) {
                            ballots.cast(id, target);
                            voteLesson(player, ballots, names);
                        }
                    });
            slot += 3;
        }
        menu.button(20, Material.GRAY_DYE, "S’abstenir", List.of("Aucun bulletin ne sera compté."), e -> {
            if (controller.lobby()) {
                ballots.abstain(id);
                voteLesson(player, ballots, names);
            }
        });
        menu.button(22, Material.BELL, "Terminer l’exercice",
                List.of("Voir le résultat de votre essai."), e -> {
                    if (!controller.lobby()) return;
                    var target = ballots.choice(id);
                    controller.messages().send(player, net.kyori.adventure.text.Component.text(target == null
                            ? "Exercice terminé. Aucun bulletin n’a été compté."
                            : "Exercice terminé. Votre bulletin compte pour " + names.get(target) + "."));
                    rules(player);
                });
        menu.button(26, Material.ARROW, "Règles", List.of(), e -> rules(player));
        menu.open(player);
    }
    private void roles(Player player) {
        roles(player, 0);
    }

    private void roles(Player player, int page) {
        var availableRoles = almanacRoleIds(controller.session().rules());
        int pageSize = availableRoles.size() <= 21 ? 21 : 45;
        int pageCount = Math.max(1, (availableRoles.size() + pageSize - 1) / pageSize);
        int currentPage = Math.clamp(page, 0, pageCount - 1);
        GuiMenu menu = controller.inventory(pageSize == 21 ? 27 : 54, "Almanach de Nocturne");
        int first = currentPage * pageSize;
        int end = Math.min(first + pageSize, availableRoles.size());
        for (int index = first; index < end; index++) {
            RoleId role = availableRoles.get(index);
            menu.button(index - first,
                    illustratedItem(player, GuiMenu.item(RolePresentation.icon(role), controller.messages().roleName(role),
                            List.of(controller.messages().roleDescription(role))),
                            role.name().toLowerCase(java.util.Locale.ROOT)), null);
        }
        if (pageSize == 21) {
            menu.button(22, Material.ARROW, "Règles", List.of(), e -> rules(player));
        } else {
            menu.button(49, Material.ARROW, "Règles", List.of(), e -> rules(player));
            if (currentPage > 0) menu.button(45, Material.ARROW, "Page précédente", List.of(),
                    e -> roles(player, currentPage - 1));
            if (currentPage + 1 < pageCount) menu.button(53, Material.ARROW, "Page suivante", List.of(),
                    e -> roles(player, currentPage + 1));
        }
        menu.open(player);
    }
    public void actions(Player player) {
        closeActionDialog(player);
        GameSession game = controller.session();
        UUID actor = player.getUniqueId();
        var available = game.availableActions(actor);
        ActionToken token = game.token();
        if (!game.variantChoices(actor).isEmpty()) {
            variantChoices(player, game, token, 0);
            return;
        }
        if (game.pendingRoleChoice(actor)) {
            roleChoices(player, game, token);
            return;
        }
        boolean worker = controller.clientBot(player);
        var menu = controller.inventory(27, worker ? "Votre tour — " + controller.phaseName() : "Votre action")
                .phaseBound().botView("actions");
        int index = 0;
        for (ActionType action : available) {
            int slot = actionSlot(index++, available.size(), worker);
            menu.button(slot, actionItem(player, game, action, actionLore(game, action)),
                    e -> openAction(player, game, token, action)).botControl(action.name(), slot);
        }
        if (available.isEmpty()) {
            if (game.phase() == GamePhase.DAY_DEFENSE) {
                var seal = GuiMenu.item(Material.BELL, "Plaidoiries", List.of(game.canPlead(actor)
                        ? "Vous avez la parole." : "Les finalistes ont la parole."));
                menu.button(13, illustratedItem(player, seal, "tribunal_seal"), null);
            } else {
                menu.button(13, Material.CLOCK, "Aucune action", List.of(), null);
            }
        } else if (!available.contains(ActionType.REPRIEVE)) {
            int pass = worker ? 22 : 26;
            menu.button(pass, Material.GRAY_DYE, available.contains(ActionType.MONKEY_INSPECT)
                            ? "Arrêter les inspections" : available.stream().anyMatch(PlayerMenu::isBallot) ? "S’abstenir" : "Passer",
                    List.of(), e -> {
                        if (controller.current(game, token)) controller.pass(player, token);
                    }).botControl("pass", pass);
        }
        contextNotice(player, game, menu, 24);
        menu.button(worker ? 26 : 18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void variantChoices(Player player, GameSession game, ActionToken token, int page) {
        if (!controller.current(game, token)) return;
        var choices = game.variantChoices(player.getUniqueId());
        int current = Math.clamp(page, 0, Math.max(0, (choices.size() - 1) / 21));
        var menu = controller.inventory(27, "Variantes Nocturne").phaseBound().botView("variant-choices");
        int start = current * 21;
        for (int i = start; i < Math.min(start + 21, choices.size()); i++) {
            var choice = choices.get(i);
            int slot = i - start;
            menu.button(slot, Material.AMETHYST_SHARD, choice.title(), choice.lore(), e -> {
                if (!controller.current(game, token)) return;
                if (!game.chooseVariant(player.getUniqueId(), choice.id(), token)) return;
                player.closeInventory();
                controller.flush();
                if (controller.current(game, token)) actions(player);
            }).botControl(choice.id(), slot);
        }
        if (current > 0) menu.button(21, Material.ARROW, "Précédent", List.of(),
                e -> variantChoices(player, game, token, current - 1)).botControl("previous", 21);
        if (start + 21 < choices.size()) menu.button(23, Material.ARROW, "Suivant", List.of(),
                e -> variantChoices(player, game, token, current + 1)).botControl("next", 23);
        if (game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.GYPSY)
            menu.button(25, Material.GRAY_DYE, "Passer cette nuit", List.of("Le groupe reste dans la pile."),
                    e -> { if (controller.current(game, token)) controller.pass(player, token); }).botControl("pass", 25);
        menu.button(26, Material.ARROW, "Journal", List.of(), e -> open(player)).botControl("back", 26);
        menu.open(player);
    }

    static int actionSlot(int index, int count, boolean worker) {
        if (worker) return 9 + index;
        if (count == 1) return 13;
        if (count == 2) return 11 + index * 4;
        return 9 + index;
    }

    private void roleChoices(Player player, GameSession game, ActionToken token) {
        UUID actor = player.getUniqueId();
        if (!controller.current(game, token) || !game.pendingRoleChoice(actor)) return;
        var choices = game.roleChoices(actor);
        var menu = controller.inventory(27, "Choisir une carte").phaseBound().botView("role-choices");
        int slot = choices.size() == 1 ? 13 : 11;
        int step = choices.size() == 2 ? 4 : 2;
        for (RoleId role : choices) {
            var item = illustratedItem(player, GuiMenu.item(RolePresentation.icon(role),
                    controller.messages().roleName(role), List.of(controller.messages().roleDescription(role))),
                    role.name().toLowerCase(java.util.Locale.ROOT));
            menu.button(slot, item, e -> confirmRoleChoice(player, game, token, role));
            slot += step;
        }
        if (!game.roleChoiceRequired(actor)) {
            boolean thief = game.participants().get(actor).role() == RoleId.THIEF;
            menu.button(26, Material.GRAY_DYE, thief ? "Conserver ma carte" : "Passer", List.of(), e -> {
                if (controller.current(game, token) && game.pendingRoleChoice(actor) && !game.roleChoiceRequired(actor)) {
                    controller.pass(player, token);
                }
            });
        }
        menu.button(18, Material.ARROW, "Retour", roleChoiceLore(game, actor), e -> open(player));
        menu.open(player);
    }

    static List<String> roleChoiceLore(GameSession game, UUID actor) {
        return game.roleChoiceRequired(actor)
                ? List.of("Les deux cartes sont des Loups.", "Vous devez prendre l’une de ces cartes.")
                : List.of("Consultez les cartes proposées.", "Vous pouvez aussi passer.");
    }

    static boolean roleChoiceAvailable(GameSession game, UUID actor, RoleId role, ActionToken token) {
        return game.token().equals(token) && game.pendingRoleChoice(actor) && game.roleChoices(actor).contains(role);
    }

    private void confirmRoleChoice(Player player, GameSession game, ActionToken token, RoleId role) {
        UUID actor = player.getUniqueId();
        if (!controller.current(game, token) || !roleChoiceAvailable(game, actor, role, token)) return;
        String name = controller.messages().roleName(role);
        String decision = game.participants().get(actor).role() == RoleId.COMEDIAN
                ? "Emprunter le pouvoir de " + name + " jusqu’au début de la prochaine nuit."
                : "Prendre la carte de " + name + ".";
        JavaPlugin plugin = controller.dialogPlugin();
        if (!controller.clientBot(player) && plugin != null) {
            closeActionDialog(player);
            player.closeInventory();
            UUID ticket = UUID.randomUUID();
            actionDialogs.put(actor, ticket);
            Consumer<Player> back = viewer -> roleChoices(viewer, game, token);
            var cancel = dialogButton(plugin, actor, ticket, "Annuler", back);
            var exit = dialogButton(plugin, actor, ticket, "Retour", back);
            var accept = dialogButton(plugin, actor, ticket, "Confirmer",
                    viewer -> submitRoleChoice(viewer, game, token, role));
            var base = DialogBase.builder(Component.text("Choisir " + name + " ?"))
                    .canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .body(List.of(DialogBody.plainMessage(Component.text(decision)))).build();
            var type = DialogType.multiAction(List.of(cancel, accept)).columns(2).exitAction(exit).build();
            player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
            return;
        }
        var menu = controller.inventory(27, "Confirmer votre carte").phaseBound();
        menu.button(11, Material.LIME_DYE, "Confirmer : " + name, List.of(decision),
                e -> submitRoleChoice(player, game, token, role));
        menu.button(15, Material.RED_DYE, "Annuler", List.of(), e -> roleChoices(player, game, token));
        menu.open(player);
    }

    private void submitRoleChoice(Player player, GameSession game, ActionToken token, RoleId role) {
        if (!controller.current(game, token) || !roleChoiceAvailable(game, player.getUniqueId(), role, token)) return;
        player.closeInventory();
        if (controller.chooseRole(player, role, token) && controller.current(game, token)
                && (game.pendingRoleChoice(player.getUniqueId()) || !game.availableActions(player.getUniqueId()).isEmpty())) {
            actions(player);
        }
    }

    private void openAction(Player player, GameSession game, ActionToken token, ActionType action) {
        if (!controller.current(game, token) || !game.availableActions(player.getUniqueId()).contains(action)) return;
        if (action == ActionType.ELECTORATE) {
            targets(player, game, token, action, List.of());
            return;
        }
        if (buildingAction(game, action) && action != ActionType.OFFER_HOUSING) {
            buildings(player, game, token, action, null);
            return;
        }
        if (action == ActionType.TEACH) {
            targets(player, game, token, action, List.of());
            return;
        }
        if (action.targetCount() == 0) confirm(player, game, token, action, List.of());
        else targets(player, game, token, action, List.of());
    }

    static boolean buildingAction(GameSession game, ActionType action) {
        return action == ActionType.IGNITE || action == ActionType.RESTORE_BUILDING
                || action == ActionType.OFFER_HOUSING || action == ActionType.RAVEN && game.villageEnabled();
    }

    private void buildings(Player player, GameSession game, ActionToken token, ActionType action, UUID applicant) {
        UUID actor = player.getUniqueId();
        if (!controller.current(game, token) || !game.availableActions(actor).contains(action)
                || action == ActionType.OFFER_HOUSING && (applicant == null
                || !game.eligibleTargets(actor, action).contains(applicant))) return;
        var menu = controller.inventory(27, label(action)).phaseBound().botView("buildings:" + action);
        int slot = 0;
        for (VillageBuilding building : game.eligibleBuildings(actor, action)) {
            var lore = new ArrayList<String>();
            lore.add(building.profession().displayName());
            if (applicant != null) lore.add("Pour " + game.name(applicant));
            menu.button(slot, Material.OAK_DOOR, building.displayName(), lore,
                    event -> confirmBuilding(player, game, token, action, building, applicant))
                    .botControl(building.name(), slot++);
        }
        menu.button(18, Material.ARROW, "Retour", List.of(), event -> {
            if (action == ActionType.OFFER_HOUSING) targets(player, game, token, action, List.of());
            else actions(player);
        }).botControl("back", 18);
        menu.open(player);
    }

    static boolean buildingSelectionAvailable(GameSession game, UUID actor, ActionType action,
                                               VillageBuilding building, UUID applicant, ActionToken token) {
        return game.token().equals(token) && game.availableActions(actor).contains(action)
                && buildingAction(game, action) && game.eligibleBuildings(actor, action).contains(building)
                && (action == ActionType.OFFER_HOUSING ? applicant != null
                && game.eligibleTargets(actor, action).contains(applicant) : applicant == null);
    }

    private void confirmBuilding(Player player, GameSession game, ActionToken token, ActionType action,
                                 VillageBuilding building, UUID applicant) {
        UUID actor = player.getUniqueId();
        if (!controller.current(game, token)
                || !buildingSelectionAvailable(game, actor, action, building, applicant, token)) return;
        String decision = building.displayName() + (applicant == null ? "" : " pour " + game.name(applicant)) + ".";
        Consumer<Player> back = viewer -> buildings(viewer, game, token, action, applicant);
        Consumer<Player> accept = viewer -> {
            if (!controller.current(game, token)
                    || !buildingSelectionAvailable(game, actor, action, building, applicant, token)) return;
            viewer.closeInventory();
            if (controller.submitBuilding(viewer, action, building, applicant, token) && controller.current(game, token)
                    && !game.availableActions(actor).isEmpty()) actions(viewer);
        };
        JavaPlugin plugin = controller.dialogPlugin();
        if (!controller.clientBot(player) && plugin != null) {
            closeActionDialog(player);
            player.closeInventory();
            UUID ticket = UUID.randomUUID();
            actionDialogs.put(actor, ticket);
            var base = DialogBase.builder(Component.text(label(action) + " ?"))
                    .canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .body(List.of(DialogBody.plainMessage(Component.text(decision)))).build();
            var type = DialogType.multiAction(List.of(dialogButton(plugin, actor, ticket, "Annuler", back),
                    dialogButton(plugin, actor, ticket, "Confirmer", accept))).columns(2)
                    .exitAction(dialogButton(plugin, actor, ticket, "Retour", back)).build();
            player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
            return;
        }
        var menu = controller.inventory(27, "Confirmer votre choix").phaseBound().botView("confirm-building:" + action);
        menu.button(11, Material.LIME_DYE, "Confirmer : " + label(action), List.of(decision),
                event -> accept.accept(player)).botControl("confirm", 11);
        menu.button(15, Material.RED_DYE, "Annuler", List.of(), event -> back.accept(player)).botControl("back", 15);
        menu.open(player);
    }

    private void contextNotice(Player player, GameSession game, GuiMenu menu, int slot) {
        if (game.phase() == GamePhase.DAY_VOTE && game.councilEvent() == GameSession.CouncilEvent.GRACE) {
            menu.button(slot, Material.BELL, "Grâce du village",
                    List.of(game.graceMinimum() + " bulletins de vivants pour condamner.",
                            "Le Corbeau pèse ensuite sur le classement."), null);
        } else if (game.turn() == NightTurn.WITCH && game.packAttackWarded()) {
            Participant actor = game.participants().get(player.getUniqueId());
            if (actor != null && actor.alive() && actor.powerRole() == RoleId.WITCH) {
                menu.button(slot, Material.SHIELD, "Attaque repoussée",
                        List.of(game.name(game.wolfVictim()) + " est sous protection."), null);
            }
        }
    }

    private ItemStack actionItem(Player player, GameSession game, ActionType action, List<String> lore) {
        String title = actionLabel(game, action);
        ItemStack item = GuiMenu.item(icon(action), title, lore);
        if (action == ActionType.POISON) {
            item.setData(DataComponentTypes.CUSTOM_NAME,
                    Component.text(title, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                    .addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        }
        if (!isBallot(action)) return item;
        return illustratedItem(player, item, action == ActionType.VOTE && game.phase() == GamePhase.DAY_NOMINATION
                ? "tribunal_seal" : "vote");
    }

    private static ItemStack accent(ItemStack item) {
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    private static boolean isBallot(ActionType action) {
        return action == ActionType.VOTE || action == ActionType.PACK_VOTE;
    }

    static boolean reversibleBallot(GamePhase phase, ActionType action, boolean electionRunoff) {
        return isBallot(action) && (phase != GamePhase.TIE_BREAK || electionRunoff);
    }

    static List<String> actionLore(GameSession game, ActionType action) {
        return switch (action) {
            case ELECTORATE -> List.of("Choisissez qui votera au prochain jour.");
            case VOTE -> game.phase() == GamePhase.DAY_NOMINATION
                    ? List.of("Les premières places passent au scrutin.") : List.of();
            case PACK_VOTE -> List.of("Une égalité épargne les cibles.");
            case CUPID -> List.of("Choisissez deux personnes distinctes.");
            case PROTECT -> game.activeNocturneEvent().map(event -> switch (event) {
                case RONDE_FIDELE -> List.of("Vous pouvez reprendre la cible de la nuit précédente.");
                case RONDE_SOLIDAIRE -> List.of("Protégez une autre personne et changez de cible.");
                default -> List.of("Changez de cible chaque nuit.");
            }).orElse(List.of("Changez de cible chaque nuit."));
            case INSPECT -> game.activeNocturneEvent().filter(event -> event == fr.marcy.nocturne.game.office.NocturneEvent.ORACLE_VOILE)
                    .map(event -> List.of("Vous seul apprenez si la cible appartient à la meute."))
                    .orElse(List.of("Vous seul voyez l’identité."));
            case FOX_SNIFF -> List.of("Choisissez le centre du trio à flairer.", "Vous seul recevez le résultat.");
            case WHITE_KILL -> List.of("Choisissez un autre Loup.");
            case HEAL -> List.of("Sauver " + game.name(game.wolfVictim()) + ".");
            case POISON -> List.of("Le poison traverse les protections.");
            case RAVEN -> game.villageEnabled()
                    ? List.of("Marquez un bâtiment.", "Deux voix pèseront contre son occupant au prochain vote.")
                    : List.of("Deux voix pèseront contre la cible.");
            case SHOOT -> List.of("Choisissez la cible du dernier tir.");
            case SUCCESSOR -> List.of("Transmettez votre insigne.");
            case REPRIEVE -> List.of("Épargnez une personne si elle est condamnée.");
            case DEFY_RAVEN -> List.of("Annulez le présage en renonçant à votre vote.");
            case WOLF_JOIN -> List.of("Rejoignez définitivement la meute.");
            case WOLF_STAY -> List.of("Restez définitivement dans le camp du Village.");
            case MODEL -> List.of("Si votre modèle disparaît, vous rejoindrez la meute.");
            case INFECT -> List.of("Remplacez la morsure de la meute par une infection.", "Ce pouvoir ne sert qu’une fois.");
            case SERVE -> List.of("Prenez la carte cachée du condamné.", "Vous découvrez votre nouvelle carte après ce choix.");
            case BIG_BAD_WOLF -> List.of("Dévorez une autre personne hors de la meute.");
            case CHARM -> List.of("Choisissez une ou deux nouvelles personnes à charmer.", "Elles conservent leurs pouvoirs.");
            case SECOND_VOTE -> List.of("Prévoyez un second scrutin après les suites du premier verdict.", "Ce pouvoir ne sert qu’une fois.");
            case COLOSSUS_REVENGE -> List.of("Choisissez un membre de la meute.", "Votre cible reste secrète pour le Village.");
            case MONKEY_INSPECT -> List.of("Après chaque carte du Village, poursuivez ou arrêtez.",
                    "Un Loup découvert vous élimine immédiatement.", "Une seule nuit dans la partie.");
            case MOTHER_SUPPRESS -> List.of("Désignez secrètement une personne.",
                    "Si elle appartient au Village, elle perd ses pouvoirs.", "Sa carte ne vous est pas révélée.");
            case CONFESS -> List.of("Consultez secrètement la carte d’une personne.", "Ce pouvoir du bâtiment ne sert qu’une fois.");
            case SHAVE -> List.of("Éliminez une personne.", "Si elle n’est pas un Loup, vous mourrez aussi.");
            case TEACH -> List.of("Choisissez zéro, une ou deux personnes logées.", "Elles ne voteront pas aujourd’hui.");
            case RESTORE_BUILDING -> List.of("Rendez disponible le pouvoir unique d’un bâtiment.");
            case OFFER_HOUSING -> List.of("Choisissez un Vagabond puis un logement vacant.", "La personne pourra accepter ou refuser.");
            case ACCEPT_HOUSING -> List.of("Acceptez le logement proposé par le Bailli.");
            case DECLINE_HOUSING -> List.of("Refusez le logement proposé ; vous restez Vagabond.");
            case REQUEST_PARDON -> List.of("Demandez au Châtelain d’épargner le condamné.");
            case PARDON -> List.of("Épargnez le condamné.", "Ce pouvoir du bâtiment ne sert qu’une fois.");
            case IGNITE -> List.of("Détruisez un bâtiment à la fin de la nuit.", "Ce pouvoir ne sert qu’une fois.");
        };
    }

    private void targets(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> selected) {
        UUID actor = player.getUniqueId();
        if (!controller.current(game, token) || !game.availableActions(actor).contains(action)) return;
        if (action == ActionType.ELECTORATE) {
            electorate(player, game, token, selected);
            return;
        }
        boolean worker = controller.clientBot(player);
        var menu = controller.inventory(36, targetTitle(game, action)).phaseBound()
                .botView("targets:" + action + ":" + selected);
        boolean publicCounts = action == ActionType.PACK_VOTE
                || action == ActionType.VOTE && game.publicVote(controller.config().bool("public-vote", true));
        var counts = publicCounts ? game.voteCounts() : Map.<UUID, Integer>of();
        int slot = 0;
        for (UUID target : game.eligibleTargets(actor, action)) {
            if (selected.contains(target)) continue;
            Integer votes = publicCounts ? counts.getOrDefault(target, 0) : null;
            var item = head(target, game.name(target), targetLore(actor, game, action, target, selected, votes));
            if (isBallot(action) && target.equals(game.selectedVote(actor))) accent(item);
            menu.button(slot, item, e -> selectTarget(player, game, token, action, selected, target))
                    .botControl(target.toString(), slot++);
        }
        int back = worker ? 31 : 27;
        menu.button(back, Material.ARROW, "Retour", List.of(), e -> {
            if (worker || singleAction(game.availableActions(actor)) == null) actions(player);
            else open(player);
        }).botControl("back", back);
        if (!worker) targetControls(player, game, token, action, selected, menu);
        if (action == ActionType.CHARM && selected.size() == 1) {
            int confirmSlot = worker ? 32 : 29;
            menu.button(confirmSlot, Material.LIME_DYE, "Charmer 1 personne",
                    List.of("Confirmez ce choix ou choisissez une seconde personne."),
                    event -> confirm(player, game, token, action, selected)).botControl("confirm", confirmSlot);
        }
        if (action == ActionType.TEACH && selected.size() < 2) {
            int confirmSlot = worker ? 32 : 29;
            menu.button(confirmSlot, Material.LIME_DYE, "Confirmer · " + selected.size() + " personne(s)",
                    List.of("Vous pouvez désigner jusqu’à deux personnes."),
                    event -> confirm(player, game, token, action, selected)).botControl("confirm", confirmSlot);
        }
        menu.open(player);
    }

    private void electorate(Player player, GameSession game, ActionToken token, List<UUID> selected) {
        var menu = controller.inventory(54, "Les voix du prochain jour").phaseBound()
                .botView("electorate:" + selected);
        int slot = 0;
        for (UUID candidate : game.eligibleTargets(player.getUniqueId(), ActionType.ELECTORATE)) {
            var item = head(candidate, game.name(candidate), List.of(
                    selected.contains(candidate) ? "Pourra voter" : "Ne votera pas",
                    "Cliquez pour modifier ce choix."));
            if (selected.contains(candidate)) accent(item);
            menu.button(slot++, item, event -> {
                if (!controller.current(game, token)) return;
                var updated = new ArrayList<>(selected);
                if (!updated.remove(candidate)) updated.add(candidate);
                electorate(player, game, token, List.copyOf(updated));
            });
        }
        menu.button(45, Material.LIME_DYE, "Confirmer · " + selected.size() + " voix",
                List.of("Enregistrez les personnes autorisées au prochain vote."), event -> {
                    if (controller.submit(player, ActionType.ELECTORATE, selected, token)
                            && controller.current(game, token)
                            && !game.availableActions(player.getUniqueId()).isEmpty()) actions(player);
                });
        menu.button(47, Material.BELL, "Tout le village", List.of("Autoriser chaque survivant."), event ->
                electorate(player, game, token, game.eligibleTargets(player.getUniqueId(), ActionType.ELECTORATE)));
        menu.button(48, Material.BARRIER, "Personne", List.of("Le prochain jour n’aura pas de scrutin."), event ->
                electorate(player, game, token, List.of()));
        menu.button(49, Material.GRAY_DYE, "Passer", List.of("Le village entier pourra voter."), event -> {
            controller.pass(player, token);
        });
        menu.open(player);
    }

    private void selectTarget(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> selected,
                              UUID target) {
        if (!controller.current(game, token) || selected.contains(target)
                || !game.eligibleTargets(player.getUniqueId(), action).contains(target)) return;
        if (isBallot(action)) {
            controller.submit(player, action, List.of(target), token);
            if (action != ActionType.PACK_VOTE && controller.current(game, token)) targets(player, game, token, action, List.of());
        } else if (action == ActionType.OFFER_HOUSING) {
            buildings(player, game, token, action, target);
        } else if ((action == ActionType.CUPID || action == ActionType.CHARM || action == ActionType.TEACH) && selected.isEmpty()) {
            targets(player, game, token, action, List.of(target));
        } else {
            List<UUID> choice = new ArrayList<>(selected);
            choice.add(target);
            confirm(player, game, token, action, choice);
        }
    }

    private void targetControls(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> selected,
                                GuiMenu menu) {
        if (isBallot(action)) {
            menu.button(31, Material.PAPER, ballotLabel(game, player.getUniqueId()), List.of(), null);
        } else if (!selected.isEmpty()) {
            menu.button(31, action == ActionType.CHARM ? Material.NOTE_BLOCK : action == ActionType.TEACH ? Material.BOOK : Material.PINK_DYE,
                    "Premier choix · " + game.name(selected.getFirst()), List.of(), null);
        }
        contextNotice(player, game, menu, 33);
        if (action != ActionType.REPRIEVE) {
            menu.button(35, Material.GRAY_DYE, action == ActionType.MONKEY_INSPECT ? "Arrêter les inspections"
                    : reversibleBallot(game.phase(), action, game.captainElectionRunoff()) ? "S’abstenir" : "Passer", List.of(), e -> {
                if (!controller.current(game, token) || !game.availableActions(player.getUniqueId()).contains(action)) return;
                controller.pass(player, token);
                if (isBallot(action) && controller.current(game, token)) targets(player, game, token, action, List.of());
            });
        }
    }

    private static String targetTitle(GameSession game, ActionType action) {
        if (action != ActionType.VOTE) return actionLabel(game, action);
        return switch (game.phase()) {
            case DAY_VOTE -> "Vote du village";
            case MAYOR_ELECTION -> "Élection du Capitaine";
            case TIE_BREAK -> "Départage";
            default -> actionLabel(game, action);
        };
    }

    private static String ballotLabel(GameSession game, UUID actor) {
        UUID vote = game.selectedVote(actor);
        if (vote != null) return "Votre vote · " + game.name(vote);
        return game.abstained(actor) ? "Abstention" : "Aucun bulletin";
    }

    static List<String> ballotLore(boolean selected, Integer visibleVotes, boolean reversible) {
        var lore = new ArrayList<String>(3);
        if (visibleVotes != null && visibleVotes > 0) lore.add(visibleVotes + " voix");
        if (selected) {
            lore.add("Votre bulletin");
            if (reversible) lore.add("Recliquer pour retirer.");
        }
        return lore;
    }

    private static List<String> targetLore(UUID actor, GameSession game, ActionType action, UUID target,
                                           List<UUID> selected, Integer votes) {
        if (!isBallot(action)) return action == ActionType.CUPID || action == ActionType.CHARM
                ? List.of(selected.isEmpty() ? "Premier choix" : "Second choix") : List.of();
        var lore = ballotLore(target.equals(game.selectedVote(actor)), votes, reversibleBallot(game.phase(), action, game.captainElectionRunoff()));
        if (action == ActionType.PACK_VOTE) {
            var voters = game.voteBallots().entrySet().stream().filter(entry -> target.equals(entry.getValue()))
                    .map(entry -> game.name(entry.getKey())).toList();
            if (!voters.isEmpty()) lore.add("Choix de : " + String.join(", ", voters));
        }
        return lore;
    }

    public void refreshPackVote(Player player) {
        GameSession game = controller.session();
        UUID actor = player.getUniqueId();
        if (!game.availableActions(actor).contains(ActionType.PACK_VOTE)) return;
        var inventory = player.getOpenInventory().getTopInventory();
        if (!(inventory.getHolder() instanceof GuiMenu menu) || !menu.botView().equals("targets:PACK_VOTE:[]")) return;
        var counts = game.voteCounts();
        for (UUID target : game.eligibleTargets(actor, ActionType.PACK_VOTE)) {
            Integer slot = menu.botSlot(target.toString());
            if (slot == null) continue;
            var item = inventory.getItem(slot);
            if (item == null) continue;
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, target.equals(game.selectedVote(actor)));
            inventory.setItem(slot, item);
            menu.updateLore(slot, targetLore(actor, game, ActionType.PACK_VOTE, target, List.of(), counts.getOrDefault(target, 0)));
        }
        if (!controller.clientBot(player)) menu.button(31, Material.PAPER, ballotLabel(game, actor), List.of(), null);
    }

    private void confirm(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> targets) {
        if (!controller.current(game, token)
                || !selectionAvailable(game, player.getUniqueId(), action, targets, token)) return;
        var choice = List.copyOf(targets);
        String decision = confirmationText(game, action, choice);
        JavaPlugin plugin = controller.dialogPlugin();
        if (!controller.clientBot(player) && plugin != null) {
            showActionDialog(plugin, player, game, token, action, choice, decision);
            return;
        }
        var menu = controller.inventory(27, "Confirmer votre choix").phaseBound()
                .botView("confirm:" + action + ":" + choice);
        menu.button(11, Material.LIME_DYE, "Confirmer : " + label(action), List.of(decision),
                e -> submitConfirmation(player, game, token, action, choice)).botControl("confirm", 11);
        menu.button(15, Material.RED_DYE, "Annuler", List.of(), e -> actions(player)).botControl("back", 15);
        menu.open(player);
    }

    static String confirmationText(GameSession game, ActionType action, List<UUID> choice) {
        return switch (action) {
            case DEFY_RAVEN -> "Annuler les deux voix du Corbeau en renonçant à votre bulletin.";
            case HEAL -> "Sauver " + game.name(game.wolfVictim()) + " avec votre potion de vie.";
            case FOX_SNIFF -> "Flairer : " + game.foxTrio(choice.getFirst()).stream().map(game::name)
                    .collect(java.util.stream.Collectors.joining(", ")) + ".";
            case WOLF_JOIN -> "Rejoindre définitivement le camp de la meute.";
            case WOLF_STAY -> "Rester définitivement dans le camp du Village.";
            case INFECT -> "Employer votre unique infection à la place de la morsure de la meute.";
            case SERVE -> "Vous révéler et prendre la carte cachée du condamné avant sa révélation.";
            case BIG_BAD_WOLF -> "Dévorer " + game.name(choice.getFirst()) + " lors de votre seconde attaque.";
            case CHARM -> "Charmer " + choice.stream().map(game::name)
                    .collect(java.util.stream.Collectors.joining(" et ")) + ".";
            case SECOND_VOTE -> "Prévoir un second scrutin après les suites du premier verdict.";
            case COLOSSUS_REVENGE -> "Éliminer " + game.name(choice.getFirst()) + " en riposte à l’attaque de la meute.";
            case MONKEY_INSPECT -> "Consulter la carte de " + game.name(choice.getFirst())
                    + ". Découvrir un Loup vous élimine immédiatement.";
            case MOTHER_SUPPRESS -> "Retirer les pouvoirs de " + game.name(choice.getFirst())
                    + " si cette personne appartient au Village.";
            case TEACH -> choice.isEmpty() ? "Ne retirer aucune voix aujourd’hui." : "Retirer la voix de "
                    + choice.stream().map(game::name).collect(java.util.stream.Collectors.joining(" et ")) + " aujourd’hui.";
            case CONFESS -> "Consulter secrètement la carte de " + game.name(choice.getFirst()) + ".";
            case SHAVE -> "Éliminer " + game.name(choice.getFirst()) + ". Si cette personne n’est pas un Loup, vous mourrez aussi.";
            case ACCEPT_HOUSING -> "Accepter le logement proposé par le Bailli.";
            case DECLINE_HOUSING -> "Refuser le logement proposé et rester Vagabond.";
            case REQUEST_PARDON -> "Demander au Châtelain d’épargner le condamné.";
            case PARDON -> "Épargner le condamné et dépenser le pouvoir du Châtelain.";
            default -> choice.stream().map(game::name).collect(java.util.stream.Collectors.joining(" et "));
        };
    }

    private void showActionDialog(JavaPlugin plugin, Player player, GameSession game, ActionToken token,
                                  ActionType action, List<UUID> choice, String decision) {
        closeActionDialog(player);
        player.closeInventory();
        UUID actor = player.getUniqueId();
        UUID ticket = UUID.randomUUID();
        actionDialogs.put(actor, ticket);
        String title = switch (action) {
            case HEAL -> "Sauver " + game.name(game.wolfVictim()) + " ?";
            case POISON -> "Empoisonner " + game.name(choice.getFirst()) + " ?";
            default -> label(action) + " ?";
        };
        String body = switch (action) {
            case HEAL -> "Vous utilisez votre potion de vie.";
            case POISON -> "Vous utilisez votre potion de mort.";
            default -> decision;
        };
        Consumer<Player> returnToAction = viewer -> {
            if (!controller.current(game, token)) return;
            if (choice.isEmpty()) actions(viewer);
            else targets(viewer, game, token, action, choice.subList(0, choice.size() - 1));
        };
        var cancel = dialogButton(plugin, actor, ticket, "Annuler", returnToAction);
        var exit = dialogButton(plugin, actor, ticket, "Retour", returnToAction);
        var accept = dialogButton(plugin, actor, ticket, "Confirmer", viewer -> submitConfirmation(viewer, game, token, action, choice));
        var base = DialogBase.builder(Component.text(title))
                .canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(Component.text(body)))).build();
        var type = DialogType.multiAction(List.of(cancel, accept)).columns(2).exitAction(exit).build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private ActionButton dialogButton(JavaPlugin plugin, UUID actor, UUID ticket, String label, Consumer<Player> action) {
        return ActionButton.builder(Component.text(label)).width(110)
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player respondent) || !actor.equals(respondent.getUniqueId()) || !plugin.isEnabled()) return;
                    try {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            Player player = Bukkit.getPlayer(actor);
                            if (player != null && player.isOnline() && actionDialogs.remove(actor, ticket)) action.accept(player);
                        });
                    } catch (IllegalPluginAccessException ignored) {
                        // The server may be stopping when a client answers.
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build())).build();
    }

    private void submitConfirmation(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> choice) {
        if (!controller.current(game, token)
                || !selectionAvailable(game, player.getUniqueId(), action, choice, token)) return;
        player.closeInventory();
        if (controller.submit(player, action, choice, token) && controller.current(game, token)
                && !game.availableActions(player.getUniqueId()).isEmpty()) {
            actions(player);
        }
    }

    static boolean selectionAvailable(GameSession game, UUID actor, ActionType action, List<UUID> choice,
                                      ActionToken token) {
        if (!game.token().equals(token) || !game.availableActions(actor).contains(action)
                || choice.stream().distinct().count() != choice.size()) return false;
        if (buildingAction(game, action)) return false;
        if (action == ActionType.CHARM) {
            if (choice.isEmpty() || choice.size() > 2) return false;
        } else if (action == ActionType.TEACH) {
            if (choice.size() > 2) return false;
        } else if (choice.size() != action.targetCount()) return false;
        return choice.isEmpty() || game.eligibleTargets(actor, action).containsAll(choice);
    }

    public void closeActionDialog(Player player) {
        if (actionDialogs.remove(player.getUniqueId()) != null) player.closeDialog();
    }

    public void results(Player player) {
        GameSession game = controller.session();
        if (!showingResults(game)) return;
        closeActionDialog(player);
        var menu = controller.inventory(27, "Bilan").phaseBound();
        String outcome = GameController.outcomeName(game.result().outcome().name());
        menu.button(13, Material.FIREWORK_STAR, outcome, List.of(game.night() + (game.night() == 1 ? " nuit" : " nuits")), null);
        menu.button(11, Material.WRITABLE_BOOK, "Chronique", List.of(),
                e -> publicChronicle(player, game, 0, ChronicleFilter.ALL));
        menu.button(15, Material.PLAYER_HEAD, "Rôles révélés", List.of(), e -> revealedRoles(player, game));
        menu.button(18, Material.ARROW, "Retour", List.of(), e -> open(player));
        menu.open(player);
    }

    private void revealedRoles(Player player, GameSession game) {
        if (controller.session() != game || !showingResults(game)) return;
        var menu = controller.inventory(36, "Rôles révélés").phaseBound();
        int slot = 0;
        for (Participant participant : game.participants().values()) {
            var details = new ArrayList<String>(4);
            details.add(participant.role() == null ? "Spectateur" : controller.messages().roleName(participant.role()));
            details.add(participant.alive() ? "Survivant" : "Disparu");
            if (game.result().winners().contains(participant.id())) details.add("Victoire du camp");
            if (game.result().individualWinners().contains(participant.id())) details.add("Victoire individuelle");
            menu.button(slot++, head(participant.id(), participant.name(), details), null);
        }
        menu.button(27, Material.ARROW, "Retour", List.of(), e -> results(player));
        menu.open(player);
    }

    private static boolean showingResults(GameSession game) {
        return game.phase() == GamePhase.GAME_END && game.result() != null
                && game.result().outcome() != GameResult.Outcome.FORCED;
    }

    private org.bukkit.inventory.ItemStack head(UUID id, String name, List<String> lore) {
        return controller.genericHead(id) ? GuiMenu.item(Material.PLAYER_HEAD, name, lore) : GuiMenu.head(id, name, lore);
    }
    private static String actionLabel(GameSession game, ActionType action) {
        return action == ActionType.VOTE && game.phase() == GamePhase.DAY_NOMINATION ? "Nommer en secret" : label(action);
    }
    static String label(ActionType action) { return switch (action) {
        case VOTE -> "Voter"; case CUPID -> "Lier deux Amoureux"; case PROTECT -> "Protéger"; case INSPECT -> "Observer les étoiles";
        case FOX_SNIFF -> "Flairer un trio";
        case PACK_VOTE -> "Vote de la meute"; case WHITE_KILL -> "Trahir un Loup"; case HEAL -> "Potion de vie";
        case POISON -> "Potion de mort"; case RAVEN -> "Marquer de deux voix"; case SHOOT -> "Dernier tir"; case SUCCESSOR -> "Choisir le Capitaine";
        case REPRIEVE -> "Accorder le sursis";
        case DEFY_RAVEN -> "Contester le présage"; case ELECTORATE -> "Choisir le prochain électorat";
        case WOLF_JOIN -> "Rejoindre la meute"; case WOLF_STAY -> "Rester au village";
        case MODEL -> "Choisir un modèle"; case INFECT -> "Infecter la morsure";
        case SERVE -> "Prendre la carte du condamné";
        case BIG_BAD_WOLF -> "Seconde attaque"; case CHARM -> "Charmer"; case SECOND_VOTE -> "Prévoir un second vote";
        case COLOSSUS_REVENGE -> "Riposte du Colosse"; case MONKEY_INSPECT -> "Consulter une carte";
        case MOTHER_SUPPRESS -> "Retirer les pouvoirs";
        case CONFESS -> "Confesser"; case SHAVE -> "Raser"; case TEACH -> "Retirer des voix";
        case RESTORE_BUILDING -> "Rétablir un pouvoir"; case OFFER_HOUSING -> "Proposer un logement";
        case ACCEPT_HOUSING -> "Accepter le logement"; case DECLINE_HOUSING -> "Refuser le logement";
        case REQUEST_PARDON -> "Demander grâce"; case PARDON -> "Accorder la grâce"; case IGNITE -> "Incendier un bâtiment";
    }; }
    static Material icon(ActionType action) { return switch (action) {
        case VOTE, PACK_VOTE -> Material.PAPER; case CUPID -> Material.PINK_DYE; case PROTECT -> Material.SHIELD;
        case INSPECT -> Material.ENDER_EYE; case FOX_SNIFF -> Material.SWEET_BERRIES;
        case WHITE_KILL -> Material.WHITE_DYE; case HEAL -> Material.HONEY_BOTTLE;
        case POISON -> Material.POTION; case RAVEN -> Material.FEATHER; case SHOOT -> Material.BOW; case SUCCESSOR -> Material.GOLDEN_HELMET;
        case REPRIEVE -> Material.GOLD_NUGGET;
        case DEFY_RAVEN -> Material.SHEARS; case ELECTORATE -> Material.WRITABLE_BOOK;
        case WOLF_JOIN -> Material.BONE; case WOLF_STAY -> Material.WHEAT;
        case MODEL -> Material.OAK_SAPLING; case INFECT -> Material.RED_DYE; case SERVE -> Material.BOOK;
        case BIG_BAD_WOLF -> Material.IRON_AXE; case CHARM -> Material.NOTE_BLOCK; case SECOND_VOTE -> Material.PAPER;
        case COLOSSUS_REVENGE -> Material.IRON_SWORD; case MONKEY_INSPECT -> Material.BOOK;
        case MOTHER_SUPPRESS -> Material.SHEARS;
        case CONFESS -> Material.BOOK; case SHAVE -> Material.SHEARS; case TEACH -> Material.WRITABLE_BOOK;
        case RESTORE_BUILDING -> Material.HONEY_BOTTLE; case OFFER_HOUSING, ACCEPT_HOUSING -> Material.OAK_DOOR;
        case DECLINE_HOUSING -> Material.BARRIER; case REQUEST_PARDON -> Material.PAPER;
        case PARDON -> Material.GOLD_INGOT; case IGNITE -> Material.FLINT_AND_STEEL;
    }; }
}
