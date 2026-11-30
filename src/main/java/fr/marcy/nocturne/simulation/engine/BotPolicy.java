package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
    private final Map<String, String> packVotes = new LinkedHashMap<>();
    private final Map<String, String> dayBallots = new LinkedHashMap<>();
    private final Map<String, Integer> publicVotes = new LinkedHashMap<>();
    private final Set<String> deadPlayers = new HashSet<>();
    private RoleId role;
    private String lover;
    private GamePhase observedPhase;
    private GamePhase lastVotePhase;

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
        if (event == null || event.key() == null) return;
        Map<String, String> values = event.values();
        switch (event.key()) {
            case "role" -> {
                String assigned = values.get("role");
                if (assigned != null) role = RoleId.valueOf(assigned);
            }
            case "pack" -> {
                String members = values.get("members");
                if (members != null && !members.isBlank()) {
                    pack.addAll(List.of(members.split(", ")));
                }
            }
            case "inspect" -> {
                String target = values.get("target");
                String inspectedRole = values.get("role");
                if (target != null && inspectedRole != null) {
                    inspected.put(target, RoleId.valueOf(inspectedRole));
                }
            }
            case "lovers" -> lover = values.get("partner");
            case "selection", "pack-changed" -> {
                String voter = values.get("voter");
                String target = values.get("target");
                if (voter != null) {
                    if (validPlayerName(target) && !deadPlayers.contains(target)) {
                        packVotes.put(voter, target);
                    } else {
                        packVotes.remove(voter);
                    }
                }
            }
            case "pack-cancelled", "pack-abstained" -> {
                String voter = values.get("voter");
                if (voter != null) packVotes.remove(voter);
            }
            case "vote" -> {
                if (!isMayorVote(observedPhase)) {
                    String voter = values.get("voter");
                    String target = values.get("target");
                    if (voter != null) {
                        String previous = dayBallots.remove(voter);
                        if (previous != null) decrementPublicVote(previous);
                        if (validPlayerName(target) && !deadPlayers.contains(target)) {
                            dayBallots.put(voter, target);
                            publicVotes.merge(target, 1, Integer::sum);
                        }
                    } else if (validPlayerName(target) && !deadPlayers.contains(target)) {
                        publicVotes.merge(target, 1, Integer::sum);
                    }
                }
            }
            case "raven" -> {
                String marked = values.getOrDefault("player", values.get("target"));
                if (validPlayerName(marked) && !deadPlayers.contains(marked)) {
                    publicVotes.merge(marked, 2, Integer::sum);
                }
            }
            case "death" -> {
                String dead = values.get("player");
                if (validPlayerName(dead)) {
                    deadPlayers.add(dead);
                    packVotes.remove(dead);
                    packVotes.values().removeIf(dead::equals);
                    dayBallots.remove(dead);
                    dayBallots.values().removeIf(dead::equals);
                    publicVotes.remove(dead);
                }
            }
            case "phase" -> {
                String phaseName = values.get("phase");
                if (phaseName != null && !phaseName.isBlank()) {
                    try {
                        GamePhase next = GamePhase.valueOf(phaseName);
                        observedPhase = next;
                        if (next == GamePhase.MAYOR_ELECTION || next == GamePhase.DAY_VOTE) {
                            lastVotePhase = next;
                        }
                        if (next == GamePhase.NIGHT_TRANSITION || next == GamePhase.DAWN
                                || next == GamePhase.LOBBY || next == GamePhase.IDLE || next == GamePhase.GAME_END) {
                            packVotes.clear();
                        }
                        if (next == GamePhase.DAWN || next == GamePhase.DAY_DISCUSSION
                                || next == GamePhase.LOBBY || next == GamePhase.IDLE
                                || next == GamePhase.GAME_END || next == GamePhase.ROLE_REVEAL) {
                            dayBallots.clear();
                            publicVotes.clear();
                        }
                        if (next == GamePhase.LOBBY || next == GamePhase.IDLE || next == GamePhase.ROLE_REVEAL) {
                            deadPlayers.clear();
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Ignore unknown phase names defensively.
                    }
                }
            }
            case "return-lobby" -> clearKnowledge();
            default -> { }
        }
    }

    public Decision choose(GamePhase phase, int night, UUID actor, Map<ActionType, List<Candidate>> options) {
        List<ActionType> legal = options.keySet().stream()
                .filter(action -> options.get(action).size() >= targetCount(action))
                .sorted()
                .toList();
        if (legal.isEmpty()) return null;
        ActionType action = chooseAction(legal, options, night, actor);
        if (action == null) return null;

        List<Candidate> candidates = new ArrayList<>(options.get(action));
        List<UUID> targets = new ArrayList<>(targetCount(action));
        while (targets.size() < targetCount(action)) {
            Candidate chosen = switch (behavior) {
                case RANDOM -> candidates.get(random.nextInt(candidates.size()));
                case STANDARD -> standard(candidates, actor, phase, action);
                case STRATEGIC -> strategic(candidates, actor, phase, action);
                case SCRIPTED -> scripted(candidates, phase, night, action);
            };
            candidates.remove(chosen);
            targets.add(chosen.id());
        }
        return new Decision(action, List.copyOf(targets));
    }

    private ActionType chooseAction(List<ActionType> legal, Map<ActionType, List<Candidate>> options, int night, UUID actor) {
        if (behavior == BotBehavior.RANDOM) return legal.get(random.nextInt(legal.size()));
        if (legal.contains(ActionType.HEAL)
                && (behavior != BotBehavior.STRATEGIC || options.get(ActionType.HEAL).stream().noneMatch(this::enemy))) {
            return ActionType.HEAL;
        }
        if (legal.contains(ActionType.POISON)) {
            return behavior == BotBehavior.STRATEGIC && !shouldUsePoison(options.get(ActionType.POISON), night, actor)
                    ? null : ActionType.POISON;
        }
        return legal.getFirst() == ActionType.HEAL ? null : legal.getFirst();
    }

    private boolean shouldUsePoison(List<Candidate> candidates, int night, UUID actor) {
        for (Candidate candidate : candidates) {
            boolean self = candidate.id().equals(actor);
            boolean loved = candidate.name().equals(lover);
            boolean knownAlly = knownAlly(candidate);
            if (self || loved || knownAlly) continue;
            if (enemy(candidate) || publicVotes.getOrDefault(candidate.name(), 0) > 0 || night >= 2) {
                return true;
            }
        }
        return false;
    }

    private static int targetCount(ActionType action) { return action == ActionType.CUPID ? 2 : 1; }

    private Candidate standard(List<Candidate> candidates, UUID actor, GamePhase phase, ActionType action) {
        if (action == ActionType.PROTECT) {
            return candidates.stream().filter(candidate -> candidate.id().equals(actor)).findFirst().orElse(candidates.getFirst());
        }
        List<Candidate> choices = filterSafeTargets(candidates, actor, phase, action);
        if (action == ActionType.PACK_VOTE) {
            List<Candidate> rallied = leadingPackTargets(choices);
            if (!rallied.isEmpty()) choices = rallied;
        }
        return varyChoices ? choices.get(random.nextInt(choices.size())) : choices.getFirst();
    }

    private Candidate strategic(List<Candidate> candidates, UUID actor, GamePhase phase, ActionType action) {
        if (action == ActionType.CUPID) return standard(candidates, actor, phase, action);
        List<Candidate> pool = candidates;
        if (lover != null && isHostile(phase, action)) {
            List<Candidate> nonLover = candidates.stream().filter(candidate -> !candidate.name().equals(lover)).toList();
            if (!nonLover.isEmpty()) pool = nonLover;
        }
        Candidate best = pool.getFirst();
        int score = Integer.MIN_VALUE;
        int tied = 0;
        for (Candidate candidate : pool) {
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
        boolean knownAlly = knownAlly(candidate);
        return switch (action) {
            case INSPECT -> self ? -100 : inspected.containsKey(candidate.name()) ? -5 : 0;
            case PROTECT, HEAL, SUCCESSOR -> loved ? 8 : knownAlly ? 3 : self ? 2 : enemy(candidate) ? -4 : 0;
            case VOTE -> isMayorVote(phase)
                    ? (loved ? 8 : knownAlly ? 4 : self ? 1 : enemy(candidate) ? -4 : 0)
                    : (role == RoleId.JESTER && lover == null && phase == GamePhase.DAY_VOTE && self
                            ? 6 : harmfulScore(candidate, self, loved, knownAlly));
            case PACK_VOTE -> {
                if (loved) yield -200;
                if (self) yield -100;
                int base = harmfulScore(candidate, false, false, knownAlly);
                yield base + packVoteCount(candidate.name()) * 10;
            }
            case POISON -> {
                if (loved) yield -200;
                if (self) yield -100;
                int base = harmfulScore(candidate, false, false, knownAlly);
                int suspicion = Math.min(15, publicVotes.getOrDefault(candidate.name(), 0) * 3);
                yield base + (knownAlly ? 0 : suspicion);
            }
            case WHITE_KILL -> loved ? -200 : self ? -100 : 0;
            case SHOOT, RAVEN -> harmfulScore(candidate, self, loved, knownAlly);
            default -> 0;
        };
    }

    private int harmfulScore(Candidate candidate, boolean self, boolean loved, boolean knownAlly) {
        return loved ? -200 : self ? -100 : knownAlly ? -20 : enemy(candidate) ? 20 : 0;
    }

    private List<Candidate> filterSafeTargets(List<Candidate> candidates, UUID actor, GamePhase phase, ActionType action) {
        List<Candidate> choices = candidates;
        if (lover != null && isHostile(phase, action)) {
            List<Candidate> nonLover = choices.stream().filter(candidate -> !candidate.name().equals(lover)).toList();
            if (!nonLover.isEmpty()) choices = nonLover;
        }
        List<Candidate> others = choices.stream().filter(candidate -> !candidate.id().equals(actor)).toList();
        return others.isEmpty() ? choices : others;
    }

    private List<Candidate> leadingPackTargets(List<Candidate> choices) {
        int max = 0;
        for (Candidate candidate : choices) {
            max = Math.max(max, packVoteCount(candidate.name()));
        }
        if (max <= 0) return List.of();
        int best = max;
        return choices.stream().filter(candidate -> packVoteCount(candidate.name()) == best).toList();
    }

    private int packVoteCount(String targetName) {
        int count = 0;
        for (String selected : packVotes.values()) {
            if (targetName.equals(selected)) count++;
        }
        return count;
    }

    private boolean knownAlly(Candidate candidate) {
        return pack.contains(candidate.name())
                || (role != null && inspected.containsKey(candidate.name()) && inspected.get(candidate.name()).camp() == role.camp());
    }

    private boolean enemy(Candidate candidate) {
        RoleId knowledge = inspected.get(candidate.name());
        boolean actorWolf = role != null && role.isWolf();
        return knowledge != null && actorWolf != knowledge.isWolf();
    }

    private boolean isMayorVote(GamePhase phase) {
        return phase == GamePhase.MAYOR_ELECTION
                || (phase == GamePhase.TIE_BREAK && lastVotePhase == GamePhase.MAYOR_ELECTION);
    }

    private boolean isHostile(GamePhase phase, ActionType action) {
        return switch (action) {
            case PACK_VOTE, POISON, SHOOT, RAVEN, WHITE_KILL -> true;
            case VOTE -> !isMayorVote(phase);
            default -> false;
        };
    }

    private void decrementPublicVote(String player) {
        Integer current = publicVotes.get(player);
        if (current == null) return;
        if (current <= 1) publicVotes.remove(player);
        else publicVotes.put(player, current - 1);
    }

    private static boolean validPlayerName(String name) {
        return name != null && !name.isBlank() && !"—".equals(name);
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

    Map<String, String> packVotes() {
        return Collections.unmodifiableMap(packVotes);
    }

    Map<String, Integer> publicVotes() {
        return Collections.unmodifiableMap(publicVotes);
    }

    void clearKnowledge() {
        role = null;
        lover = null;
        observedPhase = null;
        lastVotePhase = null;
        pack.clear();
        inspected.clear();
        packVotes.clear();
        dayBallots.clear();
        publicVotes.clear();
        deadPlayers.clear();
    }
}
