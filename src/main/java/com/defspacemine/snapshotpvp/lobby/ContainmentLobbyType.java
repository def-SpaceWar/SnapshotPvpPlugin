package com.defspacemine.snapshotpvp.lobby;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityToggleSwimEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.scoreboard.Team.Option;
import org.bukkit.scoreboard.Team.OptionStatus;

import com.sk89q.worldedit.math.BlockVector3;

import com.defspacemine.snapshotpvp.BlindnessVisibilityListener;
import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.containment.ContainmentAlignment;
import com.defspacemine.snapshotpvp.containment.ContainmentKit;
import com.defspacemine.snapshotpvp.containment.ContainmentKits;
import com.defspacemine.snapshotpvp.containment.ContainmentLineOfSight;
import com.defspacemine.snapshotpvp.containment.ContainmentMap;
import com.defspacemine.snapshotpvp.containment.ContainmentMapStage;
import com.defspacemine.snapshotpvp.containment.ContainmentMinimap;
import com.defspacemine.snapshotpvp.containment.ContainmentRole;
import com.defspacemine.snapshotpvp.containment.ContainmentTaskManager;
import com.defspacemine.snapshotpvp.containment.LaboratoryContainmentMap;
import com.defspacemine.snapshotpvp.scoreboard.GlobalScoreboardManager;
import com.defspacemine.snapshotpvp.tablist.GlobalTablistManager;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;

public final class ContainmentLobbyType extends LobbyType {

    public static final String PREFIX = "containment";
    private static final Map<UUID, ContainmentLobbyInstance> PLAYER_LOBBIES = new ConcurrentHashMap<>();
    private static final Map<String, ContainmentLobbyInstance> WORLD_LOBBIES = new ConcurrentHashMap<>();
    private static final int DEFAULT_GAME_DURATION_MINUTES = 8;
    private static final int TICKS_PER_MINUTE = 60 * 20;
    private static final int MINIMUM_ELEVATOR_TIMER_REDUCTION_TICKS = 50 * 20;
    private static final int BODY_DELAY_TICKS = 15 * 20;
    private static final int ROLE_ASSIGNMENT_DELAY_TICKS = 15 * 20;
    private static final int POST_MEETING_ABILITY_GRACE_TICKS = 15 * 20;
    private static final int DOPPELGANGER_ABILITY_DURATION_TICKS = 20 * 20;
    private static final int SUSPICIOUS_STEW_ABILITY_DURATION_TICKS = 10 * 20;
    private static final int INFECTED_COOLDOWN_TICKS = 60 * 20;
    private static final float DEFAULT_WALK_SPEED = 0.2f;
    private static final int START_COUNTDOWN_TICKS = 5 * 20;
    private static final Component SIDEBAR_TITLE = Component
            .text("---- CONTAINMENT ----", NamedTextColor.GOLD)
            .decorate(TextDecoration.BOLD);
    private static final NamespacedKey MENU_ACTION = new NamespacedKey(
            "snapshotpvp",
            "containment_menu");
    private static final NamespacedKey BODY_VICTIM = new NamespacedKey(
            "snapshotpvp",
            "containment_body");
    private static final NamespacedKey GHOST_STATE = new NamespacedKey(
            "snapshotpvp",
            "containment_ghost");
    private static final NamespacedKey GHOST_GAME_MODE = new NamespacedKey(
            "snapshotpvp",
            "containment_ghost_game_mode");
    private static final NamespacedKey GHOST_INVISIBLE = new NamespacedKey(
            "snapshotpvp",
            "containment_ghost_invisible");
    private static final NamespacedKey GHOST_INVULNERABLE = new NamespacedKey(
            "snapshotpvp",
            "containment_ghost_invulnerable");
    private static final NamespacedKey GHOST_WALK_SPEED = new NamespacedKey(
            "snapshotpvp",
            "containment_ghost_walk_speed");

    public static boolean isContainmentWorldName(String worldName) {
        return worldName.startsWith(PREFIX);
    }

    public static ContainmentLobbyInstance getLobbyForPlayer(Player player) {
        return PLAYER_LOBBIES.get(player.getUniqueId());
    }

    public static boolean shouldHideFromLobby(Player viewer, Player target) {
        ContainmentLobbyInstance viewerLobby = PLAYER_LOBBIES.get(
                viewer.getUniqueId());
        return viewerLobby != null &&
                PLAYER_LOBBIES.get(target.getUniqueId()) != viewerLobby;
    }

    public static boolean usesLineOfSightVisibility(Player viewer) {
        ContainmentLobbyInstance lobby = PLAYER_LOBBIES.get(
                viewer.getUniqueId());
        return lobby != null && lobby.shouldLimitVisibility(viewer);
    }

    /**
     * Returns a test for the entities line of sight hides from the viewer, or
     * null when the viewer's vision is not limited. Each test is a set lookup;
     * the visible set itself is recomputed at most every couple of ticks.
     */
    public static Predicate<Entity> lineOfSightHiddenFilter(Player viewer) {
        ContainmentLobbyInstance lobby = PLAYER_LOBBIES.get(
                viewer.getUniqueId());
        if (lobby == null || !lobby.shouldLimitVisibility(viewer))
            return null;
        ContainmentLineOfSight lineOfSight = lobby.lineOfSight;
        Set<UUID> visible = lineOfSight.visibleEntities(viewer);
        return entity -> !entity.equals(viewer) &&
                lineOfSight.isRelevant(entity) &&
                !visible.contains(entity.getUniqueId());
    }

    public static boolean isHiddenByLineOfSight(Player viewer, Entity entity) {
        ContainmentLobbyInstance lobby = PLAYER_LOBBIES.get(
                viewer.getUniqueId());
        return lobby != null &&
                lobby.shouldLimitVisibility(viewer) &&
                lobby.lineOfSight.isHidden(viewer, entity);
    }

    public static void refreshLineOfSight(World world) {
        ContainmentLobbyInstance lobby = WORLD_LOBBIES.get(world.getName());
        if (lobby != null && world.equals(lobby.mapWorld))
            lobby.lineOfSight.invalidate();
    }

    public static void restoreGhostStateOnJoin(Player player) {
        UUID playerId = player.getUniqueId();
        ContainmentLobbyInstance lobby = WORLD_LOBBIES.get(
                player.getWorld().getName());
        boolean hasGhostState = player
                .getPersistentDataContainer()
                .has(GHOST_STATE, PersistentDataType.BYTE);
        if (lobby != null) {
            boolean returningEliminatedPlayer = lobby.started &&
                    lobby.participants.contains(playerId) &&
                    (lobby.deadPlayers.contains(playerId) ||
                            lobby.sterilizedPlayers.contains(playerId));
            boolean legacyGhostState = (!lobby.started || !lobby.participants.contains(playerId)) &&
                    isLegacyGhostState(player);
            boolean staleInvulnerability = (!lobby.started || !lobby.participants.contains(playerId)) &&
                    isStaleContainmentInvulnerability(player);
            if (returningEliminatedPlayer || hasGhostState) {
                if (lobby.originalProfiles.containsKey(playerId)) {
                    lobby.restorePlayer(player);
                } else if (hasGhostState) {
                    restorePersistedGhostState(player);
                }
            } else if (legacyGhostState) {
                restoreLegacyGhostState(player);
            } else if (staleInvulnerability) {
                restoreStaleContainmentInvulnerability(player);
            }
            if (returningEliminatedPlayer ||
                    (player.getWorld().equals(lobby.mapWorld) &&
                            (hasGhostState ||
                                    legacyGhostState ||
                                    staleInvulnerability))) {
                if (returningEliminatedPlayer) {
                    lobby.waitingForNextRound.add(playerId);
                }
                if (!player.teleport(lobby.world.getSpawnLocation())) {
                    SnapshotPvpPlugin.instance.getLogger().warning(
                            "Could not return Containment player to the lobby on join: " +
                                    player.getName());
                }
            }
            return;
        }

        if (hasGhostState) {
            restorePersistedGhostState(player);
        } else if (isContainmentWorldName(player.getWorld().getName()) &&
                isLegacyGhostState(player)) {
            restoreLegacyGhostState(player);
        } else if (isStaleContainmentInvulnerability(player)) {
            restoreStaleContainmentInvulnerability(player);
        }

        World lobbyWorld = getLobbyWorldForMapWorld(player.getWorld());
        if (lobbyWorld != null) {
            if (!player.teleport(lobbyWorld.getSpawnLocation())) {
                SnapshotPvpPlugin.instance.getLogger().warning(
                        "Could not return Containment player to the lobby on join: " +
                                player.getName());
            }
        }
    }

    public static boolean recoverGhostState(Player player) {
        boolean hasGhostState = player
                .getPersistentDataContainer()
                .has(GHOST_STATE, PersistentDataType.BYTE);
        if (hasGhostState)
            restorePersistedGhostState(player);
        else if (isLegacyGhostState(player))
            restoreLegacyGhostState(player);

        if (player.getGameMode() == GameMode.SPECTATOR) {
            player.setSpectatorTarget(null);
            player.setGameMode(GameMode.ADVENTURE);
        }
        player.setFlying(false);
        player.setInvisible(false);
        player.setInvulnerable(false);
        player.setWalkSpeed(DEFAULT_WALK_SPEED);
        clearPersistedGhostState(player);
        if (SnapshotPvpPlugin.instance != null) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!viewer.equals(player)) {
                    viewer.showPlayer(SnapshotPvpPlugin.instance, player);
                }
            }
        }
        return true;
    }

    private static boolean isStaleContainmentInvulnerability(Player player) {
        return isContainmentWorldName(player.getWorld().getName()) &&
                player.isInvulnerable();
    }

    private static void restoreStaleContainmentInvulnerability(Player player) {
        player.setInvulnerable(false);
    }

    private static boolean isLegacyGhostState(Player player) {
        return player.isInvisible() && player.getWalkSpeed() == 0.0f;
    }

    private static void restoreLegacyGhostState(Player player) {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            player.setSpectatorTarget(null);
            player.setGameMode(GameMode.ADVENTURE);
        }
        player.setFlying(false);
        player.setInvisible(false);
        player.setInvulnerable(false);
        player.setWalkSpeed(DEFAULT_WALK_SPEED);
        clearPersistedGhostState(player);
        if (SnapshotPvpPlugin.instance != null) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!viewer.equals(player)) {
                    viewer.showPlayer(SnapshotPvpPlugin.instance, player);
                }
            }
        }
    }

    private static World getLobbyWorldForMapWorld(World playerWorld) {
        String worldName = playerWorld.getName();
        String mapSuffix = "_map";
        if (!worldName.startsWith(PREFIX) ||
                !worldName.endsWith(mapSuffix))
            return null;

        String lobbyWorldName = worldName.substring(
                0,
                worldName.length() - mapSuffix.length());
        World lobbyWorld = Bukkit.getWorld(lobbyWorldName);
        if (lobbyWorld == null) {
            lobbyWorld = Bukkit.createWorld(new WorldCreator(lobbyWorldName));
        }
        if (lobbyWorld == null) {
            SnapshotPvpPlugin.instance.getLogger().warning(
                    "Could not load Containment lobby world " + lobbyWorldName);
        }
        return lobbyWorld;
    }

    private static void restorePersistedGhostState(Player player) {
        var data = player.getPersistentDataContainer();
        String gameModeName = data.get(
                GHOST_GAME_MODE,
                PersistentDataType.STRING);
        if (gameModeName == null) {
            SnapshotPvpPlugin.instance
                    .getLogger()
                    .warning(
                            "Containment ghost state for " +
                                    player.getName() +
                                    " is missing its original game mode.");
            player.setGameMode(GameMode.ADVENTURE);
        } else {
            try {
                player.setGameMode(GameMode.valueOf(gameModeName));
            } catch (IllegalArgumentException exception) {
                SnapshotPvpPlugin.instance
                        .getLogger()
                        .warning(
                                "Ignoring invalid saved Containment game mode for " +
                                        player.getName() +
                                        ": " +
                                        gameModeName);
                player.setGameMode(GameMode.ADVENTURE);
            }
        }
        if (player.getGameMode() == GameMode.SPECTATOR) {
            player.setSpectatorTarget(null);
        }
        player.setInvisible(false);
        Byte invulnerable = data.get(
                GHOST_INVULNERABLE,
                PersistentDataType.BYTE);
        player.setInvulnerable(invulnerable != null && invulnerable != 0);
        Float walkSpeed = data.get(GHOST_WALK_SPEED, PersistentDataType.FLOAT);
        player.setWalkSpeed(
                walkSpeed == null ? DEFAULT_WALK_SPEED : walkSpeed);
        if (player.getGameMode() != GameMode.SPECTATOR) {
            player.setFlying(false);
        }
        clearPersistedGhostState(player);
        if (SnapshotPvpPlugin.instance != null) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!viewer.equals(player)) {
                    viewer.showPlayer(SnapshotPvpPlugin.instance, player);
                }
            }
        }
    }

    private static void clearPersistedGhostState(Player player) {
        var data = player.getPersistentDataContainer();
        data.remove(GHOST_STATE);
        data.remove(GHOST_GAME_MODE);
        data.remove(GHOST_INVISIBLE);
        data.remove(GHOST_INVULNERABLE);
        data.remove(GHOST_WALK_SPEED);
    }

    public static boolean forceHost(Player player) {
        ContainmentLobbyInstance lobby = getLobbyForPlayer(player);
        if (lobby == null) {
            player.sendMessage(
                    Component.text(
                            "You must be in a Containment lobby to use this command.",
                            NamedTextColor.RED));
            return false;
        }
        return lobby.forceHost(player);
    }

    public static boolean forceTask(Player player, String taskId) {
        ContainmentLobbyInstance lobby = getLobbyForPlayer(player);
        if (lobby == null) {
            player.sendMessage(
                    Component.text(
                            "You must be in a Containment lobby to use this command.",
                            NamedTextColor.RED));
            return false;
        }
        return lobby.forceTask(player, taskId);
    }

    public static List<String> availableTaskIds(Player player) {
        ContainmentLobbyInstance lobby = getLobbyForPlayer(player);
        return lobby == null
                ? List.of()
                : lobby.availableTaskIds(player);
    }

    @Override
    public String getPrefix() {
        return PREFIX;
    }

    @Override
    public LobbyInstance make(World world) {
        return new ContainmentLobbyInstance(world);
    }

    public final class ContainmentLobbyInstance
            extends LobbyInstance
            implements Listener {

        private final JavaPlugin plugin = SnapshotPvpPlugin.instance;
        private final World world;
        private final String mapWorldName;
        private World mapWorld;
        private final UUID lobbyId;
        private final PerViewerGlowPacketSender glowPacketSender = new PerViewerGlowPacketSender(plugin);
        private final ContainmentMap map = new LaboratoryContainmentMap();
        private final ContainmentLineOfSight lineOfSight = new ContainmentLineOfSight(
                map.bounds(),
                this::isLineOfSightRelevant);
        private final ContainmentMapStage mapStage;
        private ContainmentMinimap minimap;
        private final Set<ContainmentRole> enabledRoles = EnumSet.allOf(
                ContainmentRole.class);
        private final Map<ContainmentAlignment, Integer> requestedCounts = new EnumMap<>(ContainmentAlignment.class);
        private final Map<UUID, ContainmentRole> roles = new HashMap<>();
        private final Map<UUID, UUID> psycopathTargets = new HashMap<>();
        private final Map<UUID, String> kitSelections = new HashMap<>();
        private final Map<UUID, GameMode> originalGameModes = new HashMap<>();
        private final Map<UUID, Double> originalHealth = new HashMap<>();
        private final Map<UUID, Integer> originalFoodLevels = new HashMap<>();
        private final Map<UUID, Float> originalSaturation = new HashMap<>();
        private final Map<UUID, Collection<PotionEffect>> originalPotionEffects = new HashMap<>();
        private final Map<UUID, Boolean> originalInvisible = new HashMap<>();
        private final Map<UUID, Boolean> originalInvulnerable = new HashMap<>();
        private final Map<UUID, ItemStack[]> originalInventories = new HashMap<>();
        private final Map<UUID, ItemStack[]> originalArmorContents = new HashMap<>();
        private final Map<UUID, ItemStack> originalOffHands = new HashMap<>();
        private final Map<UUID, Team> nameTeams = new HashMap<>();
        private final Map<UUID, Team> previousTeams = new HashMap<>();
        private final Map<UUID, String> originalListNames = new HashMap<>();
        private final Map<UUID, PlayerProfile> originalProfiles = new HashMap<>();
        private final Map<UUID, Set<UUID>> originallyHiddenFrom = new HashMap<>();
        private final Set<UUID> participants = new HashSet<>();
        private final Set<UUID> deadPlayers = ConcurrentHashMap.newKeySet();
        private final Set<UUID> sterilizedPlayers = ConcurrentHashMap.newKeySet();
        private final Set<UUID> waitingForNextRound = ConcurrentHashMap.newKeySet();
        private final Map<UUID, Body> bodies = new HashMap<>();
        private final Map<UUID, Integer> bodyCountdownSeconds = new HashMap<>();
        private final Map<UUID, UUID> votes = new HashMap<>();
        private final Set<UUID> usedHeadScientistAbility = new HashSet<>();
        private final Set<UUID> usedMedicalRevive = new HashSet<>();
        private final Set<UUID> randomKitSelections = new HashSet<>();
        private final Map<UUID, Integer> abilityReadyAt = new HashMap<>();
        private final Map<UUID, DisguiseState> activeDisguises = new HashMap<>();
        private final Map<UUID, SuspiciousStewState> activeSuspiciousStews = new HashMap<>();
        private final Map<UUID, AbilityBossBarState> activeAbilityBossBars = new HashMap<>();
        private final Map<UUID, Integer> suspiciousTrailUntil = new HashMap<>();
        private final Map<UUID, Location> lastTrailLocations = new HashMap<>();
        private final List<TrailPoint> suspiciousTrail = new ArrayList<>();
        private final Map<UUID, Location> meetingReturnLocations = new HashMap<>();
        private final Set<UUID> factionGlowTargets = new HashSet<>();
        private final Map<UUID, Boolean> originalFactionGlowStates = new HashMap<>();
        /** Per viewer, the targets currently shown glowing through packets. */
        private final Map<UUID, Set<UUID>> sentFactionGlows = new HashMap<>();
        private final Map<UUID, SidebarState> sidebarStates = new HashMap<>();
        private final Map<UUID, TablistState> tablistStates = new HashMap<>();
        private final Map<BossBar, String> bossBarTitles = new WeakHashMap<>();

        private UUID hostId;
        private ContainmentTaskManager taskManager;
        private boolean started;
        private boolean rolesAssigned;
        private boolean meeting;
        /** True from pressing Start until the game begins or the start is cancelled. */
        private boolean startPending;
        private boolean managerShuttingDown;
        private boolean revealVotes;
        private int voteDurationSeconds = 30;
        private int gameDurationMinutes = DEFAULT_GAME_DURATION_MINUTES;
        private int roundTicksRemaining =
                DEFAULT_GAME_DURATION_MINUTES * TICKS_PER_MINUTE;
        private int spreadTicksRemaining;
        private int meetingTicksRemaining;
        private int startCountdownTicksRemaining;
        private int gameTick;
        private BossBar elevatorBar;
        private BossBar voteBar;
        private BossBar startCountdownBar;

        private ContainmentLobbyInstance(World world) {
            this.world = world;
            this.lobbyId = world.getUID();
            this.mapWorldName = world.getName() + "_map";
            this.mapStage = new ContainmentMapStage(plugin, map, mapWorldName);
            this.mapWorld = mapStage.world();
            try {
                mapStage.clear();
            } catch (RuntimeException exception) {
                plugin.getLogger().log(
                        Level.SEVERE,
                        "Could not clear Containment map world " + mapWorldName + " when creating its lobby",
                        exception);
            }
            enabledRoles.remove(ContainmentRole.SCIENTIST);
            requestedCounts.put(ContainmentAlignment.INFECTED, 1);
            requestedCounts.put(ContainmentAlignment.THIRD_PARTY, 0);

            WORLD_LOBBIES.put(world.getName(), this);
            WORLD_LOBBIES.put(mapWorldName, this);
            GlobalTablistManager.registerTablistHandler(
                    world.getName(),
                    this::updateTablist);
            GlobalTablistManager.registerTablistHandler(
                    mapWorldName,
                    this::updateTablist);
            GlobalScoreboardManager.registerBoardHandler(
                    world.getName(),
                    this::updateContainmentScoreboard);
            GlobalScoreboardManager.registerBoardHandler(
                    mapWorldName,
                    this::updateContainmentScoreboard);
            SnapshotPvpPlugin.pluginManager.registerEvents(this, plugin);
        }

        @Override
        public World getWorld() {
            return world;
        }

        public World getMapWorld() {
            return mapWorld;
        }

        @Override
        public List<Player> getPlayers() {
            Map<UUID, Player> lobbyPlayers = new LinkedHashMap<>();
            for (Player player : world.getPlayers()) {
                lobbyPlayers.put(player.getUniqueId(), player);
            }
            if (mapWorld != null) {
                for (Player player : mapWorld.getPlayers()) {
                    lobbyPlayers.put(player.getUniqueId(), player);
                }
            }
            return new ArrayList<>(lobbyPlayers.values());
        }

        private void updateLobbyTabVisibility() {
            List<Player> lobbyPlayers = getPlayers()
                    .stream()
                    .filter(player -> PLAYER_LOBBIES.get(player.getUniqueId()) == this)
                    .toList();
            for (Player viewer : lobbyPlayers) {
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (!lobbyPlayers.contains(other) ||
                            isLocked(other) ||
                            BlindnessVisibilityListener.shouldHideEntity(
                                    viewer,
                                    other)) {
                        viewer.hidePlayer(plugin, other);
                    } else {
                        viewer.showPlayer(plugin, other);
                    }
                }
            }
        }

        private void restoreLobbyPlayerVisibility(Player viewer) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (other == viewer ||
                        isLocked(other) ||
                        BlindnessVisibilityListener.shouldHideEntity(
                                viewer,
                                other)) {
                    if (other != viewer)
                        viewer.hidePlayer(plugin, other);
                } else {
                    viewer.showPlayer(plugin, other);
                }
            }
        }

        private void updateTablist(Player viewer) {
            if (PLAYER_LOBBIES.get(viewer.getUniqueId()) != this) {
                tablistStates.remove(viewer.getUniqueId());
                GlobalTablistManager.setDefaultTablist(viewer);
                return;
            }

            Component header = Component.text("---- CONTAINMENT ----", NamedTextColor.GOLD)
                    .decorate(TextDecoration.BOLD)
                    .append(Component.newline())
                    .append(
                            Component.text(
                                    started ? "In-Game" : "Lobby",
                                    started ? NamedTextColor.RED : NamedTextColor.AQUA));
            var footer = Component.text()
                    .append(Component.text("Map: ", NamedTextColor.GRAY))
                    .append(Component.text("Laboratory", NamedTextColor.WHITE));

            if (!started) {
                Player host = hostId == null ? null : Bukkit.getPlayer(hostId);
                footer
                        .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                        .append(Component.text("Players: ", NamedTextColor.GRAY))
                        .append(
                                Component.text(
                                        String.valueOf(getPlayers().size()),
                                        NamedTextColor.GREEN))
                        .append(Component.newline())
                        .append(Component.text("Host: ", NamedTextColor.GRAY))
                        .append(
                                Component.text(
                                        host == null ? "Selecting" : host.getName(),
                                        NamedTextColor.YELLOW));
            } else {
                String phase;
                if (meeting) {
                    phase = "Meeting ends in " +
                            ((meetingTicksRemaining + 19) / 20) +
                            "s";
                } else if (!rolesAssigned) {
                    phase = "Roles assigned in " +
                            ((spreadTicksRemaining + 19) / 20) +
                            "s";
                } else {
                    int seconds = Math.max(0, roundTicksRemaining / 20);
                    phase = String.format(
                            "Elevator arrival: %02d:%02d",
                            seconds / 60,
                            seconds % 60);
                }
                footer
                        .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                        .append(Component.text("Alive: ", NamedTextColor.GRAY))
                        .append(
                                Component.text(
                                        String.valueOf(alivePlayers().size()),
                                        NamedTextColor.GREEN))
                        .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                        .append(Component.text("Bodies: ", NamedTextColor.GRAY))
                        .append(
                                Component.text(
                                        String.valueOf(bodies.size()),
                                        NamedTextColor.RED))
                        .append(Component.newline())
                        .append(Component.text("Phase: ", NamedTextColor.GRAY))
                        .append(Component.text(phase, NamedTextColor.YELLOW));
            }

            // Runs every 5 ticks per player; only send a packet when it changed.
            TablistState state = new TablistState(header, footer.build());
            if (state.equals(tablistStates.put(viewer.getUniqueId(), state)))
                return;
            viewer.sendPlayerListHeaderAndFooter(state.header(), state.footer());
        }

        private void updateContainmentScoreboard(Player viewer) {
            if (PLAYER_LOBBIES.get(viewer.getUniqueId()) != this ||
                    !started) {
                sidebarStates.remove(viewer.getUniqueId());
                viewer.setScoreboard(
                        Bukkit.getScoreboardManager().getMainScoreboard());
                return;
            }

            // Also keeps this viewer's copies of the name-colour teams in sync.
            Scoreboard board = GlobalScoreboardManager.makeNewScoreboard(
                    viewer,
                    viewer.getWorld().getPlayers());
            List<String> lines = containmentSidebarLines(viewer);
            Objective objective = board.getObjective("continfo");
            SidebarState previous = sidebarStates.get(viewer.getUniqueId());
            // Runs every 5 ticks per player; rebuilding means a reset + set packet
            // per line, so skip it unless a line actually changed.
            if (objective != null &&
                    previous != null &&
                    previous.board() == board &&
                    previous.lines().equals(lines))
                return;

            if (objective == null) {
                objective = board.registerNewObjective(
                        "continfo",
                        Criteria.DUMMY,
                        SIDEBAR_TITLE);
            }
            objective.displayName(SIDEBAR_TITLE);
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            for (String entry : new ArrayList<>(board.getEntries())) {
                objective.getScore(entry).resetScore();
            }
            int score = 15;
            for (String line : lines) {
                GlobalScoreboardManager.setHiddenScore(objective, line, score--);
            }
            sidebarStates.put(viewer.getUniqueId(), new SidebarState(board, lines));
        }

        private List<String> containmentSidebarLines(Player viewer) {
            List<String> lines = new ArrayList<>();
            ContainmentRole role = roles.get(viewer.getUniqueId());
            if (role == null) {
                lines.add(ChatColor.YELLOW + "Waiting for role");
                lines.add(ChatColor.GRAY + "Roles are assigned shortly");
                return lines;
            }

            lines.add(role.chatColor() + role.displayName());
            lines.add(role.alignment().chatColor() + role.alignment().displayName());
            lines.add(role.chatColor() + " ");
            lines.add(ChatColor.GOLD + "Your job");
            for (String line : roleGuidance(role, viewer.getUniqueId())) {
                lines.add(ChatColor.GRAY + line);
            }
            Optional<ContainmentTaskManager.TaskInfo> taskInfo = taskManager == null
                    ? Optional.empty()
                    : taskManager.taskInfoFor(viewer.getUniqueId());
            if (taskInfo.isPresent()) {
                ContainmentTaskManager.TaskInfo task = taskInfo.get();
                lines.add(role.chatColor() + "   ");
                lines.add(ChatColor.GOLD + "Your Task");
                lines.add(ChatColor.YELLOW + task.name());
                for (String line : task.description()) {
                    lines.add(ChatColor.GRAY + line);
                }
            }
            lines.add(role.chatColor() + "  ");
            lines.add(ChatColor.GOLD + "Win Condition");
            for (String line : roleVictoryCondition(role)) {
                lines.add(ChatColor.WHITE + line);
            }
            return lines;
        }

        private List<String> roleGuidance(
                ContainmentRole role,
                UUID playerId) {
            return switch (role) {
                case SCIENTIST -> List.of(
                        "Avoid hostile players and",
                        "eliminate the Infected and Third Parties.");
                case MEDICAL_SCIENTIST -> List.of(
                        "Revive one eliminated player",
                        "and help Scientists survive.");
                case GOVERNOR -> List.of(
                        "Your vote counts twice",
                        "during meetings.");
                case HEAD_SCIENTIST -> List.of(
                        "Use your one-time forced",
                        "sterilization vote wisely.");
                case DOPPELGANGER -> List.of(
                        "Copy a player's appearance",
                        "and kit to eliminate Scientists.");
                case SUSPICIOUS_STEW -> List.of(
                        "Use stealth to eliminate",
                        "the Scientists.");
                case SOCIOPATH -> List.of(
                        "Get sterilized by a meeting",
                        "vote to win alone.");
                case PSYCOPATH -> {
                    UUID targetId = psycopathTargets.get(playerId);
                    Player target = targetId == null
                            ? null
                            : Bukkit.getPlayer(targetId);
                    yield target == null
                            ? List.of("Waiting for a target.")
                            : List.of("Sterilize your target:", target.getName());
                }
            };
        }

        private List<String> roleVictoryCondition(ContainmentRole role) {
            return switch (role) {
                case SCIENTIST, MEDICAL_SCIENTIST, GOVERNOR, HEAD_SCIENTIST ->
                    List.of(
                            "Eliminate the Infected and Third Parties,",
                            "or survive until the elevator reaches.");
                case DOPPELGANGER, SUSPICIOUS_STEW -> List.of(
                        "Eliminate all Scientists.");
                case SOCIOPATH -> List.of(
                        "Get voted out at a meeting",
                        "to win alone.");
                case PSYCOPATH -> List.of(
                        "Sterilize your assigned target",
                        "to win alone.");
            };
        }

        @Override
        public void onLobbyJoin(Player player) {
            UUID playerId = player.getUniqueId();
            player.setFoodLevel(20);
            player.setSaturation(20);
            boolean returningEliminatedPlayer = started &&
                    participants.contains(playerId) &&
                    (deadPlayers.contains(playerId) ||
                            sterilizedPlayers.contains(playerId));
            super.onLobbyJoin(player);
            PLAYER_LOBBIES.put(playerId, this);

            if (returningEliminatedPlayer) {
                waitingForNextRound.add(playerId);
                restorePlayer(player);
                player.teleport(world.getSpawnLocation());
                player.sendMessage(
                        Component.text(
                                "A Containment match is in progress. You can join the next round.",
                                NamedTextColor.YELLOW));
            } else if (hostId == null) {
                hostId = player.getUniqueId();
                giveHostItem(player);
                giveKitSelectionItem(player);
                player.sendMessage(
                        Component.text(
                                "You are the Containment host. Use the settings item to configure the match.",
                                NamedTextColor.GOLD));
            } else if (started) {
                player.teleport(world.getSpawnLocation());
                player.sendMessage(
                        Component.text(
                                "A Containment match is in progress. You can join the next round.",
                                NamedTextColor.YELLOW));
            } else {
                giveKitSelectionItem(player);
                giveSettingsViewItem(player);
            }

            if (started && elevatorBar != null)
                elevatorBar.addPlayer(player);
            if (startCountdownBar != null)
                startCountdownBar.addPlayer(player);
            if (meeting && voteBar != null && isAliveParticipant(player))
                voteBar.addPlayer(player);
            updateLobbyTabVisibility();
        }

        @Override
        public void onLeaveLobby(Player player) {
            UUID playerId = player.getUniqueId();
            if (startPending && playerId.equals(hostId)) {
                cancelStartCountdown();
            }
            if (voteBar != null)
                voteBar.removePlayer(player);
            if (startCountdownBar != null)
                startCountdownBar.removePlayer(player);
            PLAYER_LOBBIES.remove(playerId, this);
            lineOfSight.forget(playerId);
            sentFactionGlows.remove(playerId);
            sidebarStates.remove(playerId);
            tablistStates.remove(playerId);
            map.stopCrawling(player);
            boolean wasParticipant = participants.contains(playerId);
            if (wasParticipant) {
                deadPlayers.add(playerId);
                if (taskManager != null && !managerShuttingDown)
                    taskManager.fail(playerId);
                if (started && !managerShuttingDown) {
                    reassignPsycopathTargets(playerId);
                }
            }
            restorePlayer(player);
            restoreLobbyPlayerVisibility(player);
            if (started && !managerShuttingDown)
                updateFactionGlows();
            if (wasParticipant && !managerShuttingDown)
                checkWinConditions();
            kitSelections.remove(playerId);
            randomKitSelections.remove(playerId);
            if (player.isOnline()) {
                waitingForNextRound.remove(playerId);
            }
            if (hostId != null && hostId.equals(playerId)) {
                hostId = getPlayers()
                        .stream()
                        .map(Player::getUniqueId)
                        .findFirst()
                        .orElse(null);
                Player host = hostId == null ? null : Bukkit.getPlayer(hostId);
                if (host != null)
                    giveHostItem(host);
            }
            for (String tag : player.getScoreboardTags()) {
                player.removeScoreboardTag(tag);
            }
            updateLobbyTabVisibility();
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID playerId = player.getUniqueId();
            if (startPending && playerId.equals(hostId)) {
                cancelStartCountdown();
            }
            if (PLAYER_LOBBIES.get(playerId) != this ||
                    !originalProfiles.containsKey(playerId))
                return;
            if (participants.contains(playerId)) {
                deadPlayers.add(playerId);
                waitingForNextRound.add(playerId);
                if (taskManager != null)
                    taskManager.fail(playerId);
            }
            restorePlayer(player);
        }

        @Override
        public void onTick() {
            for (Player player : getPlayers()) {
                if (PLAYER_LOBBIES.get(player.getUniqueId()) != this)
                    continue;
                player.setFoodLevel(20);
                player.setSaturation(20);
            }
            tickStartCountdown();
            if (!started)
                return;
            map.onTick(mapWorld);
            if (rolesAssigned && !meeting && taskManager != null) {
                taskManager.tick(alivePlayers(), roles);
            }
            gameTick++;
            if (gameTick % 5 == 0)
                updateFactionGlows();
            if (gameTick % 20 == 0)
                updateInfectedAbilityActionBars();
            tickDisguiseDurations();
            tickSuspiciousStewEffects();
            tickAbilityBossBars();
            tickBodyCountdowns();
            tickSuspiciousTrails();

            if (spreadTicksRemaining > 0) {
                spreadTicksRemaining--;
                if (spreadTicksRemaining == 0) {
                    assignRolesToParticipants();
                }
            }

            if (meeting) {
                meetingTicksRemaining--;
                updateVoteBar();
                if (meetingTicksRemaining <= 0)
                    resolveMeeting();
            } else if (rolesAssigned) {
                roundTicksRemaining--;
                updateElevatorBar();
            } else {
                updateElevatorBar();
            }

            checkWinConditions();
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onSwimToggle(EntityToggleSwimEvent event) {
            if (!(event.getEntity() instanceof Player player) ||
                    event.isSwimming() ||
                    !started ||
                    !player.getWorld().equals(mapWorld) ||
                    !map.isCrawling(player))
                return;
            event.setCancelled(true);
        }

        @EventHandler
        public void onCrawlJumpInput(PlayerInputEvent event) {
            Player player = event.getPlayer();
            if (!started ||
                    !player.getWorld().equals(mapWorld) ||
                    !map.isCrawling(player))
                return;
            map.onJumpInput(player, event.getInput().isJump());
        }

        private void updateFactionGlows() {
            if (mapWorld == null)
                return;
            List<Player> viewers = mapWorld.getPlayers();
            List<Player> participantsInMap = new ArrayList<>();
            Set<UUID> currentTargets = new HashSet<>();
            for (Player target : viewers) {
                if (!isMatchParticipant(target))
                    continue;
                UUID targetId = target.getUniqueId();
                participantsInMap.add(target);
                currentTargets.add(targetId);
                originalFactionGlowStates.putIfAbsent(
                        targetId,
                        target.isGlowing());
                if (target.isGlowing())
                    target.setGlowing(false);
            }

            for (UUID previousTarget : Set.copyOf(factionGlowTargets)) {
                if (currentTargets.contains(previousTarget))
                    continue;
                Player target = Bukkit.getPlayer(previousTarget);
                if (target != null) {
                    target.setGlowing(
                            originalFactionGlowStates.getOrDefault(
                                    previousTarget,
                                    false));
                    for (Player viewer : viewers) {
                        glowPacketSender.setGlowing(
                                viewer,
                                target,
                                target.isGlowing());
                    }
                }
                factionGlowTargets.remove(previousTarget);
            }
            factionGlowTargets.addAll(currentTargets);

            // Viewers with faction vision see every participant outlined. Their
            // packets are re-sent each update because any real metadata update of a
            // target (sneaking, sprinting...) overwrites the client-side glow flag.
            // Everyone else already sees the real flags (glow off), so they only
            // need a single packet when they lose the outline.
            for (Player viewer : viewers) {
                UUID viewerId = viewer.getUniqueId();
                boolean vision = hasGlobalVision(viewer);
                Set<UUID> sent = sentFactionGlows.get(viewerId);
                if (sent == null) {
                    if (!vision)
                        continue;
                    sent = new HashSet<>();
                    sentFactionGlows.put(viewerId, sent);
                }
                sent.retainAll(currentTargets);
                for (Player target : participantsInMap) {
                    if (vision) {
                        glowPacketSender.setGlowing(viewer, target, true);
                        sent.add(target.getUniqueId());
                    } else if (sent.remove(target.getUniqueId())) {
                        glowPacketSender.setGlowing(viewer, target, false);
                    }
                }
                if (sent.isEmpty())
                    sentFactionGlows.remove(viewerId);
            }
        }

        private void clearFactionGlows() {
            sentFactionGlows.clear();
            List<Player> viewers = mapWorld == null
                    ? List.of()
                    : mapWorld.getPlayers();
            for (Map.Entry<UUID, Boolean> original : originalFactionGlowStates.entrySet()) {
                Player target = Bukkit.getPlayer(original.getKey());
                if (target == null)
                    continue;
                target.setGlowing(original.getValue());
                for (Player viewer : viewers) {
                    glowPacketSender.setGlowing(
                            viewer,
                            target,
                            original.getValue());
                }
            }
            factionGlowTargets.clear();
            originalFactionGlowStates.clear();
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onFoodLevelChange(FoodLevelChangeEvent event) {
            if (event.getEntity() instanceof Player player &&
                    PLAYER_LOBBIES.get(player.getUniqueId()) == this) {
                event.setCancelled(true);
                player.setFoodLevel(20);
                player.setSaturation(20);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onExhaustion(EntityExhaustionEvent event) {
            if (!(event.getEntity() instanceof Player player) ||
                    PLAYER_LOBBIES.get(player.getUniqueId()) != this)
                return;
            event.setCancelled(true);
            player.setFoodLevel(20);
            player.setSaturation(20);
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onInteract(PlayerInteractEvent event) {
            Player player = event.getPlayer();
            if (PLAYER_LOBBIES.get(player.getUniqueId()) != this)
                return;
            if (isAliveParticipant(player) &&
                    event.getClickedBlock() != null &&
                    !canInteractWithTask(player, event.getClickedBlock()) &&
                    isRestrictedBlockInteraction(
                            event.getClickedBlock().getType())) {
                event.setCancelled(true);
            }
            if (event.getHand() == EquipmentSlot.OFF_HAND)
                return;
            ItemStack item = event.getItem();
            if (item != null && item.hasItemMeta()) {
                String action = item
                        .getItemMeta()
                        .getPersistentDataContainer()
                        .get(MENU_ACTION, PersistentDataType.STRING);
                if (action != null) {
                    event.setCancelled(true);
                    if (action.equals("settings") && !started) {
                        openSettings(player);
                        return;
                    }
                    if (action.equals("settings_view") && !started) {
                        openSettings(player, true);
                        return;
                    }
                    if (action.equals("kit_select") && !started) {
                        openKitMenu(player);
                        return;
                    }
                    if (action.equals("vote") && meeting) {
                        openVoteMenu(player, false);
                        return;
                    }
                    if (action.equals("doppel") && started && !meeting) {
                        openDisguiseMenu(player);
                        return;
                    }
                    if (action.equals("stew") && started && !meeting) {
                        activateSuspiciousStew(player);
                        return;
                    }
                    if (action.equals("head_scientist") &&
                            started &&
                            meeting &&
                            roles.get(player.getUniqueId()) == ContainmentRole.HEAD_SCIENTIST &&
                            !usedHeadScientistAbility.contains(player.getUniqueId())) {
                        openVoteMenu(player, true);
                        return;
                    }
                }
            }
            if (isAliveParticipant(player) &&
                    meeting &&
                    (event.getClickedBlock() == null ||
                            !canInteractWithTask(player, event.getClickedBlock())))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onBlockBreak(BlockBreakEvent event) {
            if (meeting && isAliveParticipant(event.getPlayer())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onBlockPlace(BlockPlaceEvent event) {
            if (meeting && isAliveParticipant(event.getPlayer())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onDrop(PlayerDropItemEvent event) {
            if (isPreGameLobbyPlayer(event.getPlayer()) ||
                    isAliveParticipant(event.getPlayer()))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onHangingBreak(HangingBreakEvent event) {
            if (started && event.getEntity().getWorld().equals(mapWorld)) {
                if (event instanceof HangingBreakByEntityEvent byEntity &&
                        byEntity.getRemover() instanceof Player player &&
                        isGhost(player.getUniqueId()))
                    return;
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onArmorStandManipulate(
                PlayerArmorStandManipulateEvent event) {
            Player player = event.getPlayer();
            if (isAliveParticipant(player) &&
                    !canInteractWithTask(player, event.getRightClicked())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onVehicleEnter(VehicleEnterEvent event) {
            if (event.getEntered() instanceof Player player &&
                    isAliveParticipant(player))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onConsume(PlayerItemConsumeEvent event) {
            if (meeting && isAliveParticipant(event.getPlayer()))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onSwapHands(PlayerSwapHandItemsEvent event) {
            if (isPreGameLobbyPlayer(event.getPlayer()) ||
                    (meeting && isAliveParticipant(event.getPlayer())))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent event) {
            if (event.getEntity() instanceof Player player) {
                if (isPreGameLobbyPlayer(player) ||
                        isAliveParticipant(player)) {
                    event.setCancelled(true);
                }
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (isPreGameLobbyPlayer(player)) {
                event.setCancelled(true);
                return;
            }
            if (isAliveParticipant(player) &&
                    (event.getRawSlot() == -999 ||
                            event.getClick() == ClickType.DROP ||
                            event.getClick() == ClickType.CONTROL_DROP ||
                            event.getAction() == InventoryAction.DROP_ALL_SLOT ||
                            event.getAction() == InventoryAction.DROP_ONE_SLOT ||
                            event.getAction() == InventoryAction.DROP_ALL_CURSOR ||
                            event.getAction() == InventoryAction.DROP_ONE_CURSOR))
                event.setCancelled(true);
            if (isAliveParticipant(player) &&
                    (event.getView().getTopInventory().getType() == org.bukkit.event.inventory.InventoryType.WORKBENCH
                            ||
                            (event.getView().getTopInventory()
                                    .getType() == org.bukkit.event.inventory.InventoryType.CRAFTING &&
                                    event.getRawSlot() >= 0 &&
                                    event.getRawSlot() < 5)))
                event.setCancelled(true);
            if (!meeting)
                return;
            if (!isAliveParticipant(player))
                return;
            if (!(event.getView().getTopInventory().getHolder() instanceof ContainmentMenu))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onInventoryDrag(InventoryDragEvent event) {
            if (event.getWhoClicked() instanceof Player player &&
                    isPreGameLobbyPlayer(player))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onCraftingPrepare(PrepareItemCraftEvent event) {
            if (event.getView().getPlayer() instanceof Player player &&
                    isAliveParticipant(player))
                event.getInventory().setResult(null);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onInventoryOpen(InventoryOpenEvent event) {
            if (event.getPlayer() instanceof Player player &&
                    (isAliveParticipant(player) &&
                            event.getInventory().getType() == org.bukkit.event.inventory.InventoryType.WORKBENCH))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onEntityInteract(PlayerInteractEntityEvent event) {
            Player player = event.getPlayer();
            if (isAliveParticipant(player) &&
                    !canInteractWithTask(player, event.getRightClicked()) &&
                    !(event.getRightClicked() instanceof Player) &&
                    !isBodyEntity(event.getRightClicked())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onChat(AsyncChatEvent event) {
            Player sender = event.getPlayer();
            UUID senderId = sender.getUniqueId();
            ContainmentLobbyInstance senderLobby = PLAYER_LOBBIES.get(
                    senderId);
            boolean ghostSender = senderLobby == this && isGhost(senderId);

            if (senderLobby == null &&
                    isContainmentWorldName(sender.getWorld().getName())) {
                event.setCancelled(true);
                return;
            }

            if (ghostSender) {
                event.renderer(
                        ChatRenderer.viewerUnaware(
                                (source, displayName, message) -> Component
                                        .text("[GHOST] ", NamedTextColor.GRAY)
                                        .append(displayName)
                                        .append(Component.text(": "))
                                        .append(message)));
            }

            if (senderLobby == this) {
                event.viewers().removeIf(audience -> !(audience instanceof Player viewer) ||
                        PLAYER_LOBBIES.get(viewer.getUniqueId()) != this ||
                        (ghostSender && !isGhost(viewer.getUniqueId())));
            } else {
                event.viewers().removeIf(audience -> audience instanceof Player viewer &&
                        PLAYER_LOBBIES.get(viewer.getUniqueId()) == this);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onCombatRestrictions(EntityDamageEvent event) {
            // Fires for every damage event on the server; bodies and participants
            // only ever exist in this lobby's worlds.
            World damagedWorld = event.getEntity().getWorld();
            if (!damagedWorld.equals(mapWorld) && !damagedWorld.equals(world))
                return;
            Player victim = event.getEntity() instanceof Player player
                    ? player
                    : null;
            Player attacker = getAttackingPlayer(event);
            if (isBodyEntity(event.getEntity())) {
                event.setCancelled(true);
                return;
            }
            if (attacker != null &&
                    isMatchParticipant(attacker) &&
                    !(event.getEntity() instanceof Player) &&
                    !isBodyEntity(event.getEntity()) &&
                    !canInteractWithTask(attacker, event.getEntity())) {
                event.setCancelled(true);
                return;
            }
            if ((victim != null && isLocked(victim)) ||
                    (attacker != null && isLocked(attacker)) ||
                    (!rolesAssigned &&
                            (victim != null && isMatchParticipant(victim) ||
                                    attacker != null && isMatchParticipant(attacker)))
                    ||
                    (meeting &&
                            (victim != null &&
                                    isMatchParticipant(victim) ||
                                    attacker != null &&
                                            isMatchParticipant(attacker))))
                event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onLethalDamage(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim))
                return;
            if (!isMatchParticipant(victim)) {
                return;
            }
            boolean crawlingOneShot = map.isCrawling(victim) &&
                    event.getFinalDamage() > 0;
            if (isLocked(victim) ||
                    !rolesAssigned ||
                    meeting ||
                    (event.getFinalDamage() < victim.getHealth() &&
                            !crawlingOneShot)) {
                if (isLocked(victim) || !rolesAssigned || meeting) {
                    event.setCancelled(true);
                }
                return;
            }

            Player attacker = getAttackingPlayer(event);
            event.setCancelled(true);
            boolean scientistFriendlyFire = attacker != null &&
                    isAliveParticipant(attacker) &&
                    alignmentOf(attacker) == ContainmentAlignment.SCIENTIST &&
                    alignmentOf(victim) == ContainmentAlignment.SCIENTIST;

            killPlayer(victim, attacker);
            if (scientistFriendlyFire && !attacker.equals(victim)) {
                killPlayer(attacker);
            }
        }

        private Player getAttackingPlayer(EntityDamageEvent event) {
            if (!(event instanceof EntityDamageByEntityEvent damageEvent)) {
                return null;
            }
            Entity damager = damageEvent.getDamageSource().getCausingEntity();
            if (damager == null)
                damager = damageEvent.getDamager();
            return getAttackingPlayer(damager);
        }

        private Player getAttackingPlayer(Entity damager) {
            if (damager instanceof Player player)
                return player;
            if (damager instanceof Projectile projectile &&
                    projectile.getShooter() instanceof Player player)
                return player;
            return null;
        }

        private boolean canInteractWithTask(Player player, Block block) {
            return taskManager != null &&
                    isAliveParticipant(player) &&
                    taskManager.canInteract(player, block);
        }

        private boolean canInteractWithTask(Player player, Entity entity) {
            return taskManager != null &&
                    isAliveParticipant(player) &&
                    taskManager.canInteract(player, entity);
        }

        private boolean isRestrictedBlockInteraction(Material material) {
            String materialName = material.name();
            return materialName.endsWith("_SHELF") ||
                    materialName.endsWith("_BUTTON") ||
                    materialName.startsWith("POTTED_") ||
                    material == Material.CHEST ||
                    material == Material.TRAPPED_CHEST ||
                    material == Material.ENDER_CHEST ||
                    material == Material.BARREL ||
                    material == Material.FLOWER_POT ||
                    material == Material.DECORATED_POT ||
                    material == Material.LEVER;
        }

        private ContainmentAlignment alignmentOf(Player player) {
            ContainmentRole role = roles.get(player.getUniqueId());
            return role == null ? null : role.alignment();
        }

        private void killPlayer(Player player) {
            killPlayer(player, null);
        }

        private void killPlayer(Player player, Player killer) {
            UUID id = player.getUniqueId();
            if (!isAliveParticipant(player))
                return;
            deadPlayers.add(id);
            if (taskManager != null)
                taskManager.fail(id);
            reassignPsycopathTargets(id);
            bodies.put(id, createBody(player));
            lockPlayer(player);
            updateFactionGlows();
            player.sendMessage(
                    Component.text(
                            "You have died. You can't be reported for 15 seconds, but can be revived if you get lucky.",
                            NamedTextColor.RED));
            applyPostKillWeakness(killer);
        }

        private void applyPostKillWeakness(Player killer) {
            if (killer == null || !isAliveParticipant(killer))
                return;
            killer.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.WEAKNESS,
                            10 * 20,
                            2,
                            false,
                            false,
                            true),
                    true);
        }

        private Body createBody(Player player) {
            Location location = player.getLocation();
            ArmorStand body = (ArmorStand) mapWorld.spawnEntity(
                    location,
                    EntityType.ARMOR_STAND);
            body.setArms(true);
            body.setBasePlate(false);
            body.setGravity(false);
            body.setInvulnerable(true);
            body.setCustomName(player.getName() + " - Reportable in 15s");
            body.setCustomNameVisible(true);
            body.getEquipment().setArmorContents(
                    cloneItems(player.getInventory().getArmorContents()));
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta headMeta = head.getItemMeta();
            if (headMeta instanceof org.bukkit.inventory.meta.SkullMeta skullMeta) {
                skullMeta.setOwningPlayer(player);
                head.setItemMeta(skullMeta);
            }
            body.getEquipment().setHelmet(head);
            bodyCountdownSeconds.put(player.getUniqueId(), 15);
            body.getPersistentDataContainer().set(
                    BODY_VICTIM,
                    PersistentDataType.STRING,
                    player.getUniqueId().toString());
            return new Body(
                    player.getUniqueId(),
                    player.getName(),
                    body,
                    gameTick + BODY_DELAY_TICKS);
        }

        private void lockPlayer(Player player) {
            clearPersistedGhostState(player);
            player.setGameMode(GameMode.SPECTATOR);
            player.setSpectatorTarget(null);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!viewer.equals(player))
                    viewer.hidePlayer(plugin, player);
            }
        }

        private void tickBodyCountdowns() {
            for (Body body : bodies.values()) {
                int seconds = Math.max(
                        0,
                        (body.readyAtTick() - gameTick + 19) / 20);
                if (bodyCountdownSeconds.getOrDefault(
                        body.victimId(),
                        -1) == seconds)
                    continue;
                String status = seconds == 0
                        ? "Reportable"
                        : "Reportable in " + seconds + "s";
                body.entity().setCustomName(
                        body.victimName() + " - " + status);
                bodyCountdownSeconds.put(body.victimId(), seconds);
            }
        }

        private boolean isBodyEntity(Entity entity) {
            return entity
                    .getPersistentDataContainer()
                    .has(BODY_VICTIM, PersistentDataType.STRING);
        }

        private boolean isLocked(Player player) {
            UUID id = player.getUniqueId();
            return (started &&
                    participants.contains(id) &&
                    PLAYER_LOBBIES.get(id) == this &&
                    !waitingForNextRound.contains(id) &&
                    (deadPlayers.contains(id) || sterilizedPlayers.contains(id)));
        }

        private boolean isGhost(UUID playerId) {
            return deadPlayers.contains(playerId) ||
                    sterilizedPlayers.contains(playerId);
        }

        private boolean hasGlobalVision(Player player) {
            ContainmentAlignment alignment = alignmentOf(player);
            return isMatchParticipant(player) &&
                    alignment != ContainmentAlignment.SCIENTIST &&
                    (isGhost(player.getUniqueId()) ||
                            alignment == ContainmentAlignment.INFECTED ||
                            alignment == ContainmentAlignment.THIRD_PARTY);
        }

        private boolean shouldLimitVisibility(Player viewer) {
            if (!isMatchParticipant(viewer) || !isAliveParticipant(viewer)) {
                return false;
            }
            return !rolesAssigned ||
                    alignmentOf(viewer) == ContainmentAlignment.SCIENTIST;
        }

        /**
         * Entities line of sight may hide: players, creatures, bodies and
         * projectiles in flight. Static decoration (item frames, paintings,
         * displays, decorative armor stands) is always visible.
         */
        private boolean isLineOfSightRelevant(Entity entity) {
            if (entity instanceof Player)
                return true;
            if (entity instanceof Trident)
                return false;
            if (entity instanceof ArmorStand)
                return isBodyEntity(entity);
            if (entity instanceof LivingEntity)
                return true;
            if (entity instanceof AbstractArrow arrow)
                return !arrow.isInBlock();
            return entity instanceof Projectile;
        }

        private boolean isPreGameLobbyPlayer(Player player) {
            return !started &&
                    PLAYER_LOBBIES.get(player.getUniqueId()) == this;
        }

        private boolean isMatchParticipant(Player player) {
            return (isGameParticipant(player) &&
                    player.getWorld().equals(mapWorld));
        }

        private boolean isGameParticipant(Player player) {
            UUID id = player.getUniqueId();
            return (started &&
                    participants.contains(id) &&
                    PLAYER_LOBBIES.get(id) == this);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onBodyInteract(PlayerInteractAtEntityEvent event) {
            if (!started || !(event.getRightClicked() instanceof ArmorStand body)) {
                return;
            }
            String victimString = body
                    .getPersistentDataContainer()
                    .get(BODY_VICTIM, PersistentDataType.STRING);
            if (victimString == null)
                return;
            UUID victimId;
            try {
                victimId = UUID.fromString(victimString);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning(
                        "Ignoring Containment body with invalid player UUID: " +
                                victimString);
                return;
            }
            Body record = bodies.get(victimId);
            if (record == null || !isAliveParticipant(event.getPlayer())) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(true);
            Player interactor = event.getPlayer();
            boolean canMedicRevive = roles.get(interactor.getUniqueId()) == ContainmentRole.MEDICAL_SCIENTIST &&
                    !usedMedicalRevive.contains(interactor.getUniqueId()) &&
                    !interactor.isSneaking();
            if (gameTick < record.readyAtTick()) {
                if (canMedicRevive) {
                    revivePlayer(interactor, record);
                    return;
                }
                int seconds = (record.readyAtTick() - gameTick + 19) / 20;
                interactor.sendMessage(
                        Component.text(
                                "The body can't be reported for " +
                                        seconds +
                                        " more seconds.",
                                NamedTextColor.YELLOW));
                return;
            }
            startMeeting(interactor, record);
        }

        private void revivePlayer(Player medic, Body body) {
            Player revived = Bukkit.getPlayer(body.victimId());
            if (revived == null) {
                medic.sendMessage(
                        Component.text(
                                "That player is no longer online.",
                                NamedTextColor.RED));
                return;
            }
            usedMedicalRevive.add(medic.getUniqueId());
            Location reviveLocation = body.entity().getLocation();
            bodies.remove(body.victimId());
            bodyCountdownSeconds.remove(body.victimId());
            body.entity().remove();
            deadPlayers.remove(body.victimId());
            if (roles.get(body.victimId()) == ContainmentRole.PSYCOPATH) {
                ensurePsycopathTarget(body.victimId());
            }
            if (revived.getGameMode() == GameMode.SPECTATOR) {
                revived.setSpectatorTarget(null);
            }
            revived.setGameMode(GameMode.ADVENTURE);
            revived.setFlying(false);
            revived.setInvisible(
                    originalInvisible.getOrDefault(body.victimId(), false));
            revived.setInvulnerable(
                    originalInvulnerable.getOrDefault(body.victimId(), false));
            clearPersistedGhostState(revived);
            Set<UUID> hiddenFrom = originallyHiddenFrom.getOrDefault(
                    body.victimId(),
                    Set.of());
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!hiddenFrom.contains(viewer.getUniqueId())) {
                    viewer.showPlayer(plugin, revived);
                }
            }
            revived.setHealth(
                    revived.getAttribute(Attribute.MAX_HEALTH).getValue());
            revived.teleport(reviveLocation);
            updateFactionGlows();
            broadcast(
                    Component.text(
                            revived.getName() + " was revived by " + medic.getName() + ".",
                            NamedTextColor.GREEN));
            checkWinConditions();
        }

        private void startMeeting(Player reporter, Body reportedBody) {
            List<String> otherBodyNames = bodies.values()
                    .stream()
                    .filter(body ->
                            !body.victimId().equals(reportedBody.victimId()))
                    .map(body -> playerName(body.victimId()))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
            for (Body body : bodies.values())
                body.entity().remove();
            bodies.clear();
            bodyCountdownSeconds.clear();
            suspiciousTrailUntil.clear();
            lastTrailLocations.clear();
            suspiciousTrail.clear();
            meeting = true;
            meetingTicksRemaining = voteDurationSeconds * 20;
            voteBar = Bukkit.createBossBar(
                    "Voting ends in 00:" + String.format("%02d", voteDurationSeconds),
                    BarColor.PURPLE,
                    BarStyle.SOLID);
            for (Player player : mapWorld.getPlayers())
                voteBar.addPlayer(player);
            updateVoteBar();
            votes.clear();
            meetingReturnLocations.clear();
            map.openMeetingRoom(mapWorld);
            setNameTagsVisible(true);
            Location meetingSpawn = map.meetingRoomSpawn(mapWorld);
            boolean allPlayersTeleported = true;
            for (Player player : alivePlayers()) {
                meetingReturnLocations.put(
                        player.getUniqueId(),
                        player.getLocation().clone());
                if (!player.teleport(meetingSpawn)) {
                    allPlayersTeleported = false;
                }
            }
            if (allPlayersTeleported) {
                map.closeMeetingRoom(mapWorld);
            } else {
                plugin.getLogger().warning(
                        "Could not teleport every Containment player into the meeting room; leaving its door open.");
            }
            broadcast(
                    Component.text(
                            reporter.getName() +
                                    " reported " +
                                    playerName(reportedBody.victimId()) +
                                    ". " +
                                    (otherBodyNames.isEmpty()
                                            ? "No other bodies were reported. "
                                            : "Other bodies reported: " +
                                                    String.join(", ", otherBodyNames) +
                                                    ". ") +
                                    "Voting is open for " +
                                    voteDurationSeconds +
                                    " seconds.",
                            NamedTextColor.GOLD));
            for (Player player : alivePlayers()) {
                if (roles.get(player.getUniqueId()) == ContainmentRole.HEAD_SCIENTIST &&
                        !usedHeadScientistAbility.contains(player.getUniqueId())) {
                    player.getInventory().setItem(
                            7,
                            createActionItem(
                                    Material.NETHER_STAR,
                                    "Force Sterilization",
                                    "head_scientist"));
                }
                giveVoteItem(player);
            }
        }

        private void resolveMeeting() {
            meeting = false;
            meetingTicksRemaining = 0;
            if (voteBar != null) {
                voteBar.removeAll();
                voteBar = null;
            }
            setNameTagsVisible(false);
            for (Player player : getPlayers()) {
                removeActionItems(player, "vote");
            }
            for (Player player : alivePlayers()) {
                if (roles.get(player.getUniqueId()) == ContainmentRole.HEAD_SCIENTIST)
                    player.getInventory().setItem(7, null);
            }

            Map<UUID, Integer> counts = new HashMap<>();
            Map<UUID, List<UUID>> votesByTarget = new HashMap<>();
            List<UUID> skippedVotes = new ArrayList<>();
            for (Map.Entry<UUID, UUID> entry : votes.entrySet()) {
                UUID voterId = entry.getKey();
                UUID targetId = entry.getValue();
                if (deadPlayers.contains(voterId) ||
                        sterilizedPlayers.contains(voterId))
                    continue;
                if (targetId == null) {
                    if (participants.contains(voterId)) {
                        skippedVotes.add(voterId);
                    }
                    continue;
                }
                if (!participants.contains(targetId) ||
                        deadPlayers.contains(targetId) ||
                        sterilizedPlayers.contains(targetId))
                    continue;
                int weight = roles.get(voterId) == ContainmentRole.GOVERNOR
                        ? 2
                        : 1;
                counts.merge(targetId, weight, Integer::sum);
                votesByTarget.computeIfAbsent(
                        targetId,
                        ignored -> new ArrayList<>()).add(voterId);
            }

            broadcastVoteResults(votesByTarget, skippedVotes);

            UUID sterilized = uniqueHighestVote(counts);
            if (sterilized == null) {
                broadcast(
                        Component.text(
                                "No one was sterilized.",
                                NamedTextColor.YELLOW));
            } else {
                sterilizePlayer(sterilized, true);
                if (resolveSterilizationVictory(sterilized)) {
                    return;
                }
            }

            for (Map.Entry<UUID, Location> entry : meetingReturnLocations.entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player != null && isAliveParticipant(player)) {
                    player.teleport(entry.getValue());
                }
            }
            meetingReturnLocations.clear();
            map.openMeetingRoom(mapWorld);
            applyPostMeetingAbilityGrace();
            checkWinConditions();
        }

        private void broadcastVoteResults(
                Map<UUID, List<UUID>> votesByTarget,
                List<UUID> skippedVotes) {
            List<UUID> targets = new ArrayList<>(votesByTarget.keySet());
            targets.sort(Comparator.comparing(
                    this::playerName,
                    String.CASE_INSENSITIVE_ORDER));
            for (UUID targetId : targets) {
                List<UUID> voters = votesByTarget.get(targetId);
                voters.sort(Comparator.comparing(
                        this::playerName,
                        String.CASE_INSENSITIVE_ORDER));
                TextComponent.Builder result = Component.text()
                        .append(playerNameComponent(targetId))
                        .append(Component.text(": ", NamedTextColor.GRAY));
                if (revealVotes) {
                    appendVoterNames(result, voters);
                } else {
                    result.append(Component.text(
                            voters.size() + " " +
                                    (voters.size() == 1 ? "player" : "players"),
                            NamedTextColor.GRAY));
                }
                broadcast(result.build());
            }

            if (!skippedVotes.isEmpty()) {
                skippedVotes.sort(Comparator.comparing(
                        this::playerName,
                        String.CASE_INSENSITIVE_ORDER));
                TextComponent.Builder result = Component.text()
                        .append(Component.text("skip", NamedTextColor.GRAY))
                        .append(Component.text(": ", NamedTextColor.GRAY));
                if (revealVotes) {
                    appendVoterNames(result, skippedVotes);
                } else {
                    result.append(Component.text(
                            skippedVotes.size() + " " +
                                    (skippedVotes.size() == 1 ? "player" : "players"),
                            NamedTextColor.GRAY));
                }
                broadcast(result.build());
            }
        }

        private void appendVoterNames(
                TextComponent.Builder result,
                List<UUID> voterIds) {
            for (int i = 0; i < voterIds.size(); i++) {
                if (i > 0) {
                    result.append(Component.text(", ", NamedTextColor.GRAY));
                }
                result.append(playerNameComponent(voterIds.get(i)));
            }
        }

        private Component playerNameComponent(UUID playerId) {
            String name = playerName(playerId);
            DyeColor color = playerColors.get(playerId);
            return color == null
                    ? Component.text(name, NamedTextColor.GRAY)
                    : Component.text(name, colorFor(color));
        }

        private String playerName(UUID playerId) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                return player.getName();
            }
            String name = Bukkit.getOfflinePlayer(playerId).getName();
            return name == null ? "Unknown" : name;
        }

        private void applyPostMeetingAbilityGrace() {
            int readyAt = gameTick + POST_MEETING_ABILITY_GRACE_TICKS;
            for (Player player : alivePlayers()) {
                ContainmentRole role = roles.get(player.getUniqueId());
                if (role == null ||
                        role.alignment() != ContainmentAlignment.INFECTED)
                    continue;
                abilityReadyAt.merge(
                        player.getUniqueId(),
                        readyAt,
                        Math::max);
            }
        }

        private UUID uniqueHighestVote(Map<UUID, Integer> counts) {
            if (counts.isEmpty())
                return null;
            int max = Collections.max(counts.values());
            List<UUID> leaders = counts
                    .entrySet()
                    .stream()
                    .filter(entry -> entry.getValue() == max)
                    .map(Map.Entry::getKey)
                    .toList();
            return leaders.size() == 1 ? leaders.getFirst() : null;
        }

        private void sterilizePlayer(UUID playerId, boolean byVote) {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !isAliveParticipant(player))
                return;
            sterilizedPlayers.add(playerId);
            if (taskManager != null)
                taskManager.fail(playerId);
            lockPlayer(player);
            updateFactionGlows();
            Component sterilizedName = revealVotes
                    ? playerNameComponent(playerId)
                    : Component.text(player.getName(), NamedTextColor.RED);
            broadcast(
                    Component.text()
                            .append(sterilizedName)
                            .append(Component.text(
                                    " was sterilized.",
                                    NamedTextColor.RED))
                            .build());
        }

        private void setNameTagsVisible(boolean visible) {
            OptionStatus option = visible ? OptionStatus.ALWAYS : OptionStatus.NEVER;
            for (Team team : nameTeams.values()) {
                team.setOption(Option.NAME_TAG_VISIBILITY, option);
            }
        }

        @Override
        public void onDestroy() {
            managerShuttingDown = true;
            endGame(null, false);
            restoreRemainingPlayerTeams();
            destroyTaskManager();
            if (minimap != null) {
                minimap.destroy();
                minimap = null;
            }
            GlobalTablistManager.removeTablistHandler(world.getName());
            GlobalTablistManager.removeTablistHandler(mapWorldName);
            GlobalScoreboardManager.removeBoardHandler(world.getName());
            GlobalScoreboardManager.removeBoardHandler(mapWorldName);
            WORLD_LOBBIES.remove(world.getName(), this);
            WORLD_LOBBIES.remove(mapWorldName, this);
            for (Player player : getPlayers()) {
                PLAYER_LOBBIES.remove(player.getUniqueId(), this);
                restoreLobbyPlayerVisibility(player);
            }
            updateLobbyTabVisibility();
            lineOfSight.clear();
            // Clears leftovers and unloads the map world once any running paste ends.
            mapStage.destroy();
            mapWorld = null;
            org.bukkit.event.HandlerList.unregisterAll(this);
        }

        @Override
        public void onManagerShutdown() {
            managerShuttingDown = true;
            cancelStartCountdown();
        }

        private void giveHostItem(Player player) {
            ItemStack item = new ItemStack(Material.COMPARATOR);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(
                    Component.text("Containment Settings", NamedTextColor.GOLD));
            meta.getPersistentDataContainer().set(
                    MENU_ACTION,
                    PersistentDataType.STRING,
                    "settings");
            item.setItemMeta(meta);
            player.getInventory().setItem(8, item);
        }

        private void giveSettingsViewItem(Player player) {
            player.getInventory().setItem(
                    8,
                    createActionItem(
                            Material.COMPARATOR,
                            "Containment Settings (View)",
                            "settings_view"));
        }

        private void giveKitSelectionItem(Player player) {
            player.getInventory().setItem(
                    7,
                    createActionItem(
                            Material.CHEST,
                            "Choose Containment Kit",
                            "kit_select"));
        }

        private void openKitMenu(Player player) {
            if (started || PLAYER_LOBBIES.get(player.getUniqueId()) != this) {
                return;
            }
            List<ContainmentKit> kits = ContainmentKits.all();
            if (kits.isEmpty()) {
                player.sendMessage(
                        Component.text(
                                "No kits are configured for the " +
                                        map.id() +
                                        " map yet.",
                                NamedTextColor.RED));
                return;
            }
            ContainmentMenu menu = new ContainmentMenu(
                    this,
                    MenuKind.KIT_SELECTION,
                    54,
                    Component.text("Choose a Containment Kit", NamedTextColor.BLACK));
            menu.kits = kits;
            for (int slot = 0; slot < kits.size() && slot < 45; slot++) {
                ContainmentKit kit = kits.get(slot);
                try {
                    ItemStack icon = kit.getIcon();
                    ItemMeta meta = icon.getItemMeta();
                    meta.displayName(
                            Component.text(kit.name(), NamedTextColor.GOLD));
                    meta.lore(
                            List.of(
                                    Component.text(
                                            kit.description(),
                                            NamedTextColor.GRAY),
                                    Component.text("Click to select", NamedTextColor.GREEN)));
                    icon.setItemMeta(meta);
                    menu.inventory.setItem(slot, icon);
                } catch (IllegalStateException exception) {
                    plugin.getLogger().severe(exception.getMessage());
                    player.sendMessage(
                            Component.text(
                                    "A kit shulker is missing or invalid. Please notify an administrator.",
                                    NamedTextColor.RED));
                    return;
                }
            }
            setMenuItem(
                    menu.inventory,
                    49,
                    Material.CLOCK,
                    "Random Kit",
                    "Receive a random configured kit when the match starts");
            player.openInventory(menu.inventory);
        }

        private void openSettings(Player player) {
            openSettings(player, false);
        }

        private void openSettings(Player player, boolean readOnly) {
            if (started ||
                    PLAYER_LOBBIES.get(player.getUniqueId()) != this ||
                    (!readOnly && !isHost(player)))
                return;
            ContainmentMenu menu = new ContainmentMenu(
                    this,
                    MenuKind.SETTINGS,
                    54,
                    Component.text(
                            readOnly
                                    ? "Containment Lobby Settings (View Only)"
                                    : "Containment Host Settings",
                            NamedTextColor.BLACK));
            menu.readOnly = readOnly;
            int slot = 0;
            for (ContainmentRole role : ContainmentRole.values()) {
                ItemStack item = new ItemStack(role.icon());
                ItemMeta meta = item.getItemMeta();
                meta.displayName(
                        Component.text(role.displayName(), NamedTextColor.YELLOW));
                boolean enabled = role == ContainmentRole.SCIENTIST ||
                        enabledRoles.contains(role);
                meta.lore(
                        List.of(
                                Component.text(
                                        role == ContainmentRole.SCIENTIST
                                                ? "Always available"
                                                : enabled
                                                        ? readOnly
                                                                ? "Enabled"
                                                                : "Enabled - click to disable"
                                                        : readOnly
                                                                ? "Disabled"
                                                                : "Disabled - click to enable",
                                        enabled ? NamedTextColor.GREEN : NamedTextColor.RED),
                                Component.text(
                                        "Alignment: " + role.alignment().name(),
                                        NamedTextColor.GRAY)));
                item.setItemMeta(meta);
                menu.inventory.setItem(slot++, item);
            }

            setMenuItem(
                    menu.inventory,
                    20,
                    Material.RED_DYE,
                    "Fewer Infected",
                    "Current: " +
                            requestedCount(ContainmentAlignment.INFECTED) +
                            (readOnly ? "" : " - click to decrease"));
            setMenuItem(
                    menu.inventory,
                    22,
                    Material.REDSTONE,
                    "Infected count",
                    "Current: " + requestedCount(ContainmentAlignment.INFECTED));
            setMenuItem(
                    menu.inventory,
                    24,
                    Material.GLOWSTONE_DUST,
                    "More Infected",
                    "Current: " +
                            requestedCount(ContainmentAlignment.INFECTED) +
                            (readOnly ? "" : " - click to increase"));
            setMenuItem(
                    menu.inventory,
                    29,
                    Material.PURPLE_DYE,
                    "Fewer Third Parties",
                    "Current: " +
                            requestedCount(ContainmentAlignment.THIRD_PARTY) +
                            (readOnly ? "" : " - click to decrease"));
            setMenuItem(
                    menu.inventory,
                    31,
                    Material.AMETHYST_SHARD,
                    "Third-party count",
                    "Current: " +
                            requestedCount(ContainmentAlignment.THIRD_PARTY));
            setMenuItem(
                    menu.inventory,
                    33,
                    Material.GLOWSTONE_DUST,
                    "More Third Parties",
                    "Current: " +
                            requestedCount(ContainmentAlignment.THIRD_PARTY) +
                            (readOnly ? "" : " - click to increase"));
            setMenuItem(
                    menu.inventory,
                    40,
                    Material.CLOCK,
                    "Vote duration",
                    voteDurationSeconds +
                            " seconds" +
                            (readOnly ? "" : " - click to cycle"));
            setMenuItem(
                    menu.inventory,
                    41,
                    Material.OAK_SIGN,
                    "Vote visibility",
                    (revealVotes ? "Shown after voting" : "Hidden by default") +
                            (readOnly ? "" : " - click to toggle"));
            setMenuItem(
                    menu.inventory,
                    42,
                    Material.CLOCK,
                    "Game duration",
                    gameDurationMinutes +
                            " minutes" +
                            (readOnly ? "" : " - click to cycle"));
            if (!readOnly) {
                setMenuItem(
                        menu.inventory,
                        49,
                        Material.LIME_CONCRETE,
                        "Start Containment",
                        getPlayers().size() + " players in this lobby");
            }
            player.openInventory(menu.inventory);
        }

        private void setMenuItem(
                Inventory inventory,
                int slot,
                Material material,
                String name,
                String lore) {
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text(name, NamedTextColor.YELLOW));
            meta.lore(List.of(Component.text(lore, NamedTextColor.GRAY)));
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
        }

        private void openVoteMenu(Player voter, boolean forceSterilization) {
            if (!meeting || !isAliveParticipant(voter))
                return;
            ContainmentMenu menu = new ContainmentMenu(
                    this,
                    forceSterilization ? MenuKind.FORCE_VOTE : MenuKind.VOTE,
                    54,
                    Component.text(
                            forceSterilization
                                    ? "Choose a player to sterilize"
                                    : "Containment Vote",
                            NamedTextColor.BLACK));
            List<Player> candidates = alivePlayers();
            menu.targets = candidates.stream().map(Player::getUniqueId).toList();
            int slot = 0;
            for (Player candidate : candidates) {
                if (slot >= 45)
                    break;
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                ItemMeta meta = head.getItemMeta();
                meta.displayName(playerLabel(candidate));
                if (meta instanceof org.bukkit.inventory.meta.SkullMeta skullMeta) {
                    skullMeta.setOwnerProfile(candidate.getPlayerProfile());
                }
                meta.lore(
                        List.of(Component.text("Click to select", NamedTextColor.GRAY)));
                head.setItemMeta(meta);
                menu.inventory.setItem(slot++, head);
            }
            if (!forceSterilization) {
                setMenuItem(
                        menu.inventory,
                        49,
                        Material.GRAY_DYE,
                        "Skip / no vote",
                        "Skip counts as no vote");
                if (roles.get(voter.getUniqueId()) == ContainmentRole.HEAD_SCIENTIST &&
                        !usedHeadScientistAbility.contains(voter.getUniqueId())) {
                    setMenuItem(
                            menu.inventory,
                            53,
                            Material.NETHER_STAR,
                            "Force Sterilization",
                            "Choose a player for the one-time ability");
                }
            }
            voter.openInventory(menu.inventory);
        }

        private Component playerLabel(Player player) {
            DyeColor color = playerColors.get(player.getUniqueId());
            if (color == null) {
                return Component.text(
                        "[unknown] " + player.getName(),
                        NamedTextColor.WHITE);
            }
            return Component.text(
                            "[" + color.name().toLowerCase().replace('_', ' ') + "] ",
                            colorFor(color))
                    .append(Component.text(player.getName(), colorFor(color)));
        }

        private final Map<UUID, DyeColor> playerColors = new HashMap<>();

        @EventHandler
        public void onMenuClick(InventoryClickEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (!(top.getHolder() instanceof ContainmentMenu menu))
                return;
            if (menu.lobby != this)
                return;
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player))
                return;
            if (event.getRawSlot() < 0 || event.getRawSlot() >= top.getSize()) {
                return;
            }

            if (menu.kind == MenuKind.SETTINGS) {
                if (menu.readOnly ||
                        !isHost(player) ||
                        started ||
                        PLAYER_LOBBIES.get(player.getUniqueId()) != this)
                    return;
                handleSettingsClick(player, event.getRawSlot());
                return;
            }

            if (menu.kind == MenuKind.KIT_SELECTION) {
                if (started ||
                        PLAYER_LOBBIES.get(player.getUniqueId()) != this)
                    return;
                int slot = event.getRawSlot();
                if (slot == 49) {
                    kitSelections.remove(player.getUniqueId());
                    randomKitSelections.add(player.getUniqueId());
                    player.closeInventory();
                    player.sendMessage(
                            Component.text(
                                    "You will receive a random kit when the match starts.",
                                    NamedTextColor.GREEN));
                    return;
                }
                if (slot >= menu.kits.size())
                    return;
                ContainmentKit kit = menu.kits.get(slot);
                kitSelections.put(player.getUniqueId(), kit.id());
                randomKitSelections.remove(player.getUniqueId());
                player.closeInventory();
                player.sendMessage(
                        Component.text(
                                "Selected kit: " + kit.name(),
                                NamedTextColor.GREEN));
                return;
            }

            if (menu.kind == MenuKind.DISGUISE) {
                if (!isAliveParticipant(player) || meeting)
                    return;
                int slot = event.getRawSlot();
                if (slot < 0 || slot >= menu.targets.size())
                    return;
                applyDisguise(player, menu.targets.get(slot));
                player.closeInventory();
                return;
            }

            if (!isAliveParticipant(player) || !meeting)
                return;
            int slot = event.getRawSlot();
            if (menu.kind == MenuKind.VOTE && slot == 49) {
                votes.put(player.getUniqueId(), null);
                player.closeInventory();
                player.sendMessage(
                        Component.text("You skipped this vote.", NamedTextColor.GRAY));
                return;
            }
            if (menu.kind == MenuKind.VOTE &&
                    slot == 53 &&
                    roles.get(player.getUniqueId()) == ContainmentRole.HEAD_SCIENTIST &&
                    !usedHeadScientistAbility.contains(player.getUniqueId())) {
                openVoteMenu(player, true);
                return;
            }
            int targetIndex = slot;
            if (targetIndex < 0 || targetIndex >= menu.targets.size())
                return;
            UUID targetId = menu.targets.get(targetIndex);
            if (menu.kind == MenuKind.FORCE_VOTE) {
                if (roles.get(player.getUniqueId()) != ContainmentRole.HEAD_SCIENTIST ||
                        !usedHeadScientistAbility.add(player.getUniqueId()))
                    return;
                player.closeInventory();
                sterilizePlayer(targetId, true);
                player.getInventory().setItem(7, null);
                if (resolveSterilizationVictory(targetId)) {
                    return;
                }
                checkWinConditions(true);
                return;
            }
            votes.put(player.getUniqueId(), targetId);
            player.closeInventory();
            player.sendMessage(
                    Component.text("Your vote has been recorded.", NamedTextColor.GREEN));
        }

        @EventHandler
        public void onSettingsMenuDrag(InventoryDragEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (top.getHolder() instanceof ContainmentMenu menu &&
                    menu.lobby == this &&
                    menu.kind == MenuKind.SETTINGS)
                event.setCancelled(true);
        }

        private void handleSettingsClick(Player player, int slot) {
            ContainmentRole[] rolesInMenu = ContainmentRole.values();
            if (slot < rolesInMenu.length) {
                ContainmentRole role = rolesInMenu[slot];
                if (role != ContainmentRole.SCIENTIST) {
                    if (!enabledRoles.add(role))
                        enabledRoles.remove(role);
                    clampRequestedCounts();
                }
            } else if (slot == 20) {
                adjustRequestedCount(ContainmentAlignment.INFECTED, -1);
            } else if (slot == 24) {
                adjustRequestedCount(ContainmentAlignment.INFECTED, 1);
            } else if (slot == 29) {
                adjustRequestedCount(ContainmentAlignment.THIRD_PARTY, -1);
            } else if (slot == 33) {
                adjustRequestedCount(ContainmentAlignment.THIRD_PARTY, 1);
            } else if (slot == 40) {
                voteDurationSeconds = switch (voteDurationSeconds) {
                    case 30 -> 45;
                    case 45 -> 60;
                    default -> 30;
                };
            } else if (slot == 41) {
                revealVotes = !revealVotes;
            } else if (slot == 42) {
                gameDurationMinutes = switch (gameDurationMinutes) {
                    case 6 -> 8;
                    case 8 -> 10;
                    case 10 -> 12;
                    case 12 -> 6;
                    default -> throw new IllegalStateException(
                            "Invalid Containment game duration: " +
                                    gameDurationMinutes);
                };
            } else if (slot == 49) {
                player.closeInventory();
                startGame(player);
                return;
            }
            openSettings(player);
        }

        private void adjustRequestedCount(
                ContainmentAlignment alignment,
                int amount) {
            int max = enabledRoles
                    .stream()
                    .filter(role -> role.alignment() == alignment)
                    .toList()
                    .size();
            int requested = requestedCount(alignment) + amount;
            requestedCounts.put(alignment, Math.max(0, Math.min(max, requested)));
        }

        private void clampRequestedCounts() {
            for (ContainmentAlignment alignment : List.of(
                    ContainmentAlignment.INFECTED,
                    ContainmentAlignment.THIRD_PARTY)) {
                int max = enabledRoles
                        .stream()
                        .filter(role -> role.alignment() == alignment)
                        .toList()
                        .size();
                requestedCounts.put(
                        alignment,
                        Math.min(requestedCount(alignment), max));
            }
        }

        private int requestedCount(ContainmentAlignment alignment) {
            return requestedCounts.getOrDefault(alignment, 0);
        }

        private boolean isHost(Player player) {
            return player.getUniqueId().equals(hostId);
        }

        private boolean forceHost(Player player) {
            if (!player.isOp()) {
                player.sendMessage(
                        Component.text(
                                "Only operators can force themselves to become the host.",
                                NamedTextColor.RED));
                return false;
            }
            if (isHost(player)) {
                player.sendMessage(
                        Component.text(
                                "You are already the Containment host.",
                                NamedTextColor.YELLOW));
                return true;
            }

            Player previousHost = hostId == null ? null : Bukkit.getPlayer(hostId);
            if (previousHost != null) {
                removeActionItems(previousHost, "settings");
                giveSettingsViewItem(previousHost);
                previousHost.sendMessage(
                        Component.text(
                                player.getName() + " is now the Containment host.",
                                NamedTextColor.YELLOW));
            }
            hostId = player.getUniqueId();
            giveHostItem(player);
            player.sendMessage(
                    Component.text(
                            "You are now the Containment host for this lobby.",
                            NamedTextColor.GOLD));
            return true;
        }

        private boolean forceTask(Player player, String taskId) {
            if (
                    !started ||
                    !rolesAssigned ||
                    meeting ||
                    !isAliveParticipant(player) ||
                    taskManager == null) {
                player.sendMessage(
                        Component.text(
                                "You must be alive in an active Containment round to force a task.",
                                NamedTextColor.RED));
                return false;
            }

            switch (taskManager.forceAssign(player, taskId)) {
                case ASSIGNED -> player.sendMessage(
                        Component.text(
                                "Assigned task ID: " + taskId,
                                NamedTextColor.GREEN));
                case PLAYER_ALREADY_HAS_TASK -> {
                    player.sendMessage(
                            Component.text(
                                    "You already have an active task.",
                                    NamedTextColor.RED));
                    return false;
                }
                case TASK_UNAVAILABLE -> {
                    player.sendMessage(
                            Component.text(
                                    "That task is unavailable because it is already assigned, completed, or unknown.",
                                    NamedTextColor.RED));
                    return false;
                }
                case PLAYER_NOT_IN_MAP, NOT_RUNNING -> {
                    player.sendMessage(
                            Component.text(
                                    "The task manager is not active for this map.",
                                    NamedTextColor.RED));
                    return false;
                }
            }
            return true;
        }

        private List<String> availableTaskIds(Player player) {
            if (
                    taskManager == null ||
                            !rolesAssigned ||
                            meeting ||
                            !isAliveParticipant(player) ||
                            taskManager.taskInfoFor(player.getUniqueId()).isPresent()) {
                return List.of();
            }
            return taskManager.availableTaskIds();
        }

        private void startGame(Player host) {
            if (!isHost(host) || started || startPending)
                return;
            if (!validateStartRequirements(host))
                return;
            // Paste the map in the background while the countdown runs.
            try {
                mapStage.prepare();
            } catch (RuntimeException exception) {
                reportMapPreparationFailure(host, exception);
                return;
            }
            mapWorld = mapStage.world();

            startPending = true;
            startCountdownTicksRemaining = START_COUNTDOWN_TICKS;
            startCountdownBar = Bukkit.createBossBar(
                    "Containment starts in 00:05",
                    BarColor.YELLOW,
                    BarStyle.SOLID);
            for (Player player : getPlayers())
                startCountdownBar.addPlayer(player);
            updateStartCountdownBar();
            broadcast(
                    Component.text(
                            "Containment starts in 5 seconds.",
                            NamedTextColor.YELLOW));
        }

        private boolean validateStartRequirements(Player host) {
            List<Player> roster = getPlayers();
            if (roster.size() < 3) {
                host.sendMessage(
                        Component.text(
                                "At least 3 players are required to start Containment.",
                                NamedTextColor.RED));
                return false;
            }
            if (requestedCount(ContainmentAlignment.INFECTED) == 0) {
                host.sendMessage(
                        Component.text(
                                "Enable at least one Infected role and set the Infected count above zero.",
                                NamedTextColor.RED));
                return false;
            }
            return true;
        }

        private void tickStartCountdown() {
            if (!startPending)
                return;
            Player host = hostId == null ? null : Bukkit.getPlayer(hostId);
            if (host == null || !isHost(host)) {
                cancelStartCountdown();
                return;
            }

            if (startCountdownTicksRemaining > 0)
                startCountdownTicksRemaining--;
            if (startCountdownTicksRemaining > 0) {
                updateStartCountdownBar();
                return;
            }
            // Countdown over: begin as soon as the background paste is done.
            switch (mapStage.state()) {
                case READY -> {
                    cancelStartCountdown();
                    beginGame(host);
                }
                case PREPARING -> updateStartCountdownBar();
                default -> {
                    cancelStartCountdown();
                    reportMapPreparationFailure(host, mapStage.lastFailure());
                }
            }
        }

        private void updateStartCountdownBar() {
            if (startCountdownBar == null)
                return;
            if (startCountdownTicksRemaining <= 0) {
                setBarTitle(startCountdownBar, "Preparing the map...");
                setBarProgress(startCountdownBar, 1);
                return;
            }
            int seconds = (startCountdownTicksRemaining + 19) / 20;
            setBarTitle(
                    startCountdownBar,
                    String.format("Containment starts in 00:%02d", seconds));
            setBarProgress(
                    startCountdownBar,
                    (double) startCountdownTicksRemaining / START_COUNTDOWN_TICKS);
        }

        private void cancelStartCountdown() {
            startPending = false;
            startCountdownTicksRemaining = 0;
            if (startCountdownBar != null) {
                startCountdownBar.removeAll();
                startCountdownBar = null;
            }
        }

        private void beginGame(Player host) {
            if (!isHost(host) || started)
                return;
            if (!validateStartRequirements(host))
                return;
            if (!mapStage.isReady()) {
                host.sendMessage(
                        Component.text(
                                "The Containment map is not ready yet.",
                                NamedTextColor.RED));
                return;
            }
            mapWorld = mapStage.world();
            List<Player> roster = getPlayers();

            List<ContainmentKit> availableKits = ContainmentKits.all();
            if (availableKits.isEmpty()) {
                host.sendMessage(
                        Component.text(
                                "No kits are configured for " +
                                        map.id() +
                                        "; players will start without kit items.",
                                NamedTextColor.YELLOW));
            }
            Map<String, Map<Integer, ItemStack>> kitContents = new HashMap<>();
            try {
                for (ContainmentKit kit : availableKits) {
                    kitContents.put(kit.id(), kit.getItems());
                }
            } catch (IllegalStateException exception) {
                plugin.getLogger().severe(exception.getMessage());
                host.sendMessage(
                        Component.text(
                                "Containment could not start because a kit shulker is missing or invalid.",
                                NamedTextColor.RED));
                return;
            }
            try {
                taskManager = new ContainmentTaskManager(
                        plugin,
                        mapWorld,
                        map.bounds(),
                        map.taskPools(),
                        () -> ThreadLocalRandom.current().nextInt(
                                ContainmentTaskManager.MIN_ASSIGNMENT_INTERVAL_TICKS,
                                ContainmentTaskManager.MAX_ASSIGNMENT_INTERVAL_TICKS + 1),
                        percentage -> {
                            int ticksToRemove = Math.max(
                                    (int) Math.round(
                                            roundTicksRemaining * percentage),
                                    (int) Math.round(
                                            MINIMUM_ELEVATOR_TIMER_REDUCTION_TICKS *
                                                    percentage));
                            roundTicksRemaining = Math.max(
                                    0,
                                    roundTicksRemaining - ticksToRemove);
                        },
                        percentage -> {
                            int ticksToAdd = Math.max(
                                    (int) Math.round(
                                            roundTicksRemaining * percentage),
                                    (int) Math.round(
                                            MINIMUM_ELEVATOR_TIMER_REDUCTION_TICKS *
                                                    percentage));
                            roundTicksRemaining += ticksToAdd;
                        });
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().severe(
                        "Could not configure Containment tasks for " +
                                map.id() +
                                ": " +
                                exception.getMessage());
                host.sendMessage(
                        Component.text(
                                "Containment could not start because its task configuration is invalid.",
                                NamedTextColor.RED));
                return;
            }
            if (minimap == null) {
                minimap = new ContainmentMinimap(
                        mapWorld,
                        map.bounds(),
                        map.id(),
                        this::taskCoordinatesFor);
            }
            mapStage.markInUse();
            roles.clear();
            psycopathTargets.clear();
            participants.clear();
            deadPlayers.clear();
            sterilizedPlayers.clear();
            waitingForNextRound.clear();
            votes.clear();
            bodies.clear();
            bodyCountdownSeconds.clear();
            usedHeadScientistAbility.clear();
            usedMedicalRevive.clear();
            abilityReadyAt.clear();
            activeDisguises.clear();
            suspiciousTrailUntil.clear();
            lastTrailLocations.clear();
            suspiciousTrail.clear();
            meetingReturnLocations.clear();
            gameTick = 0;
            roundTicksRemaining = gameDurationMinutes * TICKS_PER_MINUTE;
            meeting = false;
            rolesAssigned = false;
            started = true;

            List<Player> shuffled = new ArrayList<>(roster);
            Collections.shuffle(shuffled);
            Location spawn = map.meetingRoomSpawn(mapWorld);
            for (Player player : shuffled) {
                UUID id = player.getUniqueId();
                participants.add(id);
                originalGameModes.put(id, player.getGameMode());
                originalHealth.put(id, player.getHealth());
                originalFoodLevels.put(id, player.getFoodLevel());
                originalSaturation.put(id, player.getSaturation());
                originalPotionEffects.put(
                        id,
                        new ArrayList<>(player.getActivePotionEffects()));
                originalInvisible.put(id, player.isInvisible());
                originalInvulnerable.put(id, player.isInvulnerable());
                originalListNames.put(id, player.getPlayerListName());
                originalProfiles.put(id, player.getPlayerProfile().clone());
                Set<UUID> hiddenFrom = new HashSet<>();
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    if (!viewer.canSee(player)) {
                        hiddenFrom.add(viewer.getUniqueId());
                    }
                }
                originallyHiddenFrom.put(id, hiddenFrom);
                originalInventories.put(
                        id,
                        cloneItems(player.getInventory().getStorageContents()));
                ItemStack originalOffHand = player
                        .getInventory()
                        .getItemInOffHand();
                originalOffHands.put(
                        id,
                        originalOffHand == null ? null : originalOffHand.clone());
                originalArmorContents.put(
                        id,
                        cloneItems(player.getInventory().getArmorContents()));
                player.setGameMode(GameMode.ADVENTURE);
                player.setFoodLevel(20);
                player.setSaturation(20);
                player.getInventory().clear();
                player.getInventory().setArmorContents(new ItemStack[4]);
                if (!player.teleport(spawn)) {
                    plugin.getLogger().severe(
                            "Could not move player into Containment map: " +
                                    player.getName());
                    host.sendMessage(
                            Component.text(
                                    "Containment could not start because a player could not be moved into the map.",
                                    NamedTextColor.RED));
                    endGame(null, false);
                    return;
                }
                giveKitItems(player, availableKits, kitContents);
                giveMinimap(player);
            }
            assignArmorColors(shuffled);

            elevatorBar = Bukkit.createBossBar(
                    "Roles assigned in 00:15",
                    BarColor.YELLOW,
                    BarStyle.SOLID);
            for (Player player : shuffled)
                elevatorBar.addPlayer(player);
            spreadTicksRemaining = ROLE_ASSIGNMENT_DELAY_TICKS;
            updateElevatorBar();
            map.openMeetingRoom(mapWorld);
            broadcast(
                    Component.text(
                            "Containment has begun. You have 15 seconds to spread out before roles are assigned.",
                            NamedTextColor.YELLOW));
        }

        /** The stage already logged background failures; this logs immediate ones and tells the host. */
        private void reportMapPreparationFailure(
                Player host,
                Throwable failure) {
            if (failure instanceof RuntimeException immediate &&
                    mapStage.lastFailure() != immediate) {
                plugin.getLogger().log(
                        Level.SEVERE,
                        "Could not prepare Containment map " + map.id(),
                        immediate);
            }
            if (host.isOnline()) {
                host.sendMessage(
                        Component.text(
                                "Containment could not start because its map is unavailable.",
                                NamedTextColor.RED));
            }
        }

        private void assignRolesToParticipants() {
            if (!started || rolesAssigned)
                return;
            List<UUID> shuffled = new ArrayList<>(participants);
            Collections.shuffle(shuffled);
            assignRoles(shuffled);
            assignPsycopathTargets();
            rolesAssigned = true;
            if (taskManager != null)
                taskManager.start();
            updateFactionGlows();
            for (UUID id : participants) {
                Player player = Bukkit.getPlayer(id);
                if (player == null || !isAliveParticipant(player))
                    continue;
                player.sendMessage(
                        Component.text(
                                "Your role: " + roles.get(id).displayName(),
                                NamedTextColor.GOLD));
                ContainmentRole role = roles.get(id);
                LegacyComponentSerializer legacySerializer = LegacyComponentSerializer.legacySection();
                player.showTitle(
                        Title.title(
                                legacySerializer.deserialize(
                                        role.chatColor() + role.displayName()),
                                legacySerializer.deserialize(
                                        role.alignment().chatColor() +
                                                role.alignment().displayName()),
                                Title.Times.times(
                                        Duration.ofMillis(500),
                                        Duration.ofMillis(3500),
                                        Duration.ofMillis(1000))));
                if (role.alignment() == ContainmentAlignment.INFECTED) {
                    abilityReadyAt.put(
                            id,
                            gameTick + INFECTED_COOLDOWN_TICKS);
                }
                giveRoleAbilityItem(player);
            }
        }

        private void giveKitItems(
                Player player,
                List<ContainmentKit> availableKits,
                Map<String, Map<Integer, ItemStack>> kitContents) {
            if (availableKits.isEmpty())
                return;
            String selectedId = kitSelections.get(player.getUniqueId());
            ContainmentKit selectedKit = availableKits
                    .stream()
                    .filter(kit -> kit.id().equals(selectedId))
                    .findFirst()
                    .orElse(null);
            if (selectedKit == null ||
                    randomKitSelections.contains(player.getUniqueId())) {
                selectedKit = availableKits.get(
                        ThreadLocalRandom.current().nextInt(availableKits.size()));
            }

            Map<Integer, ItemStack> contents = kitContents.get(selectedKit.id());
            if (contents == null) {
                plugin.getLogger().severe(
                        "No cached contents for Containment kit " + selectedKit.id());
                return;
            }
            int inventorySlot = 0;
            for (Map.Entry<Integer, ItemStack> content : contents.entrySet()) {
                ItemStack item = content.getValue().clone();
                switch (content.getKey()) {
                    case 0 -> {
                        player.getInventory().setItemInOffHand(item);
                        continue;
                    }
                    case 1 -> {
                        player.getInventory().setHelmet(item);
                        continue;
                    }
                    case 2 -> {
                        player.getInventory().setChestplate(item);
                        continue;
                    }
                    case 3 -> {
                        player.getInventory().setLeggings(item);
                        continue;
                    }
                    case 4 -> {
                        player.getInventory().setBoots(item);
                        continue;
                    }
                    default -> {
                    }
                }
                while (inventorySlot == 7 || inventorySlot == 8) {
                    inventorySlot++;
                }
                if (inventorySlot >= player.getInventory().getStorageContents().length) {
                    player.sendMessage(
                            Component.text(
                                    "Some kit items could not fit in your inventory.",
                                    NamedTextColor.RED));
                    break;
                }
                player.getInventory().setItem(inventorySlot++, item);
            }
            kitSelections.remove(player.getUniqueId());
            randomKitSelections.remove(player.getUniqueId());
            player.sendMessage(
                    Component.text(
                            "Your kit: " + selectedKit.name(),
                            NamedTextColor.GOLD));
        }

        private void giveMinimap(Player player) {
            if (minimap == null) {
                throw new IllegalStateException(
                        "Containment minimap was not initialized"
                );
            }
            if (!player.getInventory().addItem(minimap.createItem()).isEmpty()) {
                player.sendMessage(
                        Component.text(
                                "Your Containment map could not fit in your inventory.",
                                NamedTextColor.RED));
            }
        }

        private void assignPsycopathTargets() {
            for (UUID playerId : participants) {
                if (roles.get(playerId) == ContainmentRole.PSYCOPATH) {
                    assignRandomPsycopathTarget(playerId, false);
                }
            }
        }

        private void reassignPsycopathTargets(UUID eliminatedTargetId) {
            for (Map.Entry<UUID, UUID> entry : new HashMap<>(
                    psycopathTargets).entrySet()) {
                UUID psycopathId = entry.getKey();
                if (!entry.getValue().equals(eliminatedTargetId) ||
                        roles.get(psycopathId) != ContainmentRole.PSYCOPATH ||
                        !isLivingParticipant(psycopathId)) {
                    continue;
                }
                assignRandomPsycopathTarget(psycopathId, true);
            }
        }

        private void ensurePsycopathTarget(UUID psycopathId) {
            UUID targetId = psycopathTargets.get(psycopathId);
            if (targetId == null || !isLivingParticipant(targetId)) {
                assignRandomPsycopathTarget(psycopathId, targetId != null);
            }
        }

        private void assignRandomPsycopathTarget(
                UUID psycopathId,
                boolean reassigned) {
            List<UUID> candidates = participants
                    .stream()
                    .filter(id -> !id.equals(psycopathId))
                    .filter(this::isLivingParticipant)
                    .filter(id -> Bukkit.getPlayer(id) != null)
                    .toList();
            if (candidates.isEmpty()) {
                psycopathTargets.remove(psycopathId);
                Player psycopath = Bukkit.getPlayer(psycopathId);
                if (psycopath != null) {
                    psycopath.sendMessage(
                            Component.text(
                                    "There are no eligible targets right now.",
                                    NamedTextColor.YELLOW));
                }
                return;
            }
            UUID targetId = candidates.get(
                    ThreadLocalRandom.current().nextInt(candidates.size()));
            psycopathTargets.put(psycopathId, targetId);
            Player psycopath = Bukkit.getPlayer(psycopathId);
            Player target = Bukkit.getPlayer(targetId);
            if (psycopath != null && target != null) {
                psycopath.sendMessage(
                        Component.text(
                                reassigned
                                        ? "Your target was eliminated. Your new target is " +
                                                target.getName() + "."
                                        : "Your assigned target is " +
                                                target.getName() + ".",
                                NamedTextColor.DARK_PURPLE));
            }
        }

        private void assignRoles(List<UUID> shuffled) {
            Set<ContainmentRole> assignedUniqueRoles = EnumSet.noneOf(
                    ContainmentRole.class);
            List<UUID> available = new ArrayList<>(shuffled);
            assignFactionRoles(
                    available,
                    ContainmentAlignment.INFECTED,
                    assignedUniqueRoles);
            assignFactionRoles(
                    available,
                    ContainmentAlignment.THIRD_PARTY,
                    assignedUniqueRoles);
            assignFactionRoles(
                    available,
                    ContainmentAlignment.SCIENTIST,
                    assignedUniqueRoles);
            for (UUID id : available) {
                roles.put(id, ContainmentRole.SCIENTIST);
            }
        }

        private void assignFactionRoles(
                List<UUID> available,
                ContainmentAlignment alignment,
                Set<ContainmentRole> assignedUniqueRoles) {
            int slots = alignment == ContainmentAlignment.SCIENTIST
                    ? available.size()
                    : requestedCount(alignment);
            List<ContainmentRole> candidates = enabledRoles
                    .stream()
                    .filter(role -> role.alignment() == alignment)
                    .filter(role -> !assignedUniqueRoles.contains(role))
                    .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
            Collections.shuffle(candidates);
            int assigned = 0;
            while (assigned < slots &&
                    !available.isEmpty() &&
                    !candidates.isEmpty()) {
                ContainmentRole role = candidates.removeFirst();
                UUID id = available.removeFirst();
                roles.put(id, role);
                assignedUniqueRoles.add(role);
                assigned++;
            }
        }

        private void assignArmorColors(List<Player> players) {
            List<DyeColor> colors = new ArrayList<>(List.of(DyeColor.values()));
            Collections.shuffle(colors);
            for (int i = 0; i < players.size(); i++) {
                Player player = players.get(i);
                DyeColor dye = colors.get(i % colors.size());
                String colorName = dye.name().toLowerCase().replace('_', ' ');
                playerColors.put(player.getUniqueId(), dye);
                String teamName = "ct" + player
                        .getUniqueId()
                        .toString()
                        .replace("-", "")
                        .substring(0, 14);
                Team oldTeam = SnapshotPvpPlugin.scoreboard.getEntryTeam(
                        player.getName());
                previousTeams.put(player.getUniqueId(), oldTeam);
                if (oldTeam != null)
                    oldTeam.removeEntry(player.getName());
                Team nameTeam = SnapshotPvpPlugin.scoreboard.getTeam(teamName);
                if (nameTeam == null) {
                    nameTeam = SnapshotPvpPlugin.scoreboard.registerNewTeam(
                            teamName);
                }
                nameTeam.prefix(
                        Component.text(
                                "[" + colorName + "] ",
                                colorFor(dye)));
                nameTeam.color(colorFor(dye));
                nameTeam.setOption(
                        Option.NAME_TAG_VISIBILITY,
                        OptionStatus.NEVER);
                nameTeam.addEntry(player.getName());
                nameTeams.put(player.getUniqueId(), nameTeam);
                player.setPlayerListName(
                        legacyColorFor(dye) +
                                "[" +
                                colorName +
                                "] " +
                                legacyColorFor(dye) +
                                player.getName());
                ItemStack[] armor = player.getInventory().getArmorContents();
                Material[] leatherPieces = {
                        Material.LEATHER_BOOTS,
                        Material.LEATHER_LEGGINGS,
                        Material.LEATHER_CHESTPLATE,
                        Material.LEATHER_HELMET,
                };
                for (int armorSlot = 0; armorSlot < armor.length; armorSlot++) {
                    ItemStack piece = armor[armorSlot];
                    if (piece == null || piece.getType().isAir()) {
                        armor[armorSlot] = dyedLeather(
                                leatherPieces[armorSlot],
                                dye);
                    } else if (isLeatherArmor(piece.getType())) {
                        LeatherArmorMeta meta = (LeatherArmorMeta) piece.getItemMeta();
                        meta.setColor(dye.getColor());
                        meta.setUnbreakable(true);
                        meta.addEnchant(Enchantment.PROTECTION, 2, true);
                        piece.setItemMeta(meta);
                    }
                }
                player.getInventory().setArmorContents(armor);
            }
        }

        private boolean isLeatherArmor(Material material) {
            return material == Material.LEATHER_BOOTS ||
                    material == Material.LEATHER_LEGGINGS ||
                    material == Material.LEATHER_CHESTPLATE ||
                    material == Material.LEATHER_HELMET;
        }

        private ItemStack dyedLeather(Material material, DyeColor dye) {
            ItemStack item = new ItemStack(material);
            LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
            meta.setColor(dye.getColor());
            meta.setUnbreakable(true);
            meta.addEnchant(Enchantment.PROTECTION, 2, true);
            item.setItemMeta(meta);
            return item;
        }

        private ItemStack[] cloneItems(ItemStack[] items) {
            ItemStack[] result = new ItemStack[items.length];
            for (int i = 0; i < items.length; i++) {
                result[i] = cloneItem(items[i]);
            }
            return result;
        }

        private ItemStack cloneItem(ItemStack item) {
            return item == null ? null : item.clone();
        }

        private NamedTextColor colorFor(DyeColor dye) {
            return switch (dye) {
                case BLACK -> NamedTextColor.BLACK;
                case BLUE -> NamedTextColor.DARK_BLUE;
                case BROWN -> NamedTextColor.GOLD;
                case CYAN -> NamedTextColor.DARK_AQUA;
                case GRAY -> NamedTextColor.DARK_GRAY;
                case GREEN -> NamedTextColor.DARK_GREEN;
                case LIGHT_BLUE -> NamedTextColor.AQUA;
                case LIGHT_GRAY -> NamedTextColor.GRAY;
                case LIME -> NamedTextColor.GREEN;
                case MAGENTA -> NamedTextColor.LIGHT_PURPLE;
                case ORANGE -> NamedTextColor.GOLD;
                case PINK -> NamedTextColor.LIGHT_PURPLE;
                case PURPLE -> NamedTextColor.DARK_PURPLE;
                case RED -> NamedTextColor.RED;
                case WHITE -> NamedTextColor.WHITE;
                case YELLOW -> NamedTextColor.YELLOW;
            };
        }

        private ChatColor legacyColorFor(DyeColor dye) {
            return switch (dye) {
                case BLACK -> ChatColor.BLACK;
                case BLUE -> ChatColor.DARK_BLUE;
                case BROWN, ORANGE -> ChatColor.GOLD;
                case CYAN -> ChatColor.DARK_AQUA;
                case GRAY -> ChatColor.DARK_GRAY;
                case GREEN -> ChatColor.DARK_GREEN;
                case LIGHT_BLUE -> ChatColor.AQUA;
                case LIGHT_GRAY -> ChatColor.GRAY;
                case LIME -> ChatColor.GREEN;
                case MAGENTA, PINK -> ChatColor.LIGHT_PURPLE;
                case PURPLE -> ChatColor.DARK_PURPLE;
                case RED -> ChatColor.RED;
                case WHITE -> ChatColor.WHITE;
                case YELLOW -> ChatColor.YELLOW;
            };
        }

        private void giveVoteItem(Player player) {
            if (!meeting || !isAliveParticipant(player))
                return;
            ItemStack item = new ItemStack(Material.PAPER);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(
                    Component.text("Open Vote", NamedTextColor.GOLD));
            meta.getPersistentDataContainer().set(
                    MENU_ACTION,
                    PersistentDataType.STRING,
                    "vote");
            item.setItemMeta(meta);
            if (!player.getInventory().addItem(item).isEmpty()) {
                player.sendMessage(
                        Component.text(
                                "Your inventory is full; make room to receive the vote item.",
                                NamedTextColor.RED));
            }
        }

        private void removeActionItems(Player player, String action) {
            ItemStack[] contents = player.getInventory().getStorageContents();
            for (int slot = 0; slot < contents.length; slot++) {
                ItemStack item = contents[slot];
                if (item == null || !item.hasItemMeta())
                    continue;
                String itemAction = item
                        .getItemMeta()
                        .getPersistentDataContainer()
                        .get(MENU_ACTION, PersistentDataType.STRING);
                if (action.equals(itemAction)) {
                    player.getInventory().setItem(slot, null);
                }
            }
        }

        private void giveRoleAbilityItem(Player player) {
            ContainmentRole role = roles.get(player.getUniqueId());
            if (role == null)
                return;
            ItemStack abilityItem = switch (role) {
                case DOPPELGANGER -> createActionItem(
                        Material.ENDER_EYE,
                        "Copy Appearance",
                        "doppel");
                case SUSPICIOUS_STEW -> createActionItem(
                        Material.SUSPICIOUS_STEW,
                        "Among Us Potion @ 3 AM",
                        "stew");
                default -> null;
            };
            if (abilityItem != null &&
                    !player.getInventory().addItem(abilityItem).isEmpty()) {
                player.sendMessage(
                        Component.text(
                                "Your inventory is full; make room to receive your ability item.",
                                NamedTextColor.RED));
            }
        }

        private ItemStack createActionItem(
                Material material,
                String name,
                String action) {
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text(name, NamedTextColor.GOLD));
            meta.getPersistentDataContainer().set(
                    MENU_ACTION,
                    PersistentDataType.STRING,
                    action);
            item.setItemMeta(meta);
            return item;
        }

        private void openDisguiseMenu(Player player) {
            if (roles.get(player.getUniqueId()) != ContainmentRole.DOPPELGANGER ||
                    !isAliveParticipant(player))
                return;
            if (!abilityReady(player)) {
                sendAbilityCooldown(player);
                return;
            }
            ContainmentMenu menu = new ContainmentMenu(
                    this,
                    MenuKind.DISGUISE,
                    54,
                    Component.text("Copy a Player's Appearance", NamedTextColor.BLACK));
            List<Player> candidates = alivePlayers();
            menu.targets = candidates.stream().map(Player::getUniqueId).toList();
            int slot = 0;
            for (Player candidate : candidates) {
                if (slot >= 45)
                    break;
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                ItemMeta meta = head.getItemMeta();
                meta.displayName(
                        Component.text(candidate.getName(), NamedTextColor.WHITE));
                if (meta instanceof org.bukkit.inventory.meta.SkullMeta skullMeta) {
                    skullMeta.setOwnerProfile(candidate.getPlayerProfile());
                }
                head.setItemMeta(meta);
                menu.inventory.setItem(slot++, head);
            }
            player.openInventory(menu.inventory);
        }

        private void applyDisguise(Player doppelganger, UUID targetId) {
            if (!abilityReady(doppelganger)) {
                sendAbilityCooldown(doppelganger);
                return;
            }
            Player target = Bukkit.getPlayer(targetId);
            if (target == null || !isAliveParticipant(target))
                return;
            activeDisguises.put(
                    doppelganger.getUniqueId(),
                    new DisguiseState(
                            doppelganger.getPlayerProfile().clone(),
                            cloneItems(
                                    doppelganger.getInventory().getStorageContents()),
                            cloneItems(doppelganger.getInventory().getArmorContents()),
                            cloneItem(doppelganger.getInventory().getItemInOffHand()),
                            gameTick + DOPPELGANGER_ABILITY_DURATION_TICKS));
            PlayerProfile copiedProfile = Bukkit.createProfileExact(
                    doppelganger.getUniqueId(),
                    target.getName());
            copiedProfile.removeProperty("textures");
            for (ProfileProperty property : target
                    .getPlayerProfile()
                    .getProperties()) {
                if (property.getName().equals("textures")) {
                    copiedProfile.setProperty(property);
                }
            }
            setPlayerProfileAndRefresh(doppelganger, copiedProfile);
            ItemStack[] copiedStorage = cloneItems(
                    target.getInventory().getStorageContents());
            ItemStack[] originalStorage = cloneItems(
                    doppelganger.getInventory().getStorageContents());
            for (int slot = 0; slot < copiedStorage.length; slot++) {
                ItemStack copiedItem = copiedStorage[slot];
                if (copiedItem != null &&
                        copiedItem.hasItemMeta() &&
                        copiedItem
                                .getItemMeta()
                                .getPersistentDataContainer()
                                .has(MENU_ACTION, PersistentDataType.STRING))
                    copiedStorage[slot] = null;

                ItemStack originalItem = originalStorage[slot];
                if (originalItem != null &&
                        originalItem.hasItemMeta() &&
                        originalItem
                                .getItemMeta()
                                .getPersistentDataContainer()
                                .has(MENU_ACTION, PersistentDataType.STRING))
                    copiedStorage[slot] = originalItem.clone();
            }
            doppelganger.getInventory().setStorageContents(copiedStorage);
            doppelganger.getInventory().setArmorContents(
                    cloneItems(target.getInventory().getArmorContents()));
            doppelganger.getInventory().setItemInOffHand(
                    cloneItem(target.getInventory().getItemInOffHand()));
            doppelganger.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.STRENGTH,
                            DOPPELGANGER_ABILITY_DURATION_TICKS,
                            1,
                            false,
                            false,
                            true),
                    true);
            doppelganger.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.RESISTANCE,
                            DOPPELGANGER_ABILITY_DURATION_TICKS,
                            5,
                            false,
                            false,
                            true),
                    true);
            startAbilityBossBar(
                    doppelganger,
                    "Doppelganger disguise",
                    DOPPELGANGER_ABILITY_DURATION_TICKS,
                    BarColor.PURPLE);
            abilityReadyAt.put(
                    doppelganger.getUniqueId(),
                    gameTick + INFECTED_COOLDOWN_TICKS);
            doppelganger.sendMessage(
                    Component.text(
                            doppelganger.getName() +
                                    " copied " +
                                    target.getName() +
                                    "'s appearance and kit for 20 seconds.",
                            NamedTextColor.DARK_PURPLE));
        }

        private void setPlayerProfileAndRefresh(
                Player player,
                PlayerProfile profile) {
            List<Player> visibleViewers = new ArrayList<>();
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer == player ||
                        !viewer.canSee(player) ||
                        shouldHideFromLobby(viewer, player) ||
                        BlindnessVisibilityListener.shouldHideEntity(
                                viewer,
                                player))
                    continue;
                viewer.hidePlayer(plugin, player);
                visibleViewers.add(viewer);
            }
            player.setPlayerProfile(profile);
            for (Player viewer : visibleViewers) {
                viewer.showPlayer(plugin, player);
            }
        }

        private void tickDisguiseDurations() {
            activeDisguises.entrySet().removeIf(entry -> {
                DisguiseState disguise = entry.getValue();
                if (disguise.expiresAtTick() > gameTick)
                    return false;
                Player doppelganger = Bukkit.getPlayer(entry.getKey());
                if (doppelganger != null) {
                    setPlayerProfileAndRefresh(
                            doppelganger,
                            disguise.originalProfile().clone());
                    doppelganger.getInventory().setStorageContents(
                            cloneItems(disguise.originalStorage()));
                    doppelganger.getInventory().setArmorContents(
                            cloneItems(disguise.originalArmor()));
                    doppelganger.getInventory().setItemInOffHand(
                            cloneItem(disguise.originalOffHand()));
                }
                return true;
            });
        }

        private void activateSuspiciousStew(Player player) {
            if (roles.get(player.getUniqueId()) != ContainmentRole.SUSPICIOUS_STEW ||
                    !isAliveParticipant(player))
                return;
            if (!abilityReady(player)) {
                sendAbilityCooldown(player);
                return;
            }
            abilityReadyAt.put(
                    player.getUniqueId(),
                    gameTick + INFECTED_COOLDOWN_TICKS);
            int expiresAtTick = gameTick + SUSPICIOUS_STEW_ABILITY_DURATION_TICKS;
            activeSuspiciousStews.put(
                    player.getUniqueId(),
                    new SuspiciousStewState(
                            player.getPotionEffect(PotionEffectType.INVISIBILITY),
                            cloneItems(player.getInventory().getArmorContents()),
                            gameTick,
                            expiresAtTick));
            player.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.INVISIBILITY,
                            SUSPICIOUS_STEW_ABILITY_DURATION_TICKS,
                            0,
                            false,
                            false,
                            true),
                    true);
            randomizeArmorColors(player);
            suspiciousTrailUntil.put(player.getUniqueId(), expiresAtTick);
            player.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.SPEED,
                            SUSPICIOUS_STEW_ABILITY_DURATION_TICKS,
                            1));
            startAbilityBossBar(
                    player,
                    "Suspicious Stew",
                    SUSPICIOUS_STEW_ABILITY_DURATION_TICKS,
                    BarColor.GREEN);
            for (Player target : alivePlayers()) {
                ContainmentRole targetRole = roles.get(target.getUniqueId());
                if (
                        target.equals(player) ||
                                targetRole == null ||
                                targetRole.alignment() == ContainmentAlignment.INFECTED
                )
                    continue;
                target.addPotionEffect(
                        new PotionEffect(
                                PotionEffectType.BLINDNESS,
                                SUSPICIOUS_STEW_ABILITY_DURATION_TICKS,
                                0));
            }
            broadcast(
                    Component.text(
                            "Suspicious Stew is releasing a fatally toxic trail!",
                            NamedTextColor.GREEN));
        }

        private void randomizeArmorColors(Player player) {
            List<DyeColor> colors = new ArrayList<>(List.of(DyeColor.values()));
            Collections.shuffle(colors);
            ItemStack[] armor = player.getInventory().getArmorContents();
            int colorIndex = 0;
            for (ItemStack piece : armor) {
                if (piece == null || !isLeatherArmor(piece.getType()))
                    continue;
                LeatherArmorMeta meta = (LeatherArmorMeta) piece.getItemMeta();
                meta.setColor(colors.get(colorIndex++ % colors.size()).getColor());
                meta.addEnchant(Enchantment.PROTECTION, 2, true);
                piece.setItemMeta(meta);
            }
            player.getInventory().setArmorContents(armor);
        }

        private void tickSuspiciousStewEffects() {
            for (Map.Entry<UUID, SuspiciousStewState> entry : new ArrayList<>(
                    activeSuspiciousStews.entrySet())) {
                SuspiciousStewState state = entry.getValue();
                if (state.expiresAtTick() > gameTick)
                    continue;
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player != null)
                    restoreSuspiciousStew(player, state);
                activeSuspiciousStews.remove(entry.getKey());
                removeAbilityBossBar(entry.getKey());
            }
        }

        private void restoreSuspiciousStew(
                Player player,
                SuspiciousStewState state) {
            player.removePotionEffect(PotionEffectType.INVISIBILITY);
            PotionEffect originalInvisibility = state.originalInvisibility();
            if (originalInvisibility != null) {
                int remainingDuration = originalInvisibility.getDuration();
                if (remainingDuration != PotionEffect.INFINITE_DURATION) {
                    remainingDuration -= gameTick - state.startedAtTick();
                }
                if (remainingDuration > 0 ||
                        remainingDuration == PotionEffect.INFINITE_DURATION) {
                    player.addPotionEffect(
                            new PotionEffect(
                                    PotionEffectType.INVISIBILITY,
                                    remainingDuration,
                                    originalInvisibility.getAmplifier(),
                                    originalInvisibility.isAmbient(),
                                    originalInvisibility.hasParticles(),
                                    originalInvisibility.hasIcon()),
                            true);
                }
            }
            player.getInventory().setArmorContents(
                    cloneItems(state.originalArmor()));
        }

        private void startAbilityBossBar(
                Player player,
                String abilityName,
                int durationTicks,
                BarColor color) {
            UUID playerId = player.getUniqueId();
            removeAbilityBossBar(playerId);
            BossBar bar = Bukkit.createBossBar(
                    abilityName,
                    color,
                    BarStyle.SOLID);
            bar.addPlayer(player);
            activeAbilityBossBars.put(
                    playerId,
                    new AbilityBossBarState(
                            bar,
                            abilityName,
                            durationTicks,
                            gameTick + durationTicks));
        }

        private void tickAbilityBossBars() {
            if (activeAbilityBossBars.isEmpty())
                return;
            for (Map.Entry<UUID, AbilityBossBarState> entry : new ArrayList<>(
                    activeAbilityBossBars.entrySet())) {
                UUID playerId = entry.getKey();
                AbilityBossBarState state = entry.getValue();
                int ticksRemaining = state.expiresAtTick() - gameTick;
                Player player = Bukkit.getPlayer(playerId);
                if (ticksRemaining <= 0 ||
                        player == null ||
                        !player.isOnline()) {
                    removeAbilityBossBar(playerId);
                    continue;
                }
                int secondsRemaining = (ticksRemaining + 19) / 20;
                setBarTitle(
                        state.bar(),
                        state.abilityName() + " ends in " + secondsRemaining + "s");
                setBarProgress(
                        state.bar(),
                        (double) ticksRemaining / state.durationTicks());
            }
        }

        private void removeAbilityBossBar(UUID playerId) {
            AbilityBossBarState state = activeAbilityBossBars.remove(playerId);
            if (state == null)
                return;
            state.bar().removeAll();
            state.bar().setVisible(false);
        }

        private void clearAbilityBossBars() {
            for (UUID playerId : Set.copyOf(activeAbilityBossBars.keySet())) {
                removeAbilityBossBar(playerId);
            }
        }

        private boolean abilityReady(Player player) {
            return gameTick >= abilityReadyAt.getOrDefault(
                    player.getUniqueId(),
                    0);
        }

        private void sendAbilityCooldown(Player player) {
            int remaining = abilityReadyAt.getOrDefault(
                    player.getUniqueId(),
                    gameTick) - gameTick;
            player.sendMessage(
                    Component.text(
                            "Ability ready in " + (remaining + 19) / 20 + " seconds.",
                            NamedTextColor.YELLOW));
        }

        private void updateInfectedAbilityActionBars() {
            if (!rolesAssigned)
                return;
            for (Player player : alivePlayers()) {
                ContainmentRole role = roles.get(player.getUniqueId());
                if (role == null ||
                        role.alignment() != ContainmentAlignment.INFECTED)
                    continue;

                String abilityName = switch (role) {
                    case DOPPELGANGER -> "Copy Appearance";
                    case SUSPICIOUS_STEW -> "Suspicious Stew";
                    default -> null;
                };
                if (abilityName == null)
                    continue;

                int remainingTicks = Math.max(
                        0,
                        abilityReadyAt.getOrDefault(
                                player.getUniqueId(),
                                gameTick) - gameTick);
                Component status = remainingTicks == 0
                        ? Component.text("Ready", NamedTextColor.GREEN)
                        : Component.text(
                                "Ready in " + (remainingTicks + 19) / 20 + "s",
                                NamedTextColor.RED);
                player.sendActionBar(
                        Component.text(abilityName + ": ", NamedTextColor.GOLD)
                                .append(status));
            }
        }

        private void tickSuspiciousTrails() {
            if (suspiciousTrailUntil.isEmpty() && suspiciousTrail.isEmpty())
                return;
            suspiciousTrailUntil.entrySet().removeIf(entry -> {
                Player source = Bukkit.getPlayer(entry.getKey());
                return entry.getValue() <= gameTick ||
                        source == null ||
                        !isAliveParticipant(source);
            });
            lastTrailLocations
                    .keySet()
                    .removeIf(id -> !suspiciousTrailUntil.containsKey(id));
            for (UUID id : suspiciousTrailUntil.keySet()) {
                Player source = Bukkit.getPlayer(id);
                if (source != null) {
                    Location location = source.getLocation().add(0, 0.15, 0);
                    Location previous = lastTrailLocations.get(id);
                    if (previous == null ||
                            previous.distanceSquared(location) >= 0.16) {
                        suspiciousTrail.add(
                                new TrailPoint(id, location, gameTick + 10 * 20));
                        lastTrailLocations.put(id, location.clone());
                    }
                }
            }
            suspiciousTrail.removeIf(point -> point.expiresAtTick() <= gameTick);
            if (suspiciousTrail.isEmpty())
                return;
            // Resolve alive players and their positions once per tick instead of
            // rebuilding the list for every trail point (up to ~200 per stew).
            List<Player> targets = alivePlayers();
            List<Location> targetLocations = new ArrayList<>(targets.size());
            for (Player target : targets)
                targetLocations.add(target.getLocation());
            boolean showParticles = gameTick % 4 == 0;
            for (TrailPoint point : suspiciousTrail) {
                if (showParticles) {
                    point.location()
                            .getWorld()
                            .spawnParticle(
                                    Particle.HAPPY_VILLAGER,
                                    point.location(),
                                    1,
                                    0.1,
                                    0.05,
                                    0.1,
                                    0);
                }
                for (int index = 0; index < targets.size(); index++) {
                    Player target = targets.get(index);
                    if (targetLocations.get(index).distanceSquared(point.location()) <= 0.36 &&
                            !target.getUniqueId().equals(point.ownerId()) &&
                            !target.hasPotionEffect(PotionEffectType.WITHER)) {
                        target.addPotionEffect(
                                new PotionEffect(
                                        PotionEffectType.WITHER,
                                        5 * 20,
                                        2,
                                        false,
                                        false,
                                        true),
                                true);
                    }
                }
            }
        }

        private void updateElevatorBar() {
            if (elevatorBar == null)
                return;
            if (!rolesAssigned) {
                int seconds = Math.max(0, (spreadTicksRemaining + 19) / 20);
                setBarProgress(
                        elevatorBar,
                        (double) spreadTicksRemaining / ROLE_ASSIGNMENT_DELAY_TICKS);
                setBarTitle(
                        elevatorBar,
                        String.format("Roles assigned in 00:%02d", seconds));
                return;
            }
            setBarProgress(
                    elevatorBar,
                    (double) roundTicksRemaining /
                            (gameDurationMinutes * TICKS_PER_MINUTE));
            int seconds = Math.max(0, roundTicksRemaining / 20);
            setBarTitle(
                    elevatorBar,
                    String.format(
                            "Elevator arrival: %02d:%02d",
                            seconds / 60,
                            seconds % 60));
        }

        /** CraftBossBar#setTitle broadcasts a packet on every call; skip unchanged titles. */
        private void setBarTitle(BossBar bar, String title) {
            if (!title.equals(bossBarTitles.put(bar, title)))
                bar.setTitle(title);
        }

        /** Progress changes every tick; send it in 1% steps (clients smooth it) and at the ends. */
        private void setBarProgress(BossBar bar, double progress) {
            double clamped = Math.max(0, Math.min(1, progress));
            double current = bar.getProgress();
            if (Math.abs(current - clamped) >= 0.01 ||
                    ((clamped == 0 || clamped == 1) && current != clamped))
                bar.setProgress(clamped);
        }

        private void updateVoteBar() {
            if (voteBar == null)
                return;
            int seconds = Math.max(0, (meetingTicksRemaining + 19) / 20);
            setBarTitle(
                    voteBar,
                    String.format("Voting ends in 00:%02d", seconds));
            setBarProgress(
                    voteBar,
                    (double) meetingTicksRemaining /
                            Math.max(1, voteDurationSeconds * 20));
        }

        private void checkWinConditions() {
            checkWinConditions(false);
        }

        private void checkWinConditions(boolean allowDuringMeeting) {
            if (!started ||
                    !rolesAssigned ||
                    (meeting && !allowDuringMeeting))
                return;
            int scientists = countAlive(ContainmentAlignment.SCIENTIST);
            int infected = countAlive(ContainmentAlignment.INFECTED);

            if (infected == 0) {
                endGame(ContainmentAlignment.SCIENTIST, true);
            } else if (scientists == 0) {
                endGame(ContainmentAlignment.INFECTED, true);
            } else if (roundTicksRemaining <= 0 && scientists > 0) {
                endGame(ContainmentAlignment.SCIENTIST, true);
            }
        }

        private void resolveSociopathVictory() {
            checkWinConditions(true);
            if (started) {
                endGame(
                        ContainmentAlignment.THIRD_PARTY,
                        true,
                        "Sociopath wins alone!");
            }
        }

        private boolean resolveSterilizationVictory(UUID targetId) {
            if (!sterilizedPlayers.contains(targetId)) {
                return false;
            }
            if (hasLivingPsycopathTarget(targetId)) {
                endGame(
                        ContainmentAlignment.THIRD_PARTY,
                        true,
                        "Psycopath wins alone!");
                return true;
            }
            if (roles.get(targetId) == ContainmentRole.SOCIOPATH) {
                resolveSociopathVictory();
                return true;
            }
            return false;
        }

        private boolean hasLivingPsycopathTarget(UUID targetId) {
            return psycopathTargets
                    .entrySet()
                    .stream()
                    .anyMatch(entry ->
                            entry.getValue().equals(targetId) &&
                            roles.get(entry.getKey()) == ContainmentRole.PSYCOPATH &&
                            isLivingParticipant(entry.getKey()));
        }

        private boolean isLivingParticipant(UUID playerId) {
            return participants.contains(playerId) &&
                    !deadPlayers.contains(playerId) &&
                    !sterilizedPlayers.contains(playerId);
        }

        private int countAlive(ContainmentAlignment alignment) {
            int count = 0;
            for (UUID id : participants) {
                ContainmentRole role = roles.get(id);
                if (role != null &&
                        role.alignment() == alignment &&
                        !deadPlayers.contains(id) &&
                        !sterilizedPlayers.contains(id))
                    count++;
            }
            return count;
        }

        private void endGame(
                ContainmentAlignment winner,
                boolean announce) {
            endGame(winner, announce, null);
        }

        private void endGame(
                ContainmentAlignment winner,
                boolean announce,
                String winnerTitle) {
            cancelStartCountdown();
            boolean mapInUse = mapStage.state() == ContainmentMapStage.State.IN_USE;
            if (!started && bodies.isEmpty() && !mapInUse)
                return;
            clearFactionGlows();
            if (announce && winner != null) {
                Component title = Component.text(
                        winnerTitle == null
                                ? "Containment winner: " + winner.displayName()
                                : winnerTitle,
                        NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
                broadcast(title);
                for (UUID id : participants) {
                    ContainmentRole role = roles.get(id);
                    Player player = Bukkit.getPlayer(id);
                    broadcast(
                            Component.text(
                                    (player == null ? id.toString() : player.getName()) +
                                            " — " +
                                            (role == null ? "Unknown" : role.displayName()),
                                    NamedTextColor.GRAY));
                }
            }
            destroyTaskManager();
            started = false;
            map.clearEffects();
            rolesAssigned = false;
            meeting = false;
            spreadTicksRemaining = 0;
            if (elevatorBar != null) {
                elevatorBar.removeAll();
                elevatorBar = null;
            }
            if (voteBar != null) {
                voteBar.removeAll();
                voteBar = null;
            }
            for (Body body : bodies.values())
                body.entity.remove();
            bodies.clear();
            bodyCountdownSeconds.clear();
            evacuateMapWorld();
            for (UUID id : new HashSet<>(participants)) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    restorePlayer(player);
                    if (player.getWorld().equals(mapWorld)) {
                        player.teleport(world.getSpawnLocation());
                    }
                }
            }
            restoreRemainingPlayerTeams();
            for (Player player : getPlayers()) {
                removeActionItems(player, "settings");
                if (isHost(player)) {
                    giveHostItem(player);
                } else {
                    giveKitSelectionItem(player);
                    giveSettingsViewItem(player);
                }
            }
            roles.clear();
            psycopathTargets.clear();
            kitSelections.clear();
            participants.clear();
            deadPlayers.clear();
            sterilizedPlayers.clear();
            votes.clear();
            usedHeadScientistAbility.clear();
            usedMedicalRevive.clear();
            randomKitSelections.clear();
            abilityReadyAt.clear();
            activeDisguises.clear();
            activeSuspiciousStews.clear();
            clearAbilityBossBars();
            suspiciousTrailUntil.clear();
            lastTrailLocations.clear();
            suspiciousTrail.clear();
            meetingReturnLocations.clear();
            playerColors.clear();
            originalGameModes.clear();
            originalHealth.clear();
            originalFoodLevels.clear();
            originalSaturation.clear();
            originalPotionEffects.clear();
            originalInvisible.clear();
            originalInvulnerable.clear();
            originalListNames.clear();
            originalInventories.clear();
            originalArmorContents.clear();
            originalOffHands.clear();
            originalProfiles.clear();
            originallyHiddenFrom.clear();
            nameTeams.clear();
            previousTeams.clear();
            lineOfSight.clear();
            // Everyone is out of the map: remove what the game left behind (task
            // mobs, chamber animals...). The blocks stay; the next start pastes a
            // fresh copy over them, so there is no need to clear or unload the world.
            if (mapInUse)
                mapStage.release();
        }

        private void evacuateMapWorld() {
            if (mapWorld == null)
                return;
            for (Player player : mapWorld.getPlayers()) {
                if (!player.teleport(world.getSpawnLocation())) {
                    plugin.getLogger().warning(
                            "Could not move player out of Containment map world during cleanup: " +
                                    player.getName());
                }
            }
        }

        private Optional<BlockVector3> taskCoordinatesFor(UUID playerId) {
            return taskManager == null
                    ? Optional.empty()
                    : taskManager.coordinatesFor(playerId);
        }

        private void destroyTaskManager() {
            if (taskManager == null)
                return;
            taskManager.destroy();
            taskManager = null;
        }

        private void restorePlayer(Player player) {
            UUID id = player.getUniqueId();
            boolean wasDisguised = activeDisguises.remove(id) != null;
            SuspiciousStewState suspiciousStew = activeSuspiciousStews.remove(
                    id);
            if (suspiciousStew != null) {
                restoreSuspiciousStew(player, suspiciousStew);
            }
            removeAbilityBossBar(id);
            var persistentData = player.getPersistentDataContainer();
            boolean hadGhostState = persistentData.has(
                    GHOST_STATE,
                    PersistentDataType.BYTE);
            boolean shouldRecoverGhostState = hadGhostState ||
                    isLegacyGhostState(player) ||
                    (player.getGameMode() == GameMode.SPECTATOR &&
                            (deadPlayers.contains(id) ||
                                    sterilizedPlayers.contains(id)));
            Float ghostWalkSpeed = persistentData.get(
                    GHOST_WALK_SPEED,
                    PersistentDataType.FLOAT);
            boolean hasMatchSnapshot = originalProfiles.containsKey(id);
            if (!hasMatchSnapshot && hadGhostState) {
                restorePersistedGhostState(player);
            } else if (!hasMatchSnapshot && isLegacyGhostState(player)) {
                restoreLegacyGhostState(player);
            }
            if (player.getGameMode() == GameMode.SPECTATOR) {
                player.setSpectatorTarget(null);
            }
            PlayerProfile originalProfile = originalProfiles.get(id);
            String originalName = originalProfile == null
                            ? player.getName()
                            : originalProfile.getName();
            if (originalName == null)
                originalName = player.getName();
            restorePlayerTeam(id, originalName);
            if (hasMatchSnapshot) {
                // Setting a profile makes Paper re-send the player to everyone and
                // respawn them client-side; only do it if a disguise changed it.
                if (wasDisguised) {
                    setPlayerProfileAndRefresh(
                            player,
                            originalProfile.clone());
                }
                Set<UUID> hiddenFrom = originallyHiddenFrom.getOrDefault(
                        id,
                        Set.of());
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    if (!hiddenFrom.contains(viewer.getUniqueId())) {
                        viewer.showPlayer(plugin, player);
                    }
                }
                player.setInvisible(originalInvisible.getOrDefault(id, false));
                player.setInvulnerable(
                        originalInvulnerable.getOrDefault(id, false));
                for (PotionEffect effect : player.getActivePotionEffects()) {
                    player.removePotionEffect(effect.getType());
                }
                for (PotionEffect effect : originalPotionEffects.getOrDefault(
                        id,
                        List.of())) {
                    player.addPotionEffect(effect);
                }
            }
            String originalListName = originalListNames.get(id);
            if (originalListName != null) {
                player.setPlayerListName(originalListName);
            } else {
                player.setPlayerListName(null);
            }
            GameMode originalMode = originalGameModes.get(id);
            if (originalMode != null)
                player.setGameMode(originalMode);
            if (player.isOnline()) {
                if (ghostWalkSpeed != null) {
                    player.setWalkSpeed(ghostWalkSpeed);
                } else if (hadGhostState) {
                    player.setWalkSpeed(DEFAULT_WALK_SPEED);
                }
                clearPersistedGhostState(player);
            }
            if (hasMatchSnapshot) {
                Double health = originalHealth.get(id);
                if (health != null) {
                    player.setHealth(
                            Math.min(
                                    health,
                                    player.getAttribute(Attribute.MAX_HEALTH).getValue()));
                }
                Integer foodLevel = originalFoodLevels.get(id);
                if (foodLevel != null)
                    player.setFoodLevel(foodLevel);
                Float saturation = originalSaturation.get(id);
                if (saturation != null)
                    player.setSaturation(saturation);
                player.setFireTicks(0);
                ItemStack[] originalContents = originalInventories.get(id);
                player.getInventory().setStorageContents(
                        cloneItems(originalContents));
                ItemStack originalOffHand = originalOffHands.get(id);
                player
                        .getInventory()
                        .setItemInOffHand(
                                originalOffHand == null
                                        ? null
                                        : originalOffHand.clone());
                ItemStack[] originalArmor = originalArmorContents.get(id);
                player
                        .getInventory()
                        .setArmorContents(cloneItems(originalArmor));
            } else {
                player.getInventory().clear();
            }
            if (shouldRecoverGhostState)
                recoverGhostState(player);
        }

        private void restoreRemainingPlayerTeams() {
            Set<UUID> playerIds = new HashSet<>(nameTeams.keySet());
            playerIds.addAll(previousTeams.keySet());
            for (UUID playerId : playerIds) {
                PlayerProfile profile = originalProfiles.get(playerId);
                Player player = Bukkit.getPlayer(playerId);
                String originalName = profile == null
                        ? null
                        : profile.getName();
                if (originalName == null && player != null)
                    originalName = player.getName();
                restorePlayerTeam(playerId, originalName);
            }
        }

        private void restorePlayerTeam(UUID playerId, String originalName) {
            Team nameTeam = nameTeams.remove(playerId);
            Set<String> entries = nameTeam == null
                    ? Set.of()
                    : originalName == null
                            ? new HashSet<>(nameTeam.getEntries())
                            : Set.of(originalName);
            if (nameTeam != null) {
                for (String entry : entries)
                    nameTeam.removeEntry(entry);
                if (nameTeam.getEntries().isEmpty())
                    nameTeam.unregister();
            }
            Team oldTeam = previousTeams.remove(playerId);
            if (oldTeam != null && oldTeam.getName() != null) {
                for (String entry : entries)
                    oldTeam.addEntry(entry);
            }
        }

        private boolean isAliveParticipant(Player player) {
            UUID id = player.getUniqueId();
            return (isMatchParticipant(player) &&
                    !deadPlayers.contains(id) &&
                    !sterilizedPlayers.contains(id));
        }

        private List<Player> alivePlayers() {
            return getPlayers()
                    .stream()
                    .filter(this::isAliveParticipant)
                    .toList();
        }

        private void broadcast(Component message) {
            for (Player player : getPlayers())
                player.sendMessage(message);
        }

        private record Body(
                UUID victimId,
                String victimName,
                ArmorStand entity,
                int readyAtTick) {
        }

        private record DisguiseState(
                PlayerProfile originalProfile,
                ItemStack[] originalStorage,
                ItemStack[] originalArmor,
                ItemStack originalOffHand,
                int expiresAtTick) {
        }

        private record SuspiciousStewState(
                PotionEffect originalInvisibility,
                ItemStack[] originalArmor,
                int startedAtTick,
                int expiresAtTick) {
        }

        private record AbilityBossBarState(
                BossBar bar,
                String abilityName,
                int durationTicks,
                int expiresAtTick) {
        }

        private record TrailPoint(UUID ownerId, Location location, int expiresAtTick) {
        }

        private record SidebarState(Scoreboard board, List<String> lines) {
        }

        private record TablistState(Component header, Component footer) {
        }

        private enum MenuKind {
            SETTINGS,
            KIT_SELECTION,
            VOTE,
            FORCE_VOTE,
            DISGUISE,
        }

        private final class ContainmentMenu implements InventoryHolder {

            private final ContainmentLobbyInstance lobby;
            private final MenuKind kind;
            private final Inventory inventory;
            private boolean readOnly;
            private List<UUID> targets = List.of();
            private List<ContainmentKit> kits = List.of();

            private ContainmentMenu(
                    ContainmentLobbyInstance lobby,
                    MenuKind kind,
                    int size,
                    Component title) {
                this.lobby = lobby;
                this.kind = kind;
                this.inventory = Bukkit.createInventory(this, size, title);
            }

            @Override
            public Inventory getInventory() {
                return inventory;
            }
        }
    }
}
