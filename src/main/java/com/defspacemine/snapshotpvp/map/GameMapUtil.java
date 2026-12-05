package com.defspacemine.snapshotpvp.map;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockTypes;

public class GameMapUtil {
    public static void cloneMap(
            World sourceWorld, BlockVector3 min, BlockVector3 max,
            World destWorld, BlockVector3 targetLoc) {
        List<EntitySnapshot> entities = copyableEntities(
                sourceWorld,
                min,
                max);
        CuboidRegion region = new CuboidRegion(
                BukkitAdapter.adapt(sourceWorld),
                min,
                max);

        try (BlockArrayClipboard clipboard = new BlockArrayClipboard(region)) {
            try (
                    EditSession sourceSession = WorldEdit.getInstance()
                            .getEditSessionFactory()
                            .getEditSession(BukkitAdapter.adapt(sourceWorld), -1)
            ) {
                ForwardExtentCopy copy = new ForwardExtentCopy(
                        sourceSession,
                        region,
                        clipboard,
                        region.getMinimumPoint());
                copy.setCopyingBiomes(true);
                copy.setCopyingEntities(false);
                Operations.complete(copy);
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Could not copy map blocks from " +
                                sourceWorld.getName(),
                        exception);
            }

            try (
                    EditSession destSession = WorldEdit.getInstance()
                            .newEditSessionBuilder()
                            .world(BukkitAdapter.adapt(destWorld))
                            .build();
                    ClipboardHolder holder = new ClipboardHolder(clipboard)
            ) {
                var pasteOp = holder.createPaste(destSession)
                        .to(targetLoc)
                        .copyBiomes(true)
                        .copyEntities(false)
                        .ignoreAirBlocks(false)
                        .build();

                Operations.complete(pasteOp);
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Could not paste map blocks into " +
                                destWorld.getName(),
                        exception);
            }
        }

        copyEntities(
                entities,
                min,
                destWorld,
                targetLoc,
                targetLoc.add(max.subtract(min)));
    }

    private static List<EntitySnapshot> copyableEntities(
            World world,
            BlockVector3 min,
            BlockVector3 max) {
        loadRegionChunks(world, min, max);
        List<EntitySnapshot> entities = new ArrayList<>();
        for (Entity entity : world.getEntities()) {
            if (entity instanceof Player) continue;
            Location location = entity.getLocation();
            if (!contains(min, max, location)) continue;
            entities.add(
                    new EntitySnapshot(
                            entity.copy(),
                            location.clone()));
        }
        return entities;
    }

    private static void copyEntities(
            List<EntitySnapshot> entities,
            BlockVector3 sourceMin,
            World targetWorld,
            BlockVector3 targetMin,
            BlockVector3 targetMax) {
        loadRegionChunks(targetWorld, targetMin, targetMax);
        for (Entity entity : targetWorld.getEntities()) {
            if (
                    !(entity instanceof Player) &&
                            contains(targetMin, targetMax, entity.getLocation())
            ) {
                entity.remove();
            }
        }

        for (EntitySnapshot snapshot : entities) {
            Location targetLocation = snapshot.location().clone().add(
                    targetMin.x() - sourceMin.x(),
                    targetMin.y() - sourceMin.y(),
                    targetMin.z() - sourceMin.z());
            if (!snapshot.entity().spawnAt(targetLocation)) {
                throw new IllegalStateException(
                        "Could not restore an entity in " + targetWorld.getName()
                );
            }
        }
    }

    private static void loadRegionChunks(
            World world,
            BlockVector3 min,
            BlockVector3 max) {
        int minChunkX = Math.floorDiv(min.x(), 16);
        int maxChunkX = Math.floorDiv(max.x(), 16);
        int minChunkZ = Math.floorDiv(min.z(), 16);
        int maxChunkZ = Math.floorDiv(max.z(), 16);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                world.getChunkAt(chunkX, chunkZ);
            }
        }
    }

    private static boolean contains(
            BlockVector3 min,
            BlockVector3 max,
            Location location) {
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return x >= min.x() &&
                x <= max.x() &&
                y >= min.y() &&
                y <= max.y() &&
                z >= min.z() &&
                z <= max.z();
    }

    public static void removeMap(BlockVector3 min, BlockVector3 max, World destWorld, BlockVector3 targetLoc) {
        BlockVector3 destMin = targetLoc;
        BlockVector3 destMax = targetLoc.add(max.subtract(min));

        CuboidRegion destRegion = new CuboidRegion(
                BukkitAdapter.adapt(destWorld),
                destMin,
                destMax);

        try (EditSession destSession = WorldEdit.getInstance().getEditSessionFactory()
                .getEditSession(BukkitAdapter.adapt(destWorld), -1)) {
            destSession.setBlocks((Region) destRegion, BlockTypes.AIR.getDefaultState());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private record EntitySnapshot(
            Entity entity,
            Location location) {}
}
