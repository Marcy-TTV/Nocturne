package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/** Owns a rules session and its virtual clock. It never schedules Bukkit work or changes live state. */
public final class SimulationRun {
    private final GameSession session;
    private final UUID human;
    private final Map<UUID, BotPolicy> bots = new LinkedHashMap<>();
    private final BotPolicy.Version policyVersion;
    private final boolean withTrace;
    private final List<GameEvent> events = new ArrayList<>();
    private final List<String> log = new ArrayList<>();
    private long respondedRevision = -1;
    private boolean respondedBeforePause;
    private boolean clearedKnowledge;
    private int virtualSeconds;

    public SimulationRun(GameRules rules, long seed, Map<RoleId, Integer> counts,
                         UUID human, String humanName, BotBehavior behavior) {
        this(rules, seed, counts, human, humanName, behavior, BotPolicy.Version.CURRENT);
    }

    public SimulationRun(GameRules rules, long seed, Map<RoleId, Integer> counts,
                         UUID human, String humanName, BotBehavior behavior, BotPolicy.Version policyVersion) {
        this(rules, seed, counts, human, humanName, behavior, policyVersion, true);
    }

    static SimulationRun headless(GameRules rules, long seed, Map<RoleId, Integer> counts,
                                  BotBehavior behavior, BotPolicy.Version policyVersion) {
        return new SimulationRun(rules, seed, counts, null, null, behavior, policyVersion, false);
    }

    private SimulationRun(GameRules rules, long seed, Map<RoleId, Integer> counts,
                          UUID human, String humanName, BotBehavior behavior, BotPolicy.Version policyVersion,
                          boolean withTrace) {
        Objects.requireNonNull(behavior);
        Objects.requireNonNull(counts);
        this.policyVersion = Objects.requireNonNull(policyVersion);
        this.withTrace = withTrace;
        this.human = human;
        session = new GameSession(rules, seed);
        int participants = counts.values().stream().filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
        var errors = new RoleAssignmentService(new fr.marcy.nocturne.role.RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants())).validate(counts, participants, rules.minimumPlayers());
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join(" ", errors));

        int botCount = participants - (human == null ? 0 : 1);
        Random random = new Random(seed);
        for (int index = 1; index <= botCount; index++) {
            UUID id = botId(index, human);
            bots.put(id, new BotPolicy(behavior, random.nextLong(), index, false, policyVersion));
            addParticipant(id, String.format(Locale.ROOT, "Bot %02d", index));
        }
        if (human != null) addParticipant(human, Objects.requireNonNull(humanName));
        session.start(counts);
        if (withTrace) log.add("Départ avec " + botCount + " bots, seed " + seed + ", comportement " + behavior);
        collectEvents();
    }

    public GameSession session() { return session; }
    public UUID human() { return human; }
    public boolean isBot(UUID id) { return bots.containsKey(id); }
    public boolean paused() { return session.phase() == GamePhase.PAUSED; }
    public boolean finished() { return session.result() != null; }
    int virtualSeconds() { return virtualSeconds; }
    public int aliveBots() {
        return (int) bots.keySet().stream().map(session.participants()::get).filter(Participant::alive).count();
    }
    public int deadBots() { return bots.size() - aliveBots(); }

    /** Executes current actions once per phase revision and then advances the engine clock. */
    public boolean advance(int virtualSeconds) { return advance(virtualSeconds, false); }

    /** Stops accelerated time at a new human action and counts at most one second in that window. */
    public boolean advance(int virtualSeconds, boolean protectHumanWindows) {
        if (virtualSeconds < 0) throw new IllegalArgumentException("Le temps à avancer doit être positif.");
        boolean advanced = false;
        for (int second = 0; second < virtualSeconds && !paused() && !finished(); second++) {
            boolean humanAlreadyActing = protectHumanWindows && humanMayAct();
            long revision = session.revision();
            playBots();
            if (session.revision() == revision) tick();
            advanced = true;
            if (protectHumanWindows && (humanAlreadyActing || humanMayAct())) break;
        }
        return advanced;
    }

    /** Advances one actionable window with the same deadline rules as a natural timeout. */
    public boolean step() {
        if (finished()) return false;
        boolean wasPaused = paused();
        if (wasPaused) resume();
        try {
            long revision = session.revision();
            playBots();
            while (!finished() && session.revision() == revision) tick();
            return true;
        } finally {
            if (wasPaused && !finished()) pause();
        }
    }

    public boolean pause() {
        if (!session.pause()) return false;
        respondedBeforePause = respondedRevision == session.revision() - 1;
        collectEvents();
        return true;
    }

    public boolean resume() {
        if (!session.resume()) return false;
        if (respondedBeforePause) respondedRevision = session.revision();
        respondedBeforePause = false;
        collectEvents();
        return true;
    }

    public void stop() {
        if (finished()) return;
        if (withTrace) log.add("Arrêt demandé.");
        session.stop();
        collectEvents();
    }

    public boolean submit(ActionType action, List<UUID> targets, ActionToken token) {
        return human != null && submit(human, action, targets, token);
    }

    public boolean pass(ActionToken token) {
        return human != null && pass(human, token);
    }

    public Map<UUID, Set<ActionType>> pendingActions() {
        Map<UUID, Set<ActionType>> pending = new LinkedHashMap<>();
        for (UUID id : session.participants().keySet()) {
            if (isBot(id) && respondedRevision == session.revision()) continue;
            Set<ActionType> actions = session.availableActions(id);
            if (!actions.isEmpty()) pending.put(id, actions);
        }
        return Collections.unmodifiableMap(pending);
    }

    public List<GameEvent> drainEvents() {
        collectEvents();
        List<GameEvent> result = List.copyOf(events);
        events.clear();
        return result;
    }

    public List<String> log() {
        collectEvents();
        return List.copyOf(log);
    }

    private boolean humanMayAct() {
        return human != null && (!session.availableActions(human).isEmpty() || !session.variantChoices(human).isEmpty());
    }

    private void playBots() {
        collectEvents();
        long revision = session.revision();
        playVariantChoices(revision);
        if (respondedRevision == revision || !session.active()) return;
        respondedRevision = revision;
        for (var entry : bots.entrySet()) {
            UUID actor = entry.getKey();
            // Two different witch potions may be used during the same window.
            for (int move = 0; move < 3 && session.revision() == revision; move++) {
                Set<ActionType> available = session.availableActions(actor);
                if (available.isEmpty()) break;
                Map<ActionType, List<BotPolicy.Candidate>> options = new EnumMap<>(ActionType.class);
                for (ActionType action : available) {
                    options.put(action, session.eligibleTargets(actor, action).stream()
                            .map(id -> new BotPolicy.Candidate(id, session.name(id))).toList());
                }
                BotPolicy.Decision decision = entry.getValue().choose(session.phase(), session.night(), actor, options);
                if (decision == null) {
                    pass(actor, session.token());
                    break;
                }
                if (!submit(actor, decision.action(), decision.targets(), session.token())) {
                    throw new IllegalStateException("Action de bot refusée : " + session.name(actor) + " " + decision.action());
                }
                if (decision.action() != ActionType.HEAL && decision.action() != ActionType.POISON) break;
            }
        }
        playVariantChoices(revision);
    }

    /** Consent can open a relay for an earlier bot without changing the phase revision. */
    private void playVariantChoices(long revision) {
        for (int pass = 0; pass < 3 && session.revision() == revision && session.active(); pass++) {
            boolean changed = false;
            for (UUID actor : bots.keySet()) {
                if (session.revision() != revision) return;
                var choices = session.variantChoices(actor);
                if (choices.isEmpty()) continue;
                var choice = choices.getFirst();
                if (!session.chooseVariant(actor, choice.id(), session.token()))
                    throw new IllegalStateException("Variant choice refused");
                if (withTrace) recordAction(actor, choice.title(), true);
                collectEvents();
                changed = true;
            }
            if (!changed) return;
        }
    }

    private boolean submit(UUID actor, ActionType action, List<UUID> targets, ActionToken token) {
        boolean accepted = session.submit(actor, action, targets, token);
        if (withTrace) {
            String names = targets == null ? "" : targets.stream().map(session::name).collect(Collectors.joining(", "));
            recordAction(actor, action + (names.isEmpty() ? "" : " → " + names), accepted);
        }
        collectEvents();
        return accepted;
    }

    private boolean pass(UUID actor, ActionToken token) {
        boolean accepted = session.pass(actor, token);
        if (withTrace) recordAction(actor, "Passe", accepted);
        collectEvents();
        return accepted;
    }

    private void recordAction(UUID actor, String action, boolean accepted) {
        log.add(session.name(actor) + " · " + action + (accepted ? "" : " · refusé"));
    }

    private void tick() {
        session.tick();
        virtualSeconds++;
        collectEvents();
    }

    private void collectEvents() {
        List<GameEvent> batch = session.drainEvents();
        Map<UUID, Participant> participants = batch.isEmpty() ? Map.of() : session.participants();
        List<BotPolicy> present = null;
        for (GameEvent event : batch) {
            if (withTrace) {
                events.add(event);
                String recipient = event.recipient() == null ? "" : " → " + session.name(event.recipient());
                log.add(event.key() + recipient + " " + new TreeMap<>(event.values()));
            }
            if (event.recipient() == null) {
                if (policyVersion == BotPolicy.Version.V1) {
                    for (BotPolicy bot : bots.values()) bot.observe(event);
                } else {
                    if (present == null) {
                        present = bots.entrySet().stream()
                                .filter(entry -> connected(participants.get(entry.getKey())))
                                .map(Map.Entry::getValue).toList();
                    }
                    BotPolicy.observePublic(event, true, present);
                }
            } else {
                BotPolicy recipientBot = bots.get(event.recipient());
                if (recipientBot != null && (policyVersion == BotPolicy.Version.V1
                        || connected(participants.get(event.recipient())))) {
                    recipientBot.observePrivate(event.recipient(), event);
                }
            }
        }
        if (finished() && !clearedKnowledge) {
            bots.values().forEach(BotPolicy::clearKnowledge);
            clearedKnowledge = true;
        }
    }

    private static boolean connected(Participant participant) {
        return participant != null && participant.connected();
    }

    private void addParticipant(UUID id, String name) {
        if (!session.join(id, name) || !session.ready(id, true)) {
            throw new IllegalStateException("Impossible de préparer " + name + ".");
        }
    }

    private static UUID botId(int index, UUID human) {
        String key = "nocturne:simulation:" + index;
        UUID id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        return id.equals(human) ? UUID.nameUUIDFromBytes((key + ":bot").getBytes(StandardCharsets.UTF_8)) : id;
    }
}
