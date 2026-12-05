package com.defspacemine.snapshotpvp.containment;

import com.sk89q.worldedit.math.BlockVector3;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Lab task to synchronize the passive animals in three experiment chambers. */
public final class PassiveExperimentTask implements ContainmentTask {
    private static final BlockVector3 TASK_COORDINATES = BlockVector3.at(
        70,
        62,
        -30
    );
    private static final List<BlockVector3> BUTTONS = List.of(
        BlockVector3.at(71, 63, -28),
        BlockVector3.at(70, 63, -28),
        BlockVector3.at(69, 63, -28)
    );
    private static final List<BlockVector3> CHAMBERS = List.of(
        BlockVector3.at(78, 64, -37),
        BlockVector3.at(78, 64, -33),
        BlockVector3.at(78, 64, -29)
    );
    private static final List<EntityType> ANIMAL_TYPES = List.of(
        EntityType.COW,
        EntityType.PIG,
        EntityType.SHEEP,
        EntityType.ARMADILLO,
        EntityType.CHICKEN
    );
    private static final int ELEVATOR_TIMER_REDUCTION_PERCENT = 15;

    private final Entity[] chamberAnimals = new Entity[CHAMBERS.size()];
    private final EntityType[] chamberAnimalTypes = new EntityType[
        CHAMBERS.size()
    ];
    private World mapWorld;
    private Player assignedPlayer;
    private ContainmentTaskContext context;

    @Override
    public String id() {
        return "passive-experiment";
    }

    @Override
    public BlockVector3 coordinates() {
        return TASK_COORDINATES;
    }

    @Override
    public String name() {
        return "Passive Experiment";
    }

    @Override
    public List<String> description() {
        return List.of(
            "Press the three buttons to cycle chamber animals.",
            "Make all three animals the same."
        );
    }

    @Override
    public boolean canInteract(Block block) {
        return block.getWorld().equals(mapWorld) &&
            block.getType().name().endsWith("_BUTTON") &&
            buttonIndex(block) >= 0;
    }

    @Override
    public void onAssigned(Player player, ContainmentTaskContext context) {
        this.context = context;
        this.mapWorld = context.mapWorld();
        assignedPlayer = player;
        clearChamberEntities();

        for (int chamber = 0; chamber < CHAMBERS.size(); chamber++) {
            EntityType animalType = randomAnimalType();
            if (
                chamber == CHAMBERS.size() - 1 &&
                chamberAnimalTypes[0] == chamberAnimalTypes[1] &&
                animalType == chamberAnimalTypes[0]
            ) {
                while (animalType == chamberAnimalTypes[0]) {
                    animalType = randomAnimalType();
                }
            }
            spawnAnimal(chamber, animalType);
        }

        player.sendMessage(
            "Task: Passive Experiment - make all three chamber animals the same using the buttons."
        );
    }

    @Override
    public void onTick(Player player, ContainmentTaskContext context) {
        for (BlockVector3 button : BUTTONS) {
            player.spawnParticle(
                Particle.HAPPY_VILLAGER,
                new Location(
                    mapWorld,
                    button.x() + 0.5,
                    button.y() + 0.5,
                    button.z() + 0.5
                ),
                1,
                0.15,
                0.15,
                0.15,
                0
            );
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onButtonInteract(PlayerInteractEvent event) {
        if (
            !event.getPlayer().equals(assignedPlayer) ||
            event.getHand() != EquipmentSlot.HAND ||
            event.getAction() != Action.RIGHT_CLICK_BLOCK
        ) {
            return;
        }

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null || !canInteract(clickedBlock)) return;

        int chamber = buttonIndex(clickedBlock);
        spawnAnimal(chamber, randomAnimalType());
        if (
            chamberAnimalTypes[0] == chamberAnimalTypes[1] &&
            chamberAnimalTypes[1] == chamberAnimalTypes[2]
        ) {
            context.complete();
        }
    }

    @Override
    public void onFailed(Player player) {
        clearChamberEntities();
        assignedPlayer = null;
        context = null;
    }

    @Override
    public void onComplete(
        Player player,
        ContainmentTaskContext context
    ) {
        context.reduceElevatorTimerByPercent(
            ELEVATOR_TIMER_REDUCTION_PERCENT / 100.0
        );
        assignedPlayer = null;
        this.context = null;
    }

    private int buttonIndex(Block block) {
        for (int index = 0; index < BUTTONS.size(); index++) {
            BlockVector3 button = BUTTONS.get(index);
            if (
                block.getX() == button.x() &&
                block.getY() == button.y() &&
                block.getZ() == button.z()
            ) {
                return index;
            }
        }
        return -1;
    }

    private EntityType randomAnimalType() {
        return ANIMAL_TYPES.get(
            ThreadLocalRandom.current().nextInt(ANIMAL_TYPES.size())
        );
    }

    private void spawnAnimal(int chamber, EntityType type) {
        Entity previousAnimal = chamberAnimals[chamber];
        if (previousAnimal != null && previousAnimal.isValid()) {
            previousAnimal.remove();
        }

        BlockVector3 coordinates = CHAMBERS.get(chamber);
        Entity entity = mapWorld.spawnEntity(
            new Location(
                mapWorld,
                coordinates.x() + 0.5,
                coordinates.y(),
                coordinates.z() + 0.5
            ),
            type
        );
        if (!(entity instanceof Mob mob)) {
            entity.remove();
            throw new IllegalStateException(
                "Could not spawn passive experiment animal " + type
            );
        }

        mob.setAI(false);
        mob.setInvulnerable(true);
        mob.setPersistent(true);
        chamberAnimals[chamber] = mob;
        chamberAnimalTypes[chamber] = type;
    }

    private void clearChamberEntities() {
        if (mapWorld == null) return;

        for (Entity entity : mapWorld.getEntities()) {
            if (
                !(entity instanceof Player) &&
                CHAMBERS.stream().anyMatch(chamber ->
                    isInsideChamber(entity, chamber)
                )
            ) {
                entity.remove();
            }
        }

        for (int chamber = 0; chamber < chamberAnimals.length; chamber++) {
            chamberAnimals[chamber] = null;
            chamberAnimalTypes[chamber] = null;
        }
    }

    private boolean isInsideChamber(Entity entity, BlockVector3 chamber) {
        Location location = entity.getLocation();
        return Math.abs(location.getX() - (chamber.x() + 0.5)) <= 1.5 &&
            location.getY() >= chamber.y() - 0.5 &&
            location.getY() <= chamber.y() + 4 &&
            Math.abs(location.getZ() - (chamber.z() + 0.5)) <= 1.5;
    }
}
