package fr.marcy.nocturne.game.seating;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable circle of registered players, independent of Minecraft positions.
 * Left means the preceding entry in registration order, wrapping at the start;
 * right means the following entry. A rules-based relocation needs a new circle.
 */
public final class LogicalSeating {
    private final List<UUID> seats;

    public LogicalSeating(List<UUID> registrationOrder) {
        seats = List.copyOf(Objects.requireNonNull(registrationOrder, "registrationOrder"));
        if (new HashSet<>(seats).size() != seats.size()) {
            throw new IllegalArgumentException("Chaque personne doit occuper un seul siège logique.");
        }
    }

    /**
     * The living left neighbor followed by the living right neighbor, skipping
     * dead seats and excluding the anchor. In a two-person circle the sole
     * neighbor appears once. The anchor itself need not still be alive.
     * An unregistered anchor has no neighbors; unregistered living IDs are ignored.
     */
    public List<UUID> neighbors(UUID anchor, Set<UUID> alive) {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(alive, "alive");
        var neighbors = new java.util.ArrayList<UUID>(2);
        first(anchor, alive, -1).ifPresent(neighbors::add);
        first(anchor, alive, 1).filter(id -> !neighbors.contains(id)).ifPresent(neighbors::add);
        return List.copyOf(neighbors);
    }

    /**
     * Living left neighbor, living center, living right neighbor, each at most
     * once. Small circles return only their distinct survivors. A dead or
     * unregistered center has no living centered trio.
     */
    public List<UUID> trio(UUID center, Set<UUID> alive) {
        Objects.requireNonNull(center, "center");
        Objects.requireNonNull(alive, "alive");
        if (!alive.contains(center) || !seats.contains(center)) return List.of();
        var trio = new java.util.LinkedHashSet<UUID>(3);
        first(center, alive, -1).ifPresent(trio::add);
        trio.add(center);
        first(center, alive, 1).ifPresent(trio::add);
        return List.copyOf(trio);
    }

    /**
     * The first eligible person strictly to the anchor's left. The anchor may
     * already be dead, as for the Rusty Sword Knight. Callers supply and retain
     * the attack's responsible-player snapshot and the selected UUID; this
     * helper neither remembers a delayed victim nor chooses a replacement.
     * An unregistered anchor or an empty matching set produces no target.
     */
    public Optional<UUID> firstLeft(UUID anchor, Set<UUID> eligible) {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(eligible, "eligible");
        return first(anchor, eligible, -1);
    }

    private Optional<UUID> first(UUID anchor, Set<UUID> eligible, int direction) {
        int index = seats.indexOf(anchor);
        if (index < 0) return Optional.empty();
        for (int offset = 1; offset < seats.size(); offset++) {
            UUID candidate = seats.get(Math.floorMod(index + direction * offset, seats.size()));
            if (eligible.contains(candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }
}
