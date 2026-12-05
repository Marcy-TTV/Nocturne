package fr.marcy.nocturne.game.win;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;

import java.util.Collection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Evaluates end-of-game victory conditions by distinguishing each participant's initial
 * {@link Camp} from their personal victory {@link Objective}.
 */
public final class WinConditionEvaluator {
    public enum Objective {
        VILLAGE, WOLVES, WHITE_WOLF, LOVERS, FLUTE_PLAYER, ABOMINABLE_SECTARIAN, IMPASSE, NEUTRAL
    }

    public Optional<GameResult> evaluate(Collection<Participant> all, Set<UUID> individual) {
        return evaluate(all, individual, RuleProfile.CLASSIC);
    }

    /**
     * Keeps the existing individual objectives and applies the selected pack victory rule.
     * Thiercelieux requires the village's elimination; numerical parity alone does not end it.
     */
    public Optional<GameResult> evaluate(Collection<Participant> all, Set<UUID> individual, RuleProfile profile) {
        Objects.requireNonNull(profile, "profile");
        if (profile == RuleProfile.THIERCELIEUX) {
            return evaluateThiercelieux(all, individual);
        }
        List<Participant> alive = all.stream().filter(Participant::alive).toList();
        if (alive.isEmpty()) {
            return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
        }

        Map<UUID, Participant> byId = new LinkedHashMap<>();
        for (Participant p : all) {
            byId.put(p.id(), p);
        }
        Map<UUID, Objective> objectives = new LinkedHashMap<>();
        for (Participant p : all) {
            objectives.put(p.id(), resolveObjective(p, byId));
        }

        if (alive.size() == 2 && areLinked(alive.get(0), alive.get(1))) {
            Objective coupleObjective = objectives.get(alive.get(0).id());
            if (coupleObjective == Objective.LOVERS) {
                return Optional.of(new GameResult(GameResult.Outcome.LOVERS, ids(alive), individual));
            }
            if (coupleObjective == Objective.IMPASSE) {
                return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
            }
        }

        if (alive.size() == 1 && alive.getFirst().role() == RoleId.WHITE_WOLF) {
            return Optional.of(new GameResult(GameResult.Outcome.WHITE_WOLF, ids(alive), individual));
        }

        boolean loversCanStillWin = alive.stream().anyMatch(p -> {
            if (objectives.get(p.id()) != Objective.LOVERS || p.lover() == null) return false;
            Participant partner = byId.get(p.lover());
            return partner != null
                    && partner.alive()
                    && areLinked(p, partner)
                    && objectives.get(partner.id()) == Objective.LOVERS;
        });

        if (alive.stream().noneMatch(p -> p.role().isWolf())) {
            if (loversCanStillWin) {
                return Optional.empty();
            }
            long livingLoyalVillage = alive.stream()
                    .filter(p -> objectives.get(p.id()) == Objective.VILLAGE)
                    .count();
            if (livingLoyalVillage == 0) {
                return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
            }
            Set<UUID> winners = all.stream()
                    .filter(p -> objectives.get(p.id()) == Objective.VILLAGE)
                    .map(Participant::id)
                    .collect(Collectors.toSet());
            return Optional.of(new GameResult(GameResult.Outcome.VILLAGE, winners, individual));
        }

        long livingWhites = alive.stream().filter(p -> p.role() == RoleId.WHITE_WOLF).count();
        if (livingWhites == 0 && !loversCanStillWin) {
            long livingLoyalWolves = alive.stream()
                    .filter(p -> objectives.get(p.id()) == Objective.WOLVES)
                    .count();
            long livingLoyalVillage = alive.stream()
                    .filter(p -> objectives.get(p.id()) == Objective.VILLAGE)
                    .count();
            boolean packObjectiveReached = profile == RuleProfile.CLASSIC
                    ? livingLoyalWolves >= livingLoyalVillage
                    : livingLoyalVillage == 0;
            if (livingLoyalWolves > 0 && packObjectiveReached) {
                Set<UUID> winners = all.stream()
                        .filter(p -> objectives.get(p.id()) == Objective.WOLVES)
                        .map(Participant::id)
                        .collect(Collectors.toSet());
                return Optional.of(new GameResult(GameResult.Outcome.WOLVES, winners, individual));
            }
        }

        return Optional.empty();
    }

    public Objective objectiveOf(Participant participant, Collection<Participant> all) {
        Map<UUID, Participant> byId = new LinkedHashMap<>();
        for (Participant p : all) {
            byId.put(p.id(), p);
        }
        return resolveObjective(participant, byId);
    }

    public Objective objectiveOf(Participant participant, Collection<Participant> all, RuleProfile profile) {
        Objects.requireNonNull(profile, "profile");
        if (profile == RuleProfile.CLASSIC) {
            return objectiveOf(participant, all);
        }
        Map<UUID, Participant> byId = participantsById(all);
        return thiercelieuxObjectives(byId, loverComponents(byId)).get(participant.id());
    }

    private Optional<GameResult> evaluateThiercelieux(Collection<Participant> all, Set<UUID> individual) {
        List<Participant> alive = all.stream().filter(Participant::alive).toList();
        if (alive.isEmpty()) {
            return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
        }

        Map<UUID, Participant> byId = participantsById(all);
        Map<UUID, Set<UUID>> components = loverComponents(byId);
        Map<UUID, Objective> objectives = thiercelieuxObjectives(byId, components);
        List<GameResult> claims = new ArrayList<>();
        for (Participant participant : alive) {
            Objective objective = objectives.get(participant.id());
            if (objective == Objective.FLUTE_PLAYER && alive.stream()
                    .filter(other -> !other.id().equals(participant.id()))
                    .allMatch(Participant::charmed)) {
                claims.add(new GameResult(GameResult.Outcome.FLUTE_PLAYER, Set.of(participant.id()), individual));
            } else if (objective == Objective.ABOMINABLE_SECTARIAN
                    && sectarianObjectiveReached(participant, all, alive)) {
                claims.add(new GameResult(GameResult.Outcome.ABOMINABLE_SECTARIAN,
                        Set.of(participant.id()), individual));
            }
        }
        evaluateThiercelieuxCamps(all, individual, alive, byId, components, objectives).ifPresent(claims::add);
        // D05: a conflicting position has no implicit priority and must be excluded before the deal.
        return claims.size() == 1 ? Optional.of(claims.getFirst()) : Optional.empty();
    }

    private static boolean sectarianObjectiveReached(Participant sectarian, Collection<Participant> all,
                                                      List<Participant> alive) {
        int group = sectarian.sectarianGroup();
        return group != 0
                && all.stream().allMatch(p -> p.sectarianGroup() == 1 || p.sectarianGroup() == 2)
                && all.stream().anyMatch(p -> p.sectarianGroup() != group)
                && alive.stream().allMatch(p -> p.sectarianGroup() == group);
    }

    private Optional<GameResult> evaluateThiercelieuxCamps(Collection<Participant> all, Set<UUID> individual,
                                                           List<Participant> alive,
                                                           Map<UUID, Participant> byId,
                                                           Map<UUID, Set<UUID>> components,
                                                           Map<UUID, Objective> objectives) {
        Set<UUID> survivors = ids(alive);
        Set<UUID> finalComponent = components.get(alive.getFirst().id());
        if (finalComponent.size() > 1 && finalComponent.equals(survivors)) {
            if (alive.stream().allMatch(p -> objectives.get(p.id()) == Objective.LOVERS)) {
                return Optional.of(new GameResult(GameResult.Outcome.LOVERS, survivors, individual));
            }
            boolean whiteWolf = alive.stream().anyMatch(p -> p.role() == RoleId.WHITE_WOLF);
            boolean ordinaryWolf = alive.stream().anyMatch(p -> p.wolfAligned() && p.role() != RoleId.WHITE_WOLF);
            if (whiteWolf && ordinaryWolf && alive.stream().allMatch(Participant::wolfAligned)) {
                return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
            }
        }

        if (alive.size() == 1 && alive.getFirst().role() == RoleId.WHITE_WOLF) {
            return Optional.of(new GameResult(GameResult.Outcome.WHITE_WOLF, survivors, individual));
        }

        boolean livingPersonalObjective = alive.stream().anyMatch(p ->
                objectives.get(p.id()) == Objective.FLUTE_PLAYER
                        || objectives.get(p.id()) == Objective.ABOMINABLE_SECTARIAN);
        if (livingPersonalObjective) {
            return Optional.empty();
        }

        boolean loversCanStillWin = alive.stream().anyMatch(p ->
                objectives.get(p.id()) == Objective.LOVERS
                        && components.get(p.id()).stream().allMatch(id -> byId.get(id).alive()));
        if (alive.stream().noneMatch(Participant::wolfAligned)) {
            if (loversCanStillWin) {
                return Optional.empty();
            }
            return campResult(all, alive, objectives, Objective.VILLAGE,
                    GameResult.Outcome.VILLAGE, individual);
        }

        boolean livingWhiteWolf = alive.stream().anyMatch(p -> p.role() == RoleId.WHITE_WOLF);
        boolean livingLoyalVillage = alive.stream().anyMatch(p -> objectives.get(p.id()) == Objective.VILLAGE);
        if (!livingWhiteWolf && !loversCanStillWin && !livingLoyalVillage) {
            return campResult(all, alive, objectives, Objective.WOLVES,
                    GameResult.Outcome.WOLVES, individual);
        }
        return Optional.empty();
    }

    private static Optional<GameResult> campResult(Collection<Participant> all, List<Participant> alive,
                                                    Map<UUID, Objective> objectives, Objective objective,
                                                    GameResult.Outcome outcome, Set<UUID> individual) {
        if (alive.stream().noneMatch(p -> objectives.get(p.id()) == objective)) {
            return Optional.of(new GameResult(GameResult.Outcome.DRAW, Set.of(), individual));
        }
        Set<UUID> winners = all.stream()
                .filter(p -> objectives.get(p.id()) == objective)
                .map(Participant::id)
                .collect(Collectors.toSet());
        return Optional.of(new GameResult(outcome, winners, individual));
    }

    private static Map<UUID, Participant> participantsById(Collection<Participant> all) {
        Map<UUID, Participant> byId = new LinkedHashMap<>();
        for (Participant participant : all) {
            byId.put(participant.id(), participant);
        }
        return byId;
    }

    private static Map<UUID, Set<UUID>> loverComponents(Map<UUID, Participant> byId) {
        Map<UUID, Set<UUID>> components = new LinkedHashMap<>();
        for (Participant participant : byId.values()) {
            if (components.containsKey(participant.id())) continue;
            Set<UUID> component = new LinkedHashSet<>();
            var pending = new ArrayDeque<UUID>();
            pending.add(participant.id());
            while (!pending.isEmpty()) {
                Participant current = byId.get(pending.removeFirst());
                if (!component.add(current.id())) continue;
                for (UUID loverId : current.lovers()) {
                    Participant lover = byId.get(loverId);
                    if (lover != null && lover.lovers().contains(current.id())) {
                        pending.addLast(loverId);
                    }
                }
            }
            Set<UUID> members = Set.copyOf(component);
            for (UUID member : component) components.put(member, members);
        }
        return components;
    }

    private static Map<UUID, Objective> thiercelieuxObjectives(Map<UUID, Participant> byId,
                                                               Map<UUID, Set<UUID>> components) {
        Map<UUID, Objective> objectives = new LinkedHashMap<>();
        for (Participant participant : byId.values()) {
            Set<UUID> component = components.get(participant.id());
            boolean hasVillage = component.stream().anyMatch(id -> byId.get(id).activeCamp() == Camp.VILLAGE);
            boolean hasWolves = component.stream().anyMatch(id -> byId.get(id).wolfAligned());
            Objective objective;
            if (!participant.wolfAligned() && participant.role() == RoleId.FLUTE_PLAYER) {
                objective = Objective.FLUTE_PLAYER;
            } else if (!participant.wolfAligned() && participant.role() == RoleId.ABOMINABLE_SECTARIAN) {
                objective = Objective.ABOMINABLE_SECTARIAN;
            } else if (hasVillage && hasWolves) {
                objective = Objective.LOVERS;
            } else if (participant.role() == RoleId.WHITE_WOLF) {
                objective = Objective.WHITE_WOLF;
            } else if (participant.wolfAligned()) {
                objective = Objective.WOLVES;
            } else if (participant.activeCamp() == Camp.VILLAGE) {
                objective = Objective.VILLAGE;
            } else {
                objective = Objective.NEUTRAL;
            }
            objectives.put(participant.id(), objective);
        }
        return objectives;
    }

    private Objective resolveObjective(Participant a, Map<UUID, Participant> byId) {
        if (a.lover() != null) {
            Participant b = byId.get(a.lover());
            if (b != null && areLinked(a, b)) {
                if (a.role().camp() != b.role().camp()) {
                    return Objective.LOVERS;
                }
                if (isWhiteAndOrdinaryWolfCouple(a, b)) {
                    return Objective.IMPASSE;
                }
                return baseObjective(a.role());
            }
        }
        return baseObjective(a.role());
    }

    static boolean isWhiteAndOrdinaryWolfCouple(Participant a, Participant b) {
        return (a.role() == RoleId.WHITE_WOLF && b.role() == RoleId.WEREWOLF)
                || (a.role() == RoleId.WEREWOLF && b.role() == RoleId.WHITE_WOLF);
    }

    private static boolean areLinked(Participant a, Participant b) {
        return Objects.equals(a.lover(), b.id()) && Objects.equals(b.lover(), a.id());
    }

    private static Objective baseObjective(RoleId role) {
        if (role.camp() == Camp.VILLAGE) {
            return Objective.VILLAGE;
        }
        return switch (role) {
            case WEREWOLF -> Objective.WOLVES;
            case WHITE_WOLF -> Objective.WHITE_WOLF;
            case JESTER -> Objective.NEUTRAL;
            default -> Objective.VILLAGE;
        };
    }

    private static Set<UUID> ids(Collection<Participant> players) {
        return players.stream().map(Participant::id).collect(Collectors.toSet());
    }
}
