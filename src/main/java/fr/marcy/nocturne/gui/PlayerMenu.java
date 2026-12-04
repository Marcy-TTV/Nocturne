package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.vote.VoteManager;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.persistence.StatsService.Distinction;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.world.ArenaManager.Landmark;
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
    private static final int CLUES_PER_PAGE = 21;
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
        void flush();
        default boolean practice() { return false; }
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
    public PlayerMenu(Context controller) { this.controller = controller; }
    public void open(Player player) {
        GameSession game = controller.session();
        Participant participant = game.participants().get(player.getUniqueId());
        GuiMenu menu = controller.inventory(27, "Journal de Nocturne").botView("journal");
        boolean lobby = game.phase() == GamePhase.LOBBY || game.phase() == GamePhase.IDLE;
        boolean ended = game.phase() == GamePhase.GAME_END;
        menu.button(10, ended ? Material.WRITTEN_BOOK : Material.CLOCK, ended ? "Chronique de la partie" : "La partie",
                statusLore(game, player.getUniqueId(), controller.phaseName()), e -> {
                    if (controller.session().phase() == GamePhase.GAME_END) results(player);
                    else actions(player);
                });
        menu.botControl("actions", 10);
        if (controller.stats() != null) menu.button(11, Material.ENCHANTED_BOOK, "Livre des nuits",
                List.of("Vos parties terminées et vos distinctions."), e -> dossier(player));
        menu.button(12, Material.PLAYER_HEAD, "Participants", List.of("Consulter le village"), e -> participants(player));
        if (lobby && participant != null) {
            menu.button(14, participant.ready() ? Material.LIME_DYE : Material.GRAY_DYE,
                participant.ready() ? "Prêt — cliquer pour annuler" : "Je suis prêt", List.of("Indiquez que vous connaissez les règles."), e -> {
                    if (!controller.lobby()) return;
                    if (game.ready(player.getUniqueId(), !participant.ready())) {
                        controller.messages().send(player, participant.ready() ? "lobby.ready" : "lobby.unready");
                    }
                    open(player);
                });
            menu.botControl("ready", 14);
        } else if (participant != null && participant.role() != null) {
            menu.button(14, roleItem(player, participant, roleLore(game, participant,
                    controller.messages().roleDescription(participant.role()))), e -> actions(player));
            int clueCount = game.nightClues(player.getUniqueId()).size();
            menu.button(20, Material.WRITTEN_BOOK, "Carnet nocturne",
                    List.of(clueCount == 0 ? "Aucun indice recueilli." : clueCount + (clueCount == 1 ? " note privée." : " notes privées.")),
                    e -> openClues(player, game, 0));
        }
        menu.button(16, Material.BOOK, "Règles et tutoriel", List.of("Apprendre à jouer sans commande"), e -> rules(player));
        if (!lobby) menu.button(18, Material.WRITABLE_BOOK, "Chronique publique",
                List.of("Retrouvez les décès annoncés, le Capitaine et les décisions du Tribunal."),
                e -> publicChronicle(player, game, 0, ChronicleFilter.ALL));
        if (controller.canExploreVillage(player)) {
            boolean imported = controller.landmarks().contains(Landmark.MILL);
            var plan = GuiMenu.item(Material.MAP, imported ? "Plan du village" : "Plan du Val",
                    List.of(lobby ? "Visitez les lieux avant le début de la partie." : "Choisissez un repère à rejoindre à pied."));
            String model = controller.landmarks().contains(Landmark.RAMPART) ? "fort_map" : "val_map";
            menu.button(lobby ? 18 : 21, imported ? plan : illustratedItem(player, plan, model), e -> villageMap(player));
        }
        if (controller.canVisitPanorama(player)) menu.button(19, Material.SPYGLASS, "Panorama du village",
                List.of("Survolez les principaux lieux.", "Déplacez-vous pour reprendre la main."),
                e -> controller.visitPanorama(player));
        if (!controller.practice()) menu.button(22, Material.NOTE_BLOCK, "Préférences personnelles", List.of("Activer ou couper vos sons"), e -> {
            String path = "personal." + player.getUniqueId() + ".sounds";
            controller.config().set(path, !controller.config().bool(path, true));
            controller.config().saveConfig(); open(player);
        });
        if (!controller.practice()) {
            String volumeKey = "personal." + player.getUniqueId() + ".soundtrack-volume";
            int volume = Math.clamp(controller.config().integer(volumeKey, 100), 0, 100);
            menu.button(24, Material.JUKEBOX, "Bande-son · " + volume + " %",
                    List.of("Cliquez pour régler le volume de la musique du pack."), e -> {
                        int next = volume > 70 ? 70 : volume > 40 ? 40 : volume > 0 ? 0 : 100;
                        controller.config().set(volumeKey, next);
                        controller.config().saveConfig();
                        open(player);
                    });
            String motionKey = "personal." + player.getUniqueId() + ".reduced-motion";
            boolean reduced = controller.config().bool(motionKey, false);
            menu.button(23, Material.FEATHER, reduced ? "Mouvement réduit" : "Mouvement normal",
                    List.of("Lire les cinématiques dans le chat et couper les particules d’ambiance."), e -> {
                        controller.config().set(motionKey, !reduced);
                        controller.config().saveConfig();
                        open(player);
                    });
        }
        menu.button(26, Material.BARRIER, "Fermer", List.of(), e -> player.closeInventory());
        menu.open(player);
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
        menu.button(26, Material.ARROW, "Journal", List.of(), e -> open(player));
        menu.open(player);
    }

    private void dossier(Player player) {
        StatsService stats = controller.stats();
        if (stats == null) return;
        UUID id = player.getUniqueId();
        var me = stats.personal(id, player.getName());
        var menu = controller.inventory(36, "Votre livre des nuits");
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
            if (entry.match() != null) lore.add("Cliquez pour relire la chronique.");
            menu.button(9 + i, RolePresentation.icon(entry.role()), controller.messages().roleName(entry.role()), lore,
                    entry.match() == null ? null : e -> replayChronicle(player, entry.match(), 0, ChronicleFilter.ALL));
        }
        if (history.isEmpty()) menu.button(13, Material.PAPER, "Aucune partie récente", List.of(), null);
        menu.button(31, Material.ARROW, "Journal", List.of(), e -> open(player));
        menu.open(player);
    }

    private void roleStats(Player player, StatsService stats) {
        var menu = controller.inventory(36, "Vos statistiques par rôle");
        var totals = stats.roleStats(player.getUniqueId());
        var roles = RoleId.values();
        for (int index = 0; index < roles.length; index++) {
            RoleId role = roles[index];
            var result = totals.getOrDefault(role, new StatsService.RoleStats(0, 0));
            var icon = GuiMenu.item(RolePresentation.icon(role), controller.messages().roleName(role),
                    List.of("Parties terminées · " + result.played(), "Victoires · " + result.wins()));
            menu.button(10 + index / 5 * 9 + index % 5,
                    illustratedItem(player, icon, role.name().toLowerCase(java.util.Locale.ROOT)), null);
        }
        menu.button(31, Material.ARROW, "Livre des nuits", List.of(), e -> dossier(player));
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
        chroniclePage(player, "Chronique publique", game.chronicle(), page, filter, "Plus récent", "Plus ancien",
                "La chronique commence", (next, selection) -> publicChronicle(player, game, next, selection),
                "Journal", () -> open(player), null);
    }

    private void replayChronicle(Player player, UUID match, int page, ChronicleFilter filter) {
        StatsService stats = controller.stats();
        if (stats == null) return;
        var history = stats.replay(player.getUniqueId(), match);
        chroniclePage(player, "Chronique archivée", history, page, filter, "Page précédente", "Page suivante",
                "Cette chronique a expiré.", (next, selection) -> replayChronicle(player, match, next, selection),
                "Livre des nuits", () -> dossier(player),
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
        menu.button(26, Material.ARROW, backLabel, List.of(), e -> back.run());
        menu.open(player);
    }

    private void openClues(Player player, GameSession game, int page) {
        if (controller.session() != game) return;
        var clues = game.nightClues(player.getUniqueId());
        var menu = controller.inventory(27, "Votre carnet nocturne");
        int first = page * CLUES_PER_PAGE;
        int end = Math.min(clues.size(), first + CLUES_PER_PAGE);
        for (int index = first; index < end; index++) {
            var clue = clues.get(index);
            var event = clue.event();
            var values = new LinkedHashMap<>(event.values());
            if (values.containsKey("role")) {
                values.put("role", controller.messages().roleName(RoleId.valueOf(values.get("role"))));
            }
            var marker = switch (event.key()) {
                case "inspect" -> Material.ENDER_EYE;
                case "lovers" -> Material.PINK_DYE;
                case "guard-intercepted" -> Material.SHIELD;
                case "potion-life", "witch-warded" -> Material.HONEY_BOTTLE;
                case "potion-death" -> Material.POTION;
                case "raven-marked", "raven-warning" -> Material.FEATHER;
                default -> Material.PAPER;
            };
            var message = controller.messages().text("events." + event.key(), values);
            var plain = PlainTextComponentSerializer.plainText().serialize(message);
            menu.button(index - first, marker, "Nuit " + clue.night(), List.of(plain), null);
        }
        if (clues.isEmpty()) {
            menu.button(13, Material.PAPER, "Aucune note", List.of("Vos indices privés apparaîtront ici pendant cette partie."), null);
        }
        if (page > 0) menu.button(21, Material.ARROW, "Notes plus récentes", List.of(), e -> openClues(player, game, page - 1));
        if (end < clues.size()) menu.button(23, Material.ARROW, "Notes plus anciennes", List.of(), e -> openClues(player, game, page + 1));
        menu.button(26, Material.ARROW, "Journal", List.of(), e -> open(player));
        menu.open(player);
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
        if (player.role() == RoleId.WITCH) {
            lore.add("Potion de vie : " + (player.lifePotion() ? "disponible" : "épuisée"));
            lore.add("Potion de mort : " + (player.deathPotion() ? "disponible" : "épuisée"));
        }
        if (player.lover() != null) lore.add("Votre partenaire : " + game.name(player.lover()));
        if (player.role().isWolf()) {
            // The role reveal already names every wolf to the pack, without distinguishing the White Wolf.
            var allies = game.participants().values().stream()
                    .filter(other -> !other.id().equals(player.id()) && other.role() != null && other.role().isWolf())
                    .map(Participant::name).toList();
            if (!allies.isEmpty()) lore.add("Votre meute : " + String.join(", ", allies));
        }
        return lore;
    }

    private ItemStack roleItem(Player player, Participant participant, List<String> lore) {
        var item = GuiMenu.item(RolePresentation.icon(participant.role()), controller.messages().roleName(participant.role()), lore);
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
        for (Participant participant : controller.session().participants().values()) {
            String status = controller.lobby() ? (participant.ready() ? "Prêt" : "En préparation") : (participant.alive() ? "Vivant" : "Spectateur");
            menu.button(slot++, head(participant.id(), participant.name(), List.of(status, participant.connected() ? "Connecté" : "Emplacement réservé")), null);
        }
        menu.button(31, Material.ARROW, "Retour", List.of(), e -> open(player)); menu.open(player);
    }
    public void rules(Player player) {
        GuiMenu menu = controller.inventory(27, "Les règles de Nocturne");
        menu.button(10, Material.SUNFLOWER, "Le jour", List.of("Discutez dans le chat du village.",
                "En débat ouvert dans le Val, tapez ~ suivi d’un espace pour chuchoter à 12 blocs.",
                "Votez d'un clic gauche sur un avatar.", "Recliquez pour annuler votre choix.",
                "Le Journal propose aussi toutes les cibles."), null);
        menu.button(12, Material.ENDER_EYE, "La nuit", List.of("Le jeu vous réveille à votre tour.", "Le compteur privé indique le temps pour agir.", "Confirmez votre pouvoir ou passez.", "Le chat ordinaire est fermé la nuit."), null);
        menu.button(14, Material.SHIELD, "Le Capitaine", List.of("Il départage les votes à égalité.", "Il n'a pas de voix supplémentaire.", "À sa mort, il désigne son successeur."), null);
        menu.button(16, Material.SPECTRAL_ARROW, "Après la mort", List.of("Observez le village en spectateur.", "Votre chat reste réservé aux morts.", "Ne révélez aucun secret aux vivants."), null);
        menu.button(19, Material.WRITTEN_BOOK, "Almanach des rôles", List.of("Consulter les dix rôles et leurs pouvoirs."), e -> roles(player));
        if (controller.lobby()) menu.button(21, Material.PAPER, "Atelier du vote",
                List.of("Apprenez à poser, déplacer et retirer un bulletin."), e -> startVoteLesson(player));
        if (controller.lobby() && !controller.practice()) menu.button(23, Material.SPYGLASS, "Atelier de nuit",
                List.of("Essayez les pouvoirs de la Voyante, du Salvateur et de la Sorcière."),
                e -> new NightWorkshop(controller, () -> rules(player)).open(player));
        menu.button(22, Material.ARROW, "Retour", List.of(), e -> open(player)); menu.open(player);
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
        GuiMenu menu = controller.inventory(27, "Almanach de Nocturne");
        int slot = 0;
        for (RoleId role : RoleId.values()) {
            menu.button(slot++, RolePresentation.icon(role), controller.messages().roleName(role),
                    List.of(controller.messages().roleDescription(role)), null);
        }
        menu.button(22, Material.ARROW, "Règles", List.of(), e -> rules(player)); menu.open(player);
    }
    public void actions(Player player) {
        GameSession game = controller.session();
        var available = game.availableActions(player.getUniqueId());
        ActionToken token = game.token();
        GuiMenu menu = controller.inventory(27, "Votre tour — " + controller.phaseName()).botView("actions");
        int slot = 9;
        for (ActionType action : available) {
            List<String> lore = actionLore(game, action);
            String model = action == ActionType.VOTE && game.phase() == GamePhase.DAY_NOMINATION ? "tribunal_seal"
                    : action == ActionType.VOTE || action == ActionType.PACK_VOTE ? "vote" : "power";
            var item = GuiMenu.item(icon(action), actionLabel(game, action), lore);
            menu.button(slot, illustratedItem(player, item, model), e -> {
                    if (!controller.current(game, token)) return;
                    if (action.targetCount() == 0) confirm(player, game, token, action, List.of());
                    else targets(player, game, token, action, List.of());
                });
            menu.botControl(action.name(), slot++);
        }
        if (game.phase() == GamePhase.DAY_DEFENSE) {
            var seal = GuiMenu.item(Material.BELL, "Plaidoiries du Tribunal", List.of(game.canPlead(player.getUniqueId())
                    ? "Vous avez la parole dans le chat du village." : "Les finalistes ont la parole.",
                    "Le scrutin s’ouvre après les plaidoiries."));
            menu.button(13, illustratedItem(player, seal, "tribunal_seal"), null);
        } else if (available.isEmpty()) menu.button(13, Material.CLOCK, "Aucune action pour le moment", List.of("Le jeu vous préviendra à votre tour."), null);
        else if (!available.contains(ActionType.REPRIEVE)) menu.button(22, Material.GRAY_DYE, "Passer mon tour", List.of(available.contains(ActionType.VOTE) || available.contains(ActionType.PACK_VOTE)
                ? "S’abstenir pour ce scrutin." : "Valider sans utiliser de pouvoir."), e -> {
            if (controller.current(game, token)) controller.pass(player, token);
        }).botControl("pass", 22);
        if (game.phase() == GamePhase.DAY_VOTE && game.councilEvent() == GameSession.CouncilEvent.GRACE) {
            menu.button(15, Material.BELL, "La Grâce du village",
                    List.of(game.graceMinimum() + " bulletins de vivants pour qu’une cible puisse être condamnée.",
                            "Les deux voix du Corbeau s’ajoutent ensuite au classement."), null);
        }
        Participant playerState = game.participants().get(player.getUniqueId());
        if (game.turn() == NightTurn.WITCH && playerState != null && playerState.alive()
                && playerState.role() == RoleId.WITCH && game.packAttackWarded()) {
            menu.button(15, Material.SHIELD, "La protection a repoussé la meute",
                    List.of(game.name(game.wolfVictim()) + " est sous protection.", "Aucune potion de vie à dépenser."), null);
        }
        menu.button(26, Material.ARROW, "Journal", List.of(), e -> open(player)); menu.open(player);
    }
    static List<String> actionLore(GameSession game, ActionType action) {
        return switch (action) {
            case VOTE -> game.phase() == GamePhase.DAY_NOMINATION
                    ? List.of("Désignez une personne en secret.", "Les deux premières places et leurs ex æquo passent au scrutin.")
                    : List.of("Choisissez une cible dans le Journal.", "Un second clic retire votre bulletin lors d’un scrutin collectif.");
            case PACK_VOTE -> List.of("Accordez-vous avec la meute.", "Une égalité ne fait aucune victime.");
            case CUPID -> List.of("Choisissez deux personnes distinctes.", "Leur destin restera lié jusqu’à la fin.");
            case PROTECT -> game.rules().nightTactics()
                    ? List.of("Bloquez une attaque de Loup et recevez un indice si elle est repoussée.",
                            "Changez de cible par rapport à la nuit précédente.")
                    : List.of("Bloquez une attaque de Loup.", "Changez de cible par rapport à la nuit précédente.");
            case INSPECT -> List.of("Découvrez l’identité d’une personne.", "La révélation vous est réservée.");
            case WHITE_KILL -> List.of("Choisissez un autre Loup.", "Votre trahison reste secrète.");
            case HEAL -> List.of("Victime de la meute : " + game.name(game.wolfVictim()), "Une seule potion de vie pour la partie.");
            case POISON -> List.of("Éliminez une personne à l’aube.", "Le poison traverse les protections.");
            case RAVEN -> game.rules().nightTactics()
                    ? List.of("Deux voix pèseront contre cette cible.", "Elle recevra un avertissement privé à l’aube.")
                    : List.of("La prochaine mise aux voix comptera deux voix contre cette cible.");
            case SHOOT -> List.of("Désignez la personne que vous emporterez dans votre chute.");
            case SUCCESSOR -> List.of("Transmettez votre insigne à une personne encore en vie.");
            case REPRIEVE -> List.of("Épargnez une autre personne si le scrutin la condamne aujourd’hui.",
                    "Un seul sceau pour la partie. Le choix reste privé jusque-là.");
            case DEFY_RAVEN -> List.of("Annulez les deux voix du Corbeau.", "Vous perdez votre bulletin pour ce scrutin.");
        };
    }
    private void targets(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> selected) {
        if (!controller.current(game, token)) return;
        GuiMenu menu = controller.inventory(36, actionLabel(game, action)).botView("targets:" + action + ":" + selected);
        boolean showCounts = action == ActionType.PACK_VOTE
                || action == ActionType.VOTE && game.publicVote(controller.config().bool("public-vote", true));
        var counts = showCounts ? game.voteCounts() : Map.<UUID, Integer>of();
        int slot = 0;
        for (UUID target : game.eligibleTargets(player.getUniqueId(), action)) {
            if (selected.contains(target)) continue;
            List<String> lore = targetLore(player, game, action, target, selected, showCounts ? counts.getOrDefault(target, 0) : null);
            menu.button(slot, head(target, game.name(target), lore), e -> {
                if (!controller.current(game, token)) return;
                if (action == ActionType.VOTE || action == ActionType.PACK_VOTE) {
                    controller.submit(player, action, List.of(target), token);
                    if (action != ActionType.PACK_VOTE && controller.current(game, token)) targets(player, game, token, action, List.of());
                } else if (action == ActionType.CUPID && selected.isEmpty()) {
                    targets(player, game, token, action, List.of(target));
                } else {
                    List<UUID> targets = new ArrayList<>(selected); targets.add(target);
                    confirm(player, game, token, action, targets);
                }
            });
            menu.botControl(target.toString(), slot++);
        }
        menu.button(31, Material.ARROW, "Retour", List.of(), e -> actions(player)).botControl("back", 31); menu.open(player);
    }
    private List<String> targetLore(Player player, GameSession game, ActionType action, UUID target, List<UUID> selected, Integer votes) {
        List<String> lore = new ArrayList<>();
        if (votes != null) lore.add(votes + " voix");
        if (action == ActionType.PACK_VOTE) {
            List<String> voters = game.voteBallots().entrySet().stream()
                    .filter(entry -> target.equals(entry.getValue()))
                    .map(entry -> game.name(entry.getKey()))
                    .toList();
            if (!voters.isEmpty()) {
                lore.add("Choix de : " + String.join(", ", voters));
            }
        }
        if (selected.isEmpty()) lore.add(target.equals(game.selectedVote(player.getUniqueId()))
                ? "✓ Votre sélection actuelle" : action == ActionType.CUPID ? "Choisir le premier Amoureux" : "Cliquer pour sélectionner");
        else lore.add("Choisir le second Amoureux");
        return lore;
    }

    public void refreshPackVote(Player player) {
        GameSession game = controller.session();
        if (!game.availableActions(player.getUniqueId()).contains(ActionType.PACK_VOTE)) return;
        var inventory = player.getOpenInventory().getTopInventory();
        if (!(inventory.getHolder() instanceof GuiMenu menu) || !menu.botView().equals("targets:PACK_VOTE:[]")) return;
        var counts = game.voteCounts();
        for (UUID target : game.eligibleTargets(player.getUniqueId(), ActionType.PACK_VOTE)) {
            Integer slot = menu.botSlot(target.toString());
            if (slot != null) menu.updateLore(slot, targetLore(player, game, ActionType.PACK_VOTE, target, List.of(), counts.getOrDefault(target, 0)));
        }
    }
    private void confirm(Player player, GameSession game, ActionToken token, ActionType action, List<UUID> targets) {
        GuiMenu menu = controller.inventory(27, "Confirmer votre choix").botView("confirm:" + action + ":" + targets);
        String names = targets.stream().map(game::name).collect(java.util.stream.Collectors.joining(" et "));
        String decision = action == ActionType.DEFY_RAVEN ? "Échanger votre bulletin contre l’annulation des deux voix."
                : names.isEmpty() ? "Sauver la victime de la meute" : names;
        menu.button(11, Material.LIME_DYE, "Confirmer : " + label(action), List.of(decision), e -> {
            if (!controller.current(game, token)) return;
            player.closeInventory();
            if (controller.submit(player, action, targets, token) && !game.availableActions(player.getUniqueId()).isEmpty()) actions(player);
        });
        menu.botControl("confirm", 11);
        menu.button(15, Material.RED_DYE, "Annuler", List.of(), e -> actions(player)).botControl("back", 15); menu.open(player);
    }
    public void results(Player player) {
        GameSession game = controller.session();
        if (game.phase() != GamePhase.GAME_END || game.result() == null) return;
        if (game.result().outcome() == GameResult.Outcome.FORCED) return;
        GuiMenu menu = controller.inventory(36, "La chronique de cette partie"); int slot = 0;
        for (Participant participant : game.participants().values()) {
            menu.button(slot++, head(participant.id(), participant.name(), List.of(participant.role() == null ? "Spectateur" : controller.messages().roleName(participant.role()),
                participant.alive() ? "Survivant" : "Disparu", "Victoire du camp : " + (game.result() != null && game.result().winners().contains(participant.id()) ? "oui" : "non"),
                "Victoire individuelle : " + (game.result() != null && game.result().individualWinners().contains(participant.id()) ? "oui" : "non"))), null);
        }
        var result = game.result();
        String outcomeKey = result.outcome().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        String outcome = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(controller.messages().text("end." + outcomeKey));
        menu.button(28, Material.WRITTEN_BOOK, "La chronique", List.of(
                outcome, game.night() + (game.night() == 1 ? " nuit" : " nuits")), null);
        menu.button(31, Material.BARRIER, "Fermer", List.of(), e -> player.closeInventory()); menu.open(player);
    }
    private org.bukkit.inventory.ItemStack head(UUID id, String name, List<String> lore) {
        return controller.genericHead(id) ? GuiMenu.item(Material.PLAYER_HEAD, name, lore) : GuiMenu.head(id, name, lore);
    }
    private static String actionLabel(GameSession game, ActionType action) {
        return action == ActionType.VOTE && game.phase() == GamePhase.DAY_NOMINATION ? "Nommer en secret" : label(action);
    }
    static String label(ActionType action) { return switch (action) {
        case VOTE -> "Voter"; case CUPID -> "Lier deux Amoureux"; case PROTECT -> "Protéger"; case INSPECT -> "Observer les étoiles";
        case PACK_VOTE -> "Vote de la meute"; case WHITE_KILL -> "Trahir un Loup"; case HEAL -> "Potion de vie";
        case POISON -> "Potion de mort"; case RAVEN -> "Marquer de deux voix"; case SHOOT -> "Dernier tir"; case SUCCESSOR -> "Choisir le Capitaine";
        case REPRIEVE -> "Accorder le sursis";
        case DEFY_RAVEN -> "Contester le présage";
    }; }
    static Material icon(ActionType action) { return switch (action) {
        case VOTE, PACK_VOTE -> Material.PAPER; case CUPID -> Material.PINK_DYE; case PROTECT -> Material.SHIELD;
        case INSPECT -> Material.ENDER_EYE; case WHITE_KILL -> Material.WHITE_DYE; case HEAL -> Material.HONEY_BOTTLE;
        case POISON -> Material.SPIDER_EYE; case RAVEN -> Material.FEATHER; case SHOOT -> Material.BOW; case SUCCESSOR -> Material.GOLDEN_HELMET;
        case REPRIEVE -> Material.GOLD_NUGGET;
        case DEFY_RAVEN -> Material.SHEARS;
    }; }
}
