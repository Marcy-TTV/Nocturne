package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** A bot receives only its own events, public events and its legal action candidates. */
public final class BotPolicy {
    public record Candidate(UUID id, String name) {}
    public record Decision(ActionType action, List<UUID> targets) {}

    private final BotBehavior behavior;
    private final Random random;
    private final int seat;
    private final boolean varyChoices;
    private final Map<String, RoleId> inspected = new HashMap<>();
    private final Set<String> pack = new HashSet<>();
    private RoleId role;
    private String lover;

    public BotPolicy(BotBehavior behavior, long seed, int seat) {
        this(behavior, seed, seat, false);
    }

    public BotPolicy(BotBehavior behavior, long seed, int seat, boolean varyChoices) {
        this.behavior = behavior;
        this.random = new Random(seed);
        this.seat = seat;
        this.varyChoices = varyChoices;
    }

    public void observe(GameEvent event) {
        switch (event.key()) {
            case "role" -> role = RoleId.valueOf(event.values().get("role"));
            case "pack" -> pack.addAll(List.of(event.values().get("members").split(", ")));
            case "inspect" -> inspected.put(event.values().get("target"), RoleId.valueOf(event.values().get("role")));
            case "lovers" -> lover = event.values().get("partner");
            default -> { }
        }
    }

    public Decision choose(GamePhase phase, int night, UUID actor, Map<ActionType, List<Candidate>> options) {
        List<ActionType> legal = options.keySet().stream()
                .filter(action -> options.get(action).size() >= targetCount(action))
                .sorted()
                .toList();
        if (legal.isEmpty()) return null;
        ActionType action = chooseAction(legal, options);
        if (action == null) return null;

        List<Candidate> candidates = new ArrayList<>(options.get(action));
        List<UUID> targets = new ArrayList<>(targetCount(action));
        while (targets.size() < targetCount(action)) {
            Candidate chosen = switch (behavior) {
                case RANDOM -> candidates.get(random.nextInt(candidates.size()));
                case STANDARD -> standard(candidates, actor, action);
                case STRATEGIC -> strategic(candidates, actor, phase, action);
                case SCRIPTED -> scripted(candidates, phase, night, action);
            };
            candidates.remove(chosen);
            targets.add(chosen.id());
        }
        return new Decision(action, List.copyOf(targets));
    }

    private ActionType chooseAction(List<ActionType> legal, Map<ActionType, List<Candidate>> options) {
        if (behavior == BotBehavior.RANDOM) return legal.get(random.nextInt(legal.size()));
        if (legal.contains(ActionType.HEAL)
                && (behavior != BotBehavior.STRATEGIC || options.get(ActionType.HEAL).stream().noneMatch(this::enemy))) {
            return ActionType.HEAL;
        }
        if (legal.contains(ActionType.POISON)) {
            // Save the poison until there is a known target.
            return behavior == BotBehavior.STRATEGIC && options.get(ActionType.POISON).stream().noneMatch(this::enemy)
                    ? null : ActionType.POISON;
        }
        return legal.getFirst() == ActionType.HEAL ? null : legal.getFirst();
    }

    private static int targetCount(ActionType action) { return action == ActionType.CUPID ? 2 : 1; }

    private Candidate standard(List<Candidate> candidates, UUID actor, ActionType action) {
        if (action == ActionType.PROTECT) {
            return candidates.stream().filter(candidate -> candidate.id().equals(actor)).findFirst().orElse(candidates.getFirst());
        }
        List<Candidate> others = candidates.stream().filter(candidate -> !candidate.id().equals(actor)).toList();
        List<Candidate> choices = others.isEmpty() ? candidates : others;
        return varyChoices ? choices.get(random.nextInt(choices.size())) : choices.getFirst();
    }

    private Candidate strategic(List<Candidate> candidates, UUID actor, GamePhase phase, ActionType action) {
        if (action == ActionType.CUPID || action == ActionType.WHITE_KILL) return standard(candidates, actor, action);
        Candidate best = candidates.getFirst();
        int score = Integer.MIN_VALUE;
        int tied = 0;
        for (Candidate candidate : candidates) {
            int next = score(candidate, actor, phase, action);
            if (next > score) {
                best = candidate;
                score = next;
                tied = 1;
            } else if (varyChoices && next == score && random.nextInt(++tied) == 0) {
                best = candidate;
            }
        }
        return best;
    }

    private int score(Candidate candidate, UUID actor, GamePhase phase, ActionType action) {
        boolean self = candidate.id().equals(actor);
        boolean loved = candidate.name().equals(lover);
        boolean knownAlly = pack.contains(candidate.name())
                || role != null && inspected.containsKey(candidate.name()) && inspected.get(candidate.name()).camp() == role.camp();
        return switch (action) {
            case INSPECT -> inspected.containsKey(candidate.name()) ? -5 : 0;
            case PROTECT, HEAL, SUCCESSOR -> loved ? 5 : knownAlly ? 3 : self ? 2 : enemy(candidate) ? -4 : 0;
            case VOTE -> phase == GamePhase.MAYOR_ELECTION
                    ? loved || knownAlly ? 4 : self ? 1 : enemy(candidate) ? -4 : 0
                    : role == RoleId.JESTER && phase == GamePhase.DAY_VOTE && self
                            ? 6 : harmfulScore(candidate, self, loved, knownAlly);
            case PACK_VOTE, POISON, SHOOT, RAVEN -> harmfulScore(candidate, self, loved, knownAlly);
            default -> 0;
        };
    }

    private int harmfulScore(Candidate candidate, boolean self, boolean loved, boolean knownAlly) {
        return self || loved ? -8 : knownAlly ? -5 : enemy(candidate) ? 5 : 0;
    }

    private boolean enemy(Candidate candidate) {
        RoleId knowledge = inspected.get(candidate.name());
        return role != null && knowledge != null && role.isWolf() != knowledge.isWolf();
    }

    /** Fixed sequence of target positions in the legal list, indexed by the current stage. */
    private Candidate scripted(List<Candidate> candidates, GamePhase phase, int night, ActionType action) {
        int offset = switch (action) {
            case CUPID, PACK_VOTE, HEAL, POISON, WHITE_KILL -> night - 1;
            case PROTECT, INSPECT, RAVEN, SHOOT, SUCCESSOR -> night + seat - 2;
            case VOTE -> phase == GamePhase.MAYOR_ELECTION ? seat - 1 : night;
        };
        return candidates.get(Math.floorMod(offset, candidates.size()));
    }

    void clearKnowledge() {
        role = null;
        lover = null;
        pack.clear();
        inspected.clear();
    }
}
