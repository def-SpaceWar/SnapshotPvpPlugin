package com.defspacemine.snapshotpvp.containment;

import org.bukkit.ChatColor;
import org.bukkit.Material;

public enum ContainmentRole {
    SCIENTIST(
        "Scientist",
        ContainmentAlignment.SCIENTIST,
        Material.PAPER,
        false,
        ChatColor.GREEN
    ),
    MEDICAL_SCIENTIST(
        "Medic",
        ContainmentAlignment.SCIENTIST,
        Material.GHAST_TEAR,
        true,
        ChatColor.LIGHT_PURPLE
    ),
    GOVERNOR(
        "Governor",
        ContainmentAlignment.SCIENTIST,
        Material.GOLD_INGOT,
        true,
        ChatColor.GOLD
    ),
    HEAD_SCIENTIST(
        "Head Scientist",
        ContainmentAlignment.SCIENTIST,
        Material.NETHER_STAR,
        true,
        ChatColor.AQUA
    ),
    DOPPELGANGER(
        "Doppelganger",
        ContainmentAlignment.INFECTED,
        Material.ENDER_EYE,
        true,
        ChatColor.RED
    ),
    SUSPICIOUS_STEW(
        "Suspicious Stew",
        ContainmentAlignment.INFECTED,
        Material.SUSPICIOUS_STEW,
        true,
        ChatColor.DARK_GREEN
    ),
    SOCIOPATH(
        "Sociopath",
        ContainmentAlignment.THIRD_PARTY,
        Material.SKELETON_SKULL,
        true,
        ChatColor.DARK_PURPLE
    ),
    PSYCOPATH(
        "Psycopath",
        ContainmentAlignment.THIRD_PARTY,
        Material.WITHER_SKELETON_SKULL,
        true,
        ChatColor.DARK_RED
    );

    private final String displayName;
    private final ContainmentAlignment alignment;
    private final Material icon;
    private final boolean unique;
    private final ChatColor chatColor;

    ContainmentRole(
        String displayName,
        ContainmentAlignment alignment,
        Material icon,
        boolean unique,
        ChatColor chatColor
    ) {
        this.displayName = displayName;
        this.alignment = alignment;
        this.icon = icon;
        this.unique = unique;
        this.chatColor = chatColor;
    }

    public String displayName() {
        return displayName;
    }

    public ContainmentAlignment alignment() {
        return alignment;
    }

    public Material icon() {
        return icon;
    }

    public boolean unique() {
        return unique;
    }

    public ChatColor chatColor() {
        return chatColor;
    }
}
