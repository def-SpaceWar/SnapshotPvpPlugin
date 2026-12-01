package com.defspacemine.snapshotpvp.containment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.inventory.ItemStack;

public record ContainmentKit(
    String id,
    String name,
    String description,
    String sourceWorldName,
    int x,
    int y,
    int z
) {

    public Map<Integer, ItemStack> getItems() {
        ShulkerBox shulker = getShulker();
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        ItemStack[] contents = shulker.getInventory().getContents();
        for (int slot = 0; slot < contents.length - 1; slot++) {
            ItemStack item = contents[slot];
            if (item != null && !item.getType().isAir()) {
                items.put(slot, item.clone());
            }
        }
        return items;
    }

    public ItemStack getIcon() {
        ShulkerBox shulker = getShulker();
        ItemStack[] contents = shulker.getInventory().getContents();
        ItemStack icon = contents[contents.length - 1];
        if (icon != null && !icon.getType().isAir()) return icon.clone();
        return new ItemStack(Material.SHULKER_BOX);
    }

    private ShulkerBox getShulker() {
        World sourceWorld = getSourceWorld();
        BlockState state = sourceWorld.getBlockAt(x, y, z).getState();
        if (state instanceof ShulkerBox shulker) return shulker;
        throw new IllegalStateException(
            "Containment kit " +
                id +
                " expected a shulker box at " +
                sourceWorldName +
                " (" +
                x +
                ", " +
                y +
                ", " +
                z +
                ")"
        );
    }

    private World getSourceWorld() {
        World world = Bukkit.getWorld(sourceWorldName);
        if (world != null) return world;

        Path worldPath = Bukkit
            .getWorldContainer()
            .toPath()
            .resolve(sourceWorldName);
        if (!Files.isDirectory(worldPath)) {
            throw new IllegalStateException(
                "Containment kit source world does not exist: " +
                    sourceWorldName
            );
        }
        World loadedWorld = Bukkit.createWorld(
            new WorldCreator(sourceWorldName)
        );
        if (loadedWorld == null) {
            throw new IllegalStateException(
                "Could not load Containment kit source world: " +
                    sourceWorldName
            );
        }
        return loadedWorld;
    }
}
