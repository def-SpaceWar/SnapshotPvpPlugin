package com.defspacemine.snapshotpvp.containment;

import org.bukkit.World;
import org.bukkit.entity.Player;

/** Operations scoped to one active task assignment. */
public interface ContainmentTaskContext {
    Player player();

    World mapWorld();

    /** Resets and returns this task to its source pool. */
    void fail();

    /** Completes this task and removes it from future assignments. */
    void complete();

    /** Removes the given percentage of the configured elevator timer. */
    void reduceElevatorTimerByPercent(double percentage);
}
