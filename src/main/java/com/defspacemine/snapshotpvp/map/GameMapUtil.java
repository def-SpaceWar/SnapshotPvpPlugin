package com.defspacemine.snapshotpvp.map;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Art;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Painting;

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
        List<PaintingSnapshot> paintings = copyablePaintings(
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
                copy.setCopyingEntities(true);
                Operations.complete(copy);
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Could not copy map blocks and entities from " +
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
                        .copyEntities(true)
                        .ignoreAirBlocks(false)
                        .build();

                Operations.complete(pasteOp);
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Could not paste map blocks and entities into " +
                                destWorld.getName(),
                        exception);
            }
        }

        copyPaintings(
                paintings,
                min,
                destWorld,
                targetLoc,
                targetLoc.add(max.subtract(min)));
    }

    private static List<PaintingSnapshot> copyablePaintings(
            World world,
            BlockVector3 min,
            BlockVector3 max) {
        loadRegionChunks(world, min, max);
        List<PaintingSnapshot> paintings = new ArrayList<>();
        for (Painting painting : world.getEntitiesByClass(Painting.class)) {
            Location location = painting.getLocation();
            if (!contains(min, max, location)) continue;
            paintings.add(
                    new PaintingSnapshot(
                            location.clone(),
                            painting.getArt(),
                            painting.getFacing()));
        }
        return paintings;
    }

    private static void copyPaintings(
            List<PaintingSnapshot> paintings,
            BlockVector3 sourceMin,
            World targetWorld,
            BlockVector3 targetMin,
            BlockVector3 targetMax) {
        loadRegionChunks(targetWorld, targetMin, targetMax);
        for (Painting painting : targetWorld.getEntitiesByClass(Painting.class)) {
            if (contains(targetMin, targetMax, painting.getLocation())) {
                painting.remove();
            }
        }

        for (PaintingSnapshot snapshot : paintings) {
            Location targetLocation = snapshot.location().clone().add(
                    targetMin.x() - sourceMin.x(),
                    targetMin.y() - sourceMin.y(),
                    targetMin.z() - sourceMin.z());
            Painting painting = targetWorld.spawn(
                    targetLocation,
                    Painting.class);
            if (!painting.setFacingDirection(snapshot.facing(), true)) {
                painting.remove();
                throw new IllegalStateException(
                        "Could not restore a painting's facing in " +
                                targetWorld.getName());
            }
            if (!painting.setArt(snapshot.art(), true)) {
                painting.remove();
                throw new IllegalStateException(
                        "Could not restore painting art in " +
                                targetWorld.getName());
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

    private record PaintingSnapshot(
            Location location,
            Art art,
            BlockFace facing) {}
}
