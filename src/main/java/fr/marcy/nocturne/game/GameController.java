package fr.marcy.nocturne.game;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.gui.PlayerMenu;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.player.PlayerSnapshot;
import fr.marcy.nocturne.player.SnapshotStore;
import fr.marcy.nocturne.presentation.MessageService;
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
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** All world changes and rules advancement occur on Paper's primary thread. */
public final class GameController implements PlayerMenu.Context {
    private final JavaPlugin plugin;
    private final ConfigService config;
    private final MessageService messages;
    private final ArenaManager arena;
    private final StatsService stats;
    private final SnapshotStore snapshotStore;
    private final PlayerMenu menu;
    private final NamespacedKey journalKey;
    private final Map<UUID, PlayerSnapshot> snapshots = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID,Integer> lastVoteTicks = new HashMap<>();
    private final java.util.Set<UUID> packLoaded = new java.util.HashSet<>();
    public boolean packLoaded(Player player) { return packLoaded.contains(player.getUniqueId()); }
    public void packLoaded(Player player, boolean loaded) { if (loaded) packLoaded.add(player.getUniqueId()); else packLoaded.remove(player.getUniqueId()); }
    private final Map<UUID, Location> seats = new HashMap<>();
    private final Map<UUID, TextDisplay> displays = new HashMap<>();
    private TextDisplay captainBadge;
    private UUID badgedMayor;
    private final BossBar clock = BossBar.bossBar(Component.text("Nocturne"), 1, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
    private GameSession session;
    private GameSession connectedTestSession;
    private boolean localBotProfiles;
    private Consumer<GameEvent> connectedTestEvents = event -> {};
    private Consumer<ConnectedAction> connectedTestActions = action -> {};
    private BukkitTask ticker;
    private Consumer<Player> admin = p -> {};
    private java.util.function.BooleanSupplier practicing = () -> false;
    private Runnable beforeReset = () -> {};
    private Consumer<Player> leaveListener = p -> {};
    private int phaseDuration = 1;
    private boolean closed;
    private boolean nightDeaths;
    private int peacefulDawnNight = -1;
    private boolean tieAnnounced;
    private ActionToken presentedToken;
    public record ChatContext(GameSession game, ActionToken token) {}
    /** Observation of an accepted action from the normal player interaction route. A null type means pass. */
    public record ConnectedAction(UUID actor, ActionType action, List<UUID> targets, ActionToken token) {
        public ConnectedAction { targets = List.copyOf(targets); }
    }
    private volatile ChatContext chatContext;
    public ChatContext chatContext() { return chatContext; }

    public GameController(JavaPlugin plugin, ConfigService config, MessageService messages, ArenaManager arena, StatsService stats) {
        this.plugin = plugin; this.config = config; this.messages = messages; this.arena = arena; this.stats = stats;
        this.snapshotStore = new SnapshotStore(plugin,config);
        this.journalKey = new NamespacedKey(plugin, "journal"); this.menu = new PlayerMenu(this);
        session = createSession();
        chatContext = new ChatContext(session,session.token());
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (closed) return;
            session.tick(); flush(); updateClock(); updateHolograms(); updateCaptainBadge();
        }, 20L, 20L);
    }
    private GameSession createSession() {
        Map<String,Integer> timers = new LinkedHashMap<>();
        for (String key : List.of("role-reveal","night-transition","cupid","guard","seer","pack","white-wolf","witch","raven","dawn","mayor-election","day-discussion","day-vote","tie-break","shoot","successor","game-end")) {
            int fallback = switch (key) {
                case "role-reveal" -> 12; case "night-transition", "dawn" -> 8;
                case "pack" -> 30; case "witch", "tie-break", "game-end" -> 20;
                case "mayor-election" -> 45; case "day-discussion" -> 120; case "day-vote" -> 75; default -> 15;
            };
            timers.put(key, config.integer("timers." + key, fallback));
        }
        return new GameSession(new GameRules(timers, config.integer("minimum-players",6), config.integer("reconnect-grace-seconds",60)), System.nanoTime());
    }
    public JavaPlugin plugin() { return plugin; }
    public ConfigService config() { return config; }
    public MessageService messages() { return messages; }
    public ArenaManager arena() { return arena; }
    public StatsService stats() { return stats; }
    public GameSession session() { return session; }
    public PlayerMenu menu() { return menu; }
    public void admin(Consumer<Player> opener) { admin = opener; }
    public void practicing(java.util.function.BooleanSupplier active) { practicing = active; }
    public void beforeReset(Runnable hook) { beforeReset = Objects.requireNonNull(hook); }
    public void leaveListener(Consumer<Player> hook) { leaveListener = Objects.requireNonNull(hook); }
    public boolean connectedTest() { return session == connectedTestSession; }
    public void localBotProfiles(boolean enabled) { localBotProfiles = enabled; }
    @Override public boolean genericHead(UUID id) { return localBotProfiles; }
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
            case DAY_DISCUSSION -> "Discussion du village"; case DAY_VOTE -> "Vote du village";
            case TIE_BREAK -> "Départage"; case DEATH_RESOLUTION -> "Dernières volontés";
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
        if (managed(player.getUniqueId())) {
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
        if (!seated(id)) {
            if (restore(player)) {
                messages.send(player, Component.text("Vous avez quitté Nocturne.", NamedTextColor.GRAY));
            } else {
                snapshots.remove(id);
                packLoaded.remove(id);
                player.getInventory().clear();
                if (arena.lobbySpawn() != null && Objects.equals(player.getWorld(), arena.lobbySpawn().getWorld())) {
                    player.teleport(arena.lobbySpawn());
                }
            }
        }
        updateVisibility();
    }

    public void join(Player player) {
        UUID id = player.getUniqueId();
        if (!snapshots.containsKey(id)) {
            try {
                if (snapshotStore.has(id)) snapshotStore.restore(player);
                snapshots.put(id, snapshotStore.capture(player));
            } catch (IllegalStateException error) {
                messages.send(player, Component.text(error.getMessage(),NamedTextColor.RED));
                plugin.getLogger().severe("Entrée Nocturne refusée pour " + id + " : " + error.getMessage());
                return;
            }
            player.getInventory().clear();
        }
        if (!session.join(id, player.getName()) && lobby()) messages.send(player,"lobby.full");
        giveJournal(player);
        Participant participant = session.participants().get(id);
        if (!lobby()) {
            if (participant != null && participant.alive()) {
                Location seat = seats.get(id); if (seat != null) player.teleport(seat);
                player.setGameMode(GameMode.ADVENTURE);
            } else {
                player.setGameMode(GameMode.SPECTATOR);
                if (arena.center() != null) player.teleport(arena.center().clone().add(0,4,0));
            }
        }
        if (arena.lobbySpawn() != null && lobby()) player.teleport(arena.lobbySpawn());
        player.showBossBar(clock); updateVisibility(); flush();
        offerPack(player);
        if (lobby()) messages.send(player,"lobby.welcome");
        else if (!session.availableActions(id).isEmpty()) menu.actions(player);
    }
    private void giveJournal(Player player) {
        ItemStack item = new ItemStack(Material.COMPASS);
        var meta = item.getItemMeta(); meta.displayName(Component.text("Journal de Nocturne", NamedTextColor.GOLD));
        meta.getPersistentDataContainer().set(journalKey, PersistentDataType.BYTE, (byte)1); item.setItemMeta(meta);
        player.getInventory().setItem(0,item); player.setFoodLevel(20);
    }
    public boolean isJournal(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(journalKey, PersistentDataType.BYTE);
    }
    public void quit(Player player) {
        messages.clearTitles(player);
        packLoaded.remove(player.getUniqueId());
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
            Map<RoleId,Integer> counts = new LinkedHashMap<>();
            for (var entry : config.roleCounts().entrySet()) counts.put(RoleId.valueOf(entry.getKey().toUpperCase(java.util.Locale.ROOT).replace('-','_')),entry.getValue());
            replacement.start(counts);
        } catch (IllegalArgumentException | IllegalStateException invalid) { messages.send(actor, Component.text("Impossible de démarrer : " + invalid.getMessage(), NamedTextColor.RED)); return; }
        activate(replacement, false, null);
    }

    /** Launches the same arena game with a validated test roster and leaves the real statistics untouched. */
    public void startConnectedTest(Player actor, Set<UUID> roster, GameRules rules, Map<RoleId,Integer> counts,
                                   Map<UUID,RoleId> fixedRoles, long seed) {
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
        replacement.start(counts, fixedRoles);
        try { activate(replacement, true, spectator == null ? null : actor); }
        catch (RuntimeException error) {
            try { resetLobby(); }
            catch (RuntimeException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    private void requireArena(int size) {
        if (!arena.ready()) throw new IllegalStateException("Générez une arène ou configurez ses emplacements.");
        if (arena.spawns().size() < size) throw new IllegalStateException("Il n’y a pas assez d’emplacements dans l’arène.");
    }

    private GameSession copyLobby(GameSession replacement, Collection<Participant> players) {
        for (Participant participant : players) {
            replacement.join(participant.id(), participant.name());
            replacement.ready(participant.id(), participant.ready());
        }
        return replacement;
    }

    private void activate(GameSession replacement, boolean test, Player spectator) {
        session = replacement;
        connectedTestSession = test ? replacement : null;
        nightDeaths = false; peacefulDawnNight = -1; tieAnnounced = false;
        seats.clear(); int index = 0;
        config.set("runtime-session-active",true); config.saveConfig();
        for (Participant participant : session.participants().values()) {
            Location seat = arena.spawn(index++); seats.put(participant.id(),seat);
            Player player = Bukkit.getPlayer(participant.id());
            if (player != null) {
                if (!viewingConnectedAdminMenu(player)) player.closeInventory();
                if (!player.teleport(seat) && test) throw new IllegalStateException("Téléportation refusée pour " + participant.name() + ".");
                player.setGameMode(GameMode.ADVENTURE); player.setFoodLevel(20);
                player.setCollidable(false); player.setFireTicks(0); player.setFallDistance(0);
                for (var effect : new ArrayList<>(player.getActivePotionEffects())) player.removePotionEffect(effect.getType());
            }
        }
        if (spectator != null && managed(spectator.getUniqueId())) {
            if (!viewingConnectedAdminMenu(spectator)) spectator.closeInventory();
            spectator.setGameMode(GameMode.SPECTATOR);
            Location center = arena.center();
            if (center != null) spectator.teleport(center.clone().add(0,4,0));
        }
        for (Player player : audience()) messages.send(player, "game.started");
        flush();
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
        nightDeaths = false; peacefulDawnNight = -1; tieAnnounced = false;
        clearDisplays(); clearBadge(); seats.clear(); session.stop();
        beforeReset.run();
        session = createSession();
        connectedTestSession = null;
        config.set("runtime-session-active",false); config.saveConfig();
        snapshots.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || !p.isOnline();
        });
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || !snapshots.containsKey(player.getUniqueId())) continue;
            player.closeInventory();
            messages.finishTitles(player);
            if (restore(player)) {
                join(player);
            } else {
                if (player.getGameMode() == GameMode.SPECTATOR) player.setGameMode(GameMode.ADVENTURE);
                if (arena.lobbySpawn() != null) player.teleport(arena.lobbySpawn());
                giveJournal(player);
                session.join(player.getUniqueId(), player.getName());
                player.showBossBar(clock);
            }
        }
        updateVisibility(); flush();
    }
    public boolean submit(Player player, ActionType action, List<UUID> targets, ActionToken token) {
        UUID previousVote = action == ActionType.VOTE ? session.selectedVote(player.getUniqueId()) : null;
        boolean accepted = session.submit(player.getUniqueId(),action,targets,token);
        if (accepted) {
            if (connectedTest()) observe(connectedTestActions, new ConnectedAction(player.getUniqueId(), action, targets, token));
            else if (action == ActionType.VOTE && session.selectedVote(player.getUniqueId()) != null) stats.vote(player.getUniqueId());
            sound(player,Sound.UI_BUTTON_CLICK,0.4f,1.3f);
            if (action == ActionType.VOTE) {
                UUID currentVote = session.selectedVote(player.getUniqueId());
                if (currentVote != null) {
                    messages.send(player, "vote.selected", Map.of("player", session.name(currentVote)));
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
    @Override public void pass(Player player, ActionToken token) {
        if (session.pass(player.getUniqueId(), token) && connectedTest()) {
            observe(connectedTestActions, new ConnectedAction(player.getUniqueId(), null, List.of(), token));
        }
        player.closeInventory();
        flush();
    }
    public void publicVote(Player actor, UUID target) {
        int tick = Bukkit.getCurrentTick();
        if (tick - lastVoteTicks.getOrDefault(actor.getUniqueId(), -100) < 3) return;
        lastVoteTicks.put(actor.getUniqueId(), tick);
        if (session.availableActions(actor.getUniqueId()).contains(ActionType.VOTE)) submit(actor,ActionType.VOTE,List.of(target),session.token());
    }
    public boolean managed(UUID id) { return snapshots.containsKey(id); }
    public boolean seated(UUID id) { Participant p = session.participants().get(id); return !lobby() && session.phase() != GamePhase.GAME_END && p != null && p.alive() && p.connected(); }
    public Location seat(UUID id) { Location seat = seats.get(id); return seat == null ? null : seat.clone(); }
    public void flush() {
        chatContext = new ChatContext(session,session.token());
        List<GameEvent> events = session.drainEvents();
        for (GameEvent event : events) {
            if (event.key().equals("death")) nightDeaths = true;
        }
        for (GameEvent event : events) {
            if (connectedTest()) observe(connectedTestEvents, event);
            if (event.key().equals("return-lobby")) { resetLobby(); return; }
            if (event.key().equals("phase")) { phaseChanged(); continue; }
            if (event.key().equals("role")) {
                Player player = Bukkit.getPlayer(event.recipient()); Participant p = session.participants().get(event.recipient());
                if (player != null && managed(player.getUniqueId()) && p != null) {
                    messages.revealRole(player, p.role());
                    sound(player,Sound.BLOCK_AMETHYST_BLOCK_CHIME,0.7f,0.8f);
                } continue;
            }
            if (event.key().equals("death")) {
                UUID id = event.values().containsKey("uuid") ? UUID.fromString(event.values().get("uuid")) : findByName(event.values().get("player")); Player dead = id == null ? null : Bukkit.getPlayer(id);
                if (dead != null && managed(dead.getUniqueId())) {
                    if (!viewingConnectedAdminMenu(dead)) dead.closeInventory();
                    dead.setGameMode(GameMode.SPECTATOR);
                    messages.title(dead,"death.title","death.subtitle",Map.of());
                    if (config.integer("effects-intensity",1) > 0) dead.getWorld().spawnParticle(Particle.SOUL,dead.getLocation().add(0,1,0),8,0.3,0.3,0.3,0.02);
                }
                updateVisibility();
                if ("ABANDON".equals(event.values().get("cause"))) {
                    String abandonedName = event.values().getOrDefault("player", "");
                    for (Player viewer : audience()) messages.send(viewer, "connection.abandoned", Map.of("player", abandonedName));
                }
                if (!config.bool("reveal-dead-roles",true)) {
                    for (Player viewer : audience()) messages.send(viewer,"death.announced",event.values()); continue;
                }
            }
            if (event.key().equals("vote") && !config.bool("public-vote",true) && event.recipient() == null) continue;
            if (event.key().equals("individual")) {
                UUID winner = event.values().containsKey("uuid") ? UUID.fromString(event.values().get("uuid")) : findByName(event.values().get("player"));
                if (winner != null && !connectedTest()) stats.individual(session,winner);
            }
            if (event.key().equals("game-end")) {
                if (!connectedTest()) stats.record(session);
                for (Player player : audience()) {
                    boolean won = session.result() != null && (session.result().winners().contains(player.getUniqueId()) || session.result().individualWinners().contains(player.getUniqueId()));
                    String resultKey = session.result() == null ? "draw" : session.result().outcome().name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
                    messages.title(player,"end." + resultKey,won ? "end.you-won" : "end.you-lost",Map.of());
                    sound(player,won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_BELL_USE,0.7f,1);
                    if (!viewingConnectedAdminMenu(player)) menu.results(player);
                }
            }
            if (event.key().equals("hunter-turn") || event.key().equals("successor-turn")) {
                Player actor = Bukkit.getPlayer(event.recipient()); if (actor != null && managed(actor.getUniqueId()) && !viewingConnectedAdminMenu(actor)) menu.actions(actor);
            }
            Map<String,String> values = new HashMap<>(event.values());
            if (event.key().equals("game-end")) values.put("result",outcomeName(values.getOrDefault("result","DRAW")));
            if (values.containsKey("role")) try { values.put("role",messages.roleName(RoleId.valueOf(values.get("role")))); } catch (IllegalArgumentException ignored) { }
            if (event.recipient() != null) {
                Player player = Bukkit.getPlayer(event.recipient());
                if (player != null && managed(player.getUniqueId())) {
                    messages.send(player,"events." + event.key(),values);
                    if (event.key().equals("selection") || event.key().startsWith("pack-")) menu.refreshPackVote(player);
                }
            } else for (Player player : audience()) messages.send(player,"events." + event.key(),values);
        }
    }
    private <T> void observe(Consumer<T> observer, T event) {
        try { observer.accept(event); }
        catch (RuntimeException error) { plugin.getLogger().log(Level.WARNING, "Observation du test connecté impossible", error); }
    }
    public static String outcomeName(String key) { return switch (key) {
        case "VILLAGE" -> "Victoire du Village"; case "WOLVES" -> "Victoire de la meute";
        case "WHITE_WOLF" -> "Victoire solitaire du Loup-Garou Blanc"; case "LOVERS" -> "Victoire des Amoureux";
        case "FORCED" -> "Chronique interrompue"; default -> "Égalité";
    }; }
    private UUID findByName(String name) { return session.participants().values().stream().filter(p -> p.name().equals(name)).map(Participant::id).findFirst().orElse(null); }
    private List<Player> audience() { return new ArrayList<>(Bukkit.getOnlinePlayers().stream().filter(p -> managed(p.getUniqueId())).toList()); }
    private boolean viewingConnectedAdminMenu(Player player) {
        return player.hasPermission("nocturne.admin")
                && player.getOpenInventory().getTopInventory().getHolder() instanceof GuiMenu view && view.independent();
    }
    private void phaseChanged() {
        if (session.token().equals(presentedToken)) return;
        presentedToken = session.token();
        clearDisplays(); phaseDuration = Math.max(1,session.phaseDuration());
        for (Player player : audience()) if (!viewingConnectedAdminMenu(player)) player.closeInventory();
        if (session.phase() == GamePhase.NIGHT_TRANSITION) {
            nightDeaths = false;
            tieAnnounced = false;
            if (arena.world() != null) {
                setArenaTime(18000);
                for (Player player : audience()) { messages.title(player,"night.title","night.subtitle",Map.of("night",session.night())); sound(player,Sound.AMBIENT_CAVE,0.3f,0.8f); }
            }
        }
        if (session.phase() == GamePhase.DAWN) {
            if (arena.world() != null) {
                setArenaTime(1000);
                for (Player player : audience()) { messages.title(player,"dawn.title","dawn.subtitle",Map.of()); sound(player,Sound.BLOCK_BELL_USE,0.6f,1); }
            }
            if (!nightDeaths && peacefulDawnNight != session.night()) {
                peacefulDawnNight = session.night();
                for (Player player : audience()) messages.send(player, "dawn.peaceful");
            }
        }
        if (session.phase() == GamePhase.MAYOR_ELECTION || session.phase() == GamePhase.DAY_VOTE) tieAnnounced = false;
        if (session.phase() == GamePhase.DAY_VOTE) for (Player player : audience()) messages.title(player,"vote.title","vote.subtitle",Map.of());
        if (session.phase() == GamePhase.TIE_BREAK && session.mayor() != null && !tieAnnounced) {
            tieAnnounced = true;
            for (Player player : audience()) messages.send(player, "vote.tie");
        }
        updateVisibility();
        for (Player player : audience()) {
            if (!viewingConnectedAdminMenu(player) && !session.availableActions(player.getUniqueId()).isEmpty()) menu.actions(player);
        }
        updateClock(); updateHolograms(); updateCaptainBadge();
    }
    private void setArenaTime(long time) {
        if (arena.world() == null) return;
        if (ArenaManager.WORLD_NAME.equals(arena.world().getName())) arena.world().setTime(time);
        else for (Player player : audience()) if (player.getWorld() == arena.world()) player.setPlayerTime(time,false);
    }
    private boolean nightHidden() {
        return session.nightHidden();
    }
    private void updateVisibility() {
        for (Player viewer : audience()) for (Player other : audience()) {
            if (viewer == other) continue;
            Participant target = session.participants().get(other.getUniqueId());
            Participant observer = session.participants().get(viewer.getUniqueId());
            boolean livingViewer = observer != null && observer.alive();
            boolean hide = !lobby() && livingViewer && (nightHidden() || target == null || !target.alive());
            if (hide) viewer.hidePlayer(plugin,other); else viewer.showPlayer(plugin,other);
        }
    }
    private void updateClock() {
        clock.name(messages.status(phaseName(), session.remainingSeconds()).color(NamedTextColor.GOLD));
        clock.progress(Math.min(1,Math.max(0,(float)session.remainingSeconds()/phaseDuration)));
        clock.color(nightHidden() ? BossBar.Color.BLUE : BossBar.Color.YELLOW);
    }
    private void updateHolograms() {
        boolean publicVote = config.bool("public-vote",true) && (session.phase() == GamePhase.DAY_VOTE || session.phase() == GamePhase.MAYOR_ELECTION || session.phase() == GamePhase.TIE_BREAK);
        if (!publicVote) { clearDisplays(); return; }
        displays.entrySet().removeIf(entry -> {
            Participant p = session.participants().get(entry.getKey());
            if (p == null || !p.alive()) {
                if (entry.getValue() != null && entry.getValue().isValid()) entry.getValue().remove();
                return true;
            }
            return false;
        });
        int living = Math.max(1,session.alive().size()); Map<UUID,Integer> counts = session.voteCounts();
        int maximum = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (Participant participant : session.alive()) {
            Location seat = seats.get(participant.id()); if (seat == null) continue;
            TextDisplay display = displays.get(participant.id());
            if (display == null || !display.isValid()) {
                display = seat.getWorld().spawn(seat.clone().add(0,2.6,0),TextDisplay.class, entity -> { entity.setPersistent(false); entity.setBillboard(Display.Billboard.CENTER); entity.setSeeThrough(false); entity.setShadowed(true); });
                displays.put(participant.id(),display);
            }
            int n = counts.getOrDefault(participant.id(),0);
            String hologramText = (n > 0 && n == maximum ? "◆ " : "") + n + " voix";
            if (participant.id().equals(session.mayor())) hologramText += " ✦";
            display.text(Component.text(hologramText, n > 0 && n == maximum ? NamedTextColor.GOLD : NamedTextColor.GRAY));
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
    private void offerPack(Player player) {
        if (!config.bool("resource-pack.enabled",false)) return;
        String url = config.config().getString("resource-pack.url",""); String hash = config.config().getString("resource-pack.sha1","");
        if (!url.startsWith("https://") || !hash.matches("[0-9a-fA-F]{40}")) return;
        player.setResourcePack(url,java.util.HexFormat.of().parseHex(hash));
    }
    public boolean restore(Player player) {
        UUID id = player.getUniqueId();
        boolean restored = true;
        if (snapshots.containsKey(id) || snapshotStore.has(id)) {
            try {
                snapshotStore.restore(player);
                snapshots.remove(id);
                packLoaded.remove(id);
            } catch (IllegalStateException error) {
                restored = false;
                if (player.getGameMode() == GameMode.SPECTATOR) {
                    player.setGameMode(GameMode.ADVENTURE);
                }
                plugin.getLogger().severe("Restauration conservée pour " + id + " : " + error.getMessage());
                messages.send(player, Component.text("Votre état d’origine est conservé. Reconnectez-vous une fois le monde d’origine accessible.", NamedTextColor.RED));
            }
        }
        player.hideBossBar(clock); player.resetPlayerTime();
        for (Player other : Bukkit.getOnlinePlayers()) { player.showPlayer(plugin,other); other.showPlayer(plugin,player); }
        return restored;
    }
    public void shutdown() {
        closed = true; if (ticker != null) ticker.cancel(); session.stop(); clearDisplays(); clearBadge();
        for (Player player : Bukkit.getOnlinePlayers()) { player.closeInventory(); restore(player); }
        seats.clear(); arena.close();
    }
}
