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
            errors.add("Impossible de démarrer : il faut entre " + minimum + " et 24 participants, " + (count == 1 ? "1 seul est présent." : count + " sont présents."));
        }
        if (counts == null) return List.of("Aucune distribution des rôles n'est configurée.");
        validateCommonCounts(counts, count, 1, errors);
        return List.copyOf(errors);
    }

    public List<String> validateDev(Map<RoleId, Integer> counts, int count) {
        List<String> errors = new ArrayList<>();
        if (count < 3 || count > 24) {
            errors.add("Impossible de démarrer en mode développement : il faut entre 3 et 24 participants, " + (count == 1 ? "1 seul est présent." : count + " sont présents."));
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
        int reserveCards = reserveCardCount(counts);
        if (total != (long) count + reserveCards) {
            errors.add(reserveCards == 0
                    ? "Impossible de démarrer : " + (count == 1 ? "1 participant est présent" : count + " participants sont présents")
                            + ", mais " + total + " rôles sont configurés."
                    : "Impossible de démarrer : " + (count == 1 ? "1 participant nécessite " : count + " participants nécessitent ")
                    + (count + reserveCards)
                    + " cartes, dont " + reserveCards + " en réserve, mais " + total + " rôles sont configurés.");
        }
        if (actorReserveSize(counts) > 0 && actorCardCount(counts) < 3) {
            errors.add("La réserve du Comédien exige trois cartes autorisées du Village à pouvoir.");
        }
        int wolves = quantityOrZero(counts, RoleId.WEREWOLF);
        int white = quantityOrZero(counts, RoleId.WHITE_WOLF);
        if (registry.profile() == RuleProfile.CLASSIC) {
            if (wolves < 1) errors.add("Au moins un Loup-Garou normal est nécessaire.");
            if (white > 0 && wolves < 1) errors.add("Le Loup-Garou Blanc nécessite au moins un Loup-Garou normal.");
        } else {
            long officialWolves = counts.entrySet().stream()
                    .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                    .filter(entry -> entry.getKey().isWolf())
                    .mapToLong(Map.Entry::getValue).sum();
            if (officialWolves < 1) errors.add("Au moins un Loup-Garou est nécessaire.");
            validateConcurrentVictories(counts, errors);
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

    /** D05: these two living objectives can complete together without an approved result. */
    private static void validateConcurrentVictories(Map<RoleId, Integer> counts, List<String> errors) {
        if (quantityOrZero(counts, RoleId.FLUTE_PLAYER) > 0
                && quantityOrZero(counts, RoleId.ABOMINABLE_SECTARIAN) > 0) {
            errors.add("Le Joueur de Flûte et l’Abominable Sectaire peuvent revendiquer simultanément la victoire ; "
                    + "leur composition commune attend une règle de résultat.");
        }
    }

    private int reserveCardCount(Map<RoleId, Integer> counts) {
        return thiefReserveSize(counts) + actorReserveSize(counts);
    }

    private int thiefReserveSize(Map<RoleId, Integer> counts) {
        return registry.profile() == RuleProfile.THIERCELIEUX && quantityOrZero(counts, RoleId.THIEF) > 0 ? 2 : 0;
    }

    private int actorReserveSize(Map<RoleId, Integer> counts) {
        return registry.profile() == RuleProfile.THIERCELIEUX && quantityOrZero(counts, RoleId.COMEDIAN) > 0 ? 3 : 0;
    }

    private long actorCardCount(Map<RoleId, Integer> counts) {
        return counts.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0)
                .filter(entry -> isActorReserveCard(entry.getKey()))
                .mapToLong(Map.Entry::getValue).sum();
    }

    /** D01/D04: no recursive reserves, group identities, passive identity or excluded power. */
    private boolean isActorReserveCard(RoleId role) {
        if (!registry.playable(role) || role.camp() != Camp.VILLAGE) return false;
        return switch (role) {
            case SEER, WITCH, GUARD, HUNTER, RAVEN, ELDER, SCAPEGOAT, LITTLE_GIRL, PYROMANIAC,
                    FOX, BEAR_TAMER, STUTTERING_JUDGE, RUSTY_SWORD_KNIGHT, WILD_CHILD, WOLF_DOG,
                    GYPSY, COLOSSUS, SAVANT_MONKEY -> true;
            default -> false;
        };
    }

    public Map<UUID, RoleId> assign(List<UUID> players, Map<RoleId, Integer> counts, long seed) {
        return assign(players, counts, seed, Map.of());
    }

    /** Reserves requested roles before shuffling the rest of the validated distribution. */
    public Map<UUID, RoleId> assign(List<UUID> players, Map<RoleId, Integer> counts, long seed,
                                    Map<UUID, RoleId> fixedRoles) {
        return deal(players, counts, seed, fixedRoles, false).assignment();
    }

    public Map<UUID, RoleId> assignDev(List<UUID> players, Map<RoleId, Integer> counts, long seed) {
        return assignDev(players, counts, seed, Map.of());
    }

    public Map<UUID, RoleId> assignDev(List<UUID> players, Map<RoleId, Integer> counts, long seed,
                                       Map<UUID, RoleId> fixedRoles) {
        return deal(players, counts, seed, fixedRoles, true).assignment();
    }

    /** Deals one configured deck, taking the Thief reserve before the Actor reserve. */
    public RoleDeal deal(List<UUID> players, Map<RoleId, Integer> counts, long seed,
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
        int thiefCards = thiefReserveSize(counts);
        int actorCards = actorReserveSize(counts);
        if (thiefCards + actorCards > 0) {
            int requiredPlayers = quantityOrZero(remaining, RoleId.THIEF) + quantityOrZero(remaining, RoleId.COMEDIAN);
            if (players.size() - fixedRoles.size() < requiredPlayers) {
                throw new IllegalArgumentException("Les attributions manuelles ne laissent pas de place aux personnages liés aux réserves.");
            }
            if (actorCards > 0 && actorCardCount(remaining) < actorCards) {
                throw new IllegalArgumentException("La réserve du Comédien exige trois cartes autorisées du Village à pouvoir encore disponibles.");
            }
        }
        List<RoleId> deck = new ArrayList<>();
        for (RoleId id : RoleId.values()) {
            for (int i = 0; i < remaining.getOrDefault(id, 0); i++) deck.add(id);
        }
        Collections.shuffle(deck, new Random(seed));
        List<RoleId> thiefReserve = takeThiefReserve(deck, thiefCards, actorCards);
        List<RoleId> actorReserve = takeActorReserve(deck, actorCards);
        Map<UUID, RoleId> result = new LinkedHashMap<>();
        int index = 0;
        for (UUID id : players) {
            RoleId fixed = fixedRoles.get(id);
            result.put(id, fixed == null ? deck.get(index++) : fixed);
        }
        return new RoleDeal(result, thiefReserve, actorReserve);
    }

    private List<RoleId> takeThiefReserve(List<RoleId> deck, int amount, int actorCards) {
        if (amount == 0) return List.of();
        long eligibleForActor = deck.stream().filter(this::isActorReserveCard).count();
        List<RoleId> reserve = new ArrayList<>(amount);
        for (int index = 0; index < deck.size() && reserve.size() < amount;) {
            RoleId role = deck.get(index);
            boolean actorCard = isActorReserveCard(role);
            if (role == RoleId.THIEF || role == RoleId.COMEDIAN || (actorCard && eligibleForActor <= actorCards)) {
                index++;
                continue;
            }
            reserve.add(deck.remove(index));
            if (actorCard) eligibleForActor--;
        }
        if (reserve.size() != amount) throw new IllegalArgumentException("Impossible de préparer les réserves avec les cartes disponibles.");
        return List.copyOf(reserve);
    }

    private List<RoleId> takeActorReserve(List<RoleId> deck, int amount) {
        if (amount == 0) return List.of();
        List<RoleId> reserve = new ArrayList<>(amount);
        for (int index = 0; index < deck.size() && reserve.size() < amount;) {
            if (isActorReserveCard(deck.get(index))) reserve.add(deck.remove(index));
            else index++;
        }
        if (reserve.size() != amount) throw new IllegalArgumentException("Impossible de préparer la réserve du Comédien avec les cartes disponibles.");
        return List.copyOf(reserve);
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
        int deckSize = count + reserveCardCount(roles);
        if (total <= 0 || total > deckSize) return preset(count);
        if (total < deckSize) {
            roles.put(RoleId.VILLAGER, roles.get(RoleId.VILLAGER) + (int) (deckSize - total));
        }
        if (!validate(roles, count, 6).isEmpty()) return preset(count);
        return Collections.unmodifiableMap(roles);
    }
}
