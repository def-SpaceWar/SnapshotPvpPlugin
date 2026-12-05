package com.defspacemine.snapshotpvp;

import com.defspacemine.snapshotpvp.customegg.CustomEggListener;
import com.defspacemine.snapshotpvp.enchantment.EnchantmentListener;
import com.defspacemine.snapshotpvp.lobby.LobbyManager;
import com.defspacemine.snapshotpvp.lobby.ManaKitLobbyType;
import com.defspacemine.snapshotpvp.lobby.ContainmentLobbyType;
import com.defspacemine.snapshotpvp.manakit.ManaKit;
import com.defspacemine.snapshotpvp.manakit.ManaKitListener;
import com.defspacemine.snapshotpvp.scoreboard.GlobalScoreboardManager;
import com.defspacemine.snapshotpvp.tablist.GlobalTablistManager;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.lib.PaperLib;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.EntitySelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class SnapshotPvpPlugin extends JavaPlugin implements Listener {

    public static SnapshotPvpPlugin instance;
    private BlindnessVisibilityListener blindnessVisibilityListener;

    public static final NamespacedKey BLOCK_KNOCKBACK_REDUCTION =
        new NamespacedKey("combatium", "knockback_reduction");

    public static Server server;
    public static Logger logger;
    public static Scoreboard scoreboard;
    public static PluginManager pluginManager;

    public static void strikeLightning(Entity e, Player causing) {
        strikeLightning(e, causing, 5);
    }

    public static void strikeLightning(
        Entity e,
        Player causing,
        double damage
    ) {
        Location loc = e.getLocation();
        World world = loc.getWorld();
        world.strikeLightningEffect(e.getLocation());
        if (e instanceof Creeper c) c.setPowered(true);
        if (e instanceof LivingEntity l && !l.isDead()) l.damage(
            world.hasStorm() ? damage * 2 : damage,
            DamageSource.builder(DamageType.LIGHTNING_BOLT)
                .withDirectEntity(causing)
                .withCausingEntity(causing)
                .build()
        );
    }

    public static int getPlayerScore(Player p, String objective) {
        Objective o = scoreboard.getObjective(objective);
        if (o == null) return 0;
        return o.getScore(p).getScore();
    }

    public static boolean setPlayerScore(
        Player p,
        String objective,
        int value
    ) {
        Objective o = scoreboard.getObjective(objective);
        if (o == null) return false;
        o.getScore(p).setScore(value);
        return true;
    }

    public static boolean addPlayerScore(
        Player p,
        String objective,
        int value
    ) {
        Objective o = scoreboard.getObjective(objective);
        if (o == null) return false;
        Score score = o.getScore(p);
        int prev = 0;
        try {
            prev = score.getScore();
        } catch (Error e) {}
        score.setScore(prev + value);
        return true;
    }

    public static Entity getEntityFromEntry(String entry) {
        Player player = Bukkit.getPlayer(entry);
        if (player != null) return player;

        try {
            UUID uuid = UUID.fromString(entry);
            return Bukkit.getEntity(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static Team getTeam(Player p) {
        return scoreboard.getEntryTeam(p.getName());
    }

    public static Team getTeamE(Entity e) {
        return scoreboard.getEntryTeam(e.getUniqueId().toString());
    }

    public static Team getTeamG(Entity e) {
        return e instanceof Player p ? getTeam(p) : getTeamE(e);
    }

    public static void addToTeam(Player p, Entity e) {
        Team team = getTeam(p);
        if (team == null) return;
        team.addEntity(e);
    }

    public static TextColor getTeamColor(Entity e) {
        Team team = scoreboard.getEntryTeam(e.getName());
        return team != null ? team.color() : NamedTextColor.WHITE;
    }

    public static boolean isSameTeam(Entity e1, Entity e2) {
        if (e1.equals(e2)) return true;
        Team t1 = SnapshotPvpPlugin.getTeamG(e1);
        Team t2 = SnapshotPvpPlugin.getTeamG(e2);
        return t1 != null && t1.equals(t2);
    }

    public static int countInv(Player player, Material type) {
        return countInv(player, item -> item.getType() == type);
    }

    public static int countInv(Player player, ItemStack type) {
        return countInv(player, item -> item.isSimilar(type));
    }

    public static int countInv(Player player, Predicate<ItemStack> matches) {
        int count = 0;
        PlayerInventory inv = player.getInventory();
        for (ItemStack item : inv.getStorageContents()) {
            count += countMatchingStack(item, matches);
        }
        for (ItemStack item : inv.getArmorContents()) {
            count += countMatchingStack(item, matches);
        }
        count += countMatchingStack(inv.getItemInOffHand(), matches);

        InventoryView view = player.getOpenInventory();
        count += countMatchingStack(view.getCursor(), matches);
        Inventory top = view.getTopInventory();
        InventoryType topType = top.getType();
        if (
            topType == InventoryType.CRAFTING ||
            topType == InventoryType.WORKBENCH
        ) {
            for (int i = 1; i < top.getSize(); i++) {
                count += countMatchingStack(top.getItem(i), matches);
            }
        }
        return count;
    }

    private static int countMatchingStack(
        ItemStack item,
        Predicate<ItemStack> matches
    ) {
        return item != null && !item.getType().isAir() && matches.test(item)
            ? item.getAmount()
            : 0;
    }

    public static void clearInv(Player player, Material type) {
        PlayerInventory inv = player.getInventory();
        inv.remove(type);
        if (inv.getItemInOffHand().getType() == type) {
            inv.setItemInOffHand(null);
        }
        clearHeldElsewhere(player, item -> item.getType() == type);
    }

    public static void clearInv(Player player, ItemStack type) {
        ItemStack stack = type.clone();
        stack.setAmount(type.getAmount() * 99);
        player.getInventory().removeItemAnySlot(stack);
        clearHeldElsewhere(player, item -> item.isSimilar(type));
    }

    /** Clears matching items on the cursor and in the player's crafting grid. */
    private static void clearHeldElsewhere(
        Player player,
        Predicate<ItemStack> matches
    ) {
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.getType().isAir() && matches.test(cursor)) {
            player.setItemOnCursor(null);
        }

        Inventory top = player.getOpenInventory().getTopInventory();
        InventoryType topType = top.getType();
        if (
            topType == InventoryType.CRAFTING ||
            topType == InventoryType.WORKBENCH
        ) {
            // slot 0 is the result slot, it recalculates on its own
            for (int i = 1; i < top.getSize(); i++) {
                ItemStack item = top.getItem(i);
                if (
                    item != null &&
                    !item.getType().isAir() &&
                    matches.test(item)
                ) {
                    top.setItem(i, null);
                }
            }
        }

        player.updateInventory();
    }

    @Override
    public void onEnable() {
        instance = this;
        PaperLib.suggestPaper(this);
        saveDefaultConfig();
        server = getServer();
        server.getPluginManager().registerEvents(this, this);
        logger = getLogger();
        SnapshotPvpPlugin.scoreboard = server
            .getScoreboardManager()
            .getMainScoreboard();
        pluginManager = server.getPluginManager();

        blindnessVisibilityListener = new BlindnessVisibilityListener(this);
        pluginManager.registerEvents(blindnessVisibilityListener, this);
        new WeatherManager(this);
        pluginManager.registerEvents(new AntiSwapExploit(this), this);
        pluginManager.registerEvents(new CustomEggListener(this), this);
        pluginManager.registerEvents(new EnchantmentListener(this), this);
        pluginManager.registerEvents(new ManaKitListener(this), this);
        new LobbyManager(this);
        new GlobalScoreboardManager(this);
        new GlobalTablistManager(this);

        getLifecycleManager().registerEventHandler(
            LifecycleEvents.COMMANDS,
            commands -> {
                commands.registrar().register(
                    Commands.literal("hub")
                        .executes((CommandContext<CommandSourceStack> ctx) -> {
                            hub(ctx.getSource().getExecutor());
                            return Command.SINGLE_SUCCESS;
                        })
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("discord")
                        .executes(ctx -> {
                            String url = GlobalTablistManager.DISCORD_URL;
                            ctx.getSource()
                                .getSender()
                                .sendMessage(
                                    Component.text(
                                        "Discord: ",
                                        NamedTextColor.GOLD
                                    ).append(
                                        Component.text(
                                            url,
                                            NamedTextColor.AQUA
                                        )
                                            .decorate(TextDecoration.UNDERLINED)
                                            .clickEvent(ClickEvent.openUrl(url))
                                    )
                                );
                            return Command.SINGLE_SUCCESS;
                        })
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("edelete")
                        .requires(source -> source.getSender().isOp())
                        .then(
                            Commands.argument(
                                "targets",
                                ArgumentTypes.entities()
                            ).executes(ctx -> {
                                EntitySelectorArgumentResolver resolver = ctx.getArgument(
                                    "targets",
                                    EntitySelectorArgumentResolver.class
                                );
                                List<Entity> targets = resolver.resolve(
                                    ctx.getSource()
                                );
                                for (Entity entity : targets) {
                                    entity.remove();
                                }
                                ctx.getSource()
                                    .getSender()
                                    .sendMessage(
                                        Component.text(
                                            "Removed " +
                                                targets.size() +
                                                " entities.",
                                            NamedTextColor.GREEN
                                        )
                                    );
                                return Command.SINGLE_SUCCESS;
                            })
                        )
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("containment")
                        .then(
                            Commands.literal("host")
                                .executes(ctx -> {
                                    CommandSender sender = ctx
                                        .getSource()
                                        .getSender();
                                    if (sender instanceof Player player) {
                                        ContainmentLobbyType.forceHost(player);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    sender.sendMessage(
                                        Component.text(
                                            "Only players can use this command.",
                                            NamedTextColor.RED
                                        )
                                    );
                                    return 0;
                                })
                        )
                        .then(
                            Commands.literal("recover")
                                .executes(ctx -> {
                                    CommandSender sender = ctx
                                        .getSource()
                                        .getSender();
                                    if (!(sender instanceof Player player)) {
                                        sender.sendMessage(
                                            Component.text(
                                                "Only players can use this command.",
                                                NamedTextColor.RED
                                            )
                                        );
                                        return 0;
                                    }
                                    if (
                                        ContainmentLobbyType.recoverGhostState(
                                            player
                                        )
                                    ) {
                                        player.sendMessage(
                                            Component.text(
                                                "Containment ghost state recovered.",
                                                NamedTextColor.GREEN
                                            )
                                        );
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    player.sendMessage(
                                        Component.text(
                                            "No recoverable Containment ghost state found.",
                                            NamedTextColor.YELLOW
                                        )
                                    );
                                    return 0;
                                })
                        )
                        .then(
                            Commands.literal("task")
                                .requires(source ->
                                    source.getExecutor() instanceof Player player &&
                                    player.isOp()
                                )
                                .then(
                                    Commands.argument(
                                        "task",
                                        StringArgumentType.greedyString()
                                    )
                                        .suggests((ctx, builder) -> {
                                            CommandSender sender = ctx
                                                .getSource()
                                                .getSender();
                                            if (sender instanceof Player player) {
                                                ContainmentLobbyType
                                                    .availableTaskIds(player)
                                                    .forEach(builder::suggest);
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            CommandSender sender = ctx
                                                .getSource()
                                                .getSender();
                                            if (!(sender instanceof Player player)) {
                                                sender.sendMessage(
                                                    Component.text(
                                                        "Only players can use this command.",
                                                        NamedTextColor.RED
                                                    )
                                                );
                                                return 0;
                                            }
                                            return ContainmentLobbyType.forceTask(
                                                    player,
                                                    StringArgumentType.getString(
                                                        ctx,
                                                        "task"
                                                    )
                                                )
                                                ? Command.SINGLE_SUCCESS
                                                : 0;
                                        })
                                )
                        )
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("lobby")
                        .requires(source ->
                            source.getExecutor() instanceof Player
                        )
                        .executes((CommandContext<CommandSourceStack> ctx) -> {
                            CommandSender sender = ctx
                                .getSource()
                                .getExecutor();
                            if (sender instanceof Player player) {
                                ManaKitLobbyType.ManaKitLobbyInstance lobby =
                                    ManaKitLobbyType.getLobbyForPlayer(player);
                                if (
                                    lobby == null ||
                                    !lobby.sendSpectatorToLobby(player)
                                ) {
                                    player.sendMessage(
                                        ChatColor.RED +
                                            "Only Kit Rotation spectators can use /lobby."
                                    );
                                }
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("shadowworld")
                        .requires(source ->
                            source.getExecutor() instanceof Player player &&
                            player.isOp()
                        )
                        .then(
                            Commands.argument(
                                "ticks",
                                IntegerArgumentType.integer(1)
                            ).executes(ctx -> {
                                Player player = (Player) ctx
                                    .getSource()
                                    .getExecutor();
                                int ticks = IntegerArgumentType.getInteger(
                                    ctx,
                                    "ticks"
                                );
                                boolean entered;
                                if (ManaKit.isInShadowWorld(player)) {
                                    ManaKit.setShadowWorldTimer(player, ticks);
                                    entered = true;
                                } else {
                                    entered = ManaKit.enterShadowWorld(
                                        player,
                                        ticks
                                    );
                                }
                                if (entered) {
                                    player.sendMessage(
                                        ChatColor.GREEN +
                                            "Shadow world duration set to " +
                                            ticks +
                                            " ticks."
                                    );
                                } else {
                                    player.sendMessage(
                                        ChatColor.RED +
                                            "You must be in a map world to enter its shadow world."
                                    );
                                }
                                return Command.SINGLE_SUCCESS;
                            })
                        )
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("kit")
                        .requires(source ->
                            source.getExecutor() instanceof Player player &&
                            ManaKitLobbyType.isInManaKitLobby(player)
                        )
                        .executes((CommandContext<CommandSourceStack> ctx) -> {
                            ManaKitListener.instance.kit(
                                ctx.getSource().getExecutor(),
                                null
                            );
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(
                            Commands.argument("id", StringArgumentType.string())
                                .suggests((ctx, builder) -> {
                                    String remaining = builder
                                        .getRemaining()
                                        .toLowerCase();
                                    ManaKitListener.instance.manaKitRegistry
                                        .keySet()
                                        .stream()
                                        .filter(kitId ->
                                            kitId
                                                .toLowerCase()
                                                .startsWith(remaining)
                                        )
                                        .forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(
                                    (
                                        CommandContext<CommandSourceStack> ctx
                                    ) -> {
                                        String id =
                                            StringArgumentType.getString(
                                                ctx,
                                                "id"
                                            );
                                        ManaKitListener.instance.kit(
                                            ctx.getSource().getExecutor(),
                                            id
                                        );
                                        return Command.SINGLE_SUCCESS;
                                    }
                                )
                        )
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("matchend")
                        .requires(source ->
                            source.getExecutor() instanceof Player player &&
                            ManaKitLobbyType.isInManaKitLobby(player)
                        )
                        .executes(ctx -> {
                            if (
                                ctx.getSource().getExecutor() instanceof Player player
                            ) {
                                ManaKitLobbyType.ManaKitLobbyInstance lobby =
                                    ManaKitLobbyType.getLobbyForPlayer(player);
                                if (lobby != null) {
                                    lobby.voteToEndMatch(player);
                                }
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("skipphase")
                        .requires(source ->
                            source.getExecutor() instanceof Player player &&
                            player.isOp() &&
                            ManaKitLobbyType.isInManaKitLobby(player)
                        )
                        .executes(ctx -> {
                            if (
                                ctx.getSource().getExecutor() instanceof Player player
                            ) {
                                ManaKitLobbyType.ManaKitLobbyInstance lobby =
                                    ManaKitLobbyType.getLobbyForPlayer(player);
                                if (lobby != null) {
                                    lobby.skipCurrentPhase(player);
                                }
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .build()
                );

                commands.registrar().register(
                    Commands.literal("weatherqueue")
                        .requires(source ->
                            source.getSender().hasPermission("admin.weather")
                        )
                        .then(
                            Commands.literal("clear").executes(ctx -> {
                                Player p = (Player) ctx.getSource().getSender();
                                WeatherManager.instance.clearWeather(
                                    p.getWorld()
                                );
                                return Command.SINGLE_SUCCESS;
                            })
                        )
                        .then(
                            Commands.literal("rain").then(
                                Commands.argument(
                                    "seconds",
                                    IntegerArgumentType.integer(1)
                                ).executes(ctx -> {
                                    Player p = (Player) ctx
                                        .getSource()
                                        .getSender();
                                    int seconds =
                                        IntegerArgumentType.getInteger(
                                            ctx,
                                            "seconds"
                                        );
                                    WeatherManager.instance.queueWeather(
                                        p.getWorld(),
                                        WeatherManager.WeatherType.RAIN,
                                        seconds * 20L
                                    );
                                    return Command.SINGLE_SUCCESS;
                                })
                            )
                        )
                        .then(
                            Commands.literal("storm").then(
                                Commands.argument(
                                    "seconds",
                                    IntegerArgumentType.integer(1)
                                ).executes(ctx -> {
                                    Player p = (Player) ctx
                                        .getSource()
                                        .getSender();
                                    int seconds =
                                        IntegerArgumentType.getInteger(
                                            ctx,
                                            "seconds"
                                        );
                                    WeatherManager.instance.queueWeather(
                                        p.getWorld(),
                                        WeatherManager.WeatherType.STORM,
                                        seconds * 20L
                                    );
                                    return Command.SINGLE_SUCCESS;
                                })
                            )
                        )
                        .build()
                );
            }
        );
    }

    @Override
    public void onDisable() {
        MannequinFighter.stopAll();
        if (blindnessVisibilityListener != null) {
            blindnessVisibilityListener.clearHiddenEntities();
        }
        if (LobbyManager.instance != null) {
            LobbyManager.instance.onDestroy();
        }
        GlobalScoreboardManager.scoreboardHandlerRegistry.clear();
        GlobalTablistManager.tablistHandlerRegistry.clear();
        HandlerList.unregisterAll((org.bukkit.plugin.Plugin) this);
    }

    @EventHandler
    public void onMannequinSpawn(EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof Mannequin mannequin)) return;

        MannequinFighter.Difficulty difficulty = null;
        if (mannequin.getScoreboardTags().contains("fighter_easy")) {
            difficulty = MannequinFighter.Difficulty.EASY;
        } else if (mannequin.getScoreboardTags().contains("fighter_medium")) {
            difficulty = MannequinFighter.Difficulty.MEDIUM;
        } else if (mannequin.getScoreboardTags().contains("fighter_hard")) {
            difficulty = MannequinFighter.Difficulty.HARD;
        } else if (mannequin.getScoreboardTags().contains("fighter_expert")) {
            difficulty = MannequinFighter.Difficulty.EXPERT;
        } else if (mannequin.getScoreboardTags().contains("fighter_master")) {
            difficulty = MannequinFighter.Difficulty.MASTER;
        }
        if (difficulty != null) new MannequinFighter(this, mannequin, difficulty);
    }

    public void hub(CommandSender sender) {
        if (!(sender instanceof Player)) return;

        Player player = (Player) sender;
        if (player.getScoreboardTags().contains("fighting")) {
            player.sendMessage(ChatColor.DARK_RED + "You are fighting!");
            return;
        }

        player.clearActivePotionEffects();

        player.teleport(
            new Location(Bukkit.getWorld("hub"), 6, 98, 35, 0, 0)
        );
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        ContainmentLobbyType.restoreGhostStateOnJoin(player);
        e.joinMessage(null);
        if (ContainmentLobbyType.isContainmentWorldName(player.getWorld().getName())) {
            return;
        }
        Component message = Component.text(player.getName() + " joined. :D");
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (
                !ContainmentLobbyType.isContainmentWorldName(
                    viewer.getWorld().getName()
                )
            ) viewer.sendMessage(message);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player player = e.getPlayer();
        e.quitMessage(null);
        if (ContainmentLobbyType.isContainmentWorldName(player.getWorld().getName())) {
            return;
        }
        Component message = Component.text(player.getName() + " left. ;[");
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (
                viewer != player &&
                !ContainmentLobbyType.isContainmentWorldName(
                    viewer.getWorld().getName()
                )
            ) viewer.sendMessage(message);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent e) {
        if (
            Boolean.FALSE.equals(
                e.getLocation().getWorld().getGameRuleValue(GameRules.MOB_GRIEFING)
            )
        ) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent e) {
        if (
            Boolean.FALSE.equals(
                e.getBlock().getWorld().getGameRuleValue(GameRules.MOB_GRIEFING)
            )
        ) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerJump(PlayerJumpEvent event) {
        PotionEffect jumpBoost = event
            .getPlayer()
            .getPotionEffect(PotionEffectType.JUMP_BOOST);

        if (
            jumpBoost != null && jumpBoost.getAmplifier() == 255
        ) event.setCancelled(true);
    }
}
