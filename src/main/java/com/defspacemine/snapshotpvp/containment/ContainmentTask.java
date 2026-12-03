package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/**
 * One assignable, map-specific task instance and its Bukkit event listener.
 */
public interface ContainmentTask extends Listener {
    /** Returns the task marker's world coordinates. */
    BlockVector3 coordinates();

    /** Registers or initializes this task for its assigned player. */
    default void onAssigned(
        Player player,
        ContainmentTaskContext context
    ) {}

    /** Resets the task to its initial state after an unsuccessful attempt. */
    void onFailed(Player player);

    /** Applies the task's completion side effect. */
    void onComplete(Player player);

    /** Releases task-owned resources when its lobby is destroyed. */
    default void onDestroy() {}
}
