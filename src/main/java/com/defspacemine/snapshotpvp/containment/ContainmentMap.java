package com.defspacemine.snapshotpvp.containment;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public interface ContainmentMap {
    String id();

    /** Returns the loaded template world, loading it if needed. Main thread only. */
    World getSourceWorld();

    /**
     * Copies the map's blocks and biomes, not its entities. Uses only FAWE, so it
     * is safe off the main thread.
     */
    void copyBlocksTo(World sourceWorld, World targetWorld);

    /** Applies world settings (spawn) after a copy. Main thread only. */
    void setMapWorldSpawn(World sourceWorld, World targetWorld);

    ContainmentMapBounds bounds();

    /** Task factories for this map, keyed by shared alignment or specific role. */
    default Map<
        ContainmentTaskPool,
        List<Supplier<? extends ContainmentTask>>
    > taskPools() {
        return Map.of();
    }

    Location meetingRoomSpawn(World mapWorld);

    void openMeetingRoom(World mapWorld);

    void closeMeetingRoom(World mapWorld);

    boolean isCrawlVent(Location location);

    boolean isCrawling(Player player);

    void onJumpInput(Player player, boolean jumping);

    void stopCrawling(Player player);

    void onTick(World mapWorld);

    void clearEffects();
}
