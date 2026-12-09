package fr.marcy.nocturne.connected.preset;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Configuration detached from the live lobby and the authenticated launcher profile pool. */
public record ConnectedPreset(String name, int humans, List<BotSlot> bots, Map<RoleId, Integer> roles,
                              RoleId hostRole, Map<String, RoleId> humanRoles, BotBehavior behavior, Long seed) {
    public record BotSlot(String account, RoleId role, boolean automatic) {
        public BotSlot {
            account = Objects.requireNonNull(account, "Compte").strip();
            if (!account.isEmpty()) accountName(account);
        }
        public BotSlot() { this("", null, true); }
    }

    public ConnectedPreset {
        name = SimulationPreset.checkedName(name);
        if (humans < 0 || humans > 23) throw new IllegalArgumentException("Il faut entre 0 et 23 joueurs humains.");
        bots = List.copyOf(bots);
        if (bots.size() > 24 || humans + bots.size() > 24) {
            throw new IllegalArgumentException("Le nombre total de participants ne peut pas dépasser 24.");
        }
        var copy = new EnumMap<RoleId, Integer>(RoleId.class);
        copy.putAll(roles);
        copy.forEach((role, amount) -> Objects.requireNonNull(amount, "Quantité de " + role));
        roles = Collections.unmodifiableMap(copy);
        var humanCopy = new LinkedHashMap<String, RoleId>();
        humanRoles.forEach((account, role) -> {
            if (humanCopy.putIfAbsent(accountName(account).toLowerCase(Locale.ROOT), Objects.requireNonNull(role)) != null) {
                throw new IllegalArgumentException("Ce joueur humain a déjà un rôle imposé.");
            }
        });
        humanRoles = Collections.unmodifiableMap(humanCopy);
        Objects.requireNonNull(behavior);
    }

    public int participants() { return humans + bots.size(); }

    /** An empty configured map uses the same balanced compositions as the ordinary admin menu. */
    public Map<RoleId, Integer> roleCounts() {
        if (!roles.isEmpty() || participants() < 6) return roles;
        return new RoleAssignmentService().preset(participants());
    }

    public List<String> validationErrors(int minimum) {
        return validationErrors(new GameRules(Map.of(), minimum, 60));
    }

    public List<String> validationErrors(GameRules rules) {
        var registry = new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants());
        List<String> errors = new ArrayList<>();
        if (bots.isEmpty()) errors.add("Configurez au moins un bot.");
        if (hostRole != null && humans == 0) errors.add("Prévoyez une place humaine pour vous attribuer un rôle.");
        if (humanRoles.size() + (hostRole == null ? 0 : 1) > humans) {
            errors.add("Le nombre de rôles humains imposés dépasse les places humaines.");
        }
        var accounts = new HashSet<String>();
        for (BotSlot bot : bots) {
            if (bot.account().isEmpty()) continue;
            String key = bot.account().toLowerCase(Locale.ROOT);
            if (!accounts.add(key)) errors.add("Compte de bot en double : " + bot.account() + ".");
            if (humanRoles.containsKey(key)) errors.add("Ce compte est configuré à la fois comme humain et bot : " + bot.account() + ".");
        }
        Map<RoleId, Integer> counts = roleCounts();
        errors.addAll(new RoleAssignmentService(registry).validate(counts, participants(), rules.minimumPlayers()));
        Map<RoleId, Integer> pinned = new EnumMap<>(RoleId.class);
        for (BotSlot bot : bots) if (bot.role() != null) pinned.merge(bot.role(), 1, Integer::sum);
        if (hostRole != null) pinned.merge(hostRole, 1, Integer::sum);
        humanRoles.values().forEach(role -> pinned.merge(role, 1, Integer::sum));
        for (var role : pinned.entrySet()) {
            if (role.getValue() > counts.getOrDefault(role.getKey(), 0)) {
                errors.add("Attributions manuelles au-delà de la composition : " +
                        new fr.marcy.nocturne.role.RoleRegistry().get(role.getKey()).frenchName() + ".");
            }
        }
        return List.copyOf(errors);
    }

    /** Validation for the temporary six-human D06 recipe; this composition cannot be saved as a preset. */
    public List<String> littleGirlHumanRecipeErrors(int minimum) {
        List<String> errors = new ArrayList<>();
        if (humans != 6 || !bots.isEmpty()) errors.add("La recette D06 exige six joueurs humains connectés et aucun client automatisé.");
        if (hostRole != RoleId.LITTLE_GIRL) errors.add("L’administrateur doit jouer la Petite Fille pendant la recette.");
        if (humanRoles.values().stream().anyMatch(role -> role == RoleId.LITTLE_GIRL)) {
            errors.add("La Petite Fille est réservée au compte administrateur pour cette recette.");
        }
        var registry = RoleRegistry.forLittleGirlHumanRecipe();
        errors.addAll(new RoleAssignmentService(registry).validate(roleCounts(), participants(), minimum));
        if (roleCounts().getOrDefault(RoleId.LITTLE_GIRL, 0) != 1) {
            errors.add("La recette exige exactement une carte Petite Fille.");
        }
        Map<RoleId, Integer> pinned = new EnumMap<>(RoleId.class);
        if (hostRole != null) pinned.merge(hostRole, 1, Integer::sum);
        humanRoles.values().forEach(role -> pinned.merge(role, 1, Integer::sum));
        for (var role : pinned.entrySet()) {
            if (role.getValue() > roleCounts().getOrDefault(role.getKey(), 0)) {
                errors.add("Attributions manuelles au-delà de la composition : " + registry.get(role.getKey()).frenchName() + ".");
            }
        }
        if (humanRoles.size() + 1 > humans) errors.add("Les attributions humaines dépassent les six places de la recette.");
        return List.copyOf(errors);
    }

    public static ConnectedPreset littleGirlHumanRecipe() {
        var roles = new EnumMap<RoleId, Integer>(RoleId.class);
        roles.put(RoleId.LITTLE_GIRL, 1);
        roles.put(RoleId.WEREWOLF, 1);
        roles.put(RoleId.VILLAGER, 4);
        return ConnectedPreset.balanced("Recette D06 - Petite Fille", 6, 0)
                .withRoles(roles).withHostRole(RoleId.LITTLE_GIRL);
    }

    public static String accountName(String value) {
        String name = Objects.requireNonNull(value, "Compte").strip();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            throw new IllegalArgumentException("Saisissez un pseudo Minecraft de 3 à 16 lettres, chiffres ou underscores.");
        }
        return name;
    }

    public ConnectedPreset withName(String value) {
        return new ConnectedPreset(value, humans, bots, roles, hostRole, humanRoles, behavior, seed);
    }
    public ConnectedPreset withHumans(int value) {
        return new ConnectedPreset(name, value, bots, roles, hostRole, humanRoles, behavior, seed);
    }
    public ConnectedPreset withBots(List<BotSlot> value) {
        return new ConnectedPreset(name, humans, value, roles, hostRole, humanRoles, behavior, seed);
    }
    public ConnectedPreset withRoles(Map<RoleId, Integer> value) {
        return new ConnectedPreset(name, humans, bots, value, hostRole, humanRoles, behavior, seed);
    }
    public ConnectedPreset withHostRole(RoleId value) {
        return new ConnectedPreset(name, humans, bots, roles, value, humanRoles, behavior, seed);
    }
    public ConnectedPreset withHumanRoles(Map<String, RoleId> value) {
        return new ConnectedPreset(name, humans, bots, roles, hostRole, value, behavior, seed);
    }
    public ConnectedPreset withBehavior(BotBehavior value) {
        return new ConnectedPreset(name, humans, bots, roles, hostRole, humanRoles, value, seed);
    }
    public ConnectedPreset withSeed(Long value) {
        return new ConnectedPreset(name, humans, bots, roles, hostRole, humanRoles, behavior, value);
    }

    public static ConnectedPreset balanced(String name, int humans, int bots) {
        return new ConnectedPreset(name, humans, Collections.nCopies(bots, new BotSlot()), Map.of(),
                null, Map.of(), BotBehavior.STANDARD, null);
    }
}
