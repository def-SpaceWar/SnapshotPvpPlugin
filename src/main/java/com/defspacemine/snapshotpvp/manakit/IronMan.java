package com.defspacemine.snapshotpvp.manakit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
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
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

public class IronMan extends ManaKit {

    @Override
    public ItemStack getIcon() {
        ItemStack shulkerIcon = ManaKitListener.getItemFromShulker(
                26,
                SHULKER_WORLD,
                SHULKER_X,
                SHULKER_Y,
                SHULKER_Z);
        if (shulkerIcon != null && !shulkerIcon.getType().isAir()) {
            return getIconFromShulker(SHULKER_X, SHULKER_Y, SHULKER_Z);
        }

        ItemStack fallback = new ItemStack(Material.LEATHER_HELMET);
        if (fallback.getItemMeta() instanceof org.bukkit.inventory.meta.LeatherArmorMeta leatherMeta) {
            leatherMeta.setColor(Color.fromRGB(0xB81D1D));
            if (leatherMeta instanceof org.bukkit.inventory.meta.ArmorMeta armorMeta) {
                armorMeta.setTrim(
                        new org.bukkit.inventory.meta.trim.ArmorTrim(
                                org.bukkit.inventory.meta.trim.TrimMaterial.GOLD,
                                org.bukkit.inventory.meta.trim.TrimPattern.SENTRY));
            }
            fallback.setItemMeta(leatherMeta);
        }
        return fallback;
    }

    // === CONFIGURABLE SHULKER BOX LOCATION ===
    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -182;

    // === ARC REACTOR & ABILITY TUNING ===
    private static final int MAX_POWER = 200; // Displayed as 0%-100%
    private static final int THRUSTER_COST_PER_TICK = 2; // 1% per tick
    private static final int MELEE_POWER_GAIN = 12; // +6% per melee hit
    private static final int KILL_POWER_GAIN = 80; // +40% on kill

    private static final int REPULSOR_COST = 24; // 12%
    private static final int REPULSOR_COOLDOWN_TICKS = 14; // 0.7s
    private static final double REPULSOR_RANGE = 18.0;
    private static final double REPULSOR_BASE_DAMAGE = 5.0;
    private static final double REPULSOR_OVERCHARGED_DAMAGE = 6.5;

    private static final int MISSILE_COST = 60; // 30%
    private static final int MISSILE_COOLDOWN_TICKS = 120; // 6s
    private static final double MISSILE_LOCK_RANGE = 22.0;
    private static final double MISSILE_DAMAGE = 3.5;
    private static final double MISSILE_SPEED = 0.9;
    private static final int MISSILE_MAX_TICKS = 45;

    private static final int UNIBEAM_COST = 120; // 60%
    private static final int UNIBEAM_COOLDOWN_TICKS = 200; // 10s
    private static final int UNIBEAM_CHARGE_TICKS = 15; // 0.75s
    private static final double UNIBEAM_RANGE = 24.0;
    private static final double UNIBEAM_DAMAGE = 11.0;

    private static final double NANO_TRIGGER_HP = 8.0; // 4 hearts

    // === PDC KEYS ===
    private final NamespacedKey powerKey = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey isChargingKey = ManaKitListener.MANA_KIT_DATABOOL0;
    private final NamespacedKey nanoUsedKey = ManaKitListener.MANA_KIT_DATABOOL1;

    // === PARTICLES ===
    private final DustOptions arcCyan = new DustOptions(
            Color.fromRGB(90, 240, 255),
            1.25f);
    private final DustOptions arcCore = new DustOptions(
            Color.fromRGB(235, 252, 255),
            1.6f);
    private final DustOptions suitGold = new DustOptions(
            Color.fromRGB(255, 195, 40),
            1.15f);
    private final DustOptions suitRed = new DustOptions(
            Color.fromRGB(210, 30, 30),
            1.2f);

    public IronMan() {
        super("iron_man", "Iron Man", "[Ranged Movement]", 3);
    }

    @Override
    public void giveKit(Player p) {
        resetKit(p);

        ManaKitListener.giveItemsFromShulker(
                p,
                SHULKER_WORLD,
                SHULKER_X,
                SHULKER_Y,
                SHULKER_Z);
    }

    @Override
    public void resetKit(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(powerKey, PersistentDataType.INTEGER, MAX_POWER);
        pdc.set(isChargingKey, PersistentDataType.BOOLEAN, false);
        pdc.set(nanoUsedKey, PersistentDataType.BOOLEAN, false);

        p.setCooldown(Material.BLAZE_ROD, 0);
        p.setCooldown(Material.FIREWORK_STAR, 0);
        p.setCooldown(Material.HEART_OF_THE_SEA, 0);
        p.setFallDistance(0f);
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
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(isChargingKey, PersistentDataType.BOOLEAN, false);
        pdc.set(nanoUsedKey, PersistentDataType.BOOLEAN, false);
    }

    @Override
    public void onCombatTick(Player p) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        PersistentDataContainer pdc = p.getPersistentDataContainer();

        int power = pdc.getOrDefault(
                powerKey,
                PersistentDataType.INTEGER,
                MAX_POWER);
        boolean isCharging = pdc.getOrDefault(
                isChargingKey,
                PersistentDataType.BOOLEAN,
                false);
        boolean nanoUsed = pdc.getOrDefault(
                nanoUsedKey,
                PersistentDataType.BOOLEAN,
                false);

        // 1. Emergency Nanotech Shield fallback (covers fire, fall, poison, etc.)
        if (!nanoUsed && !p.isDead() && p.getHealth() <= NANO_TRIGGER_HP) {
            triggerNanotechShield(p);
            nanoUsed = true;
        }

        // 2. Flight Thrusters (Sneak mid-air) vs. Arc Reactor Recharge
        boolean thrusting = !p.isOnGround() &&
                p.isSneaking() &&
                !p.isFlying() &&
                !isCharging &&
                p.getGameMode() != GameMode.SPECTATOR &&
                power >= THRUSTER_COST_PER_TICK;

        if (thrusting) {
            applyFlightThrusters(p);
            power = Math.max(0, power - THRUSTER_COST_PER_TICK);
        } else if (!isCharging && power < MAX_POWER) {
            int regenRate = killstreak >= 3 ? 2 : 1;
            power = Math.min(MAX_POWER, power + regenRate);
        }

        pdc.set(powerKey, PersistentDataType.INTEGER, power);

        // 3. Killstreak Passives
        if (killstreak >= 1) {
            p.addPotionEffect(
                    new PotionEffect(PotionEffectType.SPEED, 100, 0, false, false));
        }
        if (killstreak >= 2) {
            p.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.RESISTANCE,
                            100,
                            0,
                            false,
                            false));
        }
        if (killstreak >= 3) {
            p.addPotionEffect(
                    new PotionEffect(PotionEffectType.HASTE, 100, 0, false, false));
        }

        // 4. Action Bar HUD
        int percent = (power * 100) / MAX_POWER;
        NamedTextColor powerColor = percent >= 60
                ? NamedTextColor.AQUA
                : (percent >= 25 ? NamedTextColor.YELLOW : NamedTextColor.RED);

        int missileCd = p.getCooldown(Material.FIREWORK_STAR);
        int unibeamCd = p.getCooldown(Material.HEART_OF_THE_SEA);

        Component missileStatus = missileCd > 0
                ? Component.text(
                        String.format("%.1fs", missileCd / 20.0),
                        NamedTextColor.WHITE)
                : (power >= MISSILE_COST
                        ? Component.text("READY", NamedTextColor.GREEN)
                        : Component.text("LOW", NamedTextColor.DARK_GRAY));

        Component unibeamStatus = isCharging
                ? Component.text("CHARGING", NamedTextColor.AQUA, TextDecoration.BOLD)
                : (unibeamCd > 0
                        ? Component.text(
                                String.format("%.1fs", unibeamCd / 20.0),
                                NamedTextColor.WHITE)
                        : (power >= UNIBEAM_COST
                                ? Component.text("READY", NamedTextColor.GREEN)
                                : Component.text("LOW", NamedTextColor.DARK_GRAY)));

        Component actionBar = Component.text("Arc: ", NamedTextColor.AQUA)
                .append(Component.text(percent + "%", powerColor))
                .append(
                        nanoUsed
                                ? Component.empty()
                                : Component.text(" [Nano]", NamedTextColor.GOLD))
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Missiles: ", NamedTextColor.GOLD))
                .append(missileStatus)
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Unibeam: ", NamedTextColor.DARK_AQUA))
                .append(unibeamStatus)
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Killstreak: ", NamedTextColor.RED))
                .append(Component.text(killstreak + "/3", NamedTextColor.WHITE));

        p.sendActionBar(actionBar);
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!e.getAction().isRightClick())
            return;

        ItemStack item = e.getItem();
        if (item == null)
            return;

        Material mat = item.getType();
        if (mat != Material.BLAZE_ROD &&
                mat != Material.FIREWORK_STAR &&
                mat != Material.HEART_OF_THE_SEA) {
            return;
        }

        e.setCancelled(true);

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.getOrDefault(isChargingKey, PersistentDataType.BOOLEAN, false)) {
            return;
        }

        if (mat == Material.BLAZE_ROD) {
            fireRepulsor(p);
        } else if (mat == Material.FIREWORK_STAR) {
            launchMicroMissiles(p);
        } else if (mat == Material.HEART_OF_THE_SEA) {
            beginUnibeamCharge(p);
        }
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.getOrDefault(isChargingKey, PersistentDataType.BOOLEAN, false)) {
            e.setCancelled(true);
            return;
        }

        // Only direct melee attacks siphon extra power back into the Arc Reactor
        if (e.getDamageSource().getDamageType() != DamageType.PLAYER_ATTACK ||
                !(e.getEntity() instanceof Player)) {
            return;
        }

        int power = pdc.getOrDefault(
                powerKey,
                PersistentDataType.INTEGER,
                MAX_POWER);
        pdc.set(
                powerKey,
                PersistentDataType.INTEGER,
                Math.min(MAX_POWER, power + MELEE_POWER_GAIN));
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.getOrDefault(nanoUsedKey, PersistentDataType.BOOLEAN, false)) {
            return;
        }

        double postHealth = p.getHealth() - e.getFinalDamage();
        if (postHealth > 0.0 && postHealth <= NANO_TRIGGER_HP) {
            triggerNanotechShield(p);
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        if (p.isDead())
            return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int power = pdc.getOrDefault(
                powerKey,
                PersistentDataType.INTEGER,
                MAX_POWER);
        pdc.set(
                powerKey,
                PersistentDataType.INTEGER,
                Math.min(MAX_POWER, power + KILL_POWER_GAIN));
        pdc.set(nanoUsedKey, PersistentDataType.BOOLEAN, false);

        p.heal(4.0);
        p.getWorld().spawnParticle(
                Particle.DUST,
                p.getLocation().add(0, 1.0, 0),
                16,
                0.35,
                0.5,
                0.35,
                0,
                arcCyan);
    }

    // ------------------------------------------------------------------
    // FLIGHT THRUSTERS
    // ------------------------------------------------------------------
    private void applyFlightThrusters(Player p) {
        Vector vel = p.getVelocity();
        Vector look = p.getLocation().getDirection();

        // Arrest hard falls quickly, then climb smoothly
        double nextY = Math.min(0.45, Math.max(vel.getY() + 0.22, -0.05));
        double nextX = vel.getX() * 0.85 + look.getX() * 0.14;
        double nextZ = vel.getZ() * 0.85 + look.getZ() * 0.14;

        Vector horiz = new Vector(nextX, 0, nextZ);
        if (horiz.lengthSquared() > 0.4225) {
            horiz.normalize().multiply(0.65);
        }

        p.setVelocity(new Vector(horiz.getX(), nextY, horiz.getZ()));
        p.setFallDistance(0f);

        Location feet = p.getLocation().add(0, 0.05, 0);
        World world = p.getWorld();
        world.spawnParticle(Particle.FLAME, feet, 2, 0.12, 0.05, 0.12, 0.03);
        world.spawnParticle(
                Particle.DUST,
                feet,
                2,
                0.14,
                0.05,
                0.14,
                0,
                arcCyan);

        if (p.getTicksLived() % 8 == 0) {
            world.playSound(
                    feet,
                    Sound.ENTITY_FIREWORK_ROCKET_BLAST,
                    0.35f,
                    1.5f);
        }
    }

    // ------------------------------------------------------------------
    // ABILITY 1: REPULSOR BLAST
    // ------------------------------------------------------------------
    private void fireRepulsor(Player p) {
        if (p.hasCooldown(Material.BLAZE_ROD))
            return;
        if (!consumePower(p, REPULSOR_COST))
            return;

        p.setCooldown(Material.BLAZE_ROD, REPULSOR_COOLDOWN_TICKS);

        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World world = p.getWorld();

        // Clamp beam at solid blocks
        double maxDist = REPULSOR_RANGE;
        RayTraceResult blockHit = world.rayTraceBlocks(
                eye,
                dir,
                REPULSOR_RANGE,
                FluidCollisionMode.NEVER,
                true);
        if (blockHit != null) {
            maxDist = eye.toVector().distance(blockHit.getHitPosition());
        }

        // Find closest valid enemy along beam
        LivingEntity hitTarget = null;
        double closestDist = maxDist;
        Vector startVec = eye.toVector();

        Location midPoint = eye.clone().add(dir.clone().multiply(maxDist / 2.0));
        double searchRadius = (maxDist / 2.0) + 1.5;

        for (Entity entity : world.getNearbyEntities(
                midPoint,
                searchRadius,
                searchRadius,
                searchRadius)) {
            if (!isValidEnemy(p, entity))
                continue;
            LivingEntity candidate = (LivingEntity) entity;
            RayTraceResult hit = candidate
                    .getBoundingBox()
                    .expand(0.55)
                    .rayTrace(startVec, dir, closestDist);
            if (hit != null) {
                double dist = startVec.distance(hit.getHitPosition());
                if (dist < closestDist) {
                    closestDist = dist;
                    hitTarget = candidate;
                }
            }
        }

        // Draw Repulsor beam
        for (double d = 0.6; d <= closestDist; d += 0.45) {
            Location point = eye.clone().add(dir.clone().multiply(d));
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, arcCyan);
            if (((int) (d * 2)) % 3 == 0) {
                world.spawnParticle(
                        Particle.END_ROD,
                        point,
                        1,
                        0.02,
                        0.02,
                        0.02,
                        0);
            }
        }

        world.playSound(eye, Sound.ENTITY_BLAZE_SHOOT, 0.7f, 1.8f);
        world.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.45f, 1.9f);

        // Subtle mid-air recoil for aerial strafing
        if (!p.isOnGround()) {
            Vector recoil = dir.clone().multiply(-0.22);
            Vector nextVel = p.getVelocity().add(recoil);
            nextVel.setY(Math.min(0.55, nextVel.getY()));
            p.setVelocity(nextVel);
        }

        if (hitTarget != null) {
            int killstreak = SnapshotPvpPlugin.getPlayerScore(
                    p,
                    "dummyKillstreak");
            double damage = killstreak >= 2
                    ? REPULSOR_OVERCHARGED_DAMAGE
                    : REPULSOR_BASE_DAMAGE;

            DamageSource source = DamageSource.builder(
                    DamageType.INDIRECT_MAGIC)
                    .withCausingEntity(p)
                    .withDirectEntity(p)
                    .build();
            hitTarget.damage(damage, source);

            Vector kb = dir.clone().multiply(0.65).setY(0.22);
            hitTarget.setVelocity(hitTarget.getVelocity().add(kb));

            Location impact = hitTarget.getLocation().add(0, 1.0, 0);
            world.spawnParticle(Particle.CRIT, impact, 12, 0.25, 0.3, 0.25, 0.15);
            world.spawnParticle(
                    Particle.DUST,
                    impact,
                    10,
                    0.25,
                    0.3,
                    0.25,
                    0,
                    arcCore);
        }
    }

    // ------------------------------------------------------------------
    // ABILITY 2: HOMING MICRO-MISSILES
    // ------------------------------------------------------------------
    private void launchMicroMissiles(Player p) {
        if (p.hasCooldown(Material.FIREWORK_STAR))
            return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int power = pdc.getOrDefault(powerKey, PersistentDataType.INTEGER, 0);
        if (power < MISSILE_COST) {
            notifyLowPower(p);
            return;
        }

        List<LivingEntity> targets = acquireMissileTargets(p);
        if (targets.isEmpty()) {
            p.sendMessage(
                    Component.text("JARVIS: ", NamedTextColor.AQUA)
                            .append(
                                    Component.text(
                                            "No targets acquired within 22 blocks.",
                                            NamedTextColor.RED)));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.2f);
            return;
        }

        // Spend power and set cooldown only after locking at least 1 target
        pdc.set(powerKey, PersistentDataType.INTEGER, power - MISSILE_COST);
        p.setCooldown(Material.FIREWORK_STAR, MISSILE_COOLDOWN_TICKS);

        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        int missileCount = killstreak >= 2 ? 4 : 3;

        for (int i = 0; i < missileCount; i++) {
            final int index = i;
            final LivingEntity lockedTarget = targets.get(i % targets.size());
            final double sideSign = (i % 2 == 0) ? 1.0 : -1.0;

            new BukkitRunnable() {
                int tick = 0;
                Location pos;
                Vector dir;

                @Override
                public void run() {
                    if (tick == 0) {
                        if (!p.isOnline() ||
                                p.isDead() ||
                                !p.getScoreboardTags().contains("combat")) {
                            cancel();
                            return;
                        }

                        Location eye = p.getEyeLocation();
                        Vector look = eye.getDirection().normalize();
                        Vector right = look
                                .clone()
                                .crossProduct(new Vector(0, 1, 0));
                        if (right.lengthSquared() < 1.0E-4) {
                            right = new Vector(1, 0, 0);
                        } else {
                            right.normalize();
                        }

                        pos = eye
                                .clone()
                                .add(right.clone().multiply(sideSign * 0.65))
                                .add(0, 0.25 + (index * 0.05), 0);

                        // Slight shoulder arc outward before locking in
                        dir = look
                                .clone()
                                .add(right.clone().multiply(sideSign * 0.35))
                                .add(new Vector(0, 0.25, 0))
                                .normalize();

                        pos
                                .getWorld()
                                .playSound(
                                        pos,
                                        Sound.ENTITY_FIREWORK_ROCKET_LAUNCH,
                                        0.7f,
                                        1.5f + (index * 0.1f));
                    }

                    if (tick >= MISSILE_MAX_TICKS ||
                            !p.isOnline() ||
                            !p.getScoreboardTags().contains("combat")) {
                        cancel();
                        return;
                    }

                    World world = pos.getWorld();

                    // Smoothly home toward locked target
                    if (lockedTarget != null &&
                            lockedTarget.isValid() &&
                            !lockedTarget.isDead() &&
                            lockedTarget.getWorld().equals(world)) {
                        Location aim = lockedTarget
                                .getLocation()
                                .add(0, lockedTarget.getHeight() * 0.5, 0);
                        Vector toTarget = aim
                                .toVector()
                                .subtract(pos.toVector());
                        if (toTarget.lengthSquared() > 1.0E-4) {
                            dir = dir
                                    .multiply(0.72)
                                    .add(toTarget.normalize().multiply(0.28))
                                    .normalize();
                        }
                    }

                    // Check solid block collision
                    RayTraceResult blockHit = world.rayTraceBlocks(
                            pos,
                            dir,
                            MISSILE_SPEED,
                            FluidCollisionMode.NEVER,
                            true);
                    if (blockHit != null) {
                        Location impact = blockHit
                                .getHitPosition()
                                .toLocation(world);
                        detonateMissileVisual(world, impact);
                        cancel();
                        return;
                    }

                    pos.add(dir.clone().multiply(MISSILE_SPEED));

                    // Missile trail
                    world.spawnParticle(
                            Particle.SMOKE,
                            pos,
                            1,
                            0.03,
                            0.03,
                            0.03,
                            0.01);
                    world.spawnParticle(
                            Particle.DUST,
                            pos,
                            2,
                            0.04,
                            0.04,
                            0.04,
                            0,
                            tick % 2 == 0 ? suitGold : suitRed);

                    // Check entity impact
                    for (Entity entity : world.getNearbyEntities(
                            pos,
                            1.2,
                            1.2,
                            1.2)) {
                        if (!isValidEnemy(p, entity))
                            continue;
                        LivingEntity victim = (LivingEntity) entity;
                        if (victim
                                .getBoundingBox()
                                .expand(0.45)
                                .contains(pos.toVector())) {
                            DamageSource source = DamageSource.builder(
                                    DamageType.INDIRECT_MAGIC)
                                    .withCausingEntity(p)
                                    .withDirectEntity(p)
                                    .build();

                            victim.setNoDamageTicks(0);
                            victim.damage(MISSILE_DAMAGE, source);

                            detonateMissileVisual(world, pos);
                            cancel();
                            return;
                        }
                    }

                    tick++;
                }
            }.runTaskTimer(SnapshotPvpPlugin.instance, i * 4L, 1L);
        }
    }

    private List<LivingEntity> acquireMissileTargets(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        List<LivingEntity> candidates = new ArrayList<>();

        for (Entity entity : p
                .getWorld()
                .getNearbyEntities(
                        eye,
                        MISSILE_LOCK_RANGE,
                        MISSILE_LOCK_RANGE,
                        MISSILE_LOCK_RANGE)) {
            if (!isValidEnemy(p, entity))
                continue;
            LivingEntity target = (LivingEntity) entity;

            Location center = target
                    .getLocation()
                    .add(0, target.getHeight() * 0.5, 0);
            Vector toTarget = center.toVector().subtract(eye.toVector());
            double dist = toTarget.length();
            if (dist < 0.5 || dist > MISSILE_LOCK_RANGE)
                continue;

            double dot = look.dot(toTarget.normalize());
            if (dot >= 0.35) {
                candidates.add(target);
            }
        }

        // Prioritize enemies closest to Iron Man's crosshair
        candidates.sort(
                Comparator.comparingDouble((LivingEntity t) -> {
                    Vector v = t
                            .getLocation()
                            .add(0, t.getHeight() * 0.5, 0)
                            .toVector()
                            .subtract(eye.toVector())
                            .normalize();
                    return look.dot(v);
                }).reversed());

        return candidates;
    }

    private void detonateMissileVisual(World world, Location loc) {
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.55f, 1.65f);
        world.spawnParticle(
                Particle.LARGE_SMOKE,
                loc,
                6,
                0.25,
                0.25,
                0.25,
                0.03);
        world.spawnParticle(Particle.FLAME, loc, 8, 0.25, 0.25, 0.25, 0.06);
        world.spawnParticle(Particle.CRIT, loc, 8, 0.25, 0.25, 0.25, 0.15);
    }

    // ------------------------------------------------------------------
    // ABILITY 3: ARC UNIBEAM
    // ------------------------------------------------------------------
    private void beginUnibeamCharge(Player p) {
        if (p.hasCooldown(Material.HEART_OF_THE_SEA))
            return;
        if (!consumePower(p, UNIBEAM_COST))
            return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(isChargingKey, PersistentDataType.BOOLEAN, true);
        p.setCooldown(Material.HEART_OF_THE_SEA, UNIBEAM_COOLDOWN_TICKS);

        p.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOWNESS,
                        UNIBEAM_CHARGE_TICKS + 2,
                        1,
                        false,
                        false));
        p.getWorld().playSound(
                p.getLocation(),
                Sound.ENTITY_WARDEN_SONIC_CHARGE,
                1.1f,
                1.35f);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!p.isOnline() ||
                        p.isDead() ||
                        !p.getScoreboardTags().contains("combat")) {
                    pdc.set(isChargingKey, PersistentDataType.BOOLEAN, false);
                    cancel();
                    return;
                }

                Location chest = p.getLocation().add(0, 1.25, 0);
                Vector forward = p.getEyeLocation().getDirection().normalize();
                Location core = chest.clone().add(forward.multiply(0.55));
                World world = p.getWorld();

                world.spawnParticle(
                        Particle.DUST,
                        core,
                        5,
                        0.18,
                        0.18,
                        0.18,
                        0,
                        arcCyan);
                world.spawnParticle(
                        Particle.END_ROD,
                        core,
                        2,
                        0.2,
                        0.2,
                        0.2,
                        0.02);

                ticks++;
                if (ticks >= UNIBEAM_CHARGE_TICKS) {
                    pdc.set(isChargingKey, PersistentDataType.BOOLEAN, false);
                    fireUnibeam(p);
                    cancel();
                }
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 1L);
    }

    private void fireUnibeam(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World world = p.getWorld();

        // Clamp beam length at solid terrain
        double beamLength = UNIBEAM_RANGE;
        RayTraceResult blockHit = world.rayTraceBlocks(
                eye,
                dir,
                UNIBEAM_RANGE,
                FluidCollisionMode.NEVER,
                true);
        if (blockHit != null) {
            beamLength = eye.toVector().distance(blockHit.getHitPosition());
        }

        world.playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.2f, 1.25f);
        world.playSound(eye, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.5f);

        // Render high-intensity Unibeam visual
        for (double d = 0.8; d <= beamLength; d += 0.4) {
            Location point = eye.clone().add(dir.clone().multiply(d));
            world.spawnParticle(Particle.DUST, point, 2, 0.08, 0.08, 0.08, 0, arcCore);
            world.spawnParticle(Particle.DUST, point, 2, 0.16, 0.16, 0.16, 0, arcCyan);
            if (((int) (d * 2.5)) % 7 == 0) {
                world.spawnParticle(Particle.SONIC_BOOM, point, 1, 0, 0, 0, 0);
            }
        }

        // Pierce all enemies in the beam path
        Location midPoint = eye
                .clone()
                .add(dir.clone().multiply(beamLength / 2.0));
        double searchRadius = (beamLength / 2.0) + 2.0;
        Vector startVec = eye.toVector();

        for (Entity entity : world.getNearbyEntities(
                midPoint,
                searchRadius,
                searchRadius,
                searchRadius)) {
            if (!isValidEnemy(p, entity))
                continue;
            LivingEntity target = (LivingEntity) entity;

            if (target
                    .getBoundingBox()
                    .expand(0.65)
                    .rayTrace(startVec, dir, beamLength) != null) {
                DamageSource source = DamageSource.builder(
                        DamageType.SONIC_BOOM)
                        .withCausingEntity(p)
                        .withDirectEntity(p)
                        .build();

                target.damage(UNIBEAM_DAMAGE, source);
                target.setFireTicks(60);

                Vector kb = dir.clone().multiply(1.1).setY(0.35);
                target.setVelocity(target.getVelocity().add(kb));

                Location impact = target.getLocation().add(0, 1.0, 0);
                world.spawnParticle(
                        Particle.DAMAGE_INDICATOR,
                        impact,
                        8,
                        0.3,
                        0.4,
                        0.3,
                        0.1);
            }
        }
    }

    // ------------------------------------------------------------------
    // NANOTECH EMERGENCY PROTOCOL
    // ------------------------------------------------------------------
    private void triggerNanotechShield(Player p) {
        p.getPersistentDataContainer().set(
                nanoUsedKey,
                PersistentDataType.BOOLEAN,
                true);

        p.addPotionEffect(
                new PotionEffect(PotionEffectType.ABSORPTION, 120, 2));

        Location loc = p.getLocation().add(0, 1.0, 0);
        World world = p.getWorld();
        world.playSound(loc, Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.6f);
        world.playSound(loc, Sound.ITEM_SHIELD_BLOCK, 1.0f, 1.4f);
        world.spawnParticle(
                Particle.DUST,
                loc,
                24,
                0.5,
                0.7,
                0.5,
                0,
                arcCyan);
        world.spawnParticle(
                Particle.DUST,
                loc,
                16,
                0.4,
                0.6,
                0.4,
                0,
                suitGold);

        p.sendMessage(
                Component.text("JARVIS: ", NamedTextColor.AQUA)
                        .append(
                                Component.text(
                                        "Suit integrity critical — Nanotech Shield deployed!",
                                        NamedTextColor.GOLD)));
    }

    // ------------------------------------------------------------------
    // HELPERS
    // ------------------------------------------------------------------
    private boolean consumePower(Player p, int cost) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int power = pdc.getOrDefault(powerKey, PersistentDataType.INTEGER, 0);
        if (power < cost) {
            notifyLowPower(p);
            return false;
        }
        pdc.set(powerKey, PersistentDataType.INTEGER, power - cost);
        return true;
    }

    private void notifyLowPower(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 1.6f);
    }

    private boolean isValidEnemy(Player owner, Entity entity) {
        if (!(entity instanceof LivingEntity target))
            return false;
        if (entity instanceof ArmorStand || target.isDead())
            return false;
        if (target.equals(owner))
            return false;
        if (target instanceof Player other &&
                other.getGameMode() == GameMode.SPECTATOR)
            return false;
        return !SnapshotPvpPlugin.isSameTeam(owner, target);
    }
}