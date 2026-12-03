package com.defspacemine.snapshotpvp.containment;

import org.bukkit.ChatColor;

public enum ContainmentAlignment {
    SCIENTIST("Scientist", ChatColor.GREEN),
    INFECTED("Infected", ChatColor.RED),
    THIRD_PARTY("Third Party", ChatColor.DARK_PURPLE);

    private final String displayName;
    private final ChatColor chatColor;

    ContainmentAlignment(String displayName, ChatColor chatColor) {
        this.displayName = displayName;
        this.chatColor = chatColor;
    }

    public String displayName() {
        return displayName;
    }

    public ChatColor chatColor() {
        return chatColor;
    }
}
