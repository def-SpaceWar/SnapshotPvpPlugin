package com.defspacemine.snapshotpvp.containment;

import org.bukkit.Material;

public enum ContainmentRole {
    SCIENTIST("Scientist", ContainmentAlignment.SCIENTIST, Material.PAPER, false),
    MEDICAL_SCIENTIST(
        "Medical Scientist",
        ContainmentAlignment.SCIENTIST,
        Material.GHAST_TEAR,
        true
    ),
    GOVERNOR(
        "Governor",
        ContainmentAlignment.SCIENTIST,
        Material.GOLD_INGOT,
        true
    ),
    HEAD_SCIENTIST(
        "Head Scientist",
        ContainmentAlignment.SCIENTIST,
        Material.NETHER_STAR,
        true
    ),
    DOPPELGANGER(
        "Doppelganger",
        ContainmentAlignment.INFECTED,
        Material.ENDER_EYE,
        true
    ),
    SUSPICIOUS_STEW(
        "Suspicious Stew",
        ContainmentAlignment.INFECTED,
        Material.SUSPICIOUS_STEW,
        true
    ),
    SOCIOPATH(
        "Sociopath",
        ContainmentAlignment.THIRD_PARTY,
        Material.SKELETON_SKULL,
        true
    );

    private final String displayName;
    private final ContainmentAlignment alignment;
    private final Material icon;
    private final boolean unique;

    ContainmentRole(
        String displayName,
        ContainmentAlignment alignment,
        Material icon,
        boolean unique
    ) {
        this.displayName = displayName;
        this.alignment = alignment;
        this.icon = icon;
        this.unique = unique;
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
}
