package fr.marcy.nocturne.role;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/** Exact role accounting and seeded allocation. Never silently adds or drops roles. */
public final class RoleAssignmentService {
    private final RoleRegistry registry;

    public RoleAssignmentService() { this(new RoleRegistry()); }
    public RoleAssignmentService(RuleProfile profile) { this(new RoleRegistry(profile)); }
    public RoleAssignmentService(RoleRegistry registry) { this.registry = Objects.requireNonNull(registry); }

    public List<String> validate(Map<RoleId, Integer> counts, int count, int minimum) {
        List<String> errors = new ArrayList<>();
        if (minimum < 6 || minimum > 24) errors.add("Le minimum doit être compris entre 6 et 24 participants.");
        if (count < minimum || count > 24) {
            errors.add("Impossible de démarrer : il faut entre " + minimum + " et 24 participants, " + count + " sont présents.");
        }
        if (counts == null) return List.of("Aucune distribution des rôles n'est configurée.");
        validateCommonCounts(counts, count, 1, errors);
        return List.copyOf(errors);
    }

    public List<String> validateDev(Map<RoleId, Integer> counts, int count) {
        List<String> errors = new ArrayList<>();
        if (count < 3 || count > 24) {
            errors.add("Impossible de démarrer en mode développement : il faut entre 3 et 24 participants, " + count + " sont présents.");
        }
        if (counts == null) return List.of("Aucune distribution des rôles n'est configurée.");
        validateCommonCounts(counts, count, 2, errors);
        return List.copyOf(errors);
    }

    private void validateCommonCounts(Map<RoleId, Integer> counts, int count, int minVillagers, List<String> errors) {
        long total = 0;
        for (var entry : counts.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                errors.add("La distribution contient un rôle ou une quantité invalide.");
                continue;
            }
            int amount = entry.getValue();
            total += amount;
            if (amount > 0 && !registry.supports(entry.getKey())) {
                String required = entry.getKey() == RoleId.JESTER ? "Classique" : "Thiercelieux";
                errors.add(registry.get(entry.getKey()).frenchName() + " nécessite le profil " + required + ".");
            } else if (amount > 0 && !registry.playable(entry.getKey())) {
                errors.add(registry.get(entry.getKey()).frenchName() + " n’est pas encore disponible pour une partie.");
            }
            if (amount < 0 || amount > 24) errors.add("Quantité invalide pour " + registry.get(entry.getKey()).frenchName() + ".");
            if (registry.get(entry.getKey()).unique() && amount > 1) errors.add(registry.get(entry.getKey()).frenchName() + " est un rôle unique.");
            if (entry.getKey() == RoleId.TWO_SISTERS && amount != 0 && amount != 2) {
                errors.add("Deux Sœurs doit être présent exactement deux fois ou être absent.");
            }
            if (entry.getKey() == RoleId.THREE_BROTHERS && amount != 0 && amount != 3) {
                errors.add("Trois Frères doit être présent exactement trois fois ou être absent.");
            }
        }
        if (total != count) {
            errors.add("Impossible de démarrer : " + count + " participants sont présents, mais " + total + " rôles sont configurés.");
        }
        int wolves = quantityOrZero(counts, RoleId.WEREWOLF);
        int white = quantityOrZero(counts, RoleId.WHITE_WOLF);
        if (registry.profile() == RuleProfile.CLASSIC) {
            if (wolves < 1) errors.add("Au moins un Loup-Garou normal est nécessaire.");
            if (white > 0 && wolves < 1) errors.add("Le Loup-Garou Blanc nécessite au moins un Loup-Garou normal.");
        } else if ((long) wolves + white < 1) {
            errors.add("Au moins un Loup-Garou est nécessaire.");
        }
        long villagers = counts.entrySet().stream().filter(e -> e.getKey() != null && e.getValue() != null)
                .filter(e -> e.getKey().camp() == Camp.VILLAGE).mapToLong(Map.Entry::getValue).sum();
        if (villagers < minVillagers) {
            errors.add(minVillagers == 1
                    ? "Au moins une personne du Village est nécessaire."
                    : "Au moins deux personnes du Village sont nécessaires en mode développement.");
        }
        if (registry.profile() == RuleProfile.CLASSIC && (long) wolves + white >= villagers) {
            errors.add("La meute serait déjà majoritaire au lancement.");
        }
    }

    private static int quantityOrZero(Map<RoleId, Integer> counts, RoleId role) {
        Integer quantity = counts.get(role);
        return quantity == null ? 0 : quantity;
    }

    public Map<UUID, RoleId> assign(List<UUID> players, Map<RoleId, Integer> counts, long seed) {
        return assign(players, counts, seed, Map.of());
    }

    /** Reserves requested roles before shuffling the rest of the validated distribution. */
    public Map<UUID, RoleId> assign(List<UUID> players, Map<RoleId, Integer> counts, long seed,
                                    Map<UUID, RoleId> fixedRoles) {
        return assignInternal(players, counts, seed, fixedRoles, false);
    }

    public Map<UUID, RoleId> assignDev(List<UUID> players, Map<RoleId, Integer> counts, long seed) {
        return assignDev(players, counts, seed, Map.of());
    }

    public Map<UUID, RoleId> assignDev(List<UUID> players, Map<RoleId, Integer> counts, long seed,
                                       Map<UUID, RoleId> fixedRoles) {
        return assignInternal(players, counts, seed, fixedRoles, true);
    }

    private Map<UUID, RoleId> assignInternal(List<UUID> players, Map<RoleId, Integer> counts, long seed,
                                             Map<UUID, RoleId> fixedRoles, boolean devMode) {
        if (players == null || new HashSet<>(players).size() != players.size() || players.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Les participants doivent avoir des UUID distincts.");
        }
        var errors = devMode ? validateDev(counts, players.size()) : validate(counts, players.size(), 6);
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        if (fixedRoles == null) throw new IllegalArgumentException("Attribution manuelle invalide.");
        var remaining = new EnumMap<RoleId, Integer>(RoleId.class);
        remaining.putAll(counts);
        for (var fixed : fixedRoles.entrySet()) {
            RoleId role = fixed.getValue();
            if (fixed.getKey() == null || !players.contains(fixed.getKey()) || role == null) {
                throw new IllegalArgumentException("Un rôle manuel vise un participant absent ou un rôle invalide.");
            }
            int quantity = remaining.getOrDefault(role, 0);
            if (quantity < 1) throw new IllegalArgumentException("Le nombre de rôles manuels dépasse la quantité prévue pour " + registry.get(role).frenchName() + ".");
            remaining.put(role, quantity - 1);
        }
        List<RoleId> deck = new ArrayList<>();
        for (RoleId id : RoleId.values()) {
            for (int i = 0; i < remaining.getOrDefault(id, 0); i++) deck.add(id);
        }
        Collections.shuffle(deck, new Random(seed));
        Map<UUID, RoleId> result = new LinkedHashMap<>();
        int index = 0;
        for (UUID id : players) {
            RoleId fixed = fixedRoles.get(id);
            result.put(id, fixed == null ? deck.get(index++) : fixed);
        }
        return Collections.unmodifiableMap(result);
    }

    public Map<RoleId, Integer> preset(int count) {
        if (count < 6 || count > 24) throw new IllegalArgumentException("Le nombre de participants doit être compris entre 6 et 24.");
        int base = count >= 24 ? 24 : count >= 20 ? 20 : count >= 16 ? 16 : count >= 12 ? 12 : count >= 8 ? 8 : 6;
        Map<RoleId, Integer> roles = new EnumMap<>(RoleId.class);
        for (Role role : registry.all()) roles.put(role.id(), 0);
        roles.put(RoleId.WEREWOLF, base == 6 ? 1 : base == 8 ? 2 : base == 12 ? 3 : base == 16 ? 4 : base == 20 ? 5 : 6);
        roles.put(RoleId.SEER, 1);
        if (base == 6 || base >= 12) roles.put(RoleId.GUARD, 1);
        if (base >= 8) roles.put(RoleId.WITCH, 1);
        if (base >= 12) {
            roles.put(RoleId.HUNTER, 1);
            roles.put(RoleId.CUPID, 1);
        }
        if (base >= 16 && registry.profile() == RuleProfile.CLASSIC) roles.put(RoleId.RAVEN, 1);
        if (base >= 20 && registry.profile() == RuleProfile.CLASSIC) {
            roles.put(RoleId.WHITE_WOLF, 1);
            roles.put(RoleId.JESTER, 1);
        }
        int specials = roles.values().stream().mapToInt(Integer::intValue).sum();
        roles.put(RoleId.VILLAGER, count - specials);
        var errors = validate(roles, count, 6);
        if (!errors.isEmpty()) throw new IllegalStateException("Présélection invalide : " + String.join("; ", errors));
        return Collections.unmodifiableMap(roles);
    }

    public Map<RoleId, Integer> preset(int count, Map<Integer, Map<RoleId, Integer>> configuredTiers) {
        if (count < 6 || count > 24) throw new IllegalArgumentException("Le nombre de participants doit être compris entre 6 et 24.");
        if (configuredTiers == null || configuredTiers.isEmpty()) return preset(count);
        Integer selectedTier = configuredTiers.keySet().stream()
                .filter(Objects::nonNull)
                .filter(tier -> tier > 0 && tier <= count)
                .max(Integer::compareTo)
                .orElse(null);
        if (selectedTier == null) return preset(count);
        Map<RoleId, Integer> raw = configuredTiers.get(selectedTier);
        if (raw == null || raw.isEmpty()) return preset(count);

        Map<RoleId, Integer> roles = new EnumMap<>(RoleId.class);
        for (Role role : registry.all()) roles.put(role.id(), 0);
        long total = 0;
        for (var entry : raw.entrySet()) {
            RoleId role = entry.getKey();
            Integer amount = entry.getValue();
            if (role == null || amount == null || amount < 0 || amount > 24) {
                return preset(count);
            }
            roles.put(role, amount);
            total += amount;
        }
        if (total <= 0 || total > count) return preset(count);
        if (total < count) {
            roles.put(RoleId.VILLAGER, roles.get(RoleId.VILLAGER) + (int) (count - total));
        }
        if (!validate(roles, count, 6).isEmpty()) return preset(count);
        return Collections.unmodifiableMap(roles);
    }
}
