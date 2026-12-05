package com.defspacemine.snapshotpvp.containment;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Works out which gameplay-relevant entities a limited-vision player can see.
 *
 * <p>The previous implementation recomputed the whole visible set (every entity
 * in the map times 21 sample rays times up to 16 ray traces) for every single
 * visibility query, including every entity-tracking event. Teleporting a lobby
 * into a map with many entities therefore cost players x entities^2 ray traces
 * and froze the server. Here a viewer's result is computed at most once per
 * {@value #REFRESH_INTERVAL_TICKS} ticks and every query is a set lookup.
 *
 * <p>Occlusion is tested by walking the voxel grid and treating occluding
 * blocks as opaque (the same rule as before). Block lookups inside the map are
 * cached for the current tick and shared by all viewers.
 */
public final class ContainmentLineOfSight {
    private static final int REFRESH_INTERVAL_TICKS = 2;
    private static final double HORIZONTAL_FOV_COS = Math.cos(Math.toRadians(65));
    private static final double MAX_PITCH_DIFFERENCE = Math.toRadians(50);
    private static final double THIRD_PERSON_DISTANCE = 4.0;
    private static final double CAMERA_WALL_OFFSET = 0.1;
    private static final double SEGMENT_END_MARGIN = 0.05;
    private static final double MIN_VIEW_DISTANCE = 16.0;
    private static final int MAX_SEGMENT_STEPS = 4096;

    private final ContainmentMapBounds bounds;
    private final Predicate<Entity> relevant;
    private final Map<UUID, Snapshot> snapshots = new HashMap<>();
    private final int sizeX;
    private final int sizeZ;
    private final BitSet occlusionKnown;
    private final BitSet occlusionValue;
    private World cacheWorld;
    private int cacheTick = Integer.MIN_VALUE;
    private List<Entity> relevantEntities = List.of();

    public ContainmentLineOfSight(
        ContainmentMapBounds bounds,
        Predicate<Entity> relevant
    ) {
        this.bounds = Objects.requireNonNull(bounds);
        this.relevant = Objects.requireNonNull(relevant);
        this.sizeX = bounds.max().x() - bounds.min().x() + 1;
        int sizeY = bounds.max().y() - bounds.min().y() + 1;
        this.sizeZ = bounds.max().z() - bounds.min().z() + 1;
        int volume = Math.multiplyExact(Math.multiplyExact(sizeX, sizeY), sizeZ);
        this.occlusionKnown = new BitSet(volume);
        this.occlusionValue = new BitSet(volume);
    }

    /** Whether line of sight can hide this entity at all. */
    public boolean isRelevant(Entity entity) {
        return relevant.test(entity);
    }

    /** Whether the entity is hidden from the viewer. O(1) after the first call in a refresh window. */
    public boolean isHidden(Player viewer, Entity entity) {
        if (viewer.equals(entity) || !relevant.test(entity)) return false;
        return !visibleEntities(viewer).contains(entity.getUniqueId());
    }

    /** The relevant entities the viewer can currently see. */
    public Set<UUID> visibleEntities(Player viewer) {
        int now = Bukkit.getCurrentTick();
        World world = viewer.getWorld();
        Snapshot snapshot = snapshots.get(viewer.getUniqueId());
        if (
            snapshot != null &&
            snapshot.world().equals(world) &&
            now >= snapshot.tick() &&
            now - snapshot.tick() < REFRESH_INTERVAL_TICKS
        ) {
            return snapshot.visible();
        }
        Set<UUID> visible = compute(viewer, world, now);
        snapshots.put(viewer.getUniqueId(), new Snapshot(now, world, visible));
        return visible;
    }

    public void forget(UUID viewerId) {
        snapshots.remove(viewerId);
    }

    public void clear() {
        invalidate();
    }

    /** Invalidates entity and viewer snapshots after the map's entities change. */
    public void invalidate() {
        snapshots.clear();
        relevantEntities = List.of();
        cacheWorld = null;
        cacheTick = Integer.MIN_VALUE;
    }

    private Set<UUID> compute(Player viewer, World world, int tick) {
        prepareTickCaches(world, tick);
        Location eye = viewer.getEyeLocation();
        Vector look = eye.getDirection();
        double maxDistance = viewDistanceBlocks(viewer, world);
        View[] views = {
            new View(eye.getX(), eye.getY(), eye.getZ(), look),
            thirdPersonView(world, eye, look.clone().multiply(-1), look),
            thirdPersonView(world, eye, look, look.clone().multiply(-1)),
        };

        Set<UUID> visible = new HashSet<>();
        for (Entity entity : relevantEntities) {
            if (entity.equals(viewer) || !entity.isValid()) continue;
            BoundingBox box = entity.getBoundingBox();
            for (View view : views) {
                if (view.canSee(box, maxDistance)) {
                    visible.add(entity.getUniqueId());
                    break;
                }
            }
        }
        return visible;
    }

    private void prepareTickCaches(World world, int tick) {
        if (tick == cacheTick && world.equals(cacheWorld)) return;
        cacheWorld = world;
        cacheTick = tick;
        occlusionKnown.clear();
        occlusionValue.clear();
        List<Entity> entities = new ArrayList<>();
        for (Entity entity : world.getEntities()) {
            if (relevant.test(entity)) entities.add(entity);
        }
        relevantEntities = entities;
    }

    private View thirdPersonView(
        World world,
        Location eye,
        Vector offsetDirection,
        Vector viewDirection
    ) {
        RayTraceResult hit = world.rayTraceBlocks(
            eye,
            offsetDirection,
            THIRD_PERSON_DISTANCE,
            FluidCollisionMode.NEVER,
            true
        );
        Vector camera = hit == null
            ? eye.toVector().add(
                offsetDirection.clone().multiply(THIRD_PERSON_DISTANCE)
            )
            : hit.getHitPosition().subtract(
                offsetDirection.clone().multiply(CAMERA_WALL_OFFSET)
            );
        return new View(camera.getX(), camera.getY(), camera.getZ(), viewDirection);
    }

    private static double viewDistanceBlocks(Player viewer, World world) {
        int clientChunks = viewer.getClientViewDistance();
        int serverChunks = world.getViewDistance();
        int chunks = clientChunks > 0
            ? Math.min(clientChunks, serverChunks)
            : serverChunks;
        return Math.max(MIN_VIEW_DISTANCE, chunks * 16.0);
    }

    /** Walks the voxels between the two points; false if an occluding block is in the way. */
    private boolean isSegmentClear(
        double originX,
        double originY,
        double originZ,
        double directionX,
        double directionY,
        double directionZ,
        double length
    ) {
        if (!(length > 0)) return true;
        int x = (int) Math.floor(originX);
        int y = (int) Math.floor(originY);
        int z = (int) Math.floor(originZ);
        int stepX = directionX > 0 ? 1 : directionX < 0 ? -1 : 0;
        int stepY = directionY > 0 ? 1 : directionY < 0 ? -1 : 0;
        int stepZ = directionZ > 0 ? 1 : directionZ < 0 ? -1 : 0;
        double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / directionX);
        double deltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / directionY);
        double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / directionZ);
        double nextX = stepX == 0
            ? Double.POSITIVE_INFINITY
            : (stepX > 0 ? x + 1 - originX : originX - x) * deltaX;
        double nextY = stepY == 0
            ? Double.POSITIVE_INFINITY
            : (stepY > 0 ? y + 1 - originY : originY - y) * deltaY;
        double nextZ = stepZ == 0
            ? Double.POSITIVE_INFINITY
            : (stepZ > 0 ? z + 1 - originZ : originZ - z) * deltaZ;

        for (int steps = 0; steps < MAX_SEGMENT_STEPS; steps++) {
            if (isOccluding(x, y, z)) return false;
            if (nextX <= nextY && nextX <= nextZ) {
                if (nextX > length) return true;
                x += stepX;
                nextX += deltaX;
            } else if (nextY <= nextZ) {
                if (nextY > length) return true;
                y += stepY;
                nextY += deltaY;
            } else {
                if (nextZ > length) return true;
                z += stepZ;
                nextZ += deltaZ;
            }
        }
        return false;
    }

    private boolean isOccluding(int x, int y, int z) {
        if (!bounds.contains(x, y, z)) return lookupOcclusion(x, y, z);
        int index =
            ((y - bounds.min().y()) * sizeZ + (z - bounds.min().z())) * sizeX +
            (x - bounds.min().x());
        if (occlusionKnown.get(index)) return occlusionValue.get(index);
        boolean occluding = lookupOcclusion(x, y, z);
        occlusionKnown.set(index);
        if (occluding) occlusionValue.set(index);
        return occluding;
    }

    private boolean lookupOcclusion(int x, int y, int z) {
        // Never trigger a synchronous chunk load from a visibility check.
        if (!cacheWorld.isChunkLoaded(x >> 4, z >> 4)) return true;
        return cacheWorld.getType(x, y, z).isOccluding();
    }

    private static double clampUnit(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }

    private final class View {
        private final double x;
        private final double y;
        private final double z;
        private final boolean hasHorizontal;
        private final double horizontalX;
        private final double horizontalZ;
        private final double pitch;

        private View(double x, double y, double z, Vector direction) {
            this.x = x;
            this.y = y;
            this.z = z;
            Vector unit = direction.clone().normalize();
            double horizontalLength = Math.sqrt(
                unit.getX() * unit.getX() + unit.getZ() * unit.getZ()
            );
            this.hasHorizontal = horizontalLength > 0;
            this.horizontalX = hasHorizontal ? unit.getX() / horizontalLength : 0;
            this.horizontalZ = hasHorizontal ? unit.getZ() / horizontalLength : 0;
            this.pitch = Math.asin(clampUnit(unit.getY()));
        }

        private boolean canSee(BoundingBox box, double maxDistance) {
            double centerX = box.getCenterX();
            double centerY = box.getCenterY();
            double centerZ = box.getCenterZ();
            return (
                canSeePoint(centerX, centerY, centerZ, maxDistance) ||
                canSeePoint(box.getMinX(), centerY, centerZ, maxDistance) ||
                canSeePoint(box.getMaxX(), centerY, centerZ, maxDistance) ||
                canSeePoint(centerX, box.getMinY(), centerZ, maxDistance) ||
                canSeePoint(centerX, box.getMaxY(), centerZ, maxDistance) ||
                canSeePoint(centerX, centerY, box.getMinZ(), maxDistance) ||
                canSeePoint(centerX, centerY, box.getMaxZ(), maxDistance)
            );
        }

        private boolean canSeePoint(
            double pointX,
            double pointY,
            double pointZ,
            double maxDistance
        ) {
            double offsetX = pointX - x;
            double offsetY = pointY - y;
            double offsetZ = pointZ - z;
            double distance = Math.sqrt(
                offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ
            );
            if (distance > maxDistance) return false;
            if (distance <= 0.01) return true;
            double unitX = offsetX / distance;
            double unitY = offsetY / distance;
            double unitZ = offsetZ / distance;
            double targetHorizontal = Math.sqrt(unitX * unitX + unitZ * unitZ);
            if (
                hasHorizontal &&
                targetHorizontal > 0 &&
                (horizontalX * unitX + horizontalZ * unitZ) / targetHorizontal <
                HORIZONTAL_FOV_COS
            ) {
                return false;
            }
            if (Math.abs(Math.asin(clampUnit(unitY)) - pitch) > MAX_PITCH_DIFFERENCE) {
                return false;
            }
            return isSegmentClear(
                x,
                y,
                z,
                unitX,
                unitY,
                unitZ,
                distance - SEGMENT_END_MARGIN
            );
        }
    }

    private record Snapshot(int tick, World world, Set<UUID> visible) {}
}
