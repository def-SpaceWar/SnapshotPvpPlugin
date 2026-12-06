package com.defspacemine.snapshotpvp.map;

import com.defspacemine.snapshotpvp.lobby.LobbyType.LobbyInstance;
import com.defspacemine.snapshotpvp.map.GameMap.SpawnPoint;
import com.sk89q.worldedit.math.BlockVector3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

public class BobInvasionRemaster extends RegenerativeGameMap {

    public static final BlockVector3 WORLD_MIN = BlockVector3.at(-47, 27, -86);
    public static final BlockVector3 WORLD_MAX = BlockVector3.at(47, 83, 86);
    public static BlockVector3 worldLoc = WORLD_MIN;

    public static World getSourceWorld() {
        return Bukkit.getWorld("bob_invasion_remaster");
    }

    public BobInvasionRemaster(LobbyInstance lobby, World world) {
        this.lobby = lobby;
        this.world = world;

        blocksPerTick *= 2;
        minDelayTicks *= 2;
        maxDelayTicks *= 2;
    }

    @Override
    public void configure() {
        // Setup/get gamemode settings or rules
        throw new UnsupportedOperationException(
            "Unimplemented method 'configure'"
        );
    }

    @Override
    public void onCreate() {
        super.onCreate();

        World source = getSourceWorld();
        if (source != null) GameMapUtil.cloneMap(
            source,
            WORLD_MIN,
            WORLD_MAX,
            world,
            worldLoc
        );
        if (source != null) cloneMapToShadow(
            source,
            WORLD_MIN,
            WORLD_MAX,
            worldLoc
        );

        setFluidFlowMinY(27);
    }

    @Override
    public void onTick() {
        super.onTick();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        GameMapUtil.removeMap(WORLD_MIN, WORLD_MAX, world, worldLoc);
        removeShadowMap(WORLD_MIN, WORLD_MAX, worldLoc);
    }

    @Override
    public SpawnPoint[] getSpawnPoints() {
        return new SpawnPoint[] {
            new SpawnPoint(
                "Spawn Point #1",
                new Location(world, 1.5, 37, 40.5),
                Material.GRASS_BLOCK
            ),
            new SpawnPoint(
                "Spawn Point #2",
                new Location(world, 0.5, 65, 0.5),
                Material.DIAMOND_BLOCK
            ),
            new SpawnPoint(
                "Spawn Point #3",
                new Location(world, -12.5, 36, -48.5),
                Material.DARK_OAK_LOG
            ),
        };
    }
}
