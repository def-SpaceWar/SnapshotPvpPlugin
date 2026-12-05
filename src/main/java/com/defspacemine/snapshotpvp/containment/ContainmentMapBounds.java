package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.Objects;

public record ContainmentMapBounds(BlockVector3 min, BlockVector3 max) {
    public ContainmentMapBounds {
        Objects.requireNonNull(min);
        Objects.requireNonNull(max);
        if (
            min.x() > max.x() ||
            min.y() > max.y() ||
            min.z() > max.z() ||
            (long) max.y() - min.y() < 2
        ) {
            throw new IllegalArgumentException("Invalid containment map bounds");
        }
    }

    public boolean containsXZ(BlockVector3 position) {
        return containsXZ(position.x(), position.z());
    }

    public boolean contains(BlockVector3 position) {
        return (
            containsXZ(position) &&
            position.y() >= min.y() &&
            position.y() <= max.y()
        );
    }

    public boolean contains(int x, int y, int z) {
        return containsXZ(x, z) && y >= min.y() && y <= max.y();
    }

    public boolean containsXZ(int x, int z) {
        return (
            x >= min.x() &&
            x <= max.x() &&
            z >= min.z() &&
            z <= max.z()
        );
    }

    public int centerX() {
        return (min.x() + max.x()) / 2;
    }

    public int centerZ() {
        return (min.z() + max.z()) / 2;
    }
}
