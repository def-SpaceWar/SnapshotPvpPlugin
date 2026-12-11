package com.defspacemine.snapshotpvp.manakit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.customegg.CustomEggListener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

public class Tactician extends ManaKit {

    private static final String SHULKER_WORLD = "goopshotpeshvp";
    private static final int SHULKER_X = -186;
    private static final int SHULKER_Y = 13;
    private static final int SHULKER_Z = -185;
    private static final int ARROW_RESTOCK_TICKS = 100;
    private static final int ATTACKS_FOR_AIRSTRIKE = 12;
    private static final int AIRSTRIKE_WARNING_TICKS = 40;
    private static final int AIRSTRIKE_BOMB_COUNT = 12;
    private static final int AIRSTRIKE_FUSE_TICKS = 60;
    private static final int SULFUR_TNT_FUSE_TICKS = CustomEggListener.TNT_CUBE_FUSE_TICKS;
    private static final double AIRSTRIKE_START_DISTANCE = 4.0;
    private static final double AIRSTRIKE_SPACING = 3.0;
    private static final int GEYSER_TNT_COUNT = 8;
    private static final int GEYSER_FUSE_MIN_TICKS = 30;
    private static final int GEYSER_FUSE_MAX_TICKS = 50;
    private static final TextColor TACTICIAN_GREEN = TextColor.color(0x50C878);
    private static final NamespacedKey arrowRestockCounter = ManaKitListener.MANA_KIT_DATA0;
    private static final NamespacedKey airstrikeAttackCounter = ManaKitListener.MANA_KIT_DATA1;
    private static final NamespacedKey tntItemTag = new NamespacedKey(
            "defspacemine",
            "tactician_tnt");
    private static final NamespacedKey airstrikeItemTag = new NamespacedKey(
            "defspacemine",
            "tactician_airstrike");
    private static final Particle.DustOptions AIRSTRIKE_MARKER = new Particle.DustOptions(Color.fromRGB(0x50C878),
            1.5f);

    private final ItemStack tntItem;
    private final ItemStack airstrikeItem;

    public Tactician() {
        super("tactician", "Tactician", "[Utility Bomber]", 0);

        tntItem = createAbilityItem(
                Material.TNT,
                "Tactical TNT",
                tntItemTag);
        airstrikeItem = createAbilityItem(
                Material.FIREWORK_ROCKET,
                "Airstrike",
                airstrikeItemTag);
    }

    private ItemStack createAbilityItem(
            Material material,
            String name,
            NamespacedKey tag) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(
                Component.text(name, TACTICIAN_GREEN)
                        .decoration(TextDecoration.ITALIC, false));
        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        meta.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public ItemStack getIcon() {
        return getIconFromShulker(SHULKER_X, SHULKER_Y, SHULKER_Z);
    }

    @Override
    public void giveKit(Player player) {
        resetKit(player);
        ManaKitListener.giveItemsFromShulker(
                player,
                SHULKER_WORLD,
                SHULKER_X,
                SHULKER_Y,
                SHULKER_Z);
        SnapshotPvpPlugin.clearInv(player, Material.ARROW);
        if (SnapshotPvpPlugin.countInv(player, tntItem) == 0)
            giveAbilityItem(player, tntItem);
    }

    @Override
    public void resetKit(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, id);
        pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, 0);
        pdc.set(airstrikeAttackCounter, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onEnterCombat(Player player) {
        resetKit(player);
    }

    @Override
    public void onLeaveCombat(Player player) {
        SnapshotPvpPlugin.clearInv(player, Material.ARROW);
        SnapshotPvpPlugin.clearInv(player, tntItem);
        SnapshotPvpPlugin.clearInv(player, airstrikeItem);
        resetKit(player);
    }

    @Override
    public void onCombatTick(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        int arrowTicks = pdc.getOrDefault(
                arrowRestockCounter,
                PersistentDataType.INTEGER,
                0) + 1;
        if (arrowTicks >= ARROW_RESTOCK_TICKS) {
            arrowTicks = 0;
            if (SnapshotPvpPlugin.countInv(player, Material.ARROW) == 0) {
                giveAbilityItem(player, new ItemStack(Material.ARROW));
                if (SnapshotPvpPlugin.countInv(player, tntItem) == 0) {
                    giveAbilityItem(player, tntItem);
                }
            }
        }
        pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, arrowTicks);

        int attackCount = pdc.getOrDefault(
                airstrikeAttackCounter,
                PersistentDataType.INTEGER,
                0);
        if (attackCount >= ATTACKS_FOR_AIRSTRIKE) {
            giveAbilityItem(player, airstrikeItem);
            pdc.set(airstrikeAttackCounter, PersistentDataType.INTEGER, 0);
            attackCount = 0;
        }

        int killstreak = SnapshotPvpPlugin.getPlayerScore(
                player,
                "dummyKillstreak");
        int arrows = SnapshotPvpPlugin.countInv(player, Material.ARROW);
        player.sendActionBar(
                Component.text("Arrow: ", NamedTextColor.GREEN)
                        .append(
                                Component.text(
                                        arrows == 0 ? arrowTicks + "/" + ARROW_RESTOCK_TICKS
                                                : arrows +
                                                        "/1",
                                        NamedTextColor.WHITE))
                        .append(Component.text("  |  ", NamedTextColor.GRAY))
                        .append(Component.text("Airstrike: ", NamedTextColor.GOLD))
                        .append(
                                Component.text(
                                        attackCount + "/" + ATTACKS_FOR_AIRSTRIKE,
                                        NamedTextColor.WHITE))
                        .append(Component.text("  |  ", NamedTextColor.GRAY))
                        .append(Component.text("Killstreak: ", NamedTextColor.RED))
                        .append(Component.text(killstreak + "/3", NamedTextColor.WHITE)));

        if (killstreak >= 1)
            player.addPotionEffect(
                    new PotionEffect(PotionEffectType.STRENGTH, 100, 0));
        if (killstreak >= 2)
            player.addPotionEffect(
                    new PotionEffect(PotionEffectType.SPEED, 100, 1));
        if (killstreak >= 3)
            player.addPotionEffect(
                    new PotionEffect(PotionEffectType.HASTE, 100, 0));
    }

    @Override
    public void onDamageDealt(
            Player player,
            EntityDamageByEntityEvent event) {
        if (!ManaKit.isPlayerOrFighterTarget(event.getEntity()))
            return;

        PersistentDataContainer pdc = player.getPersistentDataContainer();
        int attackCount = pdc.getOrDefault(
                airstrikeAttackCounter,
                PersistentDataType.INTEGER,
                0);
        pdc.set(
                airstrikeAttackCounter,
                PersistentDataType.INTEGER,
                attackCount + 1);
    }

    @Override
    public void onKill(Player player, EntityDeathEvent event) {
        if (!ManaKit.isPlayerOrFighterTarget(event.getEntity()))
            return;

        Location origin = event.getEntity().getLocation().add(0, 0.5, 0);

        new BukkitRunnable() {
            private int spawned;

            @Override
            public void run() {
                if (spawned >= GEYSER_TNT_COUNT || !player.isOnline()) {
                    cancel();
                    return;
                }
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                TNTPrimed tnt = (TNTPrimed) origin
                        .getWorld()
                        .spawnEntity(origin, EntityType.TNT);
                tnt.setFuseTicks(rng.nextInt(
                        GEYSER_FUSE_MIN_TICKS,
                        GEYSER_FUSE_MAX_TICKS + 1));
                tnt.setIsIncendiary(false);
                tnt.setVelocity(new Vector(
                        rng.nextDouble(-0.15, 0.15),
                        rng.nextDouble(0.7, 1.1),
                        rng.nextDouble(-0.15, 0.15)));
                CustomEggListener.injectOwner(tnt, player);
                origin.getWorld().spawnParticle(Particle.EXPLOSION, origin, 1);
                spawned++;
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 2L);
    }

    @Override
    public void onInteract(Player player, PlayerInteractEvent event) {
        handleInteract(player, event);
    }

    @Override
    public void onInteractShadow(Player player, PlayerInteractEvent event) {
        handleInteract(player, event);
    }

    private void handleInteract(Player player, PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND ||
                (event.getAction() != Action.RIGHT_CLICK_AIR &&
                        event.getAction() != Action.RIGHT_CLICK_BLOCK))
            return;

        ItemStack item = event.getItem();
        if (hasItemTag(item, tntItemTag)) {
            event.setCancelled(true);
            if (spawnSulfurTnt(player))
                consumeHeldItem(player);
        } else if (hasItemTag(item, airstrikeItemTag)) {
            event.setCancelled(true);
            consumeHeldItem(player);
            callAirstrike(player);
        }
    }

    private boolean spawnSulfurTnt(Player player) {
        Vector direction = player.getLocation().getDirection().setY(0);
        if (direction.lengthSquared() < 0.01) {
            direction = new Vector(0, 0, 1);
        } else {
            direction.normalize();
        }

        Location spawnLocation = player
                .getLocation()
                .add(direction.multiply(1.5))
                .add(0, 0.2, 0);
        SulfurCube cube = (SulfurCube) spawnLocation
                .getWorld()
                .spawnEntity(spawnLocation, EntityType.SULFUR_CUBE);
        cube.setInvisible(true);
        cube.setSilent(true);
        CustomEggListener.injectOwner(cube, player);
        cube.setGravity(true);
        // The cube carries the TNT in its body slot instead of having a primed
        // TNT riding it. A riding TNT entity intercepts hits meant for the cube
        // and keeps it from being knocked around. The real TNT is spawned at the
        // cube's last position when the fuse runs out.
        cube.getEquipment().setItem(EquipmentSlot.BODY, new ItemStack(Material.TNT));
        cube.getEquipment().setDropChance(EquipmentSlot.BODY, 0f);
        SnapshotPvpPlugin.addToTeam(player, cube);
        cube.setGlowing(true);

        spawnLocation.getWorld().playSound(
                spawnLocation,
                Sound.ENTITY_TNT_PRIMED,
                1f,
                1f);

        new BukkitRunnable() {
            private int ticks;
            private Location lastLocation = spawnLocation.clone();

            @Override
            public void run() {
                if (cube.isValid()) {
                    lastLocation = cube.getLocation();
                }

                if (ticks >= SULFUR_TNT_FUSE_TICKS) {
                    if (cube.isValid())
                        cube.remove();
                    TNTPrimed tnt = (TNTPrimed) lastLocation
                            .getWorld()
                            .spawnEntity(lastLocation, EntityType.TNT);
                    tnt.setFuseTicks(1);
                    tnt.setIsIncendiary(false);
                    CustomEggListener.injectOwner(tnt, player);
                    cancel();
                    return;
                }
                ticks++;
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 1L, 1L);

        playAbilityFeedback(player);
        return true;
    }

    private void callAirstrike(Player player) {
        Vector forward = player.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) {
            forward = new Vector(0, 0, 1);
        } else {
            forward.normalize();
        }

        Location origin = player.getLocation();
        List<Location> landingLocations = new ArrayList<>(
                AIRSTRIKE_BOMB_COUNT);
        for (int i = 0; i < AIRSTRIKE_BOMB_COUNT; i++) {
            Location point = origin
                    .clone()
                    .add(
                            forward
                                    .clone()
                                    .multiply(AIRSTRIKE_START_DISTANCE + i * AIRSTRIKE_SPACING));
            Location landing = point
                    .getWorld()
                    .getHighestBlockAt(point, HeightMap.MOTION_BLOCKING)
                    .getLocation()
                    .add(0.5, 1, 0.5);
            landingLocations.add(landing);
        }

        playAbilityFeedback(player);
        new BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                if (ticks >= AIRSTRIKE_WARNING_TICKS) {
                    for (Location landing : landingLocations) {
                        spawnAirstrikeTnt(player, landing);
                    }
                    cancel();
                    return;
                }

                if (ticks % 5 == 0) {
                    for (Location landing : landingLocations) {
                        landing
                                .getWorld()
                                .spawnParticle(
                                        Particle.DUST,
                                        landing.clone().add(0, 0.1, 0),
                                        16,
                                        0.45,
                                        0,
                                        0.45,
                                        0,
                                        AIRSTRIKE_MARKER);
                    }
                }
                ticks++;
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 1L);
    }

    private void spawnAirstrikeTnt(Player player, Location landing) {
        Location spawnLocation = landing.clone().add(0, 10, 0);
        TNTPrimed tnt = (TNTPrimed) spawnLocation
                .getWorld()
                .spawnEntity(spawnLocation, EntityType.TNT);
        tnt.setFuseTicks(AIRSTRIKE_FUSE_TICKS);
        tnt.setIsIncendiary(false);
        CustomEggListener.injectOwner(tnt, player);
    }

    private void consumeHeldItem(Player player) {
        PlayerInventory inventory = player.getInventory();
        ItemStack heldItem = inventory.getItemInMainHand();
        if (heldItem.getAmount() <= 1) {
            inventory.setItemInMainHand(null);
        } else {
            heldItem.setAmount(heldItem.getAmount() - 1);
        }
    }

    private void giveAbilityItem(Player player, ItemStack item) {
        var leftovers = player.getInventory().addItem(item.clone());
        leftovers
                .values()
                .forEach(leftover -> player.getWorld().dropItemNaturally(
                        player.getLocation(),
                        leftover));
        playItemGainFeedback(player);
    }

    private boolean hasItemTag(ItemStack item, NamespacedKey tag) {
        return item != null &&
                item.hasItemMeta() &&
                item
                        .getItemMeta()
                        .getPersistentDataContainer()
                        .has(tag, PersistentDataType.BYTE);
    }
}