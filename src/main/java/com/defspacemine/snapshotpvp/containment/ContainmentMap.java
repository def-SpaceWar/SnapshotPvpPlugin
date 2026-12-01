package com.defspacemine.snapshotpvp.containment;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;

public interface ContainmentMap {
    String id();

    void copyTo(World targetWorld);

    Location meetingRoomSpawn(World mapWorld);

    void openMeetingRoom(World mapWorld);

    void closeMeetingRoom(World mapWorld);

    List<ContainmentKit> kits();
}
