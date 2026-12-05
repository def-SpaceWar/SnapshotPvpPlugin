package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.awt.Color;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

public final class ContainmentMinimap {
    private static final int MAP_PIXELS = 128;
    private static final Color OUTSIDE_COLOR = new Color(24, 27, 31);
    private static final Color WALL_COLOR = new Color(77, 80, 84);
    private static final Color ROOM_COLOR = new Color(218, 183, 108);
    private static final Color HALLWAY_COLOR = new Color(103, 157, 170);
    private static final Color OPEN_COLOR = new Color(45, 61, 70);

    private final MapView mapView;
    private final ContainmentMapBounds bounds;
    private final MapRenderer renderer;

    /** One minimap per game; its layout is read from that game's pasted map. */
    public ContainmentMinimap(
        World mapWorld,
        ContainmentMapBounds bounds,
        Function<UUID, Optional<BlockVector3>> taskCoordinates
    ) {
        this.bounds = Objects.requireNonNull(bounds);
        this.mapView = Objects.requireNonNull(Bukkit.createMap(mapWorld));
        mapView.setWorld(mapWorld);
        mapView.setCenterX(bounds.centerX());
        mapView.setCenterZ(bounds.centerZ());
        mapView.setScale(scaleFor(bounds));
        mapView.setTrackingPosition(false);
        mapView.setUnlimitedTracking(false);
        for (MapRenderer existingRenderer : List.copyOf(mapView.getRenderers())) {
            mapView.removeRenderer(existingRenderer);
        }
        this.renderer = new PersonalMarkerRenderer(
            bounds,
            Objects.requireNonNull(taskCoordinates)
        );
        mapView.addRenderer(renderer);
    }

    public ItemStack createItem() {
        ItemStack item = new ItemStack(Material.FILLED_MAP);
        if (!(item.getItemMeta() instanceof MapMeta meta)) {
            throw new IllegalStateException(
                "Could not create Containment map item metadata"
            );
        }
        meta.setMapView(mapView);
        meta.setDisplayName(ChatColor.AQUA + "Containment Map");
        meta.setLore(
            List.of(
                ChatColor.GRAY + "Shows your location and map layout.",
                ChatColor.GRAY + "Rooms: gold; hallways: teal.",
                ChatColor.GRAY + "White arrow: you; red marker: task."
            )
        );
        item.setItemMeta(meta);
        return item;
    }

    public void destroy() {
        mapView.removeRenderer(renderer);
    }

    private static MapView.Scale scaleFor(ContainmentMapBounds bounds) {
        long mapWidth = (long) bounds.max().x() - bounds.min().x() + 1;
        long mapDepth = (long) bounds.max().z() - bounds.min().z() + 1;
        long longestSide = Math.max(mapWidth, mapDepth);
        for (MapView.Scale scale : MapView.Scale.values()) {
            long blocksPerPixel = blocksPerPixel(scale);
            if (longestSide <= 128 * blocksPerPixel) {
                return scale;
            }
        }
        return MapView.Scale.FARTHEST;
    }

    private static int blocksPerPixel(MapView.Scale scale) {
        return switch (scale) {
            case CLOSEST -> 1;
            case CLOSE -> 2;
            case NORMAL -> 4;
            case FAR -> 8;
            case FARTHEST -> 16;
        };
    }

    private static final class PersonalMarkerRenderer extends MapRenderer {
        private final ContainmentMapBounds bounds;
        private final Function<UUID, Optional<BlockVector3>> taskCoordinates;
        /**
         * Canvases that already hold the layout. Keyed by canvas rather than
         * player: a player who relogs gets a new, empty canvas, which must be
         * drawn again instead of staying blank.
         */
        private final Map<MapCanvas, Color[]> renderedLayouts = new WeakHashMap<>();
        private Color[] layout;

        private PersonalMarkerRenderer(
            ContainmentMapBounds bounds,
            Function<UUID, Optional<BlockVector3>> taskCoordinates
        ) {
            super(true);
            this.bounds = bounds;
            this.taskCoordinates = taskCoordinates;
        }

        @Override
        public void render(MapView map, MapCanvas canvas, Player player) {
            if (player == null || !player.getWorld().equals(map.getWorld())) {
                return;
            }

            Color[] layout = layoutFor(map);
            if (renderedLayouts.get(canvas) != layout) {
                for (int y = 0; y < MAP_PIXELS; y++) {
                    for (int x = 0; x < MAP_PIXELS; x++) {
                        canvas.setPixelColor(
                            x,
                            y,
                            layout[y * MAP_PIXELS + x]
                        );
                    }
                }
                renderedLayouts.put(canvas, layout);
            }

            MapCursorCollection cursors = canvas.getCursors();
            while (cursors.size() > 0) {
                cursors.removeCursor(cursors.getCursor(cursors.size() - 1));
            }

            Location location = player.getLocation();
            addCursor(
                map,
                cursors,
                location.getX(),
                location.getZ(),
                yawToDirection(location.getYaw()),
                MapCursor.Type.PLAYER
            );
            taskCoordinates
                .apply(player.getUniqueId())
                .ifPresent(task ->
                    addCursor(
                        map,
                        cursors,
                        task.x(),
                        task.z(),
                        (byte) 0,
                        MapCursor.Type.RED_MARKER
                    )
                );
        }

        private Color[] layoutFor(MapView map) {
            if (layout == null) {
                layout = createLayout(map);
            }
            return layout;
        }

        private Color[] createLayout(MapView map) {
            int width = bounds.max().x() - bounds.min().x() + 1;
            int depth = bounds.max().z() - bounds.min().z() + 1;
            int minY = bounds.min().y();
            int maxY = bounds.max().y();
            int floorLevelCount = maxY - minY - 1;
            BitSet[] walkableAtLevel = new BitSet[floorLevelCount];
            int[] walkableCounts = new int[floorLevelCount];
            World world = map.getWorld();
            for (int index = 0; index < floorLevelCount; index++) {
                walkableAtLevel[index] = new BitSet(width * depth);
            }

            boolean[] passableAtHeight = new boolean[maxY - minY + 1];
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    int worldX = bounds.min().x() + x;
                    int worldZ = bounds.min().z() + z;
                    for (int y = minY; y <= maxY; y++) {
                        passableAtHeight[y - minY] = world
                            .getBlockAt(worldX, y, worldZ)
                            .isPassable();
                    }
                    for (int y = minY + 1; y < maxY; y++) {
                        if (
                            passableAtHeight[y - minY] &&
                            passableAtHeight[y + 1 - minY] &&
                            !passableAtHeight[y - 1 - minY]
                        ) {
                            walkableAtLevel[y - minY - 1].set(
                                z * width + x
                            );
                        }
                    }
                }
            }
            for (int index = 0; index < floorLevelCount; index++) {
                walkableCounts[index] = walkableAtLevel[index].cardinality();
            }

            int primaryFloorY = findPrimaryFloorY(
                minY,
                floorLevelCount,
                walkableCounts
            );
            int[][] selectedFloorY = selectFloorLevels(
                width,
                depth,
                minY,
                maxY,
                primaryFloorY,
                walkableAtLevel
            );
            boolean[][] walkable = new boolean[width][depth];
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    walkable[x][z] = selectedFloorY[x][z] >= 0;
                }
            }
            boolean[][] roomCells = findRoomCells(walkable);

            Color[] colors = new Color[MAP_PIXELS * MAP_PIXELS];
            Arrays.fill(colors, OUTSIDE_COLOR);
            int blocksPerPixel = blocksPerPixel(map.getScale());
            for (int pixelZ = 0; pixelZ < MAP_PIXELS; pixelZ++) {
                int worldZ =
                    map.getCenterZ() +
                    (pixelZ - MAP_PIXELS / 2) * blocksPerPixel;
                for (int pixelX = 0; pixelX < MAP_PIXELS; pixelX++) {
                    int worldX =
                        map.getCenterX() +
                        (pixelX - MAP_PIXELS / 2) * blocksPerPixel;
                    if (!bounds.containsXZ(worldX, worldZ)) continue;

                    int localX = worldX - bounds.min().x();
                    int localZ = worldZ - bounds.min().z();
                    Color color = OPEN_COLOR;
                    if (walkable[localX][localZ]) {
                        color = roomCells[localX][localZ]
                            ? ROOM_COLOR
                            : HALLWAY_COLOR;
                    } else {
                        Block block = world.getBlockAt(
                            worldX,
                            primaryFloorY,
                            worldZ
                        );
                        Block head = world.getBlockAt(
                            worldX,
                            primaryFloorY + 1,
                            worldZ
                        );
                        if (!block.isPassable() || !head.isPassable()) {
                            color = WALL_COLOR;
                        }
                    }
                    colors[pixelZ * MAP_PIXELS + pixelX] = color;
                }
            }
            return colors;
        }

        private int findPrimaryFloorY(
            int minY,
            int floorLevelCount,
            int[] walkableCounts
        ) {
            int primaryY = minY + 1;
            int maxScore = -1;
            for (int index = 0; index < floorLevelCount; index++) {
                int score = walkableCounts[index];
                if (index > 0) score += walkableCounts[index - 1];
                if (index + 1 < floorLevelCount) {
                    score += walkableCounts[index + 1];
                }
                if (score > maxScore) {
                    maxScore = score;
                    primaryY = minY + index + 1;
                }
            }
            return primaryY;
        }

        private int[][] selectFloorLevels(
            int width,
            int depth,
            int minY,
            int maxY,
            int primaryFloorY,
            BitSet[] walkableAtLevel
        ) {
            int[][] selectedFloorY = new int[width][depth];
            for (int[] column : selectedFloorY) {
                Arrays.fill(column, -1);
            }
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    int closestY = -1;
                    int closestDistance = Integer.MAX_VALUE;
                    for (
                        int y = Math.max(minY + 1, primaryFloorY - 2);
                        y < Math.min(maxY, primaryFloorY + 3);
                        y++
                    ) {
                        BitSet level = walkableAtLevel[y - minY - 1];
                        if (!level.get(z * width + x)) continue;
                        int distance = Math.abs(y - primaryFloorY);
                        if (distance < closestDistance) {
                            closestY = y;
                            closestDistance = distance;
                        }
                    }
                    selectedFloorY[x][z] = closestY;
                }
            }
            return selectedFloorY;
        }

        private boolean[][] findRoomCells(boolean[][] walkable) {
            int width = walkable.length;
            int depth = walkable[0].length;
            boolean[][] roomCores = new boolean[width][depth];
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    if (!walkable[x][z]) continue;
                    int xSpan = contiguousSpan(walkable, x, z, 1, 0);
                    int zSpan = contiguousSpan(walkable, x, z, 0, 1);
                    int smallerSpan = Math.min(xSpan, zSpan);
                    int largerSpan = Math.max(xSpan, zSpan);
                    roomCores[x][z] =
                        smallerSpan >= 3 && largerSpan <= smallerSpan * 2;
                }
            }

            boolean[][] roomCells = new boolean[width][depth];
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) {
                    if (!walkable[x][z]) continue;
                    for (int dx = -1; dx <= 1 && !roomCells[x][z]; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int neighborX = x + dx;
                            int neighborZ = z + dz;
                            if (
                                neighborX >= 0 &&
                                neighborX < width &&
                                neighborZ >= 0 &&
                                neighborZ < depth &&
                                roomCores[neighborX][neighborZ]
                            ) {
                                roomCells[x][z] = true;
                                break;
                            }
                        }
                    }
                }
            }
            return roomCells;
        }

        private int contiguousSpan(
            boolean[][] walkable,
            int x,
            int z,
            int dx,
            int dz
        ) {
            int span = 1;
            for (int distance = 1; distance <= 3; distance++) {
                int nextX = x + dx * distance;
                int nextZ = z + dz * distance;
                if (
                    nextX < 0 ||
                    nextX >= walkable.length ||
                    nextZ < 0 ||
                    nextZ >= walkable[0].length ||
                    !walkable[nextX][nextZ]
                ) {
                    break;
                }
                span++;
            }
            for (int distance = 1; distance <= 3; distance++) {
                int nextX = x - dx * distance;
                int nextZ = z - dz * distance;
                if (
                    nextX < 0 ||
                    nextX >= walkable.length ||
                    nextZ < 0 ||
                    nextZ >= walkable[0].length ||
                    !walkable[nextX][nextZ]
                ) {
                    break;
                }
                span++;
            }
            return span;
        }

        private void addCursor(
            MapView map,
            MapCursorCollection cursors,
            double x,
            double z,
            byte direction,
            MapCursor.Type type
        ) {
            double blocksPerPixel = blocksPerPixel(map.getScale());
            int cursorX = (int) Math.round(
                (x - bounds.centerX()) / blocksPerPixel * 2
            );
            int cursorY = (int) Math.round(
                (z - bounds.centerZ()) / blocksPerPixel * 2
            );
            if (
                cursorX < -128 ||
                cursorX > 127 ||
                cursorY < -128 ||
                cursorY > 127
            ) {
                return;
            }
            cursors.addCursor(
                new MapCursor(
                    (byte) cursorX,
                    (byte) cursorY,
                    direction,
                    type,
                    true
                )
            );
        }

        private byte yawToDirection(float yaw) {
            return (byte) (Math.floorMod(Math.round(yaw * 16 / 360), 16));
        }

    }
}
