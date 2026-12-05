package fr.marcy.nocturne.game.win;

import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;

import java.util.Collection;
import java.util.LinkedHashMap;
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
        VILLAGE, WOLVES, WHITE_WOLF, LOVERS, IMPASSE, NEUTRAL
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
