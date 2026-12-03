package com.defspacemine.snapshotpvp.containment;

import java.util.Objects;

public record ContainmentTaskPool(
    ContainmentAlignment alignment,
    ContainmentRole role
) {
    public ContainmentTaskPool {
        if ((alignment == null) == (role == null)) {
            throw new IllegalArgumentException(
                "A task pool must target exactly one alignment or role"
            );
        }
        if (alignment == ContainmentAlignment.THIRD_PARTY) {
            throw new IllegalArgumentException(
                "Third Party tasks must target a specific role"
            );
        }
    }

    public static ContainmentTaskPool forAlignment(
        ContainmentAlignment alignment
    ) {
        return new ContainmentTaskPool(
            Objects.requireNonNull(alignment),
            null
        );
    }

    public static ContainmentTaskPool forRole(ContainmentRole role) {
        return new ContainmentTaskPool(
            null,
            Objects.requireNonNull(role)
        );
    }

    public boolean accepts(ContainmentRole assignedRole) {
        return role == null
            ? alignment == assignedRole.alignment()
            : role == assignedRole;
    }
}
