package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/**
 * One assignable, map-specific task instance and its Bukkit event listener.
 */
public interface ContainmentTask extends Listener {
    /** Returns this task's unique, stable ID used by the debug command. */
    String id();

    /** Returns the task marker's world coordinates. */
    BlockVector3 coordinates();

    /** Returns the task name displayed to its assigned player. */
    String name();

    /** Returns short task instructions for the containment scoreboard. */
    List<String> description();

    /** Whether this task allows its assigned player to interact with a block. */
    default boolean canInteract(Block block) {
        return false;
    }

    /** Whether this task allows its assigned player to interact with an entity. */
    default boolean canInteract(Entity entity) {
        return false;
    }

    /** Registers or initializes this task for its assigned player. */
    default void onAssigned(
        Player player,
        ContainmentTaskContext context
    ) {}

    /** Updates this active task once per game tick. */
    default void onTick(Player player, ContainmentTaskContext context) {}

    /** Resets the task to its initial state after an unsuccessful attempt. */
    void onFailed(Player player);

    /** Applies the task's completion side effect. */
    void onComplete(Player player, ContainmentTaskContext context);

    /** Releases task-owned resources when its lobby is destroyed. */
    default void onDestroy() {}
}
