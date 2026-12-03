package com.defspacemine.snapshotpvp.lobby;

import java.util.List;
import org.bukkit.World;
import org.bukkit.entity.Player;

public abstract class LobbyType {

    public abstract String getPrefix();

    public abstract LobbyInstance make(World world);

    public abstract class LobbyInstance {

        public abstract World getWorld();

        public abstract List<Player> getPlayers();

        public abstract void onTick();

        public abstract void onDestroy();

        public void onManagerShutdown() {}

        public void onLobbyJoin(Player player) {
            player.getInventory().clear();
            for (String tag : player.getScoreboardTags()) {
                player.removeScoreboardTag(tag);
            }
        }

        public void onLeaveLobby(Player player) {
            player.getInventory().clear();
            for (String tag : player.getScoreboardTags()) {
                player.removeScoreboardTag(tag);
            }
        }
    }
}
