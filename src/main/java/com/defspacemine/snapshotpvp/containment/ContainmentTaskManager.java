package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.Plugin;

public final class ContainmentTaskManager {
    public static final int MIN_ASSIGNMENT_INTERVAL_TICKS = 30 * 20;
    public static final int MAX_ASSIGNMENT_INTERVAL_TICKS = 60 * 20;

    private final Plugin plugin;
    private final World mapWorld;
    private final IntSupplier assignmentIntervalTicks;
    private final DoubleConsumer elevatorTimerReduction;
    private final DoubleConsumer elevatorTimerIncrease;
    private final Map<ContainmentTaskPool, List<TaskEntry>> availableTasks =
        new LinkedHashMap<>();
    private final Map<ContainmentAlignment, Integer> ticksUntilAssignments =
        new EnumMap<>(ContainmentAlignment.class);
    private final Map<UUID, ActiveAssignment> assignments = new LinkedHashMap<>();
    private final Set<ContainmentTask> managedTasks = Collections.newSetFromMap(
        new IdentityHashMap<>()
    );

    private boolean started;
    private boolean destroyed;
    private List<Player> currentEligiblePlayers = List.of();
    private Map<UUID, ContainmentRole> currentRoles = Map.of();

    public ContainmentTaskManager(
        Plugin plugin,
        World mapWorld,
        ContainmentMapBounds bounds,
        Map<ContainmentTaskPool, List<Supplier<? extends ContainmentTask>>> taskPools
    ) {
        this(
            plugin,
            mapWorld,
            bounds,
            taskPools,
            () ->
                ThreadLocalRandom.current().nextInt(
                    MIN_ASSIGNMENT_INTERVAL_TICKS,
                    MAX_ASSIGNMENT_INTERVAL_TICKS + 1
                ),
            ignored -> {}
        );
    }

    public ContainmentTaskManager(
        Plugin plugin,
        World mapWorld,
        ContainmentMapBounds bounds,
        Map<ContainmentTaskPool, List<Supplier<? extends ContainmentTask>>> taskPools,
        IntSupplier assignmentIntervalTicks
    ) {
        this(
            plugin,
            mapWorld,
            bounds,
            taskPools,
            assignmentIntervalTicks,
            ignored -> {}
        );
    }

    public ContainmentTaskManager(
        Plugin plugin,
        World mapWorld,
        ContainmentMapBounds bounds,
        Map<ContainmentTaskPool, List<Supplier<? extends ContainmentTask>>> taskPools,
        IntSupplier assignmentIntervalTicks,
        DoubleConsumer elevatorTimerReduction
    ) {
        this(
            plugin,
            mapWorld,
            bounds,
            taskPools,
            assignmentIntervalTicks,
            elevatorTimerReduction,
            ignored -> {}
        );
    }

    public ContainmentTaskManager(
        Plugin plugin,
        World mapWorld,
        ContainmentMapBounds bounds,
        Map<ContainmentTaskPool, List<Supplier<? extends ContainmentTask>>> taskPools,
        IntSupplier assignmentIntervalTicks,
        DoubleConsumer elevatorTimerReduction,
        DoubleConsumer elevatorTimerIncrease
    ) {
        this.plugin = Objects.requireNonNull(plugin);
        this.mapWorld = Objects.requireNonNull(mapWorld);
        this.assignmentIntervalTicks = Objects.requireNonNull(
            assignmentIntervalTicks
        );
        this.elevatorTimerReduction = Objects.requireNonNull(
            elevatorTimerReduction
        );
        this.elevatorTimerIncrease = Objects.requireNonNull(
            elevatorTimerIncrease
        );
        Objects.requireNonNull(bounds);
        Objects.requireNonNull(taskPools);

        Set<String> taskIds = new HashSet<>();
        for (var poolDefinition : taskPools.entrySet()) {
            ContainmentTaskPool pool = Objects.requireNonNull(
                poolDefinition.getKey()
            );
            List<TaskEntry> tasks = new ArrayList<>();
            for (var taskFactory : poolDefinition.getValue()) {
                ContainmentTask task = Objects.requireNonNull(
                    Objects.requireNonNull(taskFactory).get(),
                    "Containment task factory returned null"
                );
                if (!managedTasks.add(task)) {
                    throw new IllegalArgumentException(
                        "A containment task instance cannot appear in multiple pools"
                    );
                }
                String taskId = Objects.requireNonNull(
                    task.id(),
                    "Containment task ID cannot be null"
                ).trim();
                if (
                    taskId.isEmpty() ||
                    !taskIds.add(taskId.toLowerCase(Locale.ROOT))
                ) {
                    throw new IllegalArgumentException(
                        "Containment task IDs must be non-empty and unique: " +
                            taskId
                    );
                }
                BlockVector3 coordinates = Objects.requireNonNull(
                    task.coordinates(),
                    "Containment task coordinates cannot be null"
                );
                if (!bounds.contains(coordinates)) {
                    throw new IllegalArgumentException(
                        "Containment task coordinates are outside map bounds: " +
                            coordinates
                    );
                }
                tasks.add(new TaskEntry(pool, task));
            }
            availableTasks.put(pool, tasks);
        }
    }

    public void start() {
        if (destroyed || started) return;
        started = true;
        for (ContainmentAlignment alignment : ContainmentAlignment.values()) {
            if (hasAvailableTasks(alignment)) {
                scheduleNextAssignment(alignment);
            } else {
                ticksUntilAssignments.put(alignment, -1);
            }
        }
    }

    public void tick(
        Collection<Player> eligiblePlayers,
        Map<UUID, ContainmentRole> roles
    ) {
        if (!started || destroyed) return;
        // Read-only views for task contexts; no need to copy them every tick.
        currentEligiblePlayers = eligiblePlayers instanceof List<Player> list
            ? list
            : List.copyOf(eligiblePlayers);
        currentRoles = roles;
        if (!assignments.isEmpty()) {
            for (ActiveAssignment assignment : List.copyOf(assignments.values())) {
                if (assignment.active) {
                    assignment.entry.task.onTick(
                        assignment.player,
                        assignment.context
                    );
                }
            }
        }
        for (ContainmentAlignment alignment : ContainmentAlignment.values()) {
            tickAssignmentTimer(alignment, eligiblePlayers, roles);
        }
    }

    public Optional<BlockVector3> coordinatesFor(UUID playerId) {
        ActiveAssignment assignment = assignments.get(playerId);
        return assignment == null
            ? Optional.empty()
            : Optional.of(assignment.entry.task.coordinates());
    }

    public Optional<TaskInfo> taskInfoFor(UUID playerId) {
        ActiveAssignment assignment = assignments.get(playerId);
        if (assignment == null || !assignment.active) return Optional.empty();
        return Optional.of(
            new TaskInfo(
                assignment.entry.task.name(),
                assignment.entry.task.description()
            )
        );
    }

    public List<String> availableTaskIds() {
        return availableTasks
            .values()
            .stream()
            .flatMap(Collection::stream)
            .map(entry -> entry.task.id())
            .toList();
    }

    public boolean canInteract(Player player, Block block) {
        ActiveAssignment assignment = assignments.get(player.getUniqueId());
        return assignment != null &&
            assignment.active &&
            assignment.entry.task.canInteract(block);
    }

    public boolean canInteract(Player player, Entity entity) {
        ActiveAssignment assignment = assignments.get(player.getUniqueId());
        return assignment != null &&
            assignment.active &&
            assignment.entry.task.canInteract(entity);
    }

    public ForceAssignmentResult forceAssign(
        Player player,
        String taskId
    ) {
        if (destroyed || !started) return ForceAssignmentResult.NOT_RUNNING;
        if (!player.getWorld().equals(mapWorld)) {
            return ForceAssignmentResult.PLAYER_NOT_IN_MAP;
        }
        if (assignments.containsKey(player.getUniqueId())) {
            return ForceAssignmentResult.PLAYER_ALREADY_HAS_TASK;
        }

        TaskEntry entry = availableTasks
            .values()
            .stream()
            .flatMap(Collection::stream)
            .filter(candidate ->
                candidate.task.id().equalsIgnoreCase(taskId.trim())
            )
            .findFirst()
            .orElse(null);
        if (entry == null) return ForceAssignmentResult.TASK_UNAVAILABLE;

        assignTask(player, entry);
        return ForceAssignmentResult.ASSIGNED;
    }

    public void fail(UUID playerId) {
        ActiveAssignment assignment = assignments.get(playerId);
        if (assignment != null) fail(assignment);
    }

    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        assignments.values().forEach(assignment -> {
            assignment.active = false;
            assignment.taskBossBar.removeAll();
        });
        assignments.clear();
        ticksUntilAssignments.clear();
        currentEligiblePlayers = List.of();
        currentRoles = Map.of();
        for (ContainmentTask task : List.copyOf(managedTasks)) {
            try {
                task.onDestroy();
            } catch (RuntimeException exception) {
                plugin
                    .getLogger()
                    .log(
                        Level.SEVERE,
                        "Could not destroy containment task " +
                            task.getClass().getName(),
                        exception
                    );
            } finally {
                HandlerList.unregisterAll(task);
            }
        }
        availableTasks.clear();
        managedTasks.clear();
    }

    private void tickAssignmentTimer(
        ContainmentAlignment alignment,
        Collection<Player> eligiblePlayers,
        Map<UUID, ContainmentRole> roles
    ) {
        // Runs every tick: an allocation-free check, with the full candidate
        // list only built on the tick a task is actually handed out.
        if (!hasCandidate(alignment, eligiblePlayers, roles)) {
            ticksUntilAssignments.put(alignment, -1);
            return;
        }

        int ticksUntilAssignment = ticksUntilAssignments.getOrDefault(
            alignment,
            -1
        );
        if (ticksUntilAssignment < 0) {
            scheduleNextAssignment(alignment);
            return;
        }
        if (ticksUntilAssignment > 0) {
            ticksUntilAssignments.put(alignment, ticksUntilAssignment - 1);
            return;
        }

        assignOneTask(candidatesFor(alignment, eligiblePlayers, roles));
        if (!hasCandidate(alignment, eligiblePlayers, roles)) {
            ticksUntilAssignments.put(alignment, -1);
        } else {
            scheduleNextAssignment(alignment);
        }
    }

    private boolean hasCandidate(
        ContainmentAlignment alignment,
        Collection<Player> eligiblePlayers,
        Map<UUID, ContainmentRole> roles
    ) {
        for (Player player : eligiblePlayers) {
            UUID playerId = player.getUniqueId();
            ContainmentRole role = roles.get(playerId);
            if (
                role != null &&
                !assignments.containsKey(playerId) &&
                player.getWorld().equals(mapWorld) &&
                hasTasksFor(alignment, role)
            ) {
                return true;
            }
        }
        return false;
    }

    private boolean hasTasksFor(
        ContainmentAlignment alignment,
        ContainmentRole role
    ) {
        for (var entry : availableTasks.entrySet()) {
            if (
                !entry.getValue().isEmpty() &&
                alignmentOf(entry.getKey()) == alignment &&
                entry.getKey().accepts(role)
            ) {
                return true;
            }
        }
        return false;
    }

    private List<Candidate> candidatesFor(
        ContainmentAlignment alignment,
        Collection<Player> eligiblePlayers,
        Map<UUID, ContainmentRole> roles
    ) {
        List<Candidate> candidates = new ArrayList<>();
        for (Player player : eligiblePlayers) {
            UUID playerId = player.getUniqueId();
            ContainmentRole role = roles.get(playerId);
            if (
                role == null ||
                assignments.containsKey(playerId) ||
                !player.getWorld().equals(mapWorld)
            ) {
                continue;
            }

            List<TaskEntry> roleTasks = availableTasks
                .entrySet()
                .stream()
                .filter(entry ->
                    alignmentOf(entry.getKey()) == alignment &&
                    entry.getKey().accepts(role)
                )
                .flatMap(entry -> entry.getValue().stream())
                .toList();
            if (!roleTasks.isEmpty()) {
                candidates.add(new Candidate(player, roleTasks));
            }
        }
        return candidates;
    }

    private void assignOneTask(List<Candidate> candidates) {
        if (candidates.isEmpty()) return;

        Candidate candidate = candidates.get(
            ThreadLocalRandom.current().nextInt(candidates.size())
        );
        TaskEntry entry = candidate.availableTasks.get(
            ThreadLocalRandom.current().nextInt(
                candidate.availableTasks.size()
            )
        );
        assignTask(candidate.player, entry);
    }

    private void assignTask(Player player, TaskEntry entry) {
        availableTasks.get(entry.pool).remove(entry);

        ActiveAssignment assignment = new ActiveAssignment(
            player,
            entry
        );
        assignments.put(player.getUniqueId(), assignment);
        Bukkit.getPluginManager().registerEvents(entry.task, plugin);
        try {
            entry.task.onAssigned(player, assignment.context);
            player.playSound(
                player.getLocation(),
                Sound.BLOCK_NOTE_BLOCK_PLING,
                0.5f,
                1.4f
            );
        } catch (RuntimeException | Error failure) {
            assignments.remove(player.getUniqueId(), assignment);
            assignment.taskBossBar.removeAll();
            HandlerList.unregisterAll(entry.task);
            managedTasks.remove(entry.task);
            try {
                entry.task.onFailed(player);
            } catch (RuntimeException | Error resetFailure) {
                failure.addSuppressed(resetFailure);
            }
            try {
                entry.task.onDestroy();
            } catch (RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    private void fail(ActiveAssignment assignment) {
        if (!assignment.active) return;
        assignment.active = false;
        assignments.remove(
            assignment.player.getUniqueId(),
            assignment
        );
        boolean resetSuccessfully = false;
        try {
            assignment.entry.task.onFailed(assignment.player);
            resetSuccessfully = true;
        } finally {
            assignment.taskBossBar.removeAll();
            HandlerList.unregisterAll(assignment.entry.task);
            if (resetSuccessfully) {
                availableTasks
                    .get(assignment.entry.pool)
                    .add(assignment.entry);
                scheduleNextAssignment(alignmentOf(assignment.entry.pool));
            }
        }
    }

    private void complete(ActiveAssignment assignment) {
        if (!assignment.active) return;
        assignment.active = false;
        assignments.remove(
            assignment.player.getUniqueId(),
            assignment
        );
        try {
            assignment.entry.task.onComplete(
                assignment.player,
                assignment.context
            );
            playCompletionSound(assignment.entry.pool);
        } finally {
            assignment.taskBossBar.removeAll();
            HandlerList.unregisterAll(assignment.entry.task);
            managedTasks.remove(assignment.entry.task);
            ContainmentAlignment alignment = alignmentOf(
                assignment.entry.pool
            );
            if (hasAvailableTasks(alignment)) {
                scheduleNextAssignment(alignment);
            } else {
                ticksUntilAssignments.put(alignment, -1);
            }
        }
    }

    private boolean hasAvailableTasks(ContainmentAlignment alignment) {
        return availableTasks
            .entrySet()
            .stream()
            .anyMatch(entry ->
                alignmentOf(entry.getKey()) == alignment &&
                !entry.getValue().isEmpty()
        );
    }

    private void playCompletionSound(ContainmentTaskPool pool) {
        ContainmentAlignment alignment = alignmentOf(pool);
        Sound sound = alignment == ContainmentAlignment.INFECTED
            ? Sound.ENTITY_WARDEN_HEARTBEAT
            : Sound.UI_TOAST_CHALLENGE_COMPLETE;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
        }
    }

    private ContainmentAlignment alignmentOf(ContainmentTaskPool pool) {
        return pool.alignment() == null
            ? pool.role().alignment()
            : pool.alignment();
    }

    private BarColor bossBarColor(ContainmentTaskPool pool) {
        return switch (alignmentOf(pool)) {
            case SCIENTIST -> BarColor.GREEN;
            case INFECTED -> BarColor.RED;
            case THIRD_PARTY -> BarColor.PURPLE;
        };
    }

    private void scheduleNextAssignment(ContainmentAlignment alignment) {
        int intervalTicks = assignmentIntervalTicks.getAsInt();
        if (intervalTicks <= 0) {
            throw new IllegalArgumentException(
                "Containment task assignment interval must be positive"
            );
        }
        ticksUntilAssignments.put(alignment, intervalTicks);
    }

    private final class ActiveAssignment {
        private final Player player;
        private final TaskEntry entry;
        private final BossBar taskBossBar;
        private final ContainmentTaskContext context = new ContainmentTaskContext() {
            @Override
            public Player player() {
                return player;
            }

            @Override
            public World mapWorld() {
                return mapWorld;
            }

            @Override
            public Collection<Player> playersWithAlignment(
                ContainmentAlignment alignment
            ) {
                return currentEligiblePlayers
                    .stream()
                    .filter(candidate -> {
                        ContainmentRole role = currentRoles.get(
                            candidate.getUniqueId()
                        );
                        return role != null &&
                            role.alignment() == alignment;
                    })
                    .toList();
            }

            @Override
            public void fail() {
                ContainmentTaskManager.this.fail(ActiveAssignment.this);
            }

            @Override
            public void complete() {
                ContainmentTaskManager.this.complete(ActiveAssignment.this);
            }

            @Override
            public void reduceElevatorTimerByPercent(double percentage) {
                validateElevatorTimerPercentage(percentage);
                elevatorTimerReduction.accept(percentage);
            }

            @Override
            public void increaseElevatorTimerByPercent(double percentage) {
                validateElevatorTimerPercentage(percentage);
                elevatorTimerIncrease.accept(percentage);
            }
        };
        private boolean active = true;

        private ActiveAssignment(Player player, TaskEntry entry) {
            this.player = player;
            this.entry = entry;
            taskBossBar = Bukkit.createBossBar(
                entry.task.name(),
                bossBarColor(entry.pool),
                BarStyle.SOLID
            );
            taskBossBar.addPlayer(player);
        }
    }

    private void validateElevatorTimerPercentage(double percentage) {
        if (
            !Double.isFinite(percentage) ||
            percentage < 0 ||
            percentage > 1
        ) {
            throw new IllegalArgumentException(
                "Elevator timer percentage must be between 0 and 1"
            );
        }
    }

    private record TaskEntry(ContainmentTaskPool pool, ContainmentTask task) {}

    private record Candidate(Player player, List<TaskEntry> availableTasks) {}

    public enum ForceAssignmentResult {
        ASSIGNED,
        NOT_RUNNING,
        PLAYER_NOT_IN_MAP,
        PLAYER_ALREADY_HAS_TASK,
        TASK_UNAVAILABLE,
    }

    public record TaskInfo(String name, List<String> description) {
        public TaskInfo {
            Objects.requireNonNull(name);
            description = List.copyOf(description);
        }
    }
}
