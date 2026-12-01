package com.defspacemine.snapshotpvp.tablist;

import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class GlobalTablistManager {

    @FunctionalInterface
    public interface TablistHandler {
        void setTablist(Player viewer);
    }

    public static final Map<String, TablistHandler> tablistHandlerRegistry =
        new HashMap<>();
    public static final String DISCORD_URL =
        "https://discord.gg/bd4YjvkKWX";
    private static final Component DEFAULT_HEADER = Component.text(
        "SnapshotPvp"
    )
        .color(NamedTextColor.GOLD)
        .decorate(TextDecoration.BOLD);
    private static final Component DEFAULT_FOOTER = Component.text()
        .append(Component.text("IP: ", NamedTextColor.GRAY))
        .append(
            Component.text("snapshotpvp.sylant.host", NamedTextColor.WHITE)
        )
        .append(Component.newline())
        .append(Component.text("/discord: ", NamedTextColor.GRAY))
        .append(
            Component.text(DISCORD_URL, NamedTextColor.AQUA).clickEvent(
                ClickEvent.openUrl(DISCORD_URL)
            )
        )
        .build();

    public GlobalTablistManager(JavaPlugin plugin) {
        Bukkit.getScheduler().runTaskTimer(
            plugin,
            () -> {
                for (World world : Bukkit.getWorlds()) {
                    TablistHandler handler = tablistHandlerRegistry.get(
                        world.getName()
                    );
                    for (Player viewer : world.getPlayers()) {
                        if (handler == null) setDefaultTablist(viewer);
                        else handler.setTablist(viewer);
                    }
                }
            },
            0L,
            5L
        );
    }

    public static void registerTablistHandler(
        String worldName,
        TablistHandler handler
    ) {
        tablistHandlerRegistry.put(worldName, handler);
    }

    public static void removeTablistHandler(String worldName) {
        tablistHandlerRegistry.remove(worldName);
    }

    public static void setDefaultTablist(Player viewer) {
        viewer.sendPlayerListHeaderAndFooter(DEFAULT_HEADER, DEFAULT_FOOTER);
    }
}
