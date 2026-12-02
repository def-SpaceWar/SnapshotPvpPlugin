package com.defspacemine.snapshotpvp.containment;

import org.bukkit.Location;
import org.bukkit.World;

public interface ContainmentMap {
    String id();

    void copyTo(World targetWorld);

    void removeFrom(World mapWorld);

    Location meetingRoomSpawn(World mapWorld);

    void openMeetingRoom(World mapWorld);

    void closeMeetingRoom(World mapWorld);

    boolean isCrawlVent(Location location);

    void onTick(World mapWorld);

    void clearEffects();
}
