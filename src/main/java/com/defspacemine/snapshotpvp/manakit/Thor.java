package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.WeatherManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public class Thor extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -180;

    private static final int MAX_CHARGE = 6;
    private static final int LEAP_COOLDOWN = 160; // 8s
    private static final double SLAM_RADIUS = 6.0;
    private static final double SLAM_DAMAGE = 6.5;

    private final NamespacedKey chargeKey = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey leapSafeKey = ManaKitListener.MANA_KIT_DATABOOL0;
    private final DustOptions lightningBlue = new DustOptions(
        Color.fromRGB(110, 225, 255),
        1.4f
    );
    private final ItemStack mjolnir;

    public Thor() {
        super("thor", "Thor", "[Melee Control]", 3);
        mjolnir = new ItemStack(Material.TRIDENT);
        ItemMeta meta = mjolnir.getItemMeta();
        if (meta != null) {
            meta.displayName(
                Component.text("Mjolnir", NamedTextColor.AQUA)
                    .decoration(TextDecoration.BOLD, true)
                    .decoration(TextDecoration.ITALIC, false)
            );
            meta.addEnchant(Enchantment.LOYALTY, 3, true);
            meta.addEnchant(Enchantment.CHANNELING, 1, true);
            meta.setUnbreakable(true);
            mjolnir.setItemMeta(meta);
        }
    }

    @Override
    public ItemStack getIcon() {
        ItemStack icon = ManaKitListener.getItemFromShulker(
            26,
            SHULKER_WORLD,
            SHULKER_X,
            SHULKER_Y,
            SHULKER_Z
        );
        return (icon != null && !icon.getType().isAir())
            ? getIconFromShulker(SHULKER_X, SHULKER_Y, SHULKER_Z)
            : new ItemStack(Material.TRIDENT);
    }

    @Override
    public void giveKit(Player p) {
        resetKit(p);
        ManaKitListener.giveItemsFromShulker(
            p,
            SHULKER_WORLD,
            SHULKER_X,
            SHULKER_Y,
            SHULKER_Z
        );
    }

    @Override
    public void resetKit(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(chargeKey, PersistentDataType.INTEGER, 0);
        pdc.set(leapSafeKey, PersistentDataType.BOOLEAN, false);
        p.setCooldown(Material.NETHERITE_AXE, 0);
    }

    @Override
    public void onEnterCombat(Player p) {
        resetKit(p);
    }

    @Override
    public void onLeaveCombat(Player p) {
        p.clearActivePotionEffects();
        resetKit(p);
    }

    @Override
    public void onDeath(Player p, PlayerDeathEvent e) {
        PlayerInventory inv = p.getInventory();
        if (
            !inv.contains(Material.TRIDENT) &&
            inv.getItemInOffHand().getType() != Material.TRIDENT
        ) {
            removeOwnedTridents(p);
            inv.addItem(mjolnir.clone());
        }
    }

    @Override
    public void onCombatTick(Player p) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int charge = pdc.getOrDefault(chargeKey, PersistentDataType.INTEGER, 0);
        boolean inStorm = p.getWorld().hasStorm();

        // Passive charge gain during storms
        if (inStorm && charge < MAX_CHARGE && p.getTicksLived() % 40 == 0) {
            charge++;
            pdc.set(chargeKey, PersistentDataType.INTEGER, charge);
        }

        // Negate fall damage after Bifrost Leap
        if (pdc.getOrDefault(leapSafeKey, PersistentDataType.BOOLEAN, false)) {
            p.setFallDistance(0f);
            if (p.isOnGround() && p.getVelocity().getY() <= 0.05) {
                pdc.set(leapSafeKey, PersistentDataType.BOOLEAN, false);
            }
        }

        if (inStorm) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.SPEED, 100, 0, false, false)
            );
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.STRENGTH,
                    100,
                    killstreak >= 3 ? 1 : 0,
                    false,
                    false
                )
            );
        } else if (killstreak >= 3) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.STRENGTH, 100, 0, false, false)
            );
        }

        if (killstreak >= 1) {
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.RESISTANCE,
                    100,
                    0,
                    false,
                    false
                )
            );
        }
        if (killstreak >= 2) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.HASTE, 100, 0, false, false)
            );
        }

        if (charge >= MAX_CHARGE && p.getTicksLived() % 5 == 0) {
            p.getWorld().spawnParticle(
                Particle.DUST,
                p.getLocation().add(0, 1.1, 0),
                4,
                0.35,
                0.5,
                0.35,
                0,
                lightningBlue
            );
        }

        int leapCd = p.getCooldown(Material.NETHERITE_AXE);
        Component chargeText =
            charge >= MAX_CHARGE
                ? Component.text("SLAM READY", NamedTextColor.AQUA, TextDecoration.BOLD)
                : Component.text(charge + "/" + MAX_CHARGE, NamedTextColor.WHITE);

        p.sendActionBar(
            Component.text("Storm: ", NamedTextColor.AQUA)
                .append(chargeText)
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Leap: ", NamedTextColor.YELLOW))
                .append(
                    leapCd > 0
                        ? Component.text(
                              String.format("%.1fs", leapCd / 20.0),
                              NamedTextColor.WHITE
                          )
                        : Component.text("READY", NamedTextColor.GREEN)
                )
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Killstreak: ", NamedTextColor.RED))
                .append(Component.text(killstreak + "/3", NamedTextColor.WHITE))
        );
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) {
            return;
        }
        if (
            e.getItem() == null ||
            e.getItem().getType() != Material.NETHERITE_AXE
        ) {
            return;
        }

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int charge = pdc.getOrDefault(chargeKey, PersistentDataType.INTEGER, 0);

        if (charge >= MAX_CHARGE) {
            e.setCancelled(true);
            pdc.set(chargeKey, PersistentDataType.INTEGER, 0);
            triggerBifrostSlam(p);
            return;
        }

        if (p.hasCooldown(Material.NETHERITE_AXE)) return;
        e.setCancelled(true);
        p.setCooldown(Material.NETHERITE_AXE, LEAP_COOLDOWN);
        pdc.set(leapSafeKey, PersistentDataType.BOOLEAN, true);

        Vector launch = p
            .getLocation()
            .getDirection()
            .setY(0)
            .normalize()
            .multiply(1.05)
            .setY(0.85);
        p.setVelocity(launch);
        p.getWorld().playSound(
            p.getLocation(),
            Sound.ENTITY_LIGHTNING_BOLT_THUNDER,
            0.7f,
            1.4f
        );
        p.getWorld().spawnParticle(
            Particle.DUST,
            p.getLocation().add(0, 0.5, 0),
            20,
            0.4,
            0.3,
            0.4,
            0,
            lightningBlue
        );
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (
            e.getDamageSource().getDamageType() == DamageType.LIGHTNING_BOLT ||
            !ManaKit.isPlayerOrFighterTarget(e.getEntity())
        ) {
            return;
        }
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int charge = pdc.getOrDefault(chargeKey, PersistentDataType.INTEGER, 0);
        if (charge < MAX_CHARGE) {
            pdc.set(chargeKey, PersistentDataType.INTEGER, charge + 1);
        }
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        if (e.getDamageSource().getDamageType() == DamageType.LIGHTNING_BOLT) {
            e.setCancelled(true);
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        p.getPersistentDataContainer().set(
            chargeKey,
            PersistentDataType.INTEGER,
            MAX_CHARGE
        );
        if (SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak") >= 2) {
            WeatherManager.instance.queueWeather(
                p.getWorld(),
                WeatherManager.WeatherType.STORM,
                300L
            );
        }
    }

    private void triggerBifrostSlam(Player p) {
        Location center = p.getLocation();
        World world = p.getWorld();
        WeatherManager.instance.queueWeather(
            world,
            WeatherManager.WeatherType.STORM,
            300L
        );

        world.playSound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 0.8f);
        world.playSound(center, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 0.9f);

        for (int i = 0; i < 36; i++) {
            double ang = (2 * Math.PI * i) / 36;
            Location ring = center
                .clone()
                .add(
                    SLAM_RADIUS * Math.cos(ang),
                    0.2,
                    SLAM_RADIUS * Math.sin(ang)
                );
            world.spawnParticle(
                Particle.DUST,
                ring,
                1,
                0,
                0,
                0,
                0,
                lightningBlue
            );
        }

        DamageSource source = DamageSource.builder(DamageType.LIGHTNING_BOLT)
            .withCausingEntity(p)
            .withDirectEntity(p)
            .build();

        for (Entity ent : world.getNearbyEntities(
            center,
            SLAM_RADIUS,
            4.0,
            SLAM_RADIUS
        )) {
            if (!(ent instanceof LivingEntity target)) continue;
            if (
                ent instanceof ArmorStand ||
                target.isDead() ||
                target.equals(p) ||
                SnapshotPvpPlugin.isSameTeam(p, target)
            ) continue;
            if (
                target instanceof Player other &&
                other.getGameMode() == GameMode.SPECTATOR
            ) continue;

            if (target instanceof Player victimPlayer) {
                SnapshotPvpPlugin.strikeLightning(victimPlayer, p);
            } else {
                world.strikeLightningEffect(target.getLocation());
            }

            target.damage(SLAM_DAMAGE, source);
            Vector kb = target
                .getLocation()
                .toVector()
                .subtract(center.toVector())
                .setY(0);
            if (kb.lengthSquared() < 1.0E-4) kb = new Vector(0, 0, 1);
            target.setVelocity(kb.normalize().multiply(0.95).setY(0.55));
        }
    }
}