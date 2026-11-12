package fr.marcy.nocturne.role;

import java.util.Objects;

/** Immutable, Minecraft-independent role presentation and allocation constraints. */
public record Role(RoleId id, String frenchName, Camp camp, String icon,
                   String description, boolean unique) {
    public Role {
        Objects.requireNonNull(id);
        Objects.requireNonNull(frenchName);
        Objects.requireNonNull(camp);
        Objects.requireNonNull(icon);
        Objects.requireNonNull(description);
    }
}
