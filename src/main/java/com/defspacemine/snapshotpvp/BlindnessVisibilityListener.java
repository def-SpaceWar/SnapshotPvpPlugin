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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.java.JavaPlugin;

public final class BlindnessVisibilityListener implements Listener {

    public static BlindnessVisibilityListener instance;

    private static final double BLINDNESS_VIEW_RADIUS = 5.0;
    private static final double BLINDNESS_VIEW_RADIUS_SQUARED =
        BLINDNESS_VIEW_RADIUS * BLINDNESS_VIEW_RADIUS;

    private final JavaPlugin plugin;
    private final Map<UUID, Set<UUID>> hiddenEntities = new HashMap<>();
    private final Set<UUID> pendingLineOfSightRefreshes = new HashSet<>();
    private final Set<UUID> vanishedPlayers = new HashSet<>();
    private final Map<UUID, Integer> glowTicksRemaining = new HashMap<>();

    public BlindnessVisibilityListener(JavaPlugin plugin) {
        this.plugin = plugin;
        instance = this;
        Bukkit.getScheduler().runTaskTimer(
            plugin,
            () -> updateVisibility(),
            1L,
            1L
        );
    }

    public static boolean isVanished(Player player) {
        return instance != null &&
            instance.vanishedPlayers.contains(player.getUniqueId());
    }

    public void setVanished(Player player, boolean vanished) {
        UUID playerId = player.getUniqueId();
        if (vanished) {
            vanishedPlayers.add(playerId);
        } else {
            vanishedPlayers.remove(playerId);
        }

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            updateVisibility(viewer);
        }
    }

    public void setGlowing(Player player, int durationTicks) {
        if (durationTicks < 0) {
            throw new IllegalArgumentException(
                "Glow duration cannot be negative"
            );
        }

        UUID playerId = player.getUniqueId();
        if (durationTicks == 0) {
            glowTicksRemaining.remove(playerId);
        } else {
            glowTicksRemaining.put(playerId, durationTicks);
        }
        applyGlowState(player, durationTicks > 0);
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
            isVanished(target) &&
            !SnapshotPvpPlugin.isSameTeam(viewer, target)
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
    public void onPlayerJoin(PlayerJoinEvent event) {
        applyGlowState(event.getPlayer(), false);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        hiddenEntities.remove(playerId);
        vanishedPlayers.remove(playerId);
        glowTicksRemaining.remove(playerId);
        applyGlowState(event.getPlayer(), false);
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
        vanishedPlayers.clear();
        glowTicksRemaining.clear();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyGlowState(viewer, false);
            showAllHiddenEntities(viewer);
        }
        hiddenEntities.clear();
        if (instance == this) instance = null;
    }

    private void updateVisibility() {
        updateGlowingPlayers();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            updateVisibility(viewer);
        }
    }

    private void updateGlowingPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID playerId = player.getUniqueId();
            int remaining = glowTicksRemaining.getOrDefault(playerId, 0);
            applyGlowState(player, remaining > 0);
            if (remaining <= 1) {
                glowTicksRemaining.remove(playerId);
            } else {
                glowTicksRemaining.put(playerId, remaining - 1);
            }
        }
    }

    private void applyGlowState(Player player, boolean shouldGlow) {
        if (player.isGlowing() != shouldGlow) {
            player.setGlowing(shouldGlow);
        }
    }

    private void updateVisibility(Player viewer) {
        boolean blind = viewer.hasPotionEffect(PotionEffectType.BLINDNESS);
        Predicate<Entity> lineOfSightHidden =
            ContainmentLobbyType.lineOfSightHiddenFilter(viewer);
        boolean hasVanishedTargets = viewer
            .getWorld()
            .getPlayers()
            .stream()
            .anyMatch(target ->
                isVanished(target) &&
                !SnapshotPvpPlugin.isSameTeam(viewer, target)
            );
        if (!blind && lineOfSightHidden == null && !hasVanishedTargets) {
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
                    isVanished(target) &&
                    !SnapshotPvpPlugin.isSameTeam(viewer, target)) ||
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
