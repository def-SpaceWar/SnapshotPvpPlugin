package com.defspacemine.snapshotpvp.containment;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public interface ContainmentMap {
    String id();

    void copyTo(World targetWorld);

    void removeFrom(World mapWorld);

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
