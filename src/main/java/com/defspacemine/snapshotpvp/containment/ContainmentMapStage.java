package com.defspacemine.snapshotpvp.containment;

import com.defspacemine.snapshotpvp.map.GameMapUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.IntBinaryOperator;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Owns the scratch world one Containment lobby pastes its map into.
 *
 * <p>Lifecycle: {@code DIRTY -> PREPARING -> READY -> IN_USE -> DIRTY}. The
 * block paste runs on an async thread (FAWE). Entities are copied from the
 * template with Paper entity snapshots on the main thread once the blocks
 * exist, because FAWE's entity copy lost painting art and duplicated entities.
 * Everything that touches Bukkit state runs on the main thread.
 *
 * <p>Before every paste, every chunk of the map region is loaded <em>with its
 * entities</em> and every non-player entity in it is removed. The old code only
 * removed entities from chunks that happened to be loaded, so each game pasted
 * a fresh copy on top of whatever survived; the laboratory ended up holding
 * 4096 copies of every entity. The region stays ticketed while a game uses it,
 * so the end-of-game cleanup sees every entity too.
 */
public final class ContainmentMapStage {
    public enum State {
        DIRTY,
        PREPARING,
        READY,
        IN_USE,
    }

    private static final int ENTITY_LOAD_TIMEOUT_TICKS = 30 * 20;
    /** Latest paste per map world, so pastes into one world never overlap. Main thread only. */
    private static final Map<String, CompletableFuture<Void>> PENDING_PASTES = new HashMap<>();
    /** The live stage per map world; a destroyed stage can linger while its paste finishes. */
    private static final Map<String, ContainmentMapStage> OWNERS = new HashMap<>();
    /** Plugin chunk tickets are per plugin, so stages sharing a world reference-count them. */
    private static final Map<String, Integer> TICKET_REFERENCES = new HashMap<>();

    private final Plugin plugin;
    private final ContainmentMap map;
    private final String worldName;
    private World world;
    private State state = State.DIRTY;
    private CompletableFuture<Void> preparation;
    private Throwable lastFailure;
    private World ticketedWorld;
    private boolean destroyed;

    public ContainmentMapStage(Plugin plugin, ContainmentMap map, String worldName) {
        this.plugin = Objects.requireNonNull(plugin);
        this.map = Objects.requireNonNull(map);
        this.worldName = Objects.requireNonNull(worldName);
        OWNERS.put(worldName, this);
        try {
            loadWorld();
        } catch (RuntimeException exception) {
            plugin.getLogger().log(
                Level.SEVERE,
                "Could not load Containment map world " + worldName,
                exception
            );
        }
    }

    /** The map world, or null if it could not be loaded. */
    public World world() {
        return world;
    }

    public State state() {
        return state;
    }

    public boolean isReady() {
        return state == State.READY;
    }

    public Throwable lastFailure() {
        return lastFailure;
    }

    /** Loads (or creates) the map world. Main thread only. */
    public World loadWorld() {
        if (world != null && isLoaded(world)) return world;
        World loaded = Bukkit.getWorld(worldName);
        if (loaded == null) loaded = Bukkit.createWorld(new WorldCreator(worldName));
        if (loaded == null) {
            throw new IllegalStateException(
                "Could not load or create Containment map world: " + worldName
            );
        }
        world = loaded;
        return loaded;
    }

    /**
     * Starts preparing a fresh copy of the map, or joins the preparation already
     * running. Main thread only.
     *
     * @throws IllegalStateException if preparation cannot even start
     */
    public CompletableFuture<Void> prepare() {
        if (destroyed) throw new IllegalStateException("The Containment map stage was destroyed");
        switch (state) {
            case READY:
                return CompletableFuture.completedFuture(null);
            case PREPARING:
                return preparation;
            case IN_USE:
                throw new IllegalStateException("The Containment map is still in use");
            default:
                break;
        }

        World target = loadWorld();
        World source = map.getSourceWorld();
        if (source.equals(target)) {
            throw new IllegalStateException(
                "Refusing to paste the Containment map into its own source world"
            );
        }

        state = State.PREPARING;
        lastFailure = null;
        long startedAt = System.nanoTime();
        boolean[] sourceTicketed = { false };
        List<TemplateEntity> templateEntities = new ArrayList<>();
        int[] skippedDuplicates = { 0 };
        int[] copiedEntities = { 0 };
        CompletableFuture<Void> previous = PENDING_PASTES.getOrDefault(
            worldName,
            CompletableFuture.completedFuture(null)
        );
        CompletableFuture<Void> operation = previous
            // Wait for an earlier paste into this world, whatever its outcome.
            .handle((ignored, error) -> (Void) null)
            .thenCompose(ignored -> onMainThread(() -> {
                holdRegion(target);
                acquireTickets(source);
                sourceTicketed[0] = true;
                return CompletableFuture.allOf(
                    loadRegionChunks(target),
                    loadRegionChunks(source)
                );
            }))
            .thenCompose(loads -> loads)
            .thenCompose(ignored -> onMainThread(() -> CompletableFuture.allOf(
                awaitEntitiesLoaded(target),
                awaitEntitiesLoaded(source)
            )))
            .thenCompose(waiting -> waiting)
            .thenCompose(ignored -> onMainThread(() -> {
                int removed = removeRegionEntities(target, false);
                if (removed > 0) {
                    plugin.getLogger().info(
                        "Removed " + removed + " leftover entities from " +
                            worldName + " before pasting " + map.id()
                    );
                }
                skippedDuplicates[0] = snapshotTemplateEntities(source, templateEntities);
                // Only keep the template loaded long enough to snapshot it: while
                // ticketed its entities tick, and decorations could pop off.
                releaseTickets(source);
                sourceTicketed[0] = false;
                return null;
            }))
            .thenCompose(ignored -> runAsync(() -> map.copyBlocksTo(source, target)))
            .thenCompose(ignored -> onMainThread(() -> {
                // Spawn after the blocks exist, so decorations have their supports.
                copiedEntities[0] = spawnTemplateEntities(target, templateEntities);
                map.setMapWorldSpawn(source, target);
                return null;
            }));

        preparation = operation;
        PENDING_PASTES.put(worldName, operation);
        operation.whenComplete((ignored, error) -> runOnMainThread(() -> {
            if (PENDING_PASTES.get(worldName) == operation) PENDING_PASTES.remove(worldName);
            preparation = null;
            if (error == null) {
                state = State.READY;
                logPreparedMap(
                    startedAt,
                    templateEntities.size(),
                    copiedEntities[0],
                    skippedDuplicates[0]
                );
            }
            if (sourceTicketed[0]) releaseTickets(source);
            if (error != null) {
                state = State.DIRTY;
                lastFailure = unwrap(error);
                releaseRegion();
                plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not prepare Containment map " + map.id() + " in " + worldName,
                    lastFailure
                );
            }
            if (destroyed) finishDestroy();
        }));
        return operation;
    }

    /** Hands the prepared map to a game. Main thread only. */
    public void markInUse() {
        if (state != State.READY) {
            throw new IllegalStateException("The Containment map is not ready (" + state + ")");
        }
        state = State.IN_USE;
    }

    /** Clears the map region before the lobby begins accepting games. Main thread only. */
    public void clear() {
        if (state == State.PREPARING || state == State.IN_USE) {
            throw new IllegalStateException("The Containment map cannot be cleared while " + state);
        }
        clearRegion(loadWorld());
        state = State.DIRTY;
    }

    /**
     * Clears everything a game left in the map region and releases it. Players
     * must already be out of the map world. Main thread only.
     */
    public void release() {
        if (state != State.IN_USE) return;
        World target = world;
        try {
            if (target != null && isLoaded(target)) clearRegion(target);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(
                Level.SEVERE,
                "Could not clear Containment map region in " + worldName + " after the game",
                exception
            );
        } finally {
            releaseRegion();
            state = State.DIRTY;
        }
    }

    /** Releases everything and unloads the map world once no paste is running. Main thread only. */
    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        if (state == State.PREPARING) return; // finishDestroy runs when the paste ends
        finishDestroy();
    }

    private void finishDestroy() {
        boolean owner = OWNERS.get(worldName) == this;
        if (owner) OWNERS.remove(worldName);
        World target = world;
        boolean loaded = target != null && isLoaded(target);
        // A newer stage for the same world owns its region now; leave it alone.
        if (owner && loaded) {
            try {
                clearRegion(target);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not clear Containment map region in " + worldName + " while destroying its lobby",
                    exception
                );
            }
        }
        releaseRegion();
        state = State.DIRTY;
        world = null;
        if (owner && loaded && target.getPlayers().isEmpty() && !Bukkit.unloadWorld(target, true)) {
            plugin.getLogger().warning(
                "Could not unload Containment map world " + worldName + "; it will remain loaded."
            );
        }
    }

    // ------------------------------------------------------------ region helpers

    private void clearRegion(World target) {
        ContainmentMapBounds bounds = map.bounds();
        GameMapUtil.removeEntities(target, bounds.min(), bounds.max());
        GameMapUtil.removeMap(
            bounds.min(),
            bounds.max(),
            target,
            bounds.min()
        );
    }

    private void forEachRegionChunk(IntBinaryOperator action) {
        ContainmentMapBounds bounds = map.bounds();
        int minChunkX = Math.floorDiv(bounds.min().x(), 16);
        int maxChunkX = Math.floorDiv(bounds.max().x(), 16);
        int minChunkZ = Math.floorDiv(bounds.min().z(), 16);
        int maxChunkZ = Math.floorDiv(bounds.max().z(), 16);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                action.applyAsInt(chunkX, chunkZ);
            }
        }
    }

    private CompletableFuture<Void> loadRegionChunks(World target) {
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        forEachRegionChunk((chunkX, chunkZ) -> {
            loads.add(target.getChunkAtAsync(chunkX, chunkZ));
            return 0;
        });
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new));
    }

    private boolean regionEntitiesLoaded(World target) {
        boolean[] loaded = { true };
        forEachRegionChunk((chunkX, chunkZ) -> {
            if (
                loaded[0] &&
                (!target.isChunkLoaded(chunkX, chunkZ) ||
                    !target.getChunkAt(chunkX, chunkZ).isEntitiesLoaded())
            ) {
                loaded[0] = false;
            }
            return 0;
        });
        return loaded[0];
    }

    private CompletableFuture<Void> awaitEntitiesLoaded(World target) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        if (regionEntitiesLoaded(target)) {
            result.complete(null);
            return result;
        }
        new BukkitRunnable() {
            private int waitedTicks;

            @Override
            public void run() {
                if (result.isDone()) {
                    cancel();
                } else if (regionEntitiesLoaded(target)) {
                    result.complete(null);
                    cancel();
                } else if (++waitedTicks > ENTITY_LOAD_TIMEOUT_TICKS) {
                    result.completeExceptionally(new IllegalStateException(
                        "Timed out waiting for entities to load in " + target.getName()
                    ));
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return result;
    }

    private int removeRegionEntities(World target, boolean loadedChunksOnly) {
        int[] removed = { 0 };
        forEachRegionChunk((chunkX, chunkZ) -> {
            if (loadedChunksOnly && !target.isChunkLoaded(chunkX, chunkZ)) return 0;
            for (Entity entity : target.getChunkAt(chunkX, chunkZ).getEntities()) {
                if (!(entity instanceof Player)) {
                    entity.remove();
                    removed[0]++;
                }
            }
            return 0;
        });
        return removed[0];
    }

    /**
     * Snapshots every template entity in the map region (main thread, entities
     * loaded). Stacked copies of a decoration (same type, block and facing) are
     * skipped: copies that overlap make each other pop off, which is how stacked
     * paintings and item frames disappear. Returns how many were skipped.
     */
    private int snapshotTemplateEntities(World source, List<TemplateEntity> out) {
        ContainmentMapBounds bounds = map.bounds();
        Set<String> decorations = new HashSet<>();
        int[] skipped = { 0 };
        forEachRegionChunk((chunkX, chunkZ) -> {
            for (Entity entity : source.getChunkAt(chunkX, chunkZ).getEntities()) {
                // Passengers are part of their vehicle's snapshot.
                if (entity instanceof Player || entity.isInsideVehicle()) continue;
                Location location = entity.getLocation();
                if (
                    !bounds.contains(
                        location.getBlockX(),
                        location.getBlockY(),
                        location.getBlockZ()
                    )
                ) {
                    continue;
                }
                boolean hanging = entity instanceof Hanging;
                if (
                    hanging &&
                    !decorations.add(
                        entity.getType() + "@" + location.getBlockX() + "," +
                            location.getBlockY() + "," + location.getBlockZ() + "," +
                            ((Hanging) entity).getFacing()
                    )
                ) {
                    skipped[0]++;
                    continue;
                }
                EntitySnapshot snapshot = entity.createSnapshot();
                if (snapshot == null) {
                    plugin.getLogger().warning(
                        "Could not snapshot Containment template entity " +
                            entity.getType() + " at " + location.getBlockX() + ", " +
                            location.getBlockY() + ", " + location.getBlockZ()
                    );
                    continue;
                }
                out.add(new TemplateEntity(
                    snapshot,
                    hanging,
                    location.getX(),
                    location.getY(),
                    location.getZ(),
                    location.getYaw(),
                    location.getPitch()
                ));
            }
            return 0;
        });
        return skipped[0];
    }

    /** Spawns the snapshotted template entities into the map. Main thread only. */
    private int spawnTemplateEntities(World target, List<TemplateEntity> entities) {
        int spawned = 0;
        for (TemplateEntity template : entities) {
            try {
                Entity created;
                if (template.hanging()) {
                    // Paintings and frames place themselves from their saved block
                    // and facing. Moving one to its centre would shift even-sized
                    // paintings by a block, so spawn it exactly as saved.
                    created = target.addEntity(template.snapshot().createEntity(target));
                } else {
                    created = template.snapshot().createEntity(new Location(
                        target,
                        template.x(),
                        template.y(),
                        template.z(),
                        template.yaw(),
                        template.pitch()
                    ));
                }
                if (created.isValid()) spawned++;
            } catch (RuntimeException exception) {
                plugin.getLogger().log(
                    Level.WARNING,
                    "Could not copy Containment map entity " +
                        template.snapshot().getEntityType(),
                    exception
                );
            }
        }
        return spawned;
    }

    private void logPreparedMap(
        long startedAt,
        int templateEntities,
        int copiedEntities,
        int skippedDuplicates
    ) {
        long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000L;
        plugin.getLogger().info(
            "Prepared Containment map " + map.id() + " in " + worldName + " (" +
                elapsedMillis + " ms, copied " + copiedEntities + " of " +
                templateEntities + " template entities)"
        );
        if (copiedEntities < templateEntities) {
            plugin.getLogger().warning(
                (templateEntities - copiedEntities) + " Containment template entities " +
                    "could not be copied into " + worldName + "."
            );
        }
        if (skippedDuplicates > 0) {
            plugin.getLogger().warning(
                "The Containment template has " + skippedDuplicates +
                    " stacked duplicate decorations (same type, block and facing); " +
                    "they were skipped. Remove them from the template world."
            );
        }
    }

    private record TemplateEntity(
        EntitySnapshot snapshot,
        boolean hanging,
        double x,
        double y,
        double z,
        float yaw,
        float pitch
    ) {}

    // ------------------------------------------------------------ tickets

    private void holdRegion(World target) {
        if (ticketedWorld != null) return;
        acquireTickets(target);
        ticketedWorld = target;
    }

    private void releaseRegion() {
        if (ticketedWorld == null) return;
        releaseTickets(ticketedWorld);
        ticketedWorld = null;
    }

    private void acquireTickets(World target) {
        String key = target.getName() + '|' + map.id();
        if (TICKET_REFERENCES.merge(key, 1, Integer::sum) != 1) return;
        forEachRegionChunk((chunkX, chunkZ) -> {
            target.addPluginChunkTicket(chunkX, chunkZ, plugin);
            return 0;
        });
    }

    private void releaseTickets(World target) {
        String key = target.getName() + '|' + map.id();
        Integer references = TICKET_REFERENCES.get(key);
        if (references == null) return;
        if (references > 1) {
            TICKET_REFERENCES.put(key, references - 1);
            return;
        }
        TICKET_REFERENCES.remove(key);
        if (!isLoaded(target)) return;
        forEachRegionChunk((chunkX, chunkZ) -> {
            target.removePluginChunkTicket(chunkX, chunkZ, plugin);
            return 0;
        });
    }

    // ------------------------------------------------------------ threading

    private <T> CompletableFuture<T> onMainThread(Supplier<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Runnable task = () -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (!plugin.isEnabled()) {
            result.completeExceptionally(new IllegalStateException("Plugin is disabled"));
        } else {
            try {
                Bukkit.getScheduler().runTask(plugin, task);
            } catch (RuntimeException exception) {
                result.completeExceptionally(exception);
            }
        }
        return result;
    }

    private void runOnMainThread(Runnable action) {
        if (Bukkit.isPrimaryThread()) {
            action.run();
        } else if (plugin.isEnabled()) {
            try {
                Bukkit.getScheduler().runTask(plugin, action);
            } catch (RuntimeException ignored) {
                // The plugin is shutting down; the server saves and unloads worlds itself.
            }
        }
    }

    private CompletableFuture<Void> runAsync(Runnable action) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    action.run();
                    result.complete(null);
                } catch (Throwable failure) {
                    result.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException exception) {
            result.completeExceptionally(exception);
        }
        return result;
    }

    private static boolean isLoaded(World target) {
        return Bukkit.getWorld(target.getUID()) != null;
    }

    private static Throwable unwrap(Throwable error) {
        return error instanceof CompletionException && error.getCause() != null
            ? error.getCause()
            : error;
    }
}
