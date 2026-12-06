package fr.marcy.nocturne.simulation;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.gui.PlayerMenu;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.presentation.PhaseAnnouncements;
import fr.marcy.nocturne.presentation.PhaseStatus;
import fr.marcy.nocturne.presentation.PracticeHud;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Version;
import fr.marcy.nocturne.simulation.engine.SimulationRun;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.report.ReportStore;
import fr.marcy.nocturne.simulation.report.SimulationReport;
import fr.marcy.nocturne.simulation.report.SimulationReport.Status;
import fr.marcy.nocturne.simulation.scenario.ScenarioCatalogue;
import fr.marcy.nocturne.simulation.scenario.ScenarioCatalogue.Scenario;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Runs the laboratory on the server thread with a session that never reaches the real controller or statistics. */
public final class SimulationLab implements AutoCloseable {
    public static final String PERMISSION = "nocturne.admin";
    private static final int MAX_NIGHTS = 40;
    private record Job(SimulationPreset preset, Scenario scenario, long seed, Version botPolicyVersion) {
        Job(SimulationPreset preset, Scenario scenario, long seed) {
            this(preset, scenario, seed, Version.CURRENT);
        }
    }
    private final JavaPlugin plugin;
    private final GameController real;
    private final ConfigService configuration;
    private final MessageService messages;
    private final ReportStore reports;
    private final ArrayDeque<Job> queue = new ArrayDeque<>();
    private final BukkitTask ticker;
    private UUID owner;
    private Job job;
    private Instant startedAt;
    private SimulationRun run;
    private Practice practice;
    private ActionToken presented;
    private boolean batchPaused;
    private boolean humanBatch;
    private String skipReason;
    private boolean closed;
    private java.util.function.BooleanSupplier lobbyReserved = () -> false;
    private int elapsedTicks;
    private int completed;
    private int total;
    private int reportErrors;
    private long batchNumber;
    private SimulationReport latest;

    public SimulationLab(JavaPlugin plugin, GameController real, ConfigService configuration,
                         MessageService messages, ReportStore reports) {
        this.plugin = plugin;
        this.real = real;
        this.configuration = configuration;
        this.messages = messages;
        this.reports = reports;
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }

    public boolean active() { return owner != null; }
    public void reserveLobby(java.util.function.BooleanSupplier reserved) { lobbyReserved = reserved; }
    public boolean withHuman() {
        return job != null && job.preset().human() && run != null && run.human() != null;
    }
    public boolean reservesHuman() { return humanBatch; }
    public boolean paused() { return batchPaused; }
    public boolean stopping() { return skipReason != null; }
    public long batchNumber() { return batchNumber; }
    public boolean isBatch(long batch) { return active() && batchNumber == batch; }
    public SimulationRun run() { return run; }
    public String currentName() { return job == null ? "" : name(job); }
    public boolean currentScenario() { return job != null && job.scenario() != null; }
    public int completed() { return completed; }
    public int total() { return total; }
    public int reportErrors() { return reportErrors; }
    public SimulationReport latest() { return latest; }

    public void start(Player player, SimulationPreset preset) {
        checkStart(player);
        List<String> errors = preset.validationErrors();
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" ", errors));
        if (preset.human() && (!real.lobby() || lobbyReserved.getAsBoolean() || !real.managed(player.getUniqueId()))) {
            throw new IllegalStateException("Le mode avec joueur nécessite une place au lobby réel et aucune partie en cours.");
        }
        List<Job> jobs = new ArrayList<>();
        long seed = effectiveSeed(preset);
        for (int i = 0; i < preset.runs(); i++) {
            jobs.add(new Job(preset, null, seed++));
            if (preset.profile() != SimulationPreset.Profile.GAME) {
                for (Scenario scenario : ScenarioCatalogue.forSuite(ScenarioCatalogue.Suite.valueOf(preset.profile().name()))) {
                    jobs.add(new Job(preset, scenario, seed++));
                }
            }
        }
        begin(player, jobs);
    }

    public void test(Player player, SimulationPreset preset, List<Scenario> scenarios) {
        checkStart(player);
        long seed = effectiveSeed(preset);
        List<Job> jobs = new ArrayList<>();
        for (Scenario scenario : scenarios) jobs.add(new Job(preset, scenario, seed++));
        begin(player, jobs);
    }

    public void replay(Player player, SimulationReport report) {
        checkStart(player);
        Scenario scenario = report.scenarioId() == null ? null : ScenarioCatalogue.byId(report.scenarioId())
                .orElseThrow(() -> new IllegalArgumentException("Ce scénario n’existe plus dans le catalogue."));
        if (scenario == null && report.preset().human()) {
            throw new IllegalArgumentException("Une simulation avec joueur se relance depuis son preset. Les décisions humaines ne sont pas rejouées automatiquement.");
        }
        begin(player, List.of(new Job(report.preset(), scenario, report.seed(), report.botPolicyVersion())));
    }

    private void checkStart(Player player) {
        if (closed || !player.hasPermission(PERMISSION)) throw new IllegalStateException("Laboratoire indisponible.");
        if (active()) throw new IllegalStateException("Une simulation est déjà en cours.");
    }

    private static long effectiveSeed(SimulationPreset preset) {
        return preset.seed() == null ? ThreadLocalRandom.current().nextLong() : preset.seed();
    }

    private void begin(Player player, List<Job> jobs) {
        if (jobs.isEmpty()) throw new IllegalArgumentException("Aucun scénario à exécuter.");
        queue.addAll(jobs);
        owner = player.getUniqueId();
        Job first = queue.getFirst();
        humanBatch = jobs.stream().anyMatch(item -> item.scenario() == null && item.preset().human());
        batchPaused = first.scenario() == null && first.preset().interactive() && !first.preset().human();
        batchNumber++;
        completed = reportErrors = elapsedTicks = 0;
        latest = null;
        total = jobs.size();
        next();
    }

    private static String name(Job item) {
        return item.scenario() == null ? item.preset().name() : item.scenario().name();
    }

    private void next() {
        job = queue.pollFirst();
        if (job == null) {
            end();
            return;
        }
        startedAt = Instant.now();
        elapsedTicks = 0;
        if (job.scenario() != null) return;
        try {
            SimulationPreset preset = job.preset();
            Player human = preset.human() ? Bukkit.getPlayer(owner) : null;
            if (preset.human() && (human == null || !real.lobby() || !real.managed(owner))) {
                throw new IllegalStateException("Le joueur humain ne peut plus entrer dans la simulation.");
            }
            run = new SimulationRun(preset.rules(), job.seed(), preset.roleCounts(job.seed()),
                    human == null ? null : owner, human == null ? null : human.getName(), preset.behavior(), job.botPolicyVersion());
            if (batchPaused) run.pause();
            if (human != null) {
                practice = new Practice(run, human);
                presented = null;
                publish();
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    private void tick() {
        if (!active()) return;
        if (stopping()) {
            writeSkipped(12);
            return;
        }
        Player operator = Bukkit.getPlayer(owner);
        if (operator == null || !operator.hasPermission(PERMISSION)) {
            interrupt("L’administrateur a quitté le serveur ou a perdu sa permission.");
            return;
        }
        if (batchPaused) return;
        try {
            if (job == null) {
                next();
            } else if (job.scenario() != null) {
                executeScenario();
            } else if (run != null && (elapsedTicks += 5) >= 20) {
                elapsedTicks = 0;
                run.advance(job.preset().speed(), withHuman());
                publish();
                checkResult();
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    public void togglePause() {
        if (!active() || stopping()) return;
        batchPaused = !batchPaused;
        if (run == null) return;
        try {
            if (batchPaused) run.pause(); else run.resume();
            publish();
        } catch (RuntimeException error) { fail(error); }
    }

    public boolean step() {
        if (!active() || stopping()) return false;
        try {
            if (job == null) next();
            if (job == null) return false;
            if (job.scenario() != null) {
                executeScenario();
                return true;
            }
            if (run == null) return false;
            boolean changed = run.step();
            publish();
            checkResult();
            return changed;
        } catch (RuntimeException error) {
            fail(error);
            return false;
        }
    }

    public void stop() { interrupt("Arrêt demandé depuis le laboratoire."); }

    public void quit(Player player) {
        if (player.getUniqueId().equals(owner)) interrupt("L’administrateur a quitté le serveur.");
    }

    public boolean openJournal(Player player) {
        if (practice == null || !practice.valid(player)) return false;
        practice.menu.open(player);
        return true;
    }

    private void executeScenario() {
        var result = job.scenario().execute(job.seed());
        var config = new LinkedHashMap<String, String>();
        result.configuration().forEach((key, value) -> config.put(key, String.valueOf(value)));
        finish(result.passed() ? Status.PASSED : Status.FAILED, result.outcome(), config,
                result.actions(), result.assertions(), result.errors());
    }

    private void checkResult() {
        if (run == null || (!run.finished() && run.session().night() <= MAX_NIGHTS)) return;
        var result = run.session().result();
        if (result == null) {
            finish(Status.FAILED, "Aucune condition de victoire atteinte", gameConfig(job), run.log(),
                    List.of("ÉCHEC — le moteur doit produire un résultat."), List.of("La limite de " + MAX_NIGHTS + " nuits a été atteinte."));
            return;
        }
        boolean forced = result.outcome() == fr.marcy.nocturne.game.win.GameResult.Outcome.FORCED;
        finish(forced ? Status.FAILED : Status.PASSED, result.outcome().name(), gameConfig(job), run.log(),
                List.of("OK — composition validée et rôles attribués par le moteur.",
                        forced ? "ÉCHEC — aucune victoire normale avant la limite." : "OK — le moteur a produit un résultat de fin de partie."),
                forced ? List.of("La simulation s’est terminée sans résultat naturel.") : List.of());
    }

    private Map<String, String> gameConfig(Job item) {
        Map<String, String> config = new LinkedHashMap<>();
        config.put("participants", String.valueOf(item.preset().participants()));
        config.put("bots", String.valueOf(item.preset().bots()));
        config.put("rôles", item.preset().roleCounts(item.seed()).toString());
        config.put("durées", item.preset().rules().timers().toString());
        return config;
    }

    private void fail(RuntimeException error) {
        plugin.getLogger().log(Level.WARNING, "Erreur pendant une simulation Nocturne", error);
        if (job == null) {
            interrupt("Erreur en préparant la simulation : " + error);
            return;
        }
        finish(Status.FAILED, "Exception", Map.of(), run == null ? List.of() : run.log(),
                List.of(), List.of(error.toString()));
    }

    private void finish(Status status, String outcome, Map<String, String> config, List<String> actions,
                        List<String> assertions, List<String> errors) {
        Job finished = job;
        if (finished == null) return;
        record(finished, status, startedAt, outcome, config, actions, assertions, errors);
        completed++;
        clearRun();
        job = null;
        if (status == Status.FAILED && finished.preset().stopOnError()) {
            skipRemaining("Non exécuté après un échec.");
            return;
        }
        if (queue.isEmpty()) end();
    }

    private void interrupt(String reason) {
        if (!active() || stopping()) return;
        if (job != null) {
            record(job, Status.INTERRUPTED, startedAt, reason, Map.of(),
                    run == null ? List.of() : run.log(), List.of(), List.of());
            completed++;
        }
        clearRun();
        job = null;
        skipRemaining(reason);
    }

    private void skipRemaining(String reason) {
        skipReason = reason;
        humanBatch = false;
        if (queue.isEmpty()) end();
    }

    private void writeSkipped(int maximum) {
        for (int index = 0; index < maximum && !queue.isEmpty(); index++) {
            record(queue.removeFirst(), Status.NOT_RUN, Instant.now(), skipReason, Map.of(), List.of(), List.of(), List.of());
            completed++;
        }
        if (queue.isEmpty()) end();
    }

    private void clearRun() {
        if (practice != null) practice.closeView();
        practice = null;
        presented = null;
        if (run != null) {
            try { run.stop(); }
            catch (RuntimeException error) { plugin.getLogger().log(Level.WARNING, "Nettoyage d’une simulation Nocturne", error); }
            run = null;
        }
    }

    private void record(Job item, Status status, Instant start, String outcome, Map<String, String> config,
                        List<String> actions, List<String> assertions, List<String> errors) {
        SimulationReport report = new SimulationReport(UUID.randomUUID(), item.preset(),
                item.scenario() == null ? null : item.scenario().id(), item.seed(), status, start, Instant.now(),
                outcome, config, actions, assertions, errors, item.botPolicyVersion());
        if (status != Status.NOT_RUN || latest == null) latest = report;
        UUID recipient = owner;
        long batch = batchNumber;
        try {
            reports.saveLater(report, error -> {
                if (!plugin.isEnabled()) return;
                try { Bukkit.getScheduler().runTask(plugin, () -> reportFailed(report, recipient, batch)); }
                catch (IllegalStateException ignored) { /* The store logs write errors during shutdown. */ }
            });
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.SEVERE, "Écriture impossible du rapport " + report.id(), error);
            reportFailed(report, recipient, batch);
        }
    }

    private void reportFailed(SimulationReport report, UUID recipient, long batch) {
        if (batch == batchNumber) reportErrors++;
        Player operator = Bukkit.getPlayer(recipient);
        if (operator != null && operator.hasPermission(PERMISSION)) {
            messages.send(operator, Component.text("Le rapport " + report.id() + " n’a pas pu être sauvegardé.", NamedTextColor.RED));
        }
    }

    private void end() {
        Player operator = Bukkit.getPlayer(owner);
        if (operator != null && operator.hasPermission(PERMISSION)) {
            messages.send(operator, Component.text("Laboratoire Nocturne · Exécution terminée. Consultez l’historique de /nocturne test.", NamedTextColor.GOLD));
        }
        owner = null;
        batchPaused = false;
        humanBatch = false;
        skipReason = null;
    }

    static String practicePhaseLabel(GamePhase phase) {
        return "Simulation · " + switch (phase) {
            case MAYOR_ELECTION -> "Capitaine";
            case DAY_DISCUSSION -> "Débat";
            case DAY_NOMINATION -> "Tribunal";
            case DAY_VOTE -> "Vote";
            case NIGHT_ACTIONS -> "La nuit tombe";
            case VILLAGE_VERDICT -> "Grâce";
            case SERVANT_CHOICE, DEATH_RESOLUTION -> "Réactions";
            case PAUSED -> "En pause";
            default -> GameController.phaseName(phase);
        };
    }

    private void publish() {
        if (run == null) return;
        List<GameEvent> events = run.drainEvents();
        if (practice == null || !practice.valid(practice.player)) return;
        Player player = practice.player;
        GameSession game = run.session();
        GamePhase publicPhase = PhaseStatus.publicPhase(game.phase());
        String phaseLabel = practicePhaseLabel(publicPhase);
        Component status = PhaseStatus.playerCountdown(game, owner)
                ? messages.status(phaseLabel, game.remainingSeconds()) : Component.text(phaseLabel);
        practice.hud.status(status.color(NamedTextColor.GOLD));
        practice.announcements.observe(game.night(), events);
        for (GameEvent event : events) {
            if (event.recipient() != null && !event.recipient().equals(owner)) continue;
            if (event.key().equals("role")) {
                var participant = game.participants().get(owner);
                if (participant == null || participant.role() == null) continue;
                messages.revealRole(player, participant.role());
                practice.sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 0.8f);
            } else if (!event.key().equals("phase") && !event.key().equals("return-lobby")) {
                if (event.key().equals("vote") && event.recipient() == null && !configuration.bool("public-vote", true)) continue;
                if (event.key().equals("death") && !configuration.bool("reveal-dead-roles", true)) {
                    messages.send(player, "death.announced", Map.of("player", event.values().getOrDefault("player", "")));
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>(event.values());
                String role = values.get("role");
                if (role != null) {
                    try { values.put("role", messages.roleName(RoleId.valueOf(role))); }
                    catch (IllegalArgumentException ignored) { }
                }
                if (event.key().equals("game-end") && game.result() != null) {
                    String outcome = game.result().outcome().name().toLowerCase(Locale.ROOT).replace('_', '-');
                    boolean won = game.result().winners().contains(owner) || game.result().individualWinners().contains(owner);
                    messages.cinematic(player, "end." + outcome, "end.practice", Map.of(), game.remainingSeconds());
                    messages.send(player, "events.game-end", Map.of("result", GameController.outcomeName(game.result().outcome().name())));
                    practice.sound(won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_BELL_USE, 0.7f, 1f);
                } else {
                    messages.send(player, "events." + event.key(), values);
                    if (event.key().equals("selection") || event.key().startsWith("pack-")) practice.menu.refreshPackVote(player);
                }
            }
        }
        ActionToken token = game.token();
        if (token.equals(presented)) return;
        presented = token;
        switch (publicPhase) {
            case NIGHT_TRANSITION -> {
                if (practice.announcements.firstAnnouncement(publicPhase)) {
                    messages.cinematic(player, "night.title", "night.subtitle", Map.of("night", game.night()), game.remainingSeconds());
                    practice.sound(Sound.AMBIENT_CAVE, 0.3f, 0.8f);
                }
            }
            case DAWN -> {
                if (practice.announcements.firstAnnouncement(publicPhase)) {
                    messages.cinematic(player, "dawn.title", "dawn.subtitle", Map.of(), game.remainingSeconds());
                    practice.sound(Sound.BLOCK_BELL_USE, 0.6f, 1f);
                }
            }
            case DAY_VOTE -> {
                if (practice.announcements.firstAnnouncement(publicPhase)) {
                    messages.cinematic(player, "vote.title", "vote.subtitle", Map.of(), game.remainingSeconds());
                }
            }
            default -> { }
        }
        boolean atPracticeMenu = practice.isViewing();
        boolean available = !game.availableActions(owner).isEmpty();
        boolean repeatPrivatePhase = publicPhase == practice.presentedPhase && PhaseStatus.privateWindow(game.phase());
        boolean wasActing = practice.wasActing;
        practice.presentedPhase = publicPhase;
        practice.wasActing = available;
        if (atPracticeMenu) {
            if (available) practice.menu.actions(player);
            else if (!repeatPrivatePhase || wasActing) practice.menu.open(player);
        } else if (available && job.preset().interactive() && player.getOpenInventory().getTopInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
            practice.menu.actions(player);
        }
    }

    @Override public void close() {
        closed = true;
        ticker.cancel();
        interrupt("Arrêt du plugin.");
        if (stopping()) writeSkipped(queue.size());
    }

    private final class Practice implements PlayerMenu.Context {
        private final SimulationRun game;
        private final Player player;
        private final PlayerMenu menu = new PlayerMenu(this);
        private final PhaseAnnouncements announcements = new PhaseAnnouncements();
        private final PracticeHud hud;
        private GuiMenu view;
        private GamePhase presentedPhase;
        private boolean wasActing;

        private Practice(SimulationRun game, Player player) {
            this.game = game;
            this.player = player;
            this.hud = real.practiceHud(player);
        }
        private boolean valid(Player viewer) {
            return practice == this && run == game && viewer.isOnline() && viewer.getUniqueId().equals(owner)
                    && viewer.hasPermission(PERMISSION);
        }
        private boolean isViewing() { return view != null && player.getOpenInventory().getTopInventory() == view.getInventory(); }
        private void closeView() {
            if (isViewing()) player.closeInventory();
            hud.close();
            if (player.isOnline()) {
                player.sendActionBar(Component.empty());
                messages.finishTitles(player);
            }
        }
        private void sound(Sound sound, float volume, float pitch) {
            real.sound(player, sound, volume, pitch);
        }
        @Override public GuiMenu inventory(int size, String title) {
            view = new GuiMenu(size, title, () -> valid(player));
            return view;
        }
        @Override public GameSession session() { return game.session(); }
        @Override public String phaseName() { return GameController.phaseName(session().phase()); }
        @Override public MessageService messages() { return messages; }
        @Override public ConfigService config() { return configuration; }
        @Override public boolean current(GameSession session, ActionToken token) {
            return valid(player) && session == session() && session.token().equals(token);
        }
        @Override public boolean lobby() { return false; }
        @Override public boolean packLoaded(Player player) { return real.packLoaded(player); }
        @Override public boolean practice() { return true; }
        @Override public boolean genericHead(UUID id) { return game.isBot(id) || real.genericHead(id); }
        @Override public void flush() { publish(); }
        @Override public boolean submit(Player player, ActionType action, List<UUID> targets, ActionToken token) {
            if (!valid(player)) return false;
            boolean accepted = game.submit(action, targets, token);
            if (accepted) {
                sound(Sound.UI_BUTTON_CLICK, 0.4f, 1.3f);
                messages.send(player, "game.action-accepted");
            }
            publish();
            checkResult();
            return accepted;
        }
        @Override public void pass(Player player, ActionToken token) {
            if (!valid(player)) return;
            game.pass(token);
            player.closeInventory();
            publish();
            checkResult();
        }
    }
}
