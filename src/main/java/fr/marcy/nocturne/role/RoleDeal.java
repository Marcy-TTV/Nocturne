package fr.marcy.nocturne.role;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Immutable allocation of a single configured deck, including its unassigned cards. */
public record RoleDeal(Map<UUID, RoleId> assignment, List<RoleId> thiefReserve, List<RoleId> actorReserve) {
    public RoleDeal {
        Objects.requireNonNull(assignment, "assignment");
        Map<UUID, RoleId> copy = new LinkedHashMap<>();
        assignment.forEach((player, role) -> copy.put(Objects.requireNonNull(player, "player"), Objects.requireNonNull(role, "role")));
        assignment = Collections.unmodifiableMap(copy);
        thiefReserve = List.copyOf(thiefReserve);
        actorReserve = List.copyOf(actorReserve);
    }
}
