package fr.marcy.nocturne.game;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.gui.PlayerMenu;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.player.PlayerSnapshot;
import fr.marcy.nocturne.player.SnapshotStore;
import fr.marcy.nocturne.presentation.ArenaAtmosphere;
import fr.marcy.nocturne.presentation.ArenaAtmosphere.Scene;
import fr.marcy.nocturne.presentation.ArenaSoundtrack;
import fr.marcy.nocturne.presentation.LittleGirlPeek;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PaperLittleGirlScene;
import fr.marcy.nocturne.presentation.PhaseAnnouncements;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.presentation.PracticeHud;
import fr.marcy.nocturne.presentation.RoleRevealStage;
import fr.marcy.nocturne.presentation.VillagePanorama;
import fr.marcy.nocturne.presentation.VillageWaypoint;
import fr.marcy.nocturne.presentation.LocalResourcePack;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.world.ArenaManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** All world changes and rules advancement occur on Paper's primary thread. */
public final class GameController implements PlayerMenu.Context {
    private static final UUID RESOURCE_PACK_ID = UUID.fromString("ab3c7022-73f4-4a27-9fe5-cf55a8cafba9");
    private final JavaPlugin plugin;
    private final ConfigService config;
    private final MessageService messages;
    private final ArenaManager arena;
    private final ArenaAtmosphere atmosphere;
    private final ArenaSoundtrack soundtrack;
    private final VillagePanorama panorama;
    private final RoleRevealStage roleRevealStage;
    private final PaperLittleGirlScene littleGirlScene;
    private LittleGirlWindow littleGirlWindow;
    private record LittleGirlWindow(GameSession game, ActionToken actionToken, LittleGirlPeek.Window peek) {}
    private LocalResourcePack localPack;
    private final StatsService stats;
    private final SnapshotStore snapshotStore;
    private final PlayerMenu menu;
    private final NamespacedKey journalKey;
    private final Map<UUID, PlayerSnapshot> snapshots = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<UUID> failedRestores = new HashSet<>();
    private final Map<UUID,Integer> lastVoteTicks = new HashMap<>();
    private final java.util.Set<UUID> packLoaded = new java.util.HashSet<>();
    public boolean packLoaded(Player player) { return packLoaded.contains(player.getUniqueId()); }
    public void packLoaded(Player player, boolean loaded) { if (loaded) packLoaded.add(player.getUniqueId()); else packLoaded.remove(player.getUniqueId()); }
    public boolean isNocturnePack(UUID id) { return RESOURCE_PACK_ID.equals(id); }
    public void localPack(LocalResourcePack pack) { this.localPack = pack; }
    private final Map<UUID, Location> seats = new HashMap<>();
    private final Map<UUID, VillageWaypoint> waypoints = new HashMap<>();
    private final Map<UUID, TextDisplay> displays = new HashMap<>();
    private TextDisplay captainBadge;
    private UUID badgedMayor;
    private final BossBar clock = BossBar.bossBar(Component.text("Nocturne"), 1, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
    private GameSession session;
    private GameSession connectedTestSession;
    private boolean debateRoaming;
    private boolean localBotProfiles;
    private java.util.function.Predicate<UUID> connectedClient = id -> false;
    private Consumer<GameEvent> connectedTestEvents = event -> {};
    private Consumer<ConnectedAction> connectedTestActions = action -> {};
    private BukkitTask ticker;
    private BukkitTask finaleResults;
    private Consumer<Player> admin = p -> {};
    private java.util.function.BooleanSupplier practicing = () -> false;
    private Runnable beforeReset = () -> {};
    private Consumer<Player> leaveListener = p -> {};
    private int phaseDuration = 1;
    private boolean closed;
    private PhaseAnnouncements announcements = new PhaseAnnouncements();
    private boolean tieAnnounced;
    private ActionToken presentedToken;
    private GamePhase presentedPhase;
    private final Set<UUID> privateClockViewers = new HashSet<>();
    public record ChatContext(GameSession game, ActionToken token) {}
    /** Observation of an accepted action from the normal player interaction route. A null type means pass. */
    public record ConnectedAction(UUID actor, ActionType action, List<UUID> targets, ActionToken token) {
        public ConnectedAction { targets = List.copyOf(targets); }
    }
    private volatile ChatContext chatContext;
    public ChatContext chatContext() { return chatContext; }

    public GameController(JavaPlugin plugin, ConfigService config, MessageService messages, ArenaManager arena, StatsService stats) {
        this.plugin = plugin; this.config = config; this.messages = messages; this.arena = arena; this.stats = stats;
        this.messages.reducedMotion(this::reducedMotion);
        this.soundtrack = new ArenaSoundtrack(config, this::packLoaded);
        this.panorama = new VillagePanorama(plugin, messages, soundtrack, this::sound,
                () -> config.integer("effects-intensity", 1));
        this.roleRevealStage = new RoleRevealStage(plugin);
        this.atmosphere = new ArenaAtmosphere(plugin, arena, this::audience, this::sound, soundtrack,
                () -> config.integer("effects-intensity", 1), this::reducedMotion);
        this.snapshotStore = new SnapshotStore(plugin,config);
        this.journalKey = new NamespacedKey(plugin, "journal"); this.menu = new PlayerMenu(this);
        session = createSession();
        this.littleGirlScene = new PaperLittleGirlScene(plugin, new LittleGirlPeek.Access() {
            @Override public boolean eligible(LittleGirlPeek.Window window) {
                return currentLittleGirlWindow(window);
            }
            @Override public boolean wolfPresent(LittleGirlPeek.Window window, UUID wolf) {
                return currentLittleGirlWindow(window) && window.wolves().contains(wolf)
                        && littleGirlPackMember(littleGirlWindow.game(), wolf) && littleGirlPlayerPresent(wolf);
            }
            @Override public boolean requestVictimReplacement(LittleGirlPeek.Window window, UUID wolf) {
                if (!wolfPresent(window, wolf)) return false;
                LittleGirlWindow captured = littleGirlWindow;
                boolean accepted = captured.game().discoverLittleGirl(wolf, window.girl(), captured.actionToken());
                flush();
                return accepted;
            }
        }, this::littleGirlFeedback);
        plugin.getServer().getPluginManager().registerEvents(littleGirlScene, plugin);
        chatContext = new ChatContext(session,session.token());
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (closed) return;
            session.tick(); flush(); stats.tick(); updateClock(); updatePrivateClocks(); updateHolograms(); updateCaptainBadge();
            updateVillageWaypoints();
            int remaining = session.remainingSeconds();
            boolean closingCouncil = debateOpen() && remaining > 0 && remaining <= ArenaAtmosphere.COUNCIL_CALL_SECONDS;
            atmosphere.ambient(remaining, closingCouncil);
            if (closingCouncil) {
                boolean first = announcements.firstCouncilCall();
                atmosphere.councilCall(remaining, first);
                if (first) for (Player player : audience()) {
                    messages.send(player, "discussion.council-call", Map.of("seconds", remaining));
                }
            }
        }, 20L, 20L);
    }
    private GameSession createSession() {
        return new GameSession(config.rules(), System.nanoTime());
    }
    public JavaPlugin plugin() { return plugin; }
    @Override public JavaPlugin dialogPlugin() { return plugin; }
    public ConfigService config() { return config; }
    public MessageService messages() { return messages; }
    public ArenaManager arena() { return arena; }
    @Override public StatsService stats() { return stats; }
    public String villageChatName(Player player) {
        String key = "personal." + player.getUniqueId() + ".distinction";
        String title = stats.activeTitle(player.getUniqueId(), player.getName(), config.config().getString(key));
        return title == null ? player.getName() : player.getName() + " · " + title;
    }
    public GameSession session() { return session; }
    /** Rebuilds only an idle/lobby session so newly selected immutable rules take effect. */
    public void refreshLobbyRules() {
        if (session.phase() != GamePhase.IDLE && session.phase() != GamePhase.LOBBY) {
            throw new IllegalStateException("Le profil ne peut changer qu’au lobby.");
        }
        closeLittleGirlWindow();
        session = copyLobby(createSession(), session.participants().values());
    }
    public PlayerMenu menu() { return menu; }
    public void admin(Consumer<Player> opener) { admin = opener; }
    public void practicing(java.util.function.BooleanSupplier active) { practicing = active; }
    public PracticeHud practiceHud(Player player) {
        if (!lobby() || !managed(player.getUniqueId())) {
            throw new IllegalStateException("Le HUD de simulation nécessite un joueur du lobby.");
        }
        clearLandmark(player);
        clearPrivateClock(player);
        return new PracticeHud(player, clock,
                () -> !closed && player.isOnline() && managed(player.getUniqueId()));
    }
    public void beforeReset(Runnable hook) { beforeReset = Objects.requireNonNull(hook); }
    public void leaveListener(Consumer<Player> hook) { leaveListener = Objects.requireNonNull(hook); }
    public boolean connectedTest() { return session == connectedTestSession; }
    public void localBotProfiles(boolean enabled) { localBotProfiles = enabled; }
    @Override public boolean genericHead(UUID id) { return localBotProfiles; }
    public void connectedClients(java.util.function.Predicate<UUID> lookup) { connectedClient = Objects.requireNonNull(lookup); }
    @Override public boolean clientBot(Player player) { return connectedClient.test(player.getUniqueId()); }
    @Override public boolean canVisitPanorama(Player player) {
        Participant viewer = session.participants().get(player.getUniqueId());
        return !reducedMotion(player) && player.getGameMode() == GameMode.SPECTATOR && managed(player.getUniqueId())
                && (viewer == null || !viewer.alive()) && PhaseStatus.spectatorPanorama(session.phase())
                && !session.nightHidden() && arena.villageMap() && player.getWorld() == arena.world();
    }
    @Override public void visitPanorama(Player player) {
        GameSession game = session;
        ActionToken token = game.token();
        panorama.play(player, arena.panorama(), () -> current(game, token) && canVisitPanorama(player));
    }
    @Override public boolean canExploreVillage(Player player) {
        return managed(player.getUniqueId()) && arena.villageMap() && arena.ready()
                && (lobby() || seated(player.getUniqueId()) && canWalkDuringDebate(player.getLocation()));
    }
    @Override public List<ArenaManager.Landmark> landmarks() { return arena.landmarks(); }
    @Override public boolean selectLandmark(Player player, ArenaManager.Landmark landmark) {
        if (!canExploreVillage(player)) return false;
        Location target = arena.landmark(landmark);
        if (target == null || lobby() && !player.teleport(target)) {
            messages.send(player, "panorama.landmark-unavailable");
            return false;
        }
        if (lobby()) {
            messages.cinematic(player, "panorama.landmark-title", "panorama.landmark-subtitle",
                    Map.of("place", landmark.title), 2);
        } else {
            var waypoint = new VillageWaypoint(landmark, target);
            if (waypoint.show(player, messages)) waypoints.remove(player.getUniqueId());
            else waypoints.put(player.getUniqueId(), waypoint);
        }
        return true;
    }
    @Override public void clearLandmark(Player player) {
        if (waypoints.remove(player.getUniqueId()) != null && player.isOnline()) player.sendActionBar(Component.empty());
    }
    private void updateVillageWaypoints() {
        waypoints.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) return true;
            if (!debateOpen() || !canExploreVillage(player)) {
                player.sendActionBar(Component.empty());
                return true;
            }
            return entry.getValue().show(player, messages);
        });
    }
    private void clearVillageWaypoints() {
        for (UUID id : waypoints.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) player.sendActionBar(Component.empty());
        }
        waypoints.clear();
    }
    public void connectedTestEvents(Consumer<GameEvent> observer) { connectedTestEvents = Objects.requireNonNull(observer); }
    public void connectedTestActions(Consumer<ConnectedAction> observer) { connectedTestActions = Objects.requireNonNull(observer); }
    public void openAdmin(Player player) { if (player.hasPermission("nocturne.admin")) admin.accept(player); }
    public boolean lobby() { return session.phase() == GamePhase.IDLE || session.phase() == GamePhase.LOBBY; }
    public boolean current(GameSession game, ActionToken token) { return session == game && session.token().equals(token) && !closed; }
    public String phaseName() {
        return phaseName(session.phase());
    }
    public static String phaseName(GamePhase phase) {
        return switch(phase) {
            case IDLE -> "Repos"; case LOBBY -> "Préparation"; case ROLE_REVEAL -> "Votre identité";
            case NIGHT_TRANSITION -> "La nuit tombe"; case NIGHT_ACTIONS -> "Pouvoirs nocturnes";
            case DAWN -> "L'aube"; case MAYOR_ELECTION -> "Élection du Capitaine";
            case DAY_DISCUSSION -> "Discussion du village"; case DAY_NOMINATION -> "Nominations du Tribunal";
            case DAY_DEFENSE -> "Plaidoiries"; case DAY_VOTE -> "Vote du village";
            case VILLAGE_VERDICT -> "Grâce du Châtelain";
            case TIE_BREAK -> "Départage"; case SERVANT_CHOICE, DEATH_RESOLUTION -> "Dernières volontés";
            case GAME_END -> "Résultats"; case PAUSED -> "Partie en pause";
        };
    }
    public void onPlayerJoin(Player player) {
        UUID id = player.getUniqueId();
        if (config.autoJoinServer()) {
            join(player);
            return;
        }
        if (!lobby() && session.participants().containsKey(id)) {
            join(player);
        } else if (snapshotStore.has(id) || snapshots.containsKey(id)) {
            restore(player);
        }
    }

    public void commandJoin(Player player) {
        UUID id = player.getUniqueId();
        if (managed(id) && !failedRestores.contains(id)) {
            messages.send(player, Component.text("Vous êtes déjà dans Nocturne.", NamedTextColor.GOLD));
            return;
        }
        join(player);
    }

    public void commandLeave(Player player) {
        UUID id = player.getUniqueId();
        if (!managed(id) && !snapshotStore.has(id)) {
            messages.send(player, Component.text("Vous n’êtes pas dans Nocturne.", NamedTextColor.GRAY));
            return;
        }
        leaveListener.accept(player);
        quit(player);
        player.closeInventory();
        messages.clearTitles(player);
        if (restore(player)) messages.send(player, "lobby.left");
        updateVisibility();
    }

    public void join(Player player) {
        UUID id = player.getUniqueId();
        if (failedRestores.contains(id) && !restore(player)) return;
        if (!snapshots.containsKey(id)) {
            try {
                player.closeInventory();
                if (snapshotStore.has(id)) snapshotStore.restore(player);
                snapshots.put(id, snapshotStore.capture(player));
            } catch (IllegalStateException error) {
                messages.send(player, Component.text(error.getMessage(),NamedTextColor.RED));
                plugin.getLogger().severe("Entrée Nocturne refusée pour " + id + " : " + error.getMessage());
                return;
            }
            player.getInventory().clear();
        }
        Participant previous = session.participants().get(id);
        boolean rejoining = previous != null && !previous.connected();
        boolean needsSeat = rejoining && session.publiclyAlive(id) && !lobby() && session.phase() != GamePhase.GAME_END;
        if (needsSeat) {
            if (!rejoinAtSeat(session, player, seats.get(id))) {
                restore(player);
                updateVisibility();
                messages.send(player, "connection.seat-unavailable");
                return;
            }
        } else if (!session.join(id, player.getName()) && lobby()) messages.send(player,"lobby.full");
        giveJournal(player);
        Participant participant = session.participants().get(id);
        if (!lobby()) {
            if (participant != null && session.publiclyAlive(id)) {
                Location seat = seats.get(id);
                if (!needsSeat && seat != null) player.teleport(seat);
                player.setGameMode(GameMode.ADVENTURE);
                player.setCollidable(false);
            } else {
                placeSpectator(player);
            }
            if (arena.world() != null && !arena.controlsTime()
                    && player.getWorld() == arena.world()) player.setPlayerTime(nightHidden() ? 18000 : 1000, false);
        }
        if (lobby()) {
            var occupied = audience().stream().filter(other -> !other.getUniqueId().equals(id))
                    .map(Player::getLocation).toList();
            Location arrival = arena.lobbySpawnAwayFrom(occupied);
            if (arrival != null) player.teleport(arrival);
        }
        player.showBossBar(clock); updateVisibility(); flush();
        openLittleGirlWindow();
        offerPack(player);
        if (lobby()) messages.send(player,"lobby.welcome");
        else {
            if (participant == null && session.phase() != GamePhase.GAME_END) messages.send(player, "lobby.spectator");
            if (rejoining && participant.role() != null) messages.remindRole(player, participant.role());
            if (session.phase() == GamePhase.GAME_END) menu.results(player);
            else offerActionAccess(player);
        }
        updatePrivateClock(player);
    }
    private void giveJournal(Player player) {
        ItemStack item = new ItemStack(Material.COMPASS);
        var meta = item.getItemMeta();
        meta.displayName(messages.text("lobby.journal"));
        meta.lore(List.of(messages.text("lobby.journal-hint")));
        meta.getPersistentDataContainer().set(journalKey, PersistentDataType.BYTE, (byte)1); item.setItemMeta(meta);
        player.getInventory().setItem(0,item); player.setFoodLevel(20);
    }
    public boolean isJournal(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(journalKey, PersistentDataType.BYTE);
    }
    public void quit(Player player) {
        menu.closeActionDialog(player);
        roleRevealStage.stop(player.getUniqueId());
        clearLandmark(player);
        panorama.stop(player, false);
        soundtrack.stop(player);
        messages.clearTitles(player);
        clearPrivateClock(player);
        packLoaded.remove(player.getUniqueId());
        lastVoteTicks.remove(player.getUniqueId());
        if (lobby()) session.leaveLobby(player.getUniqueId()); else session.disconnect(player.getUniqueId());
        player.hideBossBar(clock); flush();
    }
    public void start(Player actor) {
        if (!actor.hasPermission("nocturne.admin") || !lobby()) return;
        if (practicing.getAsBoolean()) {
            messages.send(actor, Component.text("Terminez la préparation ou le test en cours avant de lancer une autre partie.", NamedTextColor.RED));
            return;
        }
        GameSession replacement;
        try {
            requireArena(session.participants().size());
            replacement = copyLobby(createSession(), session.participants().values());
            replacement.start(configuredRoleCounts());
        } catch (IllegalArgumentException | IllegalStateException invalid) { messages.send(actor, Component.text("Impossible de démarrer : " + invalid.getMessage(), NamedTextColor.RED)); return; }
        try {
            activate(replacement, false, null);
        } catch (RuntimeException error) {
            rollbackActivation(replacement, error);
            plugin.getLogger().log(Level.WARNING, "Impossible d'installer les joueurs dans l'arène.", error);
            messages.send(actor, "game.invalid", Map.of("reason", Objects.toString(error.getMessage(), "erreur d’arène")));
        }
    }

    /** Read-only launch requirements; the actual launch repeats them before assigning any roles. */
    public List<String> startProblems() {
        if (!lobby()) return List.of("Une partie est déjà en cours.");
        List<String> problems = new ArrayList<>();
        if (practicing.getAsBoolean()) problems.add("Terminez la préparation ou le test en cours.");
        try {
            requireArena(session.participants().size());
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            problems.add(invalid.getMessage());
        }
        try {
            GameSession next = copyLobby(createSession(), session.participants().values());
            problems.addAll(next.startProblems(configuredRoleCounts()));
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            problems.add("Configuration invalide : " + invalid.getMessage());
        }
        return List.copyOf(problems);
    }

    private Map<RoleId, Integer> configuredRoleCounts() {
        Map<RoleId, Integer> counts = new LinkedHashMap<>();
        for (var entry : config.roleCounts().entrySet()) {
            counts.put(RoleId.valueOf(entry.getKey().toUpperCase(java.util.Locale.ROOT).replace('-', '_')), entry.getValue());
        }
        return counts;
    }

    /** Launches the same arena game with a validated test roster and leaves the real statistics untouched. */
    public void startConnectedTest(Player actor, Set<UUID> roster, GameRules rules, Map<RoleId,Integer> counts,
                                   Map<UUID,RoleId> fixedRoles, long seed) {
        startConnectedTestInternal(actor, roster, rules, counts, fixedRoles, seed, false);
    }

    /** Six-human admin recipe. Its temporary role allowance is scoped to this connected test session. */
    public void startConnectedLittleGirlRecipe(Player actor, Set<UUID> roster, GameRules rules,
                                               Map<RoleId, Integer> counts, Map<UUID, RoleId> fixedRoles, long seed) {
        if (actor == null || roster == null || roster.size() != 6 || fixedRoles == null
                || fixedRoles.get(actor.getUniqueId()) != RoleId.LITTLE_GIRL
                || counts == null || counts.getOrDefault(RoleId.LITTLE_GIRL, 0) != 1
                || fixedRoles.values().stream().filter(RoleId.LITTLE_GIRL::equals).count() != 1) {
            throw new IllegalArgumentException("La recette D06 exige six humains, dont l’administrateur assigné à l’unique Petite Fille.");
        }
        GameRules recipeRules = rules.withRuleProfile(RuleProfile.THIERCELIEUX).withVillageModule(false);
        startConnectedTestInternal(actor, roster, recipeRules, counts, fixedRoles, seed, true);
    }

    private void startConnectedTestInternal(Player actor, Set<UUID> roster, GameRules rules,
                                            Map<RoleId,Integer> counts, Map<UUID,RoleId> fixedRoles,
                                            long seed, boolean littleGirlHumanRecipe) {
        if (closed || !actor.isOnline() || !actor.hasPermission("nocturne.admin") || !lobby()) {
            throw new IllegalStateException("Le lancement d’une partie de test nécessite un administrateur connecté et un lobby disponible.");
        }
        Set<UUID> expected = Set.copyOf(roster);
        UUID spectator = expected.contains(actor.getUniqueId()) ? null : actor.getUniqueId();
        Set<UUID> actual = new HashSet<>(session.participants().keySet());
        if (spectator != null) actual.remove(spectator);
        if (!expected.equals(actual)) throw new IllegalStateException("Les participants du lobby ne correspondent pas au roster du test.");
        for (UUID id : expected) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline() || !managed(id)) {
                throw new IllegalStateException("Tous les participants du test doivent être connectés au serveur et au lobby Nocturne.");
            }
        }
        requireArena(expected.size());
        List<Participant> players = session.participants().values().stream()
                .filter(participant -> expected.contains(participant.id()))
                .sorted(Comparator.comparing((Participant participant) -> participant.name(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Participant::id))
                .toList();
        GameSession replacement = copyLobby(new GameSession(rules, seed), players);
        if (littleGirlHumanRecipe) {
            replacement.startLittleGirlHumanRecipe(counts, fixedRoles);
        } else {
            replacement.start(counts, fixedRoles);
        }
        try { activate(replacement, true, spectator == null ? null : actor); }
        catch (RuntimeException error) {
            rollbackActivation(replacement, error);
            throw error;
        }
        if (littleGirlHumanRecipe) littleGirlScene.approveHumanRecipe();
    }

    private void rollbackActivation(GameSession replacement, RuntimeException error) {
        if (session != replacement) return;
        try { resetLobby(); }
        catch (RuntimeException cleanup) { error.addSuppressed(cleanup); }
    }

    private void requireArena(int size) {
        if (!arena.ready()) throw new IllegalStateException("Générez une arène ou configurez ses emplacements.");
        if (arena.spawns().size() < size) throw new IllegalStateException("Il n’y a pas assez d’emplacements dans l’arène.");
        arena.verifySeats();
    }

    private void placeSpectator(Player player) {
        player.setGameMode(GameMode.SPECTATOR);
        var destination = arena.spectatorSpawn();
        if (destination != null) player.teleport(destination);
    }

    private GameSession copyLobby(GameSession replacement, Collection<Participant> players) {
        for (Participant participant : players) {
            replacement.join(participant.id(), participant.name());
            replacement.ready(participant.id(), participant.ready());
        }
        return replacement;
    }

    private void activate(GameSession replacement, boolean test, Player spectator) {
        Map<Player, Location> destinations = new LinkedHashMap<>();
        int index = 0;
        for (Participant participant : replacement.participants().values()) {
            Player player = Bukkit.getPlayer(participant.id());
            if (player == null || !player.isOnline()) {
                throw new IllegalStateException(participant.name() + " n’est plus connecté.");
            }
            destinations.put(player, arena.spawn(index++));
        }
        teleportToSeats(destinations);

        closeLittleGirlWindow();
        session = replacement;
        debateRoaming = arena.villageMap() && config.bool("debate-roaming", false);
        connectedTestSession = test ? replacement : null;
        announcements = new PhaseAnnouncements(); tieAnnounced = false;
        seats.clear();
        config.set("runtime-session-active",true); config.saveConfig();
        for (var destination : destinations.entrySet()) {
            Player player = destination.getKey();
            seats.put(player.getUniqueId(), destination.getValue());
            if (!viewingConnectedAdminMenu(player)) player.closeInventory();
            player.setGameMode(GameMode.ADVENTURE); player.setFoodLevel(20);
            player.setCollidable(false); player.setFireTicks(0); player.setFallDistance(0);
            for (var effect : new ArrayList<>(player.getActivePotionEffects())) player.removePotionEffect(effect.getType());
        }
        for (Player observer : audience()) {
            if (observer != spectator && (!arena.importedVillage() || seats.containsKey(observer.getUniqueId()))) continue;
            if (!viewingConnectedAdminMenu(observer)) observer.closeInventory();
            placeSpectator(observer);
        }
        for (Player player : audience()) messages.send(player, "game.started");
        flush();
    }

    static void teleportToSeats(Map<Player, Location> destinations) {
        var moved = new LinkedHashMap<Player, Location>();
        try {
            for (var destination : destinations.entrySet()) {
                Player player = destination.getKey();
                Location origin = player.getLocation();
                Location seat = destination.getValue();
                if (!player.teleport(seat)) {
                    throw new IllegalStateException("Téléportation refusée pour " + player.getName() + ".");
                }
                moved.put(player, origin);
                if (!isAtSeat(player.getLocation(), seat)) {
                    throw new IllegalStateException("Téléportation redirigée pour " + player.getName() + ".");
                }
            }
        } catch (RuntimeException error) {
            for (var move : moved.sequencedEntrySet().reversed()) {
                try {
                    if (!move.getKey().teleport(move.getValue())) {
                        throw new IllegalStateException("Retour au lobby refusé pour " + move.getKey().getName() + ".");
                    }
                } catch (RuntimeException cleanup) {
                    error.addSuppressed(cleanup);
                }
            }
            throw error;
        }
    }
    public void pauseResume(Player actor) {
        if (!actor.hasPermission("nocturne.admin")) return;
        boolean resumed = session.phase() == GamePhase.PAUSED;
        boolean changed = resumed ? session.resume() : session.pause();
        flush();
        if (changed) {
            String key = resumed ? "game.resumed" : "game.paused";
            for (Player player : audience()) messages.send(player, key);
        }
    }
    public void forceStop() {
        boolean hadGame = session.phase() != GamePhase.IDLE;
        session.stop();
        beforeReset.run();
        flush();
        if (hadGame) {
            for (Player player : audience()) messages.send(player, "game.stopped");
        }
        resetLobby();
    }
    public void resetLobby() {
        if (closed) return;
        littleGirlScene.endHumanRecipe();
        closeLittleGirlWindow();
        cancelFinaleResults();
        roleRevealStage.clear();
        clearVillageWaypoints();
        panorama.stopAll(false);
        atmosphere.reset();
        if (arena.controlsTime()) setArenaTime(6000);
        announcements = new PhaseAnnouncements(); tieAnnounced = false;
        lastVoteTicks.clear();
        clearDisplays(); clearBadge(); seats.clear(); session.stop();
        beforeReset.run();
        session = createSession();
        connectedTestSession = null;
        debateRoaming = false;
        config.set("runtime-session-active",false); config.saveConfig();
        snapshots.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || !p.isOnline();
        });
        failedRestores.retainAll(snapshots.keySet());
        var arrivals = arena.lobbySpawns(snapshots.size()).iterator();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || !snapshots.containsKey(player.getUniqueId())) continue;
            player.closeInventory();
            messages.finishTitles(player);
            UUID id = player.getUniqueId();
            try {
                // No leave/rejoin: the capture committed before entering Nocturne
                // remains the recovery authority across successive games.
                snapshots.get(id).restoreForLobby(player, arrivals.hasNext() ? arrivals.next() : null);
                failedRestores.remove(id);
                soundtrack.stop(player);
                clearLandmark(player);
                clearPrivateClock(player);
                player.resetPlayerTime();
                if (!session.join(id, player.getName())) messages.send(player, "lobby.full");
                giveJournal(player);
                player.showBossBar(clock);
                messages.send(player, "lobby.welcome");
            } catch (RuntimeException error) {
                failedRestores.add(id);
                plugin.getLogger().log(Level.WARNING, "Retour au lobby incomplet pour " + id + "; capture conservée.", error);
                messages.send(player, Component.text("Votre état d’origine est conservé. Réessayez /nocturne leave lorsque la restauration est possible.", NamedTextColor.RED));
            }
        }
        updateVisibility(); flush();
    }
    public boolean submit(Player player, ActionType action, List<UUID> targets, ActionToken token) {
        boolean nomination = session.phase() == GamePhase.DAY_NOMINATION;
        UUID previousVote = action == ActionType.VOTE ? session.selectedVote(player.getUniqueId()) : null;
        boolean accepted = session.submit(player.getUniqueId(),action,targets,token);
        if (accepted) {
            if (connectedTest()) observe(connectedTestActions, new ConnectedAction(player.getUniqueId(), action, targets, token));
            sound(player,Sound.UI_BUTTON_CLICK,0.4f,1.3f);
            if (action == ActionType.VOTE && token.equals(session.token())) {
                UUID currentVote = session.selectedVote(player.getUniqueId());
                if (currentVote != null) {
                    messages.send(player, nomination ? "tribunal.selected" : "vote.selected", Map.of("player", session.name(currentVote)));
                } else if (previousVote != null) {
                    messages.send(player, "vote.canceled");
                } else {
                    messages.send(player, "game.action-accepted");
                }
            } else {
                messages.send(player,"game.action-accepted");
            }
        }
        flush(); return accepted;
    }
    @Override public boolean submitBuilding(Player player, ActionType action, VillageBuilding building,
                                             UUID applicant, ActionToken token) {
        boolean accepted = session.submitBuilding(player.getUniqueId(), action, building, applicant, token);
        if (accepted) {
            sound(player, Sound.UI_BUTTON_CLICK, 0.4f, 1.3f);
            messages.send(player, "game.action-accepted");
        }
        flush();
        return accepted;
    }
    @Override public boolean chooseRole(Player player, RoleId role, ActionToken token) {
        boolean accepted = session.chooseRole(player.getUniqueId(), role, token);
        if (accepted) {
            sound(player, Sound.UI_BUTTON_CLICK, 0.4f, 1.3f);
            messages.send(player, "game.action-accepted");
        }
        flush();
        return accepted;
    }
    @Override public void pass(Player player, ActionToken token) {
        if (session.pass(player.getUniqueId(), token)) {
            if (connectedTest()) observe(connectedTestActions, new ConnectedAction(player.getUniqueId(), null, List.of(), token));
            messages.send(player, "game.pass");
        }
        player.closeInventory();
        flush();
    }
    public void publicVote(Player actor, UUID target) {
        if (!canPublicVote(actor.getUniqueId())) return;
        int tick = Bukkit.getCurrentTick();
        if (tick - lastVoteTicks.getOrDefault(actor.getUniqueId(), -100) < 3) return;
        lastVoteTicks.put(actor.getUniqueId(), tick);
        submit(actor,ActionType.VOTE,List.of(target),session.token());
    }
    public boolean canPublicVote(UUID actor) {
        return session.publicVote(true) && session.availableActions(actor).contains(ActionType.VOTE);
    }
    public boolean managed(UUID id) { return snapshots.containsKey(id); }
    public boolean seated(UUID id) { return seated(session, id); }
    static boolean seated(GameSession game, UUID id) {
        Participant player = game.participants().get(id);
        return game.active() && player != null && game.publiclyAlive(id) && player.connected();
    }
    public boolean debateOpen() { return debateRoaming && session.phase() == GamePhase.DAY_DISCUSSION; }
    public boolean canWalkDuringDebate(Location destination) {
        return debateOpen() && arena.allowsDebateWalk(destination);
    }
    public Location seat(UUID id) { Location seat = seats.get(id); return seat == null ? null : seat.clone(); }
    public void flush() {
        chatContext = new ChatContext(session,session.token());
        var ballots = session.drainClosedBallots();
        if (!connectedTest()) stats.countBallots(ballots);
        List<GameEvent> events = session.drainEvents();
        announcements.observe(session.night(), events);
        for (GameEvent event : events) {
            if (connectedTest()) observe(connectedTestEvents, event);
            if (event.key().equals("return-lobby")) { resetLobby(); return; }
            if (event.key().equals("phase")) {
                // A dawn title follows the public deaths, including when resolution and dawn share a tick.
                if (session.phase() != GamePhase.DAWN || "DAWN".equals(event.values().get("phase"))) phaseChanged();
                continue;
            }
            if (event.key().equals("role")) {
                Player player = Bukkit.getPlayer(event.recipient()); Participant p = session.participants().get(event.recipient());
                if (player != null && managed(player.getUniqueId()) && p != null) {
                    messages.revealRole(player, p.role());
                    playPrivateCue(player, p.role().isWolf() ? "power_wolf" : "role_reveal",
                            Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 0.8f);
                    if (session.phase() == GamePhase.ROLE_REVEAL && player.getWorld() == arena.world()
                            && !reducedMotion(player) && config.integer("effects-intensity", 1) > 0) {
                        roleRevealStage.play(player, p.role(), packLoaded(player), session.remainingSeconds());
                    }
                    if (p.role().isWolf() && !reducedMotion(player) && config.integer("effects-intensity", 1) > 0) {
                        player.spawnParticle(Particle.ASH, player.getLocation().add(0, 0.85, 0),
                                14, 0.45, 0.45, 0.45, 0.01);
                    }
                } continue;
            }
            if (event.key().equals("death")) {
                UUID id = event.values().containsKey("uuid") ? UUID.fromString(event.values().get("uuid")) : findByName(event.values().get("player")); Player dead = id == null ? null : Bukkit.getPlayer(id);
                if (dead != null && managed(dead.getUniqueId())) {
                    menu.closeActionDialog(dead);
                    if (!viewingConnectedAdminMenu(dead)) dead.closeInventory();
                    dead.setGameMode(GameMode.SPECTATOR);
                    messages.cinematic(dead,"death.title","death.subtitle",Map.of(),3);
                    playPrivateCue(dead, "death", Sound.BLOCK_SOUL_SAND_BREAK, 0.45f, 0.75f);
                    if (config.integer("effects-intensity",1) > 0) for (Player viewer : audience()) {
                        if (viewer.getWorld() == dead.getWorld() && !reducedMotion(viewer)) {
                            viewer.spawnParticle(Particle.SOUL, dead.getLocation().add(0, 1, 0), 8, 0.3, 0.3, 0.3, 0.02);
                        }
                    }
                    if (arena.importedVillage()) placeSpectator(dead);
                }
                updateVisibility();
                if ("ABANDON".equals(event.values().get("cause"))) {
                    String abandonedName = event.values().getOrDefault("player", "");
                    for (Player viewer : audience()) messages.send(viewer, "connection.abandoned", Map.of("player", abandonedName));
                }
                if (!config.bool("reveal-dead-roles",true)) {
                    var visible = Map.of("player", event.values().getOrDefault("player", ""));
                    for (Player viewer : audience()) messages.send(viewer,"death.announced",visible);
                    continue;
                }
            }
            if (event.key().equals("vote") && !session.publicVote(config.bool("public-vote",true)) && event.recipient() == null) continue;
            if (event.key().equals("individual")) {
                UUID winner = event.values().containsKey("uuid") ? UUID.fromString(event.values().get("uuid")) : findByName(event.values().get("player"));
                if (winner != null && !connectedTest()) stats.individual(session,winner);
            }
            if (event.key().equals("game-end")) {
                if (!connectedTest()) stats.record(session);
                GameResult result = session.result();
                if (result != null && result.outcome() != GameResult.Outcome.FORCED) presentFinale(result);
            }
            if (event.key().equals("hunter-turn") || event.key().equals("successor-turn")
                    || event.key().equals("scapegoat-turn") || event.key().equals("spirit-dead-turn")
                    || event.key().equals("spirit-relay-turn")) {
                Player actor = Bukkit.getPlayer(event.recipient());
                if (actor != null && managed(actor.getUniqueId())) {
                    // Restores the connected client's action route after the death transition.
                    offerActionAccess(actor);
                }
            }
            Map<String,String> values = new HashMap<>(event.values());
            if (event.key().equals("game-end")) values.put("result",outcomeName(values.getOrDefault("result","DRAW")));
            if (values.containsKey("role")) try { values.put("role",messages.roleName(RoleId.valueOf(values.get("role")))); } catch (IllegalArgumentException ignored) { }
            if (event.recipient() != null) {
                Player player = Bukkit.getPlayer(event.recipient());
                if (player != null && managed(player.getUniqueId())) {
                    messages.send(player,"events." + event.key(),values);
                    String cue = switch (event.key()) {
                        case "guard-intercepted" -> "power_guard";
                        case "reprieve-granted", "reprieve-received" -> "power_guard";
                        case "raven-warning", "raven-marked" -> "power_raven";
                        case "inspect" -> "power_seer";
                        case "lovers" -> "power_lovers";
                        case "potion-life", "potion-death", "witch-warded" -> "power_witch";
                        default -> null;
                    };
                    if (cue != null) playPrivateCue(player, cue, Sound.BLOCK_NOTE_BLOCK_HARP, 0.38f, 0.8f);
                    if (event.key().equals("selection") || event.key().startsWith("pack-")) menu.refreshPackVote(player);
                }
            } else for (Player player : audience()) messages.send(player,"events." + event.key(),values);
        }
    }
    private void presentFinale(GameResult result) {
        Scene scene = switch (result.outcome()) {
            case VILLAGE -> Scene.VERDICT;
            case ANGEL, FLUTE_PLAYER, ABOMINABLE_SECTARIAN -> Scene.VERDICT;
            case WOLVES -> Scene.WOLVES;
            case WHITE_WOLF -> Scene.WHITE_WOLF;
            case LOVERS -> Scene.LOVERS;
            case DRAW, FORCED -> Scene.DRAW;
        };
        int seconds = session.remainingSeconds();
        int delay = ArenaAtmosphere.finaleResultsDelay(scene, seconds);
        String resultKey = result.outcome().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        atmosphere.play(scene, seconds);
        var delayed = new ArrayList<Player>();
        for (Player player : audience()) {
            UUID id = player.getUniqueId();
            boolean won = result.winners().contains(id) || result.individualWinners().contains(id);
            messages.cinematic(player, "end." + resultKey, won ? "end.you-won" : "end.you-lost", Map.of(), seconds);
            if (viewingConnectedAdminMenu(player)) continue;
            if (delay > 0 && atmosphere.canSeeFinale(player)) delayed.add(player);
            else menu.results(player);
        }
        openFinaleResults(delayed, delay);
    }

    private void openFinaleResults(List<Player> viewers, int delay) {
        cancelFinaleResults();
        if (viewers.isEmpty()) return;
        var game = session;
        var token = game.token();
        finaleResults = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            finaleResults = null;
            if (!current(game, token)) return;
            for (Player player : viewers) {
                if (Bukkit.getPlayer(player.getUniqueId()) == player && managed(player.getUniqueId())
                        && player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING) {
                    menu.results(player);
                }
            }
        }, delay);
    }

    private void cancelFinaleResults() {
        if (finaleResults == null) return;
        finaleResults.cancel();
        finaleResults = null;
    }
    private <T> void observe(Consumer<T> observer, T event) {
        try { observer.accept(event); }
        catch (RuntimeException error) { plugin.getLogger().log(Level.WARNING, "Observation du test connecté impossible", error); }
    }
    public static String outcomeName(String key) { return switch (key) {
        case "VILLAGE" -> "Victoire du Village"; case "WOLVES" -> "Victoire de la meute";
        case "WHITE_WOLF" -> "Victoire solitaire du Loup-Garou Blanc"; case "LOVERS" -> "Victoire des Amoureux";
        case "ANGEL" -> "Victoire de l’Ange";
        case "FLUTE_PLAYER" -> "Victoire du Joueur de Flûte";
        case "ABOMINABLE_SECTARIAN" -> "Victoire de l’Abominable Sectaire";
        case "FORCED" -> "Chronique interrompue"; default -> "Égalité";
    }; }
    private UUID findByName(String name) { return session.participants().values().stream().filter(p -> p.name().equals(name)).map(Participant::id).findFirst().orElse(null); }
    private List<? extends Player> audience() { return Bukkit.getOnlinePlayers().stream().filter(p -> managed(p.getUniqueId())).toList(); }
    private boolean viewingConnectedAdminMenu(Player player) {
        return player.hasPermission("nocturne.admin")
                && player.getOpenInventory().getTopInventory().getHolder() instanceof GuiMenu view && view.independent();
    }
    private void phaseChanged() {
        if (session.token().equals(presentedToken)) return;
        if (session.phase() == GamePhase.PAUSED) suspendLittleGirlWindow();
        else if (session.phase() != GamePhase.NIGHT_ACTIONS || session.turn() != NightTurn.PACK) closeLittleGirlWindow();
        panorama.stopAll(true);
        presentedToken = session.token();
        GamePhase phase = session.phase();
        if (phase != GamePhase.ROLE_REVEAL) roleRevealStage.clear();
        atmosphere.paused(phase == GamePhase.PAUSED);
        GamePhase publicPhase = PhaseStatus.publicPhase(phase);
        boolean privateWindow = PhaseStatus.privateWindow(phase);
        boolean samePrivatePhase = privateWindow && presentedPhase == publicPhase;
        if (debateRoaming && presentedPhase == GamePhase.DAY_DISCUSSION && phase != GamePhase.DAY_DISCUSSION) {
            clearVillageWaypoints();
            returnDebatersToSeats();
        }
        presentedPhase = publicPhase;
        clearDisplays(); phaseDuration = Math.max(1,session.phaseDuration());
        var viewers = audience();
        for (Player player : viewers) {
            menu.closeActionDialog(player);
            if (samePrivatePhase && !privateClockViewers.contains(player.getUniqueId())
                    && !PhaseStatus.playerCountdown(session, player.getUniqueId())) continue;
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof GuiMenu view) {
                if ("journal".equals(view.botView())) menu.open(player);
                else if (view.isPhaseBound()) player.closeInventory();
            }
        }
        if (phase == GamePhase.ROLE_REVEAL && announcements.firstAnnouncement(GamePhase.ROLE_REVEAL)) {
            atmosphere.play(Scene.INTRO, session.remainingSeconds());
        }
        if (publicPhase == GamePhase.NIGHT_TRANSITION && announcements.firstAnnouncement(GamePhase.NIGHT_TRANSITION)) {
            tieAnnounced = false;
            setArenaTime(18000);
            atmosphere.play(Scene.NIGHT, session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player,"night.title","night.subtitle",Map.of("night",session.night()),session.remainingSeconds());
            }
        }
        if (phase == GamePhase.DAWN && announcements.firstAnnouncement(GamePhase.DAWN)) {
            setArenaTime(1000);
            var victims = announcements.dawnVictims();
            atmosphere.dawn(session.remainingSeconds(),
                    victims.stream().map(victim -> seat(victim.id())).filter(Objects::nonNull).toList());
            String names = String.join(", ", victims.stream().map(PhaseAnnouncements.DawnVictim::name).toList());
            for (Player player : viewers) {
                messages.cinematic(player, "dawn.title", victims.isEmpty() ? "dawn.subtitle" : "dawn.vacant-seats",
                        Map.of(), session.remainingSeconds());
                if (victims.isEmpty()) messages.send(player, "dawn.peaceful");
                else messages.send(player, "dawn.victims", Map.of("players", names));
            }
        }
        if (phase == GamePhase.MAYOR_ELECTION || phase == GamePhase.DAY_VOTE) tieAnnounced = false;
        if (phase == GamePhase.MAYOR_ELECTION && announcements.firstAnnouncement(GamePhase.MAYOR_ELECTION)) {
            atmosphere.play(Scene.ELECTION, session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player, "election.title", "election.subtitle", Map.of(), session.remainingSeconds());
            }
        }
        if (phase == GamePhase.DAY_DISCUSSION && announcements.firstAnnouncement(GamePhase.DAY_DISCUSSION)) {
            var event = session.councilEvent();
            if (event == GameSession.CouncilEvent.CHANDELLES) setArenaTime(12600);
            atmosphere.play(event == GameSession.CouncilEvent.GRACE ? Scene.GRACE : Scene.DISCUSSION,
                    session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player, "discussion.title", debateOpen() ? "discussion.roaming" : "discussion.subtitle",
                        Map.of(), session.remainingSeconds());
                if (debateOpen() && seated(player.getUniqueId())) messages.send(player, "chat.whisper-hint");
            }
        }
        if (phase == GamePhase.DAY_NOMINATION && announcements.firstAnnouncement(GamePhase.DAY_NOMINATION)) {
            atmosphere.play(Scene.TRIBUNAL, session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player, "tribunal.title", "tribunal.subtitle", Map.of(), session.remainingSeconds());
            }
        }
        if (phase == GamePhase.DAY_DEFENSE && announcements.firstAnnouncement(GamePhase.DAY_DEFENSE)) {
            atmosphere.play(Scene.DEFENSE, session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player, "tribunal.defense-title",
                        session.canPlead(player.getUniqueId()) ? "tribunal.defense-speak" : "tribunal.defense-listen",
                        Map.of(), session.remainingSeconds());
            }
        }
        if (phase == GamePhase.DAY_VOTE && announcements.firstAnnouncement(GamePhase.DAY_VOTE)) {
            String votingMode = session.publicVote(config.bool("public-vote", true)) ? "vote.open-ballots" : "vote.secret-ballots";
            atmosphere.play(session.councilEvent() == GameSession.CouncilEvent.CHANDELLES
                    ? Scene.CANDLES : Scene.VOTE, session.remainingSeconds());
            for (Player player : viewers) {
                messages.cinematic(player,"vote.title","vote.subtitle",Map.of(),session.remainingSeconds());
                messages.send(player, votingMode);
            }
        }
        if (phase == GamePhase.TIE_BREAK && session.mayor() != null && !tieAnnounced) {
            tieAnnounced = true;
            for (Player player : viewers) messages.send(player, "vote.tie");
        }
        updateVisibility();
        for (Player player : viewers) {
            if (!viewingConnectedAdminMenu(player) && (!session.availableActions(player.getUniqueId()).isEmpty() || !session.variantChoices(player.getUniqueId()).isEmpty())) {
                if (privateWindow) sound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.45f, 1.15f);
                offerActionAccess(player);
            }
            updatePrivateClock(player);
        }
        updateClock(); updateHolograms(); updateCaptainBadge();
        openLittleGirlWindow();
    }
    private void openLittleGirlWindow() {
        GameSession game = session;
        if (game.phase() == GamePhase.PAUSED) return;
        ActionToken token = game.token();
        List<UUID> girls = game.participants().keySet().stream()
                .filter(id -> littleGirlEligible(game, token, id)).toList();
        if (girls.size() != 1) {
            closeLittleGirlWindow();
            return;
        }
        UUID girl = girls.getFirst();
        Set<UUID> wolves = game.participants().keySet().stream()
                .filter(id -> littleGirlWolfAligned(game, id)).collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (wolves.isEmpty()) {
            closeLittleGirlWindow();
            return;
        }
        var window = new LittleGirlPeek.Window(littleGirlWakeToken(game), girl, wolves);
        LittleGirlWindow existing = littleGirlWindow;
        boolean sameWake = existing != null && existing.game() == game && existing.peek().equals(window);
        LittleGirlPeek.Window activeWindow = sameWake ? existing.peek() : window;
        littleGirlWindow = new LittleGirlWindow(game, token, activeWindow);
        // No automatic approval: the optical prototype stays unavailable before its human recipe passes.
        if (!littleGirlScene.ensurePackWindow(activeWindow)) littleGirlWindow = null;
        else {
            Player player = Bukkit.getPlayer(girl);
            if (player != null && !sameWake) messages.send(player, Component.text(
                    "Pendant ce réveil collectif, utilisez la touche de main secondaire pour entrouvrir les yeux. Les Loups peuvent vous repérer.",
                    NamedTextColor.GRAY));
        }
    }
    static long littleGirlWakeToken(GameSession game) {
        UUID sessionId = game.sessionId();
        return sessionId.getMostSignificantBits() ^ Long.rotateLeft(sessionId.getLeastSignificantBits(), 17)
                ^ (game.night() * 0x9e3779b97f4a7c15L);
    }
    private boolean currentLittleGirlWindow(LittleGirlPeek.Window window) {
        LittleGirlWindow captured = littleGirlWindow;
        return captured != null && captured.peek() == window && current(captured.game(), captured.actionToken())
                && littleGirlEligible(captured.game(), captured.actionToken(), window.girl())
                && littleGirlPlayerPresent(window.girl());
    }
    private boolean littleGirlPlayerPresent(UUID id) {
        Player player = Bukkit.getPlayer(id);
        return player != null && player.isOnline() && managed(id) && seats.containsKey(id)
                && player.getWorld() == arena.world();
    }
    static boolean littleGirlEligible(GameSession game, ActionToken token, UUID girl) {
        if (game == null || token == null || !token.equals(game.token()) || !game.officialProfile()
                || game.phase() != GamePhase.NIGHT_ACTIONS || game.turn() != NightTurn.PACK
                || game.remainingSeconds() <= 0) return false;
        Participant participant = game.participants().get(girl);
        return participant != null && participant.alive() && participant.connected()
                && !participant.wolfAligned() && participant.powerRole() == RoleId.LITTLE_GIRL;
    }
    static boolean littleGirlPackMember(GameSession game, UUID wolf) {
        Participant participant = game.participants().get(wolf);
        return participant != null && participant.alive() && participant.connected() && participant.wolfAligned();
    }
    static boolean littleGirlWolfAligned(GameSession game, UUID wolf) {
        Participant participant = game.participants().get(wolf);
        return participant != null && participant.alive() && participant.wolfAligned();
    }
    private void littleGirlFeedback(Player player, PaperLittleGirlScene.Signal signal) {
        String text = switch (signal) {
            case PEEK_OPENED -> "Vous entrouvrez les yeux pour un bref aperçu. Utilisez la touche de main secondaire pour les refermer.";
            case PEEK_CLOSED -> "Vous refermez les yeux.";
            case GIRL_FOUND -> "Un Loup vous a repérée. Vos yeux se referment.";
            case WOLF_FOUND -> "Vous avez repéré la Petite Fille.";
            case REPLACEMENT_REQUESTED -> "Vous avez repéré la Petite Fille et demandé le remplacement de la victime.";
        };
        messages.send(player, Component.text(text, NamedTextColor.GRAY));
    }
    private void closeLittleGirlWindow() {
        littleGirlWindow = null;
        littleGirlScene.close();
    }
    private void suspendLittleGirlWindow() {
        LittleGirlWindow current = littleGirlWindow;
        if (current == null || current.game() != session) return;
        littleGirlWindow = new LittleGirlWindow(current.game(), session.token(), current.peek());
        littleGirlScene.suspendPackWindow();
    }
    private void returnDebatersToSeats() {
        for (var entry : seats.entrySet()) {
            UUID id = entry.getKey();
            Player player = Bukkit.getPlayer(id);
            if (player == null || !seated(id)) continue;
            if (!returnToSeat(player, entry.getValue())) messages.send(player, "discussion.seat-unavailable");
        }
    }
    static boolean returnToSeat(Player player, Location seat) {
        if (isAtSeat(player.getLocation(), seat)) return true;
        if (!player.teleport(seat) || !isAtSeat(player.getLocation(), seat)) return false;
        player.setFallDistance(0);
        return true;
    }

    static boolean rejoinAtSeat(GameSession game, Player player, Location seat) {
        return seat != null && returnToSeat(player, seat) && game.join(player.getUniqueId(), player.getName());
    }
    private static boolean isAtSeat(Location position, Location seat) {
        return Objects.equals(position.getWorld(), seat.getWorld())
                && position.toVector().distanceSquared(seat.toVector()) <= 0.01;
    }
    private void setArenaTime(long time) {
        if (arena.world() == null) return;
        if (arena.controlsTime()) arena.world().setTime(time);
        else for (Player player : audience()) if (player.getWorld() == arena.world()) player.setPlayerTime(time,false);
    }
    private boolean nightHidden() {
        return session.nightHidden();
    }
    private void updateVisibility() {
        var players = audience();
        for (Player viewer : players) {
            for (Player other : players) {
                if (viewer == other) continue;
                boolean hide = hiddenFrom(session, viewer.getUniqueId(), other.getUniqueId());
                if (hide) viewer.hidePlayer(plugin,other); else viewer.showPlayer(plugin,other);
            }
        }
    }
    static boolean hiddenFrom(GameSession game, UUID viewer, UUID target) {
        boolean inLobby = game.phase() == GamePhase.IDLE || game.phase() == GamePhase.LOBBY;
        Participant observer = game.participants().get(viewer);
        boolean observing = game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.BAKER
                && game.remainingSeconds() > 0 && observer != null && observer.alive() && observer.connected()
                && game.bakerObserver().filter(viewer::equals).isPresent();
        return !inLobby && game.publiclyAlive(viewer)
                && (game.nightHidden() && !observing || !game.publiclyAlive(target));
    }
    private void updateClock() {
        GamePhase phase = session.phase();
        boolean timed = PhaseStatus.publicCountdown(phase);
        String name = PhaseStatus.publicPhase(phase) == GamePhase.NIGHT_TRANSITION
                ? "Nuit " + session.night() + " · Le village dort" : phaseName();
        Component label = timed ? messages.status(name, session.remainingSeconds()) : Component.text(name);
        clock.name(label.color(TextColor.color(PhaseStatus.privateWindow(phase) ? 0xa6bae8 : 0xe5b95b)));
        clock.progress(timed ? Math.min(1,Math.max(0,(float)session.remainingSeconds()/phaseDuration)) : 1);
        clock.color(switch (phase) {
            case NIGHT_TRANSITION, NIGHT_ACTIONS -> BossBar.Color.BLUE;
            case SERVANT_CHOICE, DEATH_RESOLUTION -> BossBar.Color.RED;
            case PAUSED -> BossBar.Color.PURPLE;
            default -> BossBar.Color.YELLOW;
        });
    }
    private void offerActionAccess(Player player) {
        var available = session.availableActions(player.getUniqueId());
        boolean roleChoice = session.pendingRoleChoice(player.getUniqueId());
        boolean variant = !session.variantChoices(player.getUniqueId()).isEmpty();
        if (viewingConnectedAdminMenu(player) || (!roleChoice && !variant && available.isEmpty())) return;
        boolean posthumous = player.getGameMode() == GameMode.SPECTATOR
                && (available.contains(ActionType.SHOOT) || available.contains(ActionType.SUCCESSOR) || variant);
        if (clientBot(player) || posthumous) {
            if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof GuiMenu view)
                    || !(roleChoice ? "role-choices" : variant ? "variant-choices" : "actions").equals(view.botView())) menu.actions(player);
        } else if (!PhaseStatus.privateWindow(session.phase())) {
            player.sendActionBar(messages.text("game.journal-action"));
        }
    }

    private void updatePrivateClocks() {
        if (PhaseStatus.privateWindow(session.phase()) || !privateClockViewers.isEmpty()) {
            for (Player player : audience()) updatePrivateClock(player);
        }
    }
    private void updatePrivateClock(Player player) {
        if (PhaseStatus.privateWindow(session.phase()) && PhaseStatus.playerCountdown(session, player.getUniqueId())) {
            privateClockViewers.add(player.getUniqueId());
            messages.turnStatus(player, session.remainingSeconds());
        } else clearPrivateClock(player);
    }
    private void clearPrivateClock(Player player) {
        if (privateClockViewers.remove(player.getUniqueId()) && player.isOnline()) player.sendActionBar(Component.empty());
    }
    private void updateHolograms() {
        boolean defense = session.phase() == GamePhase.DAY_DEFENSE;
        boolean publicVote = session.publicVote(config.bool("public-vote",true))
                && (session.phase() == GamePhase.DAY_VOTE || session.phase() == GamePhase.MAYOR_ELECTION || session.phase() == GamePhase.TIE_BREAK);
        if (!publicVote && !defense) { clearDisplays(); return; }
        Map<UUID,Integer> counts = session.voteCounts();
        displays.entrySet().removeIf(entry -> {
            if (!counts.containsKey(entry.getKey())) {
                if (entry.getValue() != null && entry.getValue().isValid()) entry.getValue().remove();
                return true;
            }
            return false;
        });
        int maximum = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (var count : counts.entrySet()) {
            UUID candidate = count.getKey();
            Location seat = seats.get(candidate); if (seat == null) continue;
            TextDisplay display = displays.get(candidate);
            if (display == null || !display.isValid()) {
                display = seat.getWorld().spawn(seat.clone().add(0,2.6,0),TextDisplay.class, entity -> { entity.setPersistent(false); entity.setBillboard(Display.Billboard.CENTER); entity.setSeeThrough(false); entity.setShadowed(true); });
                displays.put(candidate,display);
            }
            int n = count.getValue();
            String hologramText = defense ? "◇ Finaliste" : (n > 0 && n == maximum ? "◆ " : "") + n + " voix";
            if (candidate.equals(session.mayor())) hologramText += " ✦";
            Component text = Component.text(hologramText, defense || n > 0 && n == maximum ? NamedTextColor.GOLD : NamedTextColor.GRAY);
            if (!text.equals(display.text())) display.text(text);
        }
    }
    private void updateCaptainBadge() {
        UUID mayor = session.mayor(); Location seat = mayor == null ? null : seats.get(mayor);
        if (seat == null || nightHidden() || lobby() || session.phase() == GamePhase.GAME_END) { clearBadge(); return; }
        if (mayor.equals(badgedMayor) && captainBadge != null && captainBadge.isValid()) return;
        clearBadge(); badgedMayor = mayor;
        captainBadge = seat.getWorld().spawn(seat.clone().add(0,2.25,0),TextDisplay.class, entity -> {
            entity.setPersistent(false); entity.setBillboard(Display.Billboard.CENTER); entity.setShadowed(true);
            entity.text(Component.text("✦ Capitaine",NamedTextColor.GOLD));
        });
    }
    private void clearBadge() { if (captainBadge != null) captainBadge.remove(); captainBadge = null; badgedMayor = null; }
    private void clearDisplays() { for (TextDisplay display : displays.values()) display.remove(); displays.clear(); }
    public void sound(Player player, Sound sound, float volume, float pitch) {
        if (config.bool("sounds",true) && config.bool("personal." + player.getUniqueId() + ".sounds",true)) player.playSound(player.getLocation(),sound,volume,pitch);
    }
    private void playPrivateCue(Player player, String clip, Sound fallback, float volume, float pitch) {
        if (soundtrack.supported(player)) soundtrack.play(player, clip, SoundCategory.PLAYERS, volume);
        else sound(player, fallback, volume, pitch);
    }
    private void offerPack(Player player) {
        String url = config.config().getString("resource-pack.url", "");
        String hash = config.config().getString("resource-pack.sha1", "");
        Component description = Component.text("Ambiances et illustrations de Nocturne");
        if (config.bool("resource-pack.enabled", false) && url.startsWith("https://") && hash.matches("[a-fA-F0-9]{40}")) {
            player.setResourcePack(RESOURCE_PACK_ID, url, java.util.HexFormat.of().parseHex(hash), description, false);
        } else if (localPack != null) {
            player.setResourcePack(RESOURCE_PACK_ID, localPack.url(), localPack.digest(), description, false);
        }
    }
    public boolean requiresPack() {
        return config.bool("resource-pack.enabled", false) && config.bool("resource-pack.required", false)
                && config.config().getString("resource-pack.url", "").startsWith("https://")
                && config.config().getString("resource-pack.sha1", "").matches("[a-fA-F0-9]{40}");
    }
    public boolean restore(Player player) {
        panorama.stop(player, false);
        soundtrack.stop(player);
        UUID id = player.getUniqueId();
        boolean restored = true;
        if (snapshots.containsKey(id) || snapshotStore.has(id)) {
            try {
                snapshotStore.restore(player);
                snapshots.remove(id);
                packLoaded.remove(id);
            } catch (IllegalStateException error) {
                restored = false;
                failedRestores.add(id);
                plugin.getLogger().severe("Restauration conservée pour " + id + " : " + error.getMessage());
                messages.send(player, Component.text("Votre état d’origine est conservé. Réessayez /nocturne leave lorsque la restauration est possible.", NamedTextColor.RED));
            }
        }
        if (restored) failedRestores.remove(id);
        clearLandmark(player);
        clearPrivateClock(player);
        player.hideBossBar(clock); player.resetPlayerTime();
        for (Player other : Bukkit.getOnlinePlayers()) { player.showPlayer(plugin,other); other.showPlayer(plugin,player); }
        return restored;
    }
    private boolean reducedMotion(Player player) {
        return config.bool("personal." + player.getUniqueId() + ".reduced-motion", false);
    }
    public void shutdown() {
        closed = true; if (ticker != null) ticker.cancel(); session.stop(); clearDisplays(); clearBadge();
        littleGirlScene.endHumanRecipe();
        closeLittleGirlWindow();
        cancelFinaleResults();
        roleRevealStage.clear();
        atmosphere.reset();
        panorama.stopAll(false);
        stats.flushVotes();
        for (Player player : Bukkit.getOnlinePlayers()) { menu.closeActionDialog(player); player.closeInventory(); restore(player); }
        seats.clear(); arena.close();
    }
}
