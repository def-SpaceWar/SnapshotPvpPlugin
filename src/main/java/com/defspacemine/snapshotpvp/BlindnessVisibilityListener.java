package com.defspacemine.snapshotpvp;

import com.defspacemine.snapshotpvp.lobby.ContainmentLobbyType;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.java.JavaPlugin;

public final class BlindnessVisibilityListener implements Listener {

    private static final double BLINDNESS_VIEW_RADIUS = 5.0;
    private static final double BLINDNESS_VIEW_RADIUS_SQUARED =
        BLINDNESS_VIEW_RADIUS * BLINDNESS_VIEW_RADIUS;

    private final JavaPlugin plugin;
    private final Map<UUID, Set<UUID>> hiddenEntities = new HashMap<>();
    private final Set<UUID> pendingLineOfSightRefreshes = new HashSet<>();

    public BlindnessVisibilityListener(JavaPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(
            plugin,
            () -> updateVisibility(),
            1L,
            1L
        );
    }

    /**
     * Single-entity check, also used by the entity-tracking event, which fires for
     * every entity a player starts tracking. Every branch here must stay cheap:
     * line of sight is a cached set lookup, never a recomputation.
     */
    public static boolean shouldHideEntity(Player viewer, Entity entity) {
        if (viewer.equals(entity)) return false;
        if (
            viewer.hasPotionEffect(PotionEffectType.BLINDNESS) &&
            !entity.isGlowing() &&
            (!viewer.getWorld().equals(entity.getWorld()) ||
                viewer.getLocation().distanceSquared(entity.getLocation()) >
                    BLINDNESS_VIEW_RADIUS_SQUARED)
        ) return true;
        if (
            entity instanceof Player target &&
            ContainmentLobbyType.shouldHideFromLobby(viewer, target)
        ) return true;
        return ContainmentLobbyType.isHiddenByLineOfSight(viewer, entity);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTrack(PlayerTrackEntityEvent event) {
        Player viewer = event.getPlayer();
        Entity entity = event.getEntity();
        if (shouldHideEntity(viewer, entity)) {
            event.setCancelled(true);
            viewer.hideEntity(plugin, entity);
            hiddenEntities
                .computeIfAbsent(viewer.getUniqueId(), unused -> new HashSet<>())
                .add(entity.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        World world = event.getEntity().getWorld();
        if (
            world.getPlayers().stream().noneMatch(
                ContainmentLobbyType::usesLineOfSightVisibility
            )
        ) return;

        UUID worldId = world.getUID();
        if (!pendingLineOfSightRefreshes.add(worldId)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            pendingLineOfSightRefreshes.remove(worldId);
            ContainmentLobbyType.refreshLineOfSight(world);
            for (Player viewer : world.getPlayers()) {
                if (ContainmentLobbyType.usesLineOfSightVisibility(viewer)) {
                    updateVisibility(viewer);
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (
            !(event.getEntity() instanceof Player player) ||
            event.getModifiedType() != PotionEffectType.BLINDNESS
        ) return;

        Bukkit.getScheduler().runTask(plugin, () -> updateVisibility(player));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        hiddenEntities.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onEntityRemoveFromWorld(EntityRemoveFromWorldEvent event) {
        UUID entityId = event.getEntity().getUniqueId();
        Iterator<Map.Entry<UUID, Set<UUID>>> iterator = hiddenEntities
            .entrySet()
            .iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Set<UUID>> entry = iterator.next();
            if (entry.getValue().remove(entityId)) {
                Player viewer = Bukkit.getPlayer(entry.getKey());
                if (viewer != null) {
                    viewer.showEntity(plugin, event.getEntity());
                }
            }
            if (entry.getValue().isEmpty()) iterator.remove();
        }
    }

    public void clearHiddenEntities() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            showAllHiddenEntities(viewer);
        }
        hiddenEntities.clear();
    }

    private void updateVisibility() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            updateVisibility(viewer);
        }
    }

    private void updateVisibility(Player viewer) {
        boolean blind = viewer.hasPotionEffect(PotionEffectType.BLINDNESS);
        Predicate<Entity> lineOfSightHidden =
            ContainmentLobbyType.lineOfSightHiddenFilter(viewer);
        if (!blind && lineOfSightHidden == null) {
            showAllHiddenEntities(viewer);
            return;
        }

        Set<UUID> hidden = hiddenEntities.computeIfAbsent(
            viewer.getUniqueId(),
            unused -> new HashSet<>()
        );
        Location viewerLocation = viewer.getLocation();

        for (Entity entity : viewer.getWorld().getEntities()) {
            if (entity.equals(viewer)) continue;

            UUID entityId = entity.getUniqueId();
            boolean hide =
                (blind &&
                    !entity.isGlowing() &&
                    viewerLocation.distanceSquared(entity.getLocation()) >
                        BLINDNESS_VIEW_RADIUS_SQUARED) ||
                (entity instanceof Player target &&
                    ContainmentLobbyType.shouldHideFromLobby(viewer, target)) ||
                (lineOfSightHidden != null && lineOfSightHidden.test(entity));
            if (hide) {
                if (hidden.add(entityId)) viewer.hideEntity(plugin, entity);
            } else if (hidden.remove(entityId)) {
                viewer.showEntity(plugin, entity);
            }
        }

        removeUnavailableEntities(viewer, hidden);
        if (hidden.isEmpty()) hiddenEntities.remove(viewer.getUniqueId());
    }

    private void removeUnavailableEntities(Player viewer, Set<UUID> hidden) {
        Iterator<UUID> iterator = hidden.iterator();
        while (iterator.hasNext()) {
            Entity entity = Bukkit.getEntity(iterator.next());
            if (entity == null || !entity.isValid()) {
                iterator.remove();
            } else if (!viewer.getWorld().equals(entity.getWorld())) {
                showEntityUnlessHiddenByLobby(viewer, entity);
                iterator.remove();
            }
        }
    }

    private void showAllHiddenEntities(Player viewer) {
        Set<UUID> hidden = hiddenEntities.remove(viewer.getUniqueId());
        if (hidden == null) return;

        for (UUID entityId : hidden) {
            Entity entity = Bukkit.getEntity(entityId);
            if (entity != null && entity.isValid()) {
                showEntityUnlessHiddenByLobby(viewer, entity);
            }
        }
    }

    private void showEntityUnlessHiddenByLobby(Player viewer, Entity entity) {
        if (shouldHideEntity(viewer, entity)) {
            viewer.hideEntity(plugin, entity);
        } else {
            viewer.showEntity(plugin, entity);
        }
    }
}
