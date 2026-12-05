package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;

/** Lab task to play tic-tac-toe against a random-move AI. */
public final class AIResearchTrainingTask implements ContainmentTask {
    private static final int BOARD_MIN_X = 17;
    private static final int BOARD_MIN_Y = 68;
    private static final int BOARD_MIN_Z = -2;
    private static final int BOARD_SIZE = 3;
    private static final int AI_MOVE_DELAY_TICKS = 3 * 20;
    private static final double MAX_FRAME_ANCHOR_DISTANCE_SQUARED = 1.0;
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 15;
    private static final Marker[][] FAILURE_RESET_BOARD_BOTTOM_TO_TOP = {
        { Marker.PLAYER, Marker.AI, Marker.AI },
        { Marker.AI, Marker.PLAYER, Marker.PLAYER },
        { Marker.AI, Marker.PLAYER, Marker.AI },
    };

    private final ItemFrame[][] frames = new ItemFrame[BOARD_SIZE][BOARD_SIZE];
    private final Marker[][] board = new Marker[BOARD_SIZE][BOARD_SIZE];
    private final Map<UUID, Cell> cellsByFrame = new HashMap<>();
    private final Set<Chunk> forcedLoadedChunks = new HashSet<>();
    private World mapWorld;
    private UUID assignedPlayerId;
    private ContainmentTaskContext context;
    private boolean aiTurn;
    private int ticksUntilAiMove;

    @Override
    public String id() {
        return "ai-research-training";
    }

    @Override
    public BlockVector3 coordinates() {
        return BlockVector3.at(18, 69, -1);
    }

    @Override
    public String name() {
        return "AI Research: Training";
    }

    @Override
    public List<String> description() {
        return List.of(
            "AI moves first; you go second.",
            "Right-click a frame. Win or draw."
        );
    }

    @Override
    public boolean canInteract(Entity entity) {
        return entity instanceof ItemFrame &&
            entity.getWorld().equals(mapWorld) &&
            cellsByFrame.containsKey(entity.getUniqueId());
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        this.context = context;
        mapWorld = context.mapWorld();
        assignedPlayerId = player.getUniqueId();
        initializeBoard();
        aiTurn = true;
        ticksUntilAiMove = AI_MOVE_DELAY_TICKS;
        player.sendMessage(
            "Task: AI Research: Training - you play second; win or draw."
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        if (!aiTurn) {
            showOpenCellIndicators(player);
            return;
        }
        if (ticksUntilAiMove > 0) {
            ticksUntilAiMove--;
            return;
        }

        List<Cell> availableCells = availableCells();
        if (availableCells.isEmpty()) {
            context.complete();
            return;
        }

        Cell move = availableCells.get(
            ThreadLocalRandom.current().nextInt(availableCells.size())
        );
        setMarker(move, Marker.AI);
        aiTurn = false;

        if (hasWinner(Marker.AI)) {
            player.sendMessage(
                "The AI won. The task failed and the board was reset."
            );
            context.fail();
        } else if (availableCells().isEmpty()) {
            player.sendMessage("The game is a draw. Task complete.");
            context.complete();
        }
    }

    private void showOpenCellIndicators(Player player) {
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int column = 0; column < BOARD_SIZE; column++) {
                if (board[row][column] != Marker.EMPTY) continue;
                ItemFrame frame = frames[row][column];
                if (frame == null || !frame.isValid()) continue;

                Location particleLocation = frame.getLocation();
                particleLocation.add(
                    frame.getFacing().getDirection().multiply(0.4)
                );
                player.spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    particleLocation,
                    1,
                    0.08,
                    0.08,
                    0.08,
                    0
                );
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBoardFrameInteract(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        Cell cell = cellsByFrame.get(clicked.getUniqueId());
        if (cell == null) return;
        event.setCancelled(true);

        Player player = event.getPlayer();
        if (
            !player.getUniqueId().equals(assignedPlayerId) ||
            aiTurn ||
            board[cell.row][cell.column] != Marker.EMPTY
        ) {
            return;
        }

        setMarker(cell, Marker.PLAYER);
        if (hasWinner(Marker.PLAYER)) {
            player.sendMessage("You won. Task complete.");
            context.complete();
            return;
        }
        if (availableCells().isEmpty()) {
            player.sendMessage("The game is a draw. Task complete.");
            context.complete();
            return;
        }

        aiTurn = true;
        ticksUntilAiMove = AI_MOVE_DELAY_TICKS;
    }

    @Override
    public void onFailed(Player player) {
        resetBoardToFailurePattern();
        assignedPlayerId = null;
        context = null;
        aiTurn = false;
        ticksUntilAiMove = 0;
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        try {
            context.reduceElevatorTimerByPercent(
                ELEVATOR_TIMER_REDUCTION_PERCENT / 100.0
            );
        } finally {
            releaseBoardChunks();
        }
    }

    @Override
    public void onDestroy() {
        releaseBoardChunks();
    }

    private void initializeBoard() {
        loadBoardChunks();
        List<ItemFrame> availableFrames = new ArrayList<>(
            mapWorld.getEntitiesByClass(ItemFrame.class)
        );
        cellsByFrame.clear();

        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int column = 0; column < BOARD_SIZE; column++) {
                Location anchor = new Location(
                    mapWorld,
                    BOARD_MIN_X + 0.5,
                    BOARD_MIN_Y + row + 0.5,
                    BOARD_MIN_Z + column + 0.5
                );
                ItemFrame frame = availableFrames
                    .stream()
                    .min(
                        Comparator.comparingDouble(candidate ->
                            candidate.getLocation().distanceSquared(anchor)
                        )
                    )
                    .orElseThrow(() ->
                        new IllegalStateException(
                            "Missing tic-tac-toe item frame at " +
                                anchor.getBlockX() +
                                ", " +
                                anchor.getBlockY() +
                                ", " +
                                anchor.getBlockZ()
                        )
                    );
                if (
                    frame.getLocation().distanceSquared(anchor) >
                    MAX_FRAME_ANCHOR_DISTANCE_SQUARED
                ) {
                    throw new IllegalStateException(
                        "Could not locate tic-tac-toe item frame at " +
                            anchor.getBlockX() +
                            ", " +
                            anchor.getBlockY() +
                            ", " +
                            anchor.getBlockZ()
                    );
                }

                availableFrames.remove(frame);
                frame.setItem(new ItemStack(Material.AIR));
                frames[row][column] = frame;
                board[row][column] = Marker.EMPTY;
                cellsByFrame.put(
                    frame.getUniqueId(),
                    new Cell(row, column)
                );
            }
        }
    }

    private void resetBoard() {
        try {
            for (int row = 0; row < BOARD_SIZE; row++) {
                for (int column = 0; column < BOARD_SIZE; column++) {
                    ItemFrame frame = frames[row][column];
                    if (frame != null && frame.isValid()) {
                        frame.setItem(new ItemStack(Material.AIR));
                    }
                    frames[row][column] = null;
                    board[row][column] = Marker.EMPTY;
                }
            }
        } finally {
            cellsByFrame.clear();
            releaseBoardChunks();
        }
    }

    private void resetBoardToFailurePattern() {
        try {
            if (!hasAllFrames()) {
                resetBoard();
                initializeBoard();
            }
            for (int row = 0; row < BOARD_SIZE; row++) {
                for (int column = 0; column < BOARD_SIZE; column++) {
                    setMarker(
                        new Cell(row, column),
                        FAILURE_RESET_BOARD_BOTTOM_TO_TOP[row][column]
                    );
                }
            }
        } finally {
            clearBoardReferences();
        }
    }

    private boolean hasAllFrames() {
        for (ItemFrame[] row : frames) {
            for (ItemFrame frame : row) {
                if (frame == null || !frame.isValid()) return false;
            }
        }
        return true;
    }

    private void clearBoardReferences() {
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int column = 0; column < BOARD_SIZE; column++) {
                frames[row][column] = null;
                board[row][column] = Marker.EMPTY;
            }
        }
        cellsByFrame.clear();
        releaseBoardChunks();
    }

    private void loadBoardChunks() {
        for (int x = BOARD_MIN_X - 1; x <= BOARD_MIN_X + 1; x++) {
            for (
                int z = BOARD_MIN_Z - 1;
                z <= BOARD_MIN_Z + BOARD_SIZE;
                z++
            ) {
                Chunk chunk = mapWorld
                    .getBlockAt(x, BOARD_MIN_Y, z)
                    .getChunk();
                if (!chunk.isLoaded() && !chunk.load()) {
                    throw new IllegalStateException(
                        "Could not load tic-tac-toe board chunk"
                    );
                }
                if (!chunk.isForceLoaded()) {
                    chunk.setForceLoaded(true);
                    forcedLoadedChunks.add(chunk);
                }
            }
        }
    }

    private void releaseBoardChunks() {
        for (Chunk chunk : forcedLoadedChunks) {
            chunk.setForceLoaded(false);
        }
        forcedLoadedChunks.clear();
    }

    private List<Cell> availableCells() {
        List<Cell> available = new ArrayList<>();
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int column = 0; column < BOARD_SIZE; column++) {
                if (board[row][column] == Marker.EMPTY) {
                    available.add(new Cell(row, column));
                }
            }
        }
        return available;
    }

    private void setMarker(Cell cell, Marker marker) {
        board[cell.row][cell.column] = marker;
        frames[cell.row][cell.column].setItem(
            new ItemStack(
                marker == Marker.AI
                    ? Material.STRUCTURE_VOID
                    : Material.BARRIER
            )
        );
    }

    private boolean hasWinner(Marker marker) {
        for (int index = 0; index < BOARD_SIZE; index++) {
            if (
                board[index][0] == marker &&
                board[index][1] == marker &&
                board[index][2] == marker
            ) {
                return true;
            }
            if (
                board[0][index] == marker &&
                board[1][index] == marker &&
                board[2][index] == marker
            ) {
                return true;
            }
        }
        return (
            board[0][0] == marker &&
            board[1][1] == marker &&
            board[2][2] == marker
        ) ||
            (
                board[0][2] == marker &&
                board[1][1] == marker &&
                board[2][0] == marker
            );
    }

    private record Cell(int row, int column) {}

    private enum Marker {
        EMPTY,
        AI,
        PLAYER,
    }
}
