package fr.marcy.nocturne.connected;

import fr.marcy.nocturne.connected.BotBridge.BotState;
import fr.marcy.nocturne.connected.BotBridge.Command;
import fr.marcy.nocturne.connected.preset.ConnectedPreset;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.gui.ConnectedBotMenu;
import fr.marcy.nocturne.gui.ConnectedBotMenu.BotView;
import fr.marcy.nocturne.gui.ConnectedBotMenu.MatchView;
import fr.marcy.nocturne.gui.ConnectedBotMenu.Target;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.engine.BotPolicy;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Candidate;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Decision;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Orchestrates normal Paper players. Every bot decision is completed by client packets and the ordinary Journal. */
public final class ConnectedBots implements ConnectedBotMenu.Runtime, AutoCloseable {
    private static final long HEARTBEAT_LIMIT = Duration.ofSeconds(4).toNanos();
    private static final long RETRY_CONNECT = Duration.ofSeconds(8).toNanos();
    private static final long COMMAND_LIMIT = Duration.ofSeconds(3).toNanos();
    private static final String PERMISSION = "nocturne.admin";
    private final JavaPlugin plugin;
    private final GameController controller;
    private final BooleanSupplier practicing;
    private final BotBridge bridge;
    private final boolean localOffline;
    private final boolean mainOffline;
    private final BukkitTask ticker;
    private final Map<String, Leaving> leaving = new LinkedHashMap<>();
    private Match match;

    private record Intent(ActionToken token, ActionType action, List<UUID> targets, boolean manual) {}
    private record Leaving(Command command, long deadline) {}

    static final class AgentWatchdog {
        private static final long GRACE_NANOS = Duration.ofSeconds(30).toNanos();
        private Long absentSince;

        boolean expired(boolean available, long now) {
            if (available) {
                absentSince = null;
                return false;
            }
            if (absentSince == null) absentSince = now;
            return now - absentSince >= GRACE_NANOS;
        }
    }

    static final class ReconnectGrace {
        private Long disconnectedAt;

        int remainingSeconds(long now, int graceSeconds) {
            if (disconnectedAt == null) disconnectedAt = now;
            long graceNanos = Duration.ofSeconds(graceSeconds).toNanos();
            long elapsedNanos = Math.max(0, now - disconnectedAt);
            long remainingNanos = graceNanos - elapsedNanos;
            return remainingNanos <= 0 ? 0 : Math.toIntExact(Math.ceilDiv(remainingNanos, Duration.ofSeconds(1).toNanos()));
        }

        void reconnected() { disconnectedAt = null; }
    }

    private static final class Bot {
        final String name;
        final RoleId fixedRole;
        final BotPolicy policy;
        final Set<ActionType> acted = EnumSet.noneOf(ActionType.class);
        boolean automatic;
        boolean passed;
        UUID playerId;
        ActionToken actionWindow;
        Intent intent;
        Command command;
        long commandAt;
        long connectAt;
        long quietUntil;
        GuiMenu lastClickMenu;
        Integer lastClickWindow;
        String lastAction = "";

        Bot(String name, ConnectedPreset.BotSlot slot, BotPolicy policy) {
            this.name = name;
            fixedRole = slot.role();
            automatic = slot.automatic();
            this.policy = policy;
        }
    }

    private record TestLog(String text, boolean privateDetail) {}

    private static final class Match {
        final UUID id = UUID.randomUUID();
        final UUID host;
        final ConnectedPreset preset;
        final long seed;
        final Map<String, Bot> bots;
        final boolean littleGirlHumanRecipe;
        final ArrayDeque<TestLog> events = new ArrayDeque<>();
        final AgentWatchdog agentWatchdog = new AgentWatchdog();
        final ReconnectGrace hostReconnect = new ReconnectGrace();
        List<String> waiting = List.of();
        boolean paused;
        boolean started;
        boolean completed;
        String arenaFailure;

        Match(UUID host, ConnectedPreset preset, long seed, Map<String, Bot> bots) {
            this(host, preset, seed, bots, false);
        }

        Match(UUID host, ConnectedPreset preset, long seed, Map<String, Bot> bots, boolean littleGirlHumanRecipe) {
            this.host = host;
            this.preset = preset;
            this.seed = seed;
            this.bots = bots;
            this.littleGirlHumanRecipe = littleGirlHumanRecipe;
        }

        void event(String text) { append(text, false); }

        void detail(String text) {
            if (preset.humans() == 0) append(text, true);
        }

        private void append(String text, boolean privateDetail) {
            if (events.size() >= 160) events.removeFirst();
            events.addLast(new TestLog(text, privateDetail));
        }
    }

    public ConnectedBots(JavaPlugin plugin, GameController controller, BooleanSupplier practicing) throws IOException {
        this.plugin = plugin;
        this.controller = controller;
        this.practicing = practicing;
        boolean onlineMode = Bukkit.getOnlineMode();
        int port = Bukkit.getPort();
        String serverIp = Bukkit.getIp();
        boolean mainOfflineConfigured = controller.config().config().isBoolean("allowOfflineBotsOnMainServer")
                && controller.config().bool("allowOfflineBotsOnMainServer", false);
        localOffline = allowsLocalOffline(Boolean.getBoolean("nocturne.localOfflineBots"), onlineMode, serverIp);
        mainOffline = !localOffline && allowsMainOffline(mainOfflineConfigured, onlineMode, port, serverIp);
        if (!localOffline && mainOfflineConfigured && !mainOffline) {
            plugin.getLogger().warning("allowOfflineBotsOnMainServer refusé : sur Paper hors ligne (port 25565), server-ip=127.0.0.1 est obligatoire (une whitelist ne protège jamais contre l'usurpation en mode hors ligne).");
        }
        bridge = new BotBridge(plugin.getDataFolder().toPath(), plugin.getLogger(), localOffline, mainOffline,
                onlineMode, port);
        controller.localBotProfiles(offlineBots());
        controller.connectedClients(this::ownsClient);
        controller.connectedTestEvents(this::observe);
        controller.connectedTestActions(this::accepted);
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    public boolean active() { return match != null; }

    private boolean ownsClient(UUID id) {
        Match current = match;
        return current != null && current.bots.values().stream().anyMatch(bot -> id.equals(bot.playerId));
    }

    static boolean canInspectTest(boolean authorized, boolean host, int humans, boolean participating) {
        return authorized && host && humans == 0 && !participating;
    }

    private boolean canInspect(Player viewer, Match current, GameSession game) {
        return viewer != null && canInspectTest(viewer.hasPermission(PERMISSION), current.host.equals(viewer.getUniqueId()),
                current.preset.humans(), game.participants().containsKey(viewer.getUniqueId()));
    }
    static boolean allowsLocalOffline(boolean enabled, boolean online, String ip) {
        return enabled && !online && "127.0.0.1".equals(ip);
    }

    static boolean allowsMainOffline(boolean enabled, boolean online, int port) {
        return enabled && !online && port == 25565;
    }

    static boolean allowsMainOffline(boolean enabled, boolean online, int port, String ip) {
        return allowsMainOffline(enabled, online, port) && "127.0.0.1".equals(ip);
    }

    private boolean offlineBots() { return localOffline || mainOffline; }

    static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static boolean privileged(Player player) {
        return player.isOp() || player.hasPermission(PERMISSION);
    }

    private static boolean offlineAdminAccount(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && privileged(online)) return true;
        return Bukkit.getOperators().stream()
                .anyMatch(operator -> operator.getName() != null && operator.getName().equalsIgnoreCase(name));
    }

    private boolean eligibleBotClient(BotState state, Player player) {
        if (!state.connected() || player == null) return false;
        if (!offlineBots()) return true;
        return !privileged(player)
                && player.getAddress() != null
                && player.getAddress().getAddress() != null && player.getAddress().getAddress().isLoopbackAddress()
                && player.getUniqueId().equals(offlineUuid(state.name()));
    }

    private boolean reusable(BotState state, Player player) {
        return offlineBots() && eligibleBotClient(state, player) && controller.managed(player.getUniqueId());
    }

    private Player botPlayer(Bot bot) {
        if (bot.playerId != null) {
            Player player = Bukkit.getPlayer(bot.playerId);
            return offlineBots() && player != null && privileged(player) ? null : player;
        }
        Player candidate = Bukkit.getPlayerExact(bot.name);
        if (candidate == null) return null;
        if (offlineBots()) {
            return !privileged(candidate) && candidate.getUniqueId().equals(offlineUuid(bot.name)) ? candidate : null;
        }
        BotState state = agent().get(BotBridge.key(bot.name));
        return state != null && state.connected() ? candidate : null;
    }

    static void syncHostLobbySeat(GameSession session, UUID hostId, String hostName, int expectedHumans) {
        if (expectedHumans == 0) {
            session.leaveLobby(hostId);
        } else if (!session.participants().containsKey(hostId) && !session.join(hostId, hostName)) {
            throw new IllegalStateException("Le lobby accueille déjà 24 participants.");
        }
    }

    private boolean selectable(BotState state) {
        if (offlineBots() && offlineAdminAccount(state.name())) return false;
        Player player = Bukkit.getPlayerExact(state.name());
        return (!state.connected() && player == null) || reusable(state, player);
    }
    @Override public GameRules rules() { return controller.config().rules(); }
    @Override public int minimumPlayers() { return controller.config().rules().minimumPlayers(); }

    private Map<String, BotState> agent() {
        var heartbeat = bridge.heartbeat();
        return heartbeat.received() == 0 || System.nanoTime() - heartbeat.received() > HEARTBEAT_LIMIT
                ? Map.of() : heartbeat.bots();
    }

    @Override public List<String> accounts() {
        return agent().values().stream().map(BotState::name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @Override public List<String> connectedHumans() {
        Set<String> automated = agent().keySet();
        return controller.session().participants().values().stream()
                .filter(participant -> controller.managed(participant.id()))
                .filter(participant -> !automated.contains(BotBridge.key(participant.name())))
                .map(Participant::name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @Override public void launch(Player actor, ConnectedPreset preset) {
        authorize(actor);
        if (!Bukkit.getOnlineMode() && !offlineBots()) throw new IllegalStateException(
                "Bots hors ligne désactivés : utilisez le serveur local ou activez allowOfflineBotsOnMainServer sur Paper (port 25565, server-ip=127.0.0.1 obligatoire), puis redémarrez.");
        if (active() || !leaving.isEmpty() || !controller.lobby() || practicing.getAsBoolean()) {
            throw new IllegalStateException("Terminez la partie ou le test en cours avant de lancer les clients.");
        }
        if (!controller.managed(actor.getUniqueId())) throw new IllegalStateException("Rejoignez d’abord le lobby Nocturne.");
        if (preset.bots().isEmpty()) throw new IllegalArgumentException("Ajoutez au moins un compte de bot.");
        var errors = preset.validationErrors(controller.config().rules());
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" ", errors));
        Map<String, BotState> pool = agent();
        if (pool.isEmpty()) throw new IllegalStateException("Aucun compte disponible. Démarrez Lancer-bots.bat et renseignez les comptes Minecraft.");
        if (Bukkit.getMaxPlayers() < preset.participants() + (preset.humans() == 0 ? 1 : 0)) {
            throw new IllegalArgumentException("Le serveur n’a pas assez de places pour cette partie et son éventuel administrateur spectateur.");
        }
        String actorKey = BotBridge.key(actor.getName());
        Set<String> explicit = preset.bots().stream().map(ConnectedPreset.BotSlot::account)
                .filter(name -> !name.isBlank()).map(BotBridge::key).collect(java.util.stream.Collectors.toSet());
        if (explicit.contains(actorKey)) {
            throw new IllegalArgumentException("Le compte de l’administrateur ne peut pas être attribué à un bot : " + actor.getName());
        }
        List<BotState> spare = pool.values().stream().filter(state -> !explicit.contains(BotBridge.key(state.name()))
                && !actorKey.equals(BotBridge.key(state.name()))
                && !preset.humanRoles().containsKey(BotBridge.key(state.name()))
                && selectable(state))
                .sorted(java.util.Comparator.comparing(BotState::name, String.CASE_INSENSITIVE_ORDER)).toList();
        int nextSpare = 0;
        long seed = preset.seed() == null ? ThreadLocalRandom.current().nextLong() : preset.seed();
        var random = new java.util.Random(seed);
        Map<String, Bot> bots = new LinkedHashMap<>();
        for (var slot : preset.bots()) {
            BotState selected;
            if (slot.account().isBlank()) {
                if (nextSpare >= spare.size()) throw new IllegalArgumentException("Il manque des comptes de bots Minecraft distincts dans le client.");
                selected = spare.get(nextSpare++);
            } else {
                selected = pool.get(BotBridge.key(slot.account()));
                if (selected == null) throw new IllegalArgumentException("Compte absent du client local : " + slot.account());
            }
            String key = BotBridge.key(selected.name());
            if (actorKey.equals(key)) {
                throw new IllegalArgumentException("Le compte de l’administrateur ne peut pas être attribué à un bot : " + selected.name());
            }
            if (offlineBots() && offlineAdminAccount(selected.name())) {
                throw new IllegalArgumentException("Un compte administrateur ne peut pas être piloté par un bot hors ligne : " + selected.name());
            }
            if (!selectable(selected) || bots.containsKey(key)) {
                throw new IllegalArgumentException("Compte déjà connecté ou utilisé : " + selected.name());
            }
            bots.put(key, new Bot(selected.name(), slot, new BotPolicy(preset.behavior(), random.nextLong(), bots.size() + 1, true)));
        }
        if (offlineBots()) {
            for (var state : pool.values()) {
                Player player = Bukkit.getPlayerExact(state.name());
                if (!bots.containsKey(BotBridge.key(state.name())) && reusable(state, player)) {
                    disconnectBot(state.name(), player);
                }
            }
        }
        syncHostLobbySeat(controller.session(), actor.getUniqueId(), actor.getName(), preset.humans());
        controller.flush();
        match = new Match(actor.getUniqueId(), preset, seed, bots);
        Match launched = match;
        launched.event("Préparation des connexions Minecraft.");
        launched.detail("Seed de l’essai : " + seed);
        controller.messages().send(actor, Component.text("Nocturne prépare les connexions. Les joueurs humains se déclarent prêts dans leur Journal.", NamedTextColor.GOLD));
        if (!controller.arena().ready() && !controller.arena().generating()) {
            controller.arena().generate(error -> {
                if (match == launched && error != null) launched.arenaFailure = error;
            });
        }
    }

    @Override public void launchLittleGirlRecipe(Player actor, ConnectedPreset preset) {
        authorize(actor);
        if (active() || !leaving.isEmpty() || !controller.lobby() || practicing.getAsBoolean()) {
            throw new IllegalStateException("Terminez la partie ou le test en cours avant de lancer la recette D06.");
        }
        if (!controller.managed(actor.getUniqueId())) {
            throw new IllegalStateException("Rejoignez d’abord le lobby Nocturne.");
        }
        var errors = preset.littleGirlHumanRecipeErrors(controller.config().rules().minimumPlayers());
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" ", errors));
        if (preset.humans() != 6 || !preset.bots().isEmpty() || preset.hostRole() != RoleId.LITTLE_GIRL) {
            throw new IllegalArgumentException("La recette D06 est réservée à six humains, dont l’administrateur assigné à la Petite Fille.");
        }
        long seed = preset.seed() == null ? ThreadLocalRandom.current().nextLong() : preset.seed();
        syncHostLobbySeat(controller.session(), actor.getUniqueId(), actor.getName(), 6);
        controller.flush();
        Match launched = new Match(actor.getUniqueId(), preset, seed, Map.of(), true);
        match = launched;
        launched.event("Préparation de la recette humaine D06. Six joueurs doivent rejoindre le lobby et se déclarer prêts.");
        controller.messages().send(actor, Component.text(
                "Recette D06 préparée. Réunissez six joueurs humains dans le lobby et demandez-leur de se déclarer prêts dans le Journal.",
                NamedTextColor.GOLD));
        if (!controller.arena().ready() && !controller.arena().generating()) {
            controller.arena().generate(error -> {
                if (match == launched && error != null) launched.arenaFailure = error;
            });
        }
    }

    private void tick() {
        try {
            Map<String, BotState> states = agent();
            pollLeaving(states);
            Match current = match;
            if (current != null) drive(current, states);
            List<Command> outgoing = new ArrayList<>();
            if (match != null) {
                for (Bot bot : match.bots.values()) if (bot.command != null) outgoing.add(bot.command);
            }
            for (Leaving disconnected : leaving.values()) outgoing.add(disconnected.command());
            bridge.publish(outgoing);
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "Erreur dans une partie avec clients Nocturne.", error);
            finish("La partie de test a été arrêtée après une erreur. Consultez le journal serveur.", true);
        }
    }

    private void drive(Match current, Map<String, BotState> states) {
        Player host = Bukkit.getPlayer(current.host);
        if (host == null) {
            if (current.littleGirlHumanRecipe && current.started && controller.connectedTest()) {
                int remaining = current.hostReconnect.remainingSeconds(System.nanoTime(),
                        controller.config().rules().reconnectGraceSeconds());
                if (remaining > 0) {
                    current.waiting = List.of("Administrateur déconnecté : délai de reconnexion de " + remaining + " s.");
                    return;
                }
            }
            finish("L’administrateur a quitté le test.", true);
            return;
        }
        current.hostReconnect.reconnected();
        if (!host.hasPermission(PERMISSION) || !controller.managed(current.host)) {
            finish("L’administrateur a quitté le test.", true);
            return;
        }
        if (current.started && !controller.connectedTest()) {
            finish(current.completed ? "Partie de test terminée." : "Partie de test arrêtée.", false);
            return;
        }
        if (!current.bots.isEmpty() && current.agentWatchdog.expired(!states.isEmpty(), System.nanoTime())) {
            finish("Les clients automatisés ne répondent plus.", true);
            return;
        }
        if (!current.bots.isEmpty() && states.isEmpty()) {
            current.waiting = List.of("Le processus local des clients ne répond plus.");
            return;
        }
        List<String> waiting = new ArrayList<>();
        for (Bot bot : current.bots.values()) {
            BotState state = states.get(BotBridge.key(bot.name));
            if (state == null) { waiting.add(bot.name + " : compte absent du processus local."); continue; }
            acknowledge(bot, state);
            Player client = Bukkit.getPlayerExact(bot.name);
            if (!state.connected() || client == null) {
                bot.lastClickMenu = null;
                bot.lastClickWindow = null;
                if (bot.command != null && !bot.command.kind().equals("connect")) bot.command = null;
                if (bot.command == null && System.nanoTime() - bot.connectAt > RETRY_CONNECT) {
                    issue(bot, "connect", null, null);
                    bot.connectAt = System.nanoTime();
                }
                waiting.add(bot.name + " : " + (state.error() == null ? "attente de la connexion Minecraft." : state.error()));
                continue;
            }
            if (!current.started && controller.lobby() && bot.connectAt > 0
                    && !controller.managed(client.getUniqueId()) && eligibleBotClient(state, client)) {
                controller.join(client);
            }
            if (bot.playerId == null && (!offlineBots() || reusable(state, client))) bot.playerId = client.getUniqueId();
            if (!client.getUniqueId().equals(bot.playerId) || !controller.managed(bot.playerId)
                    || (offlineBots() && !reusable(state, client))) {
                waiting.add(bot.name + " : Nocturne n’a pas pu prendre en charge ce joueur.");
                continue;
            }
            Participant participant = controller.session().participants().get(bot.playerId);
            if (!current.started) {
                if (participant == null) waiting.add(bot.name + " : attente du lobby.");
                else if (!participant.ready()) {
                    waiting.add(bot.name + " : préparation dans le Journal.");
                    if (!current.paused && bot.command == null) navigate(bot, client, state, null);
                }
            } else if (!current.completed && bot.command == null) {
                planAndNavigate(current, bot, client, state);
            }
        }
        current.waiting = List.copyOf(waiting);
        if (!current.started) prepare(current, host);
    }

    private void prepare(Match current, Player host) {
        var game = controller.session();
        if (current.preset.humans() == 0 && game.participants().containsKey(current.host)) {
            game.leaveLobby(current.host);
        } else if (current.preset.humans() > 0 && !game.participants().containsKey(current.host)
                && game.participants().size() < 24) {
            game.join(current.host, host.getName());
        }
        var waiting = new ArrayList<>(current.waiting);
        Set<UUID> botIds = current.bots.values().stream().filter(bot -> bot.playerId != null)
                .map(bot -> bot.playerId).collect(java.util.stream.Collectors.toSet());
        Set<String> automatedAccounts = current.littleGirlHumanRecipe ? agent().keySet() : Set.of();
        List<Participant> humans = game.participants().values().stream()
                .filter(participant -> !botIds.contains(participant.id()))
                .filter(participant -> !automatedAccounts.contains(BotBridge.key(participant.name())))
                .filter(participant -> current.preset.humans() != 0 || !participant.id().equals(current.host)).toList();
        if (humans.size() != current.preset.humans()) {
            waiting.add("Joueurs humains : " + humans.size() + "/" + current.preset.humans() + ".");
        }
        if (current.preset.humans() > 0 && humans.stream().noneMatch(person -> person.id().equals(current.host))) {
            waiting.add("L’administrateur doit rejoindre le lobby.");
        }
        for (Participant human : humans) if (!human.ready()) waiting.add(human.name() + " : se déclarer prêt dans le Journal.");
        if (current.arenaFailure != null) waiting.add("Arène : " + current.arenaFailure + ". Préparez-la dans /nocturne admin.");
        if (!controller.arena().ready()) waiting.add("Arène en préparation.");
        else if (controller.arena().spawns().size() < current.preset.participants()) {
            waiting.add("L’arène n’a pas assez d’emplacements.");
        }
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (Bot bot : current.bots.values()) if (bot.playerId != null && bot.fixedRole != null) pinned.put(bot.playerId, bot.fixedRole);
        for (var entry : current.preset.humanRoles().entrySet()) {
            Participant participant = humans.stream().filter(human -> human.name().equalsIgnoreCase(entry.getKey())).findFirst().orElse(null);
            if (participant == null) waiting.add("Rôle manuel : joueur " + entry.getKey() + " attendu.");
            else pinned.put(participant.id(), entry.getValue());
        }
        if (current.preset.hostRole() != null) {
            RoleId duplicate = pinned.put(current.host, current.preset.hostRole());
            if (duplicate != null && duplicate != current.preset.hostRole()) waiting.add("Deux rôles manuels différents sont attribués à l’administrateur.");
        }
        if (current.paused) waiting.add("Automatisation en pause.");
        current.waiting = List.copyOf(waiting);
        if (!waiting.isEmpty() || botIds.size() != current.bots.size()) return;
        var roster = new java.util.LinkedHashSet<UUID>();
        for (Bot bot : current.bots.values()) roster.add(bot.playerId);
        humans.forEach(human -> roster.add(human.id()));
        // Role events are emitted synchronously during the real controller's startup.
        current.started = true;
        try {
            if (current.littleGirlHumanRecipe) {
                controller.startConnectedLittleGirlRecipe(host, roster, controller.config().connectedTestRules(),
                        current.preset.roleCounts(), pinned, current.seed);
            } else {
                controller.startConnectedTest(host, roster, controller.config().connectedTestRules(),
                        current.preset.roleCounts(), pinned, current.seed);
            }
            current.event("Partie Nocturne lancée avec " + roster.size() + " joueurs connectés.");
        } catch (IllegalStateException | IllegalArgumentException error) {
            current.started = false;
            finish("Lancement impossible : " + error.getMessage(), false);
        }
    }

    private void acknowledge(Bot bot, BotState state) {
        Command command = bot.command;
        if (command == null) return;
        long now = System.nanoTime();
        if (command.id().equals(state.ack()) || now - bot.commandAt > COMMAND_LIMIT) {
            bot.command = null;
            bot.quietUntil = now + Duration.ofMillis(120).toNanos();
        }
    }

    private void planAndNavigate(Match current, Bot bot, Player client, BotState state) {
        GameSession game = controller.session();
        ActionToken token = game.token();
        if (!token.equals(bot.actionWindow)) {
            bot.actionWindow = token;
            bot.acted.clear();
            bot.passed = false;
        }
        if (bot.intent != null && !bot.intent.token().equals(token)) bot.intent = null;
        if (bot.intent != null && !legal(game, bot, bot.intent.action(), bot.intent.targets())) bot.intent = null;
        var variants = game.variantChoices(bot.playerId);
        if (!variants.isEmpty() && bot.automatic && !current.paused) {
            navigateVariant(bot, client, state, variants.getFirst().id());
            return;
        }
        Set<ActionType> available = game.availableActions(bot.playerId);
        if (available.isEmpty()) return;
        if (bot.intent == null && bot.automatic && !current.paused && !bot.passed) {
            Map<ActionType, List<Candidate>> options = new EnumMap<>(ActionType.class);
            for (ActionType action : available) if (!bot.acted.contains(action)) {
                options.put(action, game.eligibleTargets(bot.playerId, action).stream()
                        .map(id -> new Candidate(id, game.name(id))).toList());
            }
            if (!options.isEmpty()) {
                Decision decision = bot.policy.choose(game.phase(), game.night(), bot.playerId, options);
                bot.intent = decision == null ? new Intent(token, null, List.of(), false)
                        : new Intent(token, decision.action(), decision.action().targetCount() == 0 ? List.of() : decision.targets(), false);
            }
        }
        if (bot.intent != null && (bot.intent.manual() || (!current.paused && bot.automatic))) {
            navigate(bot, client, state, bot.intent);
        }
    }

    // Uses only this client's authorized offers and real inventory clicks.
    private void navigateVariant(Bot bot, Player client, BotState state, String choice) {
        if (System.nanoTime() < bot.quietUntil) return;
        var top = client.getOpenInventory().getTopInventory();
        if (!(top.getHolder() instanceof GuiMenu menu) || menu.botView().isEmpty()) {
            if (state.windowId() != null && state.windowId() > 0) issue(bot, "close", null, state);
            else issue(bot, "open_journal", null, null);
            return;
        }
        if (!menu.title().equals(state.title()) || state.windowId() == null || state.windowId() <= 0) return;
        if (menu != bot.lastClickMenu && state.windowId().equals(bot.lastClickWindow)) return;
        String button = menu.botView().equals("variant-choices") ? choice
                : menu.botView().equals("journal") ? "actions" : "back";
        Integer slot = menu.botSlot(button);
        if (slot == null) { issue(bot, "close", null, state); return; }
        issue(bot, "click", slot, state);
        bot.lastClickMenu = menu;
        bot.lastClickWindow = state.windowId();
    }

    private static boolean legal(GameSession game, Bot bot, ActionType action, List<UUID> targets) {
        if (bot.playerId == null) return false;
        Set<ActionType> available = game.availableActions(bot.playerId);
        if (action == null) return targets.isEmpty() && !available.isEmpty();
        if (!available.contains(action)) return false;
        int count = action.targetCount();
        return targets.size() == count && Set.copyOf(targets).size() == count
                && game.eligibleTargets(bot.playerId, action).containsAll(targets);
    }

    private void navigate(Bot bot, Player client, BotState state, Intent intent) {
        if (System.nanoTime() < bot.quietUntil) return;
        var inventory = client.getOpenInventory();
        GuiMenu menu = inventory.getTopInventory().getHolder() instanceof GuiMenu holder ? holder : null;
        if (menu == null || menu.botView().isEmpty()) {
            if (state.windowId() != null && state.windowId() > 0) issue(bot, "close", null, state);
            else issue(bot, "open_journal", null, null);
            return;
        }
        if (!menu.title().equals(state.title()) || state.windowId() == null || state.windowId() <= 0) return;
        // The second Cupid picker has the same title but a different container ID.
        if (menu != bot.lastClickMenu && state.windowId().equals(bot.lastClickWindow)) return;
        String button = control(menu.botView(), intent == null, intent == null ? null : intent.action(),
                intent == null ? List.of() : intent.targets());
        Integer slot = menu.botSlot(button);
        if (slot == null) {
            issue(bot, "close", null, state);
            return;
        }
        issue(bot, "click", slot, state);
        bot.lastClickMenu = menu;
        bot.lastClickWindow = state.windowId();
    }

    static String control(String view, boolean ready, ActionType action, List<UUID> targets) {
        if (ready) return view.equals("journal") ? "ready" : "back";
        if (view.equals("journal")) return "actions";
        if (view.equals("actions")) return action == null ? "pass" : action.name();
        if (action == null) return "back";
        if (view.equals("confirm:" + action + ":" + targets)) return "confirm";
        for (int i = 0; i < targets.size(); i++) {
            if (view.equals("targets:" + action + ":" + targets.subList(0, i))) return targets.get(i).toString();
        }
        return "back";
    }

    private void issue(Bot bot, String kind, Integer slot, BotState state) {
        bot.command = command(bot.name, kind, slot, state);
        bot.commandAt = System.nanoTime();
    }

    private Command command(String name, String kind, Integer slot, BotState state) {
        return new Command(UUID.randomUUID().toString(), name, kind, slot, slot == null ? null : 0,
                state == null ? null : state.title(), state == null ? null : state.windowId());
    }

    private void observe(GameEvent event) {
        Match current = match;
        if (current == null || !current.started) return;
        if (event.key().equals("return-lobby")) {
            finish(current.completed ? "Partie de test terminée." : "Partie de test arrêtée.", false);
            return;
        }
        current.detail(event.key() + (event.recipient() == null ? "" : " → " + controller.session().name(event.recipient()))
                + " " + event.values());
        var participants = controller.session().participants();
        var available = current.bots.values().stream()
                .filter(bot -> bot.playerId != null && controller.managed(bot.playerId))
                .filter(bot -> {
                    Participant participant = participants.get(bot.playerId);
                    return participant != null && participant.connected();
                }).toList();
        if (event.recipient() == null) {
            BotPolicy.observePublic(event, controller.config().bool("reveal-dead-roles", true),
                    available.stream().map(bot -> bot.policy).toList());
        } else {
            for (Bot bot : available) bot.policy.observePrivate(bot.playerId, event);
        }
        if (event.key().equals("game-end")) {
            current.completed = true;
            for (Bot bot : current.bots.values()) { bot.intent = null; bot.command = null; }
        }
    }

    private void accepted(GameController.ConnectedAction action) {
        Match current = match;
        if (current == null || !current.started) return;
        for (Bot bot : current.bots.values()) {
            if (!action.actor().equals(bot.playerId)) continue;
            if (!action.token().equals(bot.actionWindow)) {
                bot.actionWindow = action.token();
                bot.acted.clear();
                bot.passed = false;
            }
            if (action.action() == null) bot.passed = true; else bot.acted.add(action.action());
            boolean matches = bot.intent != null && bot.intent.token().equals(action.token())
                    && bot.intent.action() == action.action() && bot.intent.targets().equals(action.targets());
            boolean manual = matches && bot.intent.manual();
            bot.lastAction = (manual ? "Manuel · " : "") + (action.action() == null ? "Passe" : action.action().name())
                    + (action.targets().isEmpty() ? "" : " → " + action.targets().stream().map(controller.session()::name).toList());
            current.detail(bot.name + " · " + bot.lastAction);
            if (matches) bot.intent = null;
            return;
        }
    }

    @Override public MatchView view() { return view(null); }

    @Override public MatchView view(Player viewer) {
        Match current = match;
        if (current == null) return null;
        GameSession game = controller.session();
        boolean details = canInspect(viewer, current, game);
        var states = agent();
        List<BotView> bots = new ArrayList<>();
        for (Bot bot : current.bots.values()) {
            Participant participant = bot.playerId == null ? null : game.participants().get(bot.playerId);
            BotState state = states.get(BotBridge.key(bot.name));
            boolean connected = state != null && state.connected() && Bukkit.getPlayerExact(bot.name) != null;
            bots.add(new BotView(bot.name, connected, participant != null && participant.ready(),
                    details && participant != null && participant.alive(), details && participant != null ? participant.role() : null,
                    bot.automatic, details && current.started && !current.completed && connected && participant != null
                            ? game.availableActions(participant.id()) : Set.of(), details ? bot.lastAction : ""));
        }
        var phase = PhaseStatus.publicPhase(game.phase());
        int seconds = details || PhaseStatus.publicCountdown(game.phase())
                ? game.remainingSeconds() : -1;
        boolean gamePaused = game.phase() == fr.marcy.nocturne.game.GamePhase.PAUSED;
        boolean automationPaused = current.littleGirlHumanRecipe ? gamePaused : current.paused;
        var events = current.events.stream().filter(entry -> details || !entry.privateDetail()).map(TestLog::text).toList();
        return new MatchView(current.id, current.preset.name(), current.started ? GameController.phaseName(phase) : "Préparation",
                seconds, game.night(), automationPaused, gamePaused, current.littleGirlHumanRecipe,
                game.token(), bots, events, current.waiting);
    }

    @Override public void pause(Player actor, UUID id, boolean paused) {
        Match current = check(actor, id);
        if (current.littleGirlHumanRecipe && controller.connectedTest()
                && (controller.session().phase() == fr.marcy.nocturne.game.GamePhase.PAUSED) != paused) {
            controller.pauseResume(actor);
        }
        current.paused = paused;
        if (paused) for (Bot bot : current.bots.values()) cancelAutomatic(bot);
        current.event(current.littleGirlHumanRecipe
                ? paused ? "Partie suspendue pour la recette D06." : "Partie reprise pour la recette D06."
                : paused ? "Automatisation suspendue." : "Automatisation reprise.");
    }

    @Override public void stop(Player actor, UUID id) {
        check(actor, id);
        finish("Partie de test arrêtée par l’administration.", true);
    }

    @Override public void automatic(Player actor, UUID id, String name, boolean automatic) {
        Match current = check(actor, id);
        Bot bot = find(current, name);
        bot.automatic = automatic;
        if (!automatic) cancelAutomatic(bot);
        current.event(bot.name + (automatic ? " · automatique." : " · manuel."));
    }

    private static void cancelAutomatic(Bot bot) {
        if (bot.intent == null || !bot.intent.manual()) {
            bot.intent = null;
            if (bot.command != null && !bot.command.kind().equals("connect")) bot.command = null;
        }
    }

    @Override public List<Target> targets(Player viewer, UUID id, String name, ActionType action, ActionToken token) {
        Match current = match;
        GameSession game = controller.session();
        if (current == null || !current.id.equals(id) || !current.started || current.completed
                || !canInspect(viewer, current, game) || !game.token().equals(token)) return List.of();
        Bot bot = find(current, name);
        if (bot.playerId == null || !game.availableActions(bot.playerId).contains(action)) return List.of();
        return game.eligibleTargets(bot.playerId, action).stream().map(target -> new Target(target, game.name(target))).toList();
    }

    @Override public void force(Player actor, UUID id, String name, ActionType action, List<UUID> targets, ActionToken token) {
        Match current = check(actor, id);
        GameSession game = controller.session();
        if (!canInspect(actor, current, game)) {
            throw new IllegalStateException("Les décisions privées sont réservées à l’observateur d’un essai sans joueur humain.");
        }
        Bot bot = find(current, name);
        if (!current.started || current.completed || !game.token().equals(token) || !legal(game, bot, action, targets)) {
            throw new IllegalArgumentException("Cette action n’est plus autorisée pour ce bot.");
        }
        if (Bukkit.getPlayerExact(bot.name) == null) throw new IllegalStateException("Ce client est déconnecté.");
        bot.intent = new Intent(token, action, List.copyOf(targets), true);
        bot.command = null;
        bot.quietUntil = System.nanoTime() + Duration.ofMillis(300).toNanos();
        current.detail(actor.getName() + " · demande manuelle pour " + bot.name);
    }

    private Match check(Player actor, UUID id) {
        authorize(actor);
        if (match == null || !match.id.equals(id)) throw new IllegalStateException("Cette partie de test est terminée.");
        return match;
    }

    private static void authorize(Player actor) {
        if (!actor.hasPermission(PERMISSION)) throw new IllegalStateException("Ce panneau est réservé aux administrateurs.");
    }

    private static Bot find(Match current, String name) {
        Bot bot = current.bots.get(BotBridge.key(name));
        if (bot == null) throw new IllegalArgumentException("Ce compte ne participe pas à la partie de test.");
        return bot;
    }

    public void abortExternal() {
        if (match == null) return;
        if (controller.connectedTest()) controller.session().stop();
        finish("Partie de test interrompue depuis l’administration.", false);
    }

    private void finish(String message, boolean stopGame) {
        Match previous = match;
        if (previous == null) return;
        match = null;
        if (stopGame && controller.connectedTest()) {
            // Stop the session before restoring bots so GameListener.teleport does not cancel their return teleport.
            controller.session().stop();
        }
        Map<String, Player> clients = new LinkedHashMap<>();
        for (Bot bot : previous.bots.values()) {
            Player client = botPlayer(bot);
            if (client != null) {
                if (controller.lobby()) controller.session().leaveLobby(client.getUniqueId());
                controller.restore(client);
                clients.put(bot.name, client);
            }
        }
        if (stopGame && controller.connectedTest()) controller.forceStop();
        for (Bot bot : previous.bots.values()) {
            disconnectBot(bot.name, clients.get(bot.name));
        }
        if (controller.lobby()) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (controller.managed(online.getUniqueId())
                        && !leaving.containsKey(BotBridge.key(online.getName()))
                        && !controller.session().participants().containsKey(online.getUniqueId())) {
                    controller.session().join(online.getUniqueId(), online.getName());
                }
            }
        }
        bridge.publish(leaving.values().stream().map(Leaving::command).toList());
        Player host = Bukkit.getPlayer(previous.host);
        if (host != null) controller.messages().send(host, Component.text(message, NamedTextColor.GOLD));
    }

    private void disconnectBot(String name, Player client) {
        leaving.put(BotBridge.key(name), new Leaving(command(name, "disconnect", null, null),
                System.nanoTime() + Duration.ofSeconds(5).toNanos()));
        if (client != null) {
            if (controller.managed(client.getUniqueId())) controller.restore(client);
            client.kick(Component.text("Ce client automatisé quitte le test Nocturne."));
        }
    }

    private void pollLeaving(Map<String, BotState> states) {
        long now = System.nanoTime();
        leaving.entrySet().removeIf(entry -> {
            BotState state = states.get(entry.getKey());
            return now > entry.getValue().deadline() || state != null && !state.connected()
                    && entry.getValue().command().id().equals(state.ack())
                    && Bukkit.getPlayerExact(entry.getValue().command().name()) == null;
        });
    }

    @Override public void close() {
        ticker.cancel();
        finish("Le serveur arrête la partie de test.", true);
        bridge.close();
    }
}
