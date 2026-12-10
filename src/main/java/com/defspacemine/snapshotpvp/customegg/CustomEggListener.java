package com.defspacemine.snapshotpvp.customegg;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.TippedArrow;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.WeatherManager;
import com.defspacemine.snapshotpvp.custommob.EngineerDroid;
import com.defspacemine.snapshotpvp.custommob.EngineerSentry;
import com.defspacemine.snapshotpvp.custommob.EngineerUpgradedDroid;
import com.defspacemine.snapshotpvp.custommob.EngineerUpgradedSentry;
import com.defspacemine.snapshotpvp.custommob.FITHBomb1;
import com.defspacemine.snapshotpvp.custommob.FITHBomb2;
import com.defspacemine.snapshotpvp.custommob.FITHBomb3;
import com.defspacemine.snapshotpvp.custommob.FITHNuke;
import com.defspacemine.snapshotpvp.custommob.FighterDummy;
import com.defspacemine.snapshotpvp.custommob.FighterDummyEasy;
import com.defspacemine.snapshotpvp.custommob.FighterDummyExpert;
import com.defspacemine.snapshotpvp.custommob.FighterDummyMaster;
import com.defspacemine.snapshotpvp.custommob.FighterDummyMedium;
import com.defspacemine.snapshotpvp.custommob.MercAutoBomb;
import com.defspacemine.snapshotpvp.custommob.MercGoodShotBhaiya;
import com.defspacemine.snapshotpvp.custommob.MercLauncher;
import com.defspacemine.snapshotpvp.manakit.ICBM;
import com.defspacemine.snapshotpvp.manakit.LightPaladin;

import io.papermc.paper.event.entity.WardenAngerChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public class CustomEggListener implements Listener {

    public static final NamespacedKey CUSTOM_EGG = new NamespacedKey(
            "defspacemine",
            "custom_egg");
    /**
     * Fuse length for a sulfur cube carrying TNT, counted from when the cube
     * spawned.
     */
    public static final int TNT_CUBE_FUSE_TICKS = 80;
    public static final NamespacedKey OWNER = new NamespacedKey(
            "defspacemine",
            "owner");
    public static final NamespacedKey CUSTOM_DAMAGE = new NamespacedKey(
            "defspacemine",
            "custom_damage");
    public static final NamespacedKey CUSTOM_DAMAGE_MULTIPLIER = new NamespacedKey(
            "defspacemine",
            "custom_damage_multiplier");

    public static final NamespacedKey RED_TERROR = new NamespacedKey(
            "defspacemine",
            "red_terror");
    public static final NamespacedKey BLINDING_LIGHT = new NamespacedKey(
            "defspacemine",
            "blinding_light");
    private static final String OMNISCIENT_TAG = "omniscient";

    private static final Map<String, CustomMob> registry = new HashMap<>();
    private final Map<UUID, TextDisplay> explosiveTimerDisplays = new HashMap<>();

    public static void register(CustomMob mob) {
        registry.put(mob.getId(), mob);
    }

    public static CustomMob get(String id) {
        return registry.get(id);
    }

    public static boolean exists(String id) {
        return registry.containsKey(id);
    }

    public static ItemStack injectOwner(ItemStack egg, Player p) {
        ItemStack result = egg.clone();
        ItemMeta meta = egg.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(OWNER, PersistentDataType.STRING, p.getUniqueId().toString());
        result.setItemMeta(meta);
        return result;
    }

    public static void injectOwner(Entity e, Player p) {
        PersistentDataContainer pdc = e.getPersistentDataContainer();
        pdc.set(OWNER, PersistentDataType.STRING, p.getUniqueId().toString());
    }

    public static Player getOwner(Entity entity) {
        if (entity == null)
            return null;
        String uuid = entity
                .getPersistentDataContainer()
                .get(OWNER, PersistentDataType.STRING);

        if (uuid == null)
            return null;
        return Bukkit.getPlayer(UUID.fromString(uuid));
    }

    public static Player getOwner(ItemMeta meta) {
        if (meta == null)
            return null;
        String uuid = meta
                .getPersistentDataContainer()
                .get(OWNER, PersistentDataType.STRING);

        if (uuid == null)
            return null;
        return Bukkit.getPlayer(UUID.fromString(uuid));
    }

    private static JavaPlugin plugin;

    public CustomEggListener(JavaPlugin plugin) {
        CustomEggListener.plugin = plugin;

        register(new FITHBomb1());
        register(new FITHBomb2());
        register(new FITHBomb3());
        register(new FITHNuke());
        register(new MercLauncher());
        register(new MercAutoBomb());
        register(new MercGoodShotBhaiya());
        register(new EngineerDroid());
        register(new EngineerUpgradedDroid());
        register(new EngineerSentry());
        register(new EngineerUpgradedSentry());
        register(new FighterDummy());
        register(new FighterDummyMedium());
        register(new FighterDummyEasy());
        register(new FighterDummyExpert());
        register(new FighterDummyMaster());

        startGlobalAggroTask();
        startSlimeDamageTask();
        startExplosionCountdownTask();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null)
            return;

        if (!e.hasItem())
            return;

        Action action = e.getAction();
        if (action != Action.RIGHT_CLICK_AIR &&
                action != Action.RIGHT_CLICK_BLOCK)
            return;

        ItemStack item = e.getItem();
        if (item == null || !item.getType().toString().endsWith("_SPAWN_EGG"))
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String id = pdc.get(
                CustomEggListener.CUSTOM_EGG,
                PersistentDataType.STRING);
        if (id == null)
            return;

        if (!exists(id))
            return;

        Block clicked = e.getClickedBlock();
        BlockFace face = e.getBlockFace();

        if (clicked == null || face == null)
            return;

        Block targetBlock = clicked.getRelative(face);

        if (!targetBlock.isPassable())
            return;

        e.setCancelled(true);

        Location spawnLoc = targetBlock.getLocation().add(0.5, 0, 0.5);
        CustomMob mob = get(id);
        mob.spawn(spawnLoc.add(0, 0.01, 0), pdc);

        if (e.getPlayer().getGameMode() != GameMode.CREATIVE)
            item.setAmount(
                    item.getAmount() - 1);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent e) {
        {
            Entity causing = e.getDamageSource().getCausingEntity();
            if (causing instanceof Player)
                return;
        }

        DamageSource dmgSrc = e.getDamageSource();
        Entity entity = dmgSrc.getCausingEntity();
        if (entity == null)
            entity = e.getDamager();
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        double damage = pdc.getOrDefault(
                CUSTOM_DAMAGE,
                PersistentDataType.FLOAT,
                (float) e.getDamage());
        double multiplier = pdc.getOrDefault(
                CUSTOM_DAMAGE_MULTIPLIER,
                PersistentDataType.FLOAT,
                1f);
        double finalDamage = damage * multiplier;
        e.setDamage(finalDamage);

        Player owner = getOwner(entity);
        if (owner == null)
            return;

        Team ownerTeam = SnapshotPvpPlugin.scoreboard.getEntryTeam(
                owner.getName());
        if (entity instanceof Creeper creeper) {
            if (e.getEntity() instanceof LivingEntity victim) {
                e.setCancelled(true);
                applyExplosionKnockback(
                        victim,
                        creeper.getLocation(),
                        creeper.getExplosionRadius(),
                        creeper.isPowered());
                Bukkit.getScheduler().runTaskLater(
                        plugin,
                        () -> {
                            if (victim.isValid() && !victim.isDead())
                                victim.damage(
                                        finalDamage,
                                        DamageSource.builder(DamageType.EXPLOSION)
                                                .withDirectEntity(creeper)
                                                .withCausingEntity(owner)
                                                .build());
                        },
                        1L);
            }
            return;
        }

        if (e.getEntity() instanceof LivingEntity victim) {
            e.setCancelled(true);

            Entity damager = e.getDamager();
            if (damager instanceof Arrow arrow)
                arrow.remove();
            if (damager instanceof TippedArrow arrow)
                arrow.remove();

            final Entity direct = entity;
            Bukkit.getScheduler().runTaskLater(
                    plugin,
                    () -> {
                        if (victim.isValid() && !victim.isDead())
                            victim.damage(
                                    finalDamage,
                                    DamageSource.builder(dmgSrc.getDamageType())
                                            .withDirectEntity(direct)
                                            .withCausingEntity(owner)
                                            .build());
                    },
                    1L);
        }
    }

    private void applyExplosionKnockback(
            Entity entity,
            Location explosion,
            float radius,
            boolean isPowered) {
        if (isPowered)
            radius *= 2;
        double exposure = getExplosionExposure(entity, explosion, 2);

        Location el = entity.getLocation();
        double dx = el.getX() - explosion.getX();
        double dy = el.getY() + entity.getHeight() * 0.5 - explosion.getY();
        double dz = el.getZ() - explosion.getZ();

        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance == 0)
            return;

        double nx = dx / distance;
        double ny = dy / distance;
        double nz = dz / distance;

        double distanceRatio = distance / radius;
        if (distanceRatio > 1)
            return;

        double impact = (1 - distanceRatio) * exposure;
        Vector knockback = new Vector(
                nx * impact,
                ny * impact + impact * 0.5,
                nz * impact);

        if (entity instanceof LivingEntity le) {
            double expRes = 0.0;
            if (le.getAttribute(Attribute.EXPLOSION_KNOCKBACK_RESISTANCE) != null)
                expRes = le
                        .getAttribute(Attribute.EXPLOSION_KNOCKBACK_RESISTANCE)
                        .getValue();

            double genRes = 0.0;
            if (le.getAttribute(Attribute.KNOCKBACK_RESISTANCE) != null)
                genRes = le
                        .getAttribute(Attribute.KNOCKBACK_RESISTANCE)
                        .getValue();

            expRes = Math.max(0, Math.min(1, expRes));
            genRes = Math.max(0, Math.min(1, genRes));
            double combinedRes = 1 - (1 - expRes) * (1 - genRes);
            knockback.multiply(1 - combinedRes);
        }

        entity.setVelocity(entity.getVelocity().add(knockback));
    }

    private double getExplosionExposure(
            Entity entity,
            Location explosionLoc,
            int samplesPerAxis) {
        BoundingBox box = entity.getBoundingBox();

        int unobstructed = 0;
        int total = 0;

        World world = entity.getWorld();

        double dx = box.getMaxX() - box.getMinX();
        double dy = box.getMaxY() - box.getMinY();
        double dz = box.getMaxZ() - box.getMinZ();

        // iterate over a grid inside the bounding box
        for (int i = 0; i <= samplesPerAxis; i++) {
            double x = box.getMinX() + (dx * i) / samplesPerAxis;
            for (int j = 0; j <= samplesPerAxis; j++) {
                double y = box.getMinY() + (dy * j) / samplesPerAxis;
                for (int k = 0; k <= samplesPerAxis; k++) {
                    double z = box.getMinZ() + (dz * k) / samplesPerAxis;
                    Vector dir = new Vector(
                            x - explosionLoc.getX(),
                            y - explosionLoc.getY(),
                            z - explosionLoc.getZ());
                    if (dir.isZero()) {
                        unobstructed++;
                        total++;
                        continue;
                    }
                    RayTraceResult result = world.rayTraceBlocks(
                            explosionLoc,
                            dir,
                            dir.length(),
                            FluidCollisionMode.NEVER);
                    if (result == null)
                        unobstructed++;
                    total++;
                }
            }
        }

        if (total == 0)
            return 1.0; // fallback
        return (double) unobstructed / total;
    }

    @EventHandler
    public void onFireworkLaunch(EntitySpawnEvent e) {
        if (!(e.getEntity() instanceof Firework firework))
            return;

        ItemStack item = firework.getItem();
        if (item == null)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        if (meta
                .getPersistentDataContainer()
                .has(RED_TERROR, PersistentDataType.INTEGER))
            startRedTerrorTask(firework);

        if (meta
                .getPersistentDataContainer()
                .has(BLINDING_LIGHT, PersistentDataType.INTEGER))
            startBlindingLightTask(firework);
    }

    private void startRedTerrorTask(Firework firework) {
        firework
                .getPersistentDataContainer()
                .set(RED_TERROR, PersistentDataType.INTEGER, 1);
        Vector dir = firework.getVelocity();
        Player owner = (Player) firework.getShooter();

        new BukkitRunnable() {
            double radius = ICBM.RED_TERROR_RADIUS;

            @Override
            public void run() {
                if (firework.isDead() || !firework.isValid()) {
                    cancel();
                    return;
                }
                firework.setVelocity(dir);

                Location loc = firework.getLocation();
                World world = loc.getWorld();

                Creeper creeper = (Creeper) world.spawnEntity(
                        loc,
                        EntityType.CREEPER);
                injectOwner(creeper, owner);

                creeper.customName(
                        Component.text("Red Terror")
                                .color(NamedTextColor.RED)
                                .decorate(TextDecoration.BOLD));
                creeper.setFuseTicks(0);
                creeper.setExplosionRadius((int) radius);
                creeper.explode();

                firework.setVelocity(dir);
                radius += ICBM.RED_TERROR_RADIUS_GROWTH;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startBlindingLightTask(Firework firework) {
        firework
                .getPersistentDataContainer()
                .set(BLINDING_LIGHT, PersistentDataType.INTEGER, 1);
        Player owner = (Player) firework.getShooter();

        new BukkitRunnable() {
            @Override
            public void run() {
                WeatherManager.instance.queueWeather(
                        owner.getWorld(),
                        WeatherManager.WeatherType.STORM,
                        200L);
            }
        }.runTaskLater(plugin, 40L);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (firework.isDead() || !firework.isValid()) {
                    cancel();
                    return;
                }

                Location loc = firework.getLocation();
                World world = loc.getWorld();
                world.strikeLightningEffect(loc);

                if (!(firework.getShooter() instanceof Player p))
                    return;
                Team pTeam = SnapshotPvpPlugin.scoreboard.getEntryTeam(
                        p.getName());

                for (Entity target : world.getNearbyEntities(
                        loc,
                        LightPaladin.BLINDING_LIGHT_RADIUS,
                        LightPaladin.BLINDING_LIGHT_RADIUS,
                        LightPaladin.BLINDING_LIGHT_RADIUS)) {
                    if (target.equals(p) || target instanceof LightningStrike)
                        continue;

                    Team targetTeam = SnapshotPvpPlugin.getTeamG(target);
                    if (pTeam != null && pTeam.equals(targetTeam))
                        continue;

                    SnapshotPvpPlugin.strikeLightning(target, owner);

                    if (target instanceof LivingEntity e) {
                        e.addPotionEffect(
                                new PotionEffect(
                                        PotionEffectType.GLOWING,
                                        100,
                                        0,
                                        false,
                                        true,
                                        true));
                        e.addPotionEffect(
                                new PotionEffect(
                                        PotionEffectType.BLINDNESS,
                                        100,
                                        0,
                                        false,
                                        true,
                                        true));
                        e.addPotionEffect(
                                new PotionEffect(
                                        PotionEffectType.LEVITATION,
                                        20,
                                        6,
                                        false,
                                        true,
                                        true));
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    public void startGlobalAggroTask() {
        Bukkit.getScheduler().runTaskTimer(
                plugin,
                task -> {
                    for (World world : Bukkit.getWorlds()) {
                        for (Mob mob : world.getEntitiesByClass(Mob.class)) {
                            boolean omniscient = mob instanceof Creaking ||
                                    mob.getScoreboardTags().contains(OMNISCIENT_TAG);
                            if (!mob.isValid() ||
                                    mob.isDead() ||
                                    (mob instanceof Warden && !omniscient))
                                continue;

                            Team mobTeam = SnapshotPvpPlugin.getTeamE(mob);
                            if (mobTeam == null && !omniscient)
                                continue;

                            double range = 16;
                            LivingEntity closestEnemy = null;
                            double closestDistance = Double.MAX_VALUE;
                            Iterable<? extends Entity> candidates = omniscient
                                    ? world.getLivingEntities()
                                    : mob.getNearbyEntities(range, range, range);
                            for (Entity nearby : candidates) {
                                if (!(nearby instanceof LivingEntity target) ||
                                        target.isDead() ||
                                        target == mob)
                                    continue;

                                Team targetTeam = SnapshotPvpPlugin.getTeamG(
                                        target);
                                // if (
                                // targetTeam == null || targetTeam.equals(mobTeam)
                                // ) continue;
                                if (mobTeam != null &&
                                        mobTeam.equals(targetTeam))
                                    continue;

                                double distance = mob
                                        .getLocation()
                                        .distanceSquared(target.getLocation());
                                if (distance < closestDistance) {
                                    closestDistance = distance;
                                    closestEnemy = target;
                                }
                            }

                            LivingEntity currentTarget = mob.getTarget();
                            if (closestEnemy != null) {
                                if (mob instanceof Creaking creaking &&
                                        closestEnemy instanceof Player player) {
                                    if (!creaking.isActive() ||
                                            !player.equals(currentTarget))
                                        creaking.activate(player);
                                } else if (currentTarget == null ||
                                        !currentTarget.equals(closestEnemy))
                                    mob.setTarget(closestEnemy);
                            } else if (mob instanceof Creaking creaking) {
                                if (creaking.isActive() || currentTarget != null) {
                                    creaking.deactivate();
                                }
                            } else if (currentTarget != null) {
                                Team currentTargetTeam = SnapshotPvpPlugin.getTeamG(
                                        currentTarget);
                                if (currentTarget.isDead() ||
                                        !currentTarget.isValid() ||
                                        (mobTeam != null &&
                                                currentTargetTeam != null &&
                                                currentTargetTeam.equals(mobTeam)))
                                    mob.setTarget(null);
                            }
                        }
                    }
                },
                0L,
                10L);
    }

    public void startSlimeDamageTask() {
        Bukkit.getScheduler().runTaskTimer(
                plugin,
                task -> {
                    for (World world : Bukkit.getWorlds()) {
                        Set<Mob> cubes = new HashSet<>();
                        cubes.addAll(world.getEntitiesByClass(Slime.class));
                        cubes.addAll(world.getEntitiesByClass(MagmaCube.class));

                        for (Mob slime : cubes) {
                            if (!slime.isValid() || slime.isDead() || !slime.hasAI())
                                continue;

                            boolean magma = slime instanceof MagmaCube;
                            int size = magma
                                    ? ((MagmaCube) slime).getSize()
                                    : ((Slime) slime).getSize();

                            if (!magma && size <= 1)
                                continue;

                            Team slimeTeam = SnapshotPvpPlugin.getTeamE(slime);
                            if (slimeTeam == null)
                                continue;

                            double damage;
                            if (slime
                                    .getPersistentDataContainer()
                                    .has(CUSTOM_DAMAGE, PersistentDataType.FLOAT)) {
                                damage = slime
                                        .getPersistentDataContainer()
                                        .get(CUSTOM_DAMAGE, PersistentDataType.FLOAT);
                            } else {
                                var attr = slime.getAttribute(
                                        Attribute.ATTACK_DAMAGE);
                                damage = attr != null ? attr.getValue() : size;
                                if (magma)
                                    damage += 2.0;
                            }
                            if (damage <= 0)
                                continue;

                            double reach = 0.6 * size;
                            double reachSq = reach * reach;
                            double search = reach + 2.0;
                            Player owner = getOwner(slime);
                            BoundingBox slimeBox = slime.getBoundingBox();

                            for (Entity nearby : slime.getNearbyEntities(
                                    search,
                                    search,
                                    search)) {
                                if (!(nearby instanceof LivingEntity target))
                                    continue;
                                if (target instanceof Player)
                                    continue;
                                if (target == slime ||
                                        target.isDead() ||
                                        !target.isValid() ||
                                        target.isInvulnerable())
                                    continue;

                                Team targetTeam = SnapshotPvpPlugin.getTeamG(
                                        target);
                                if (slimeTeam.equals(targetTeam))
                                    continue;

                                if (target.getNoDamageTicks() > target.getMaximumNoDamageTicks() / 2f)
                                    continue;

                                BoundingBox touchBox = target
                                        .getBoundingBox()
                                        .expand(1.0, 0.5, 1.0);
                                if (!touchBox.overlaps(slimeBox))
                                    continue;

                                if (slime
                                        .getLocation()
                                        .distanceSquared(target.getLocation()) >= reachSq)
                                    continue;
                                if (!slime.hasLineOfSight(target))
                                    continue;

                                DamageSource.Builder builder = DamageSource.builder(
                                        DamageType.MOB_ATTACK).withDirectEntity(slime);
                                if (owner != null)
                                    builder.withCausingEntity(owner);

                                target.damage(damage, builder.build());

                                if (target.getNoDamageTicks() > target.getMaximumNoDamageTicks() / 2f) {
                                    ThreadLocalRandom r = ThreadLocalRandom.current();
                                    slime
                                            .getWorld()
                                            .playSound(
                                                    slime.getLocation(),
                                                    Sound.ENTITY_SLIME_ATTACK,
                                                    SoundCategory.HOSTILE,
                                                    1.0f,
                                                    (r.nextFloat() - r.nextFloat()) * 0.2f +
                                                            1.0f);
                                }

                            }
                        }
                    }
                },
                0L,
                1L);
    }

    private void startExplosionCountdownTask() {
        Bukkit.getScheduler().runTaskTimer(
                plugin,
                task -> {
                    Set<UUID> activeExplosives = new HashSet<>();
                    for (World world : Bukkit.getWorlds()) {
                        for (Creeper creeper : world.getEntitiesByClass(
                                Creeper.class)) {
                            int fuseTicks = creeper.getFuseTicks();
                            if (!creeper.isIgnited() && fuseTicks <= 0)
                                continue;

                            updateExplosiveCountdown(
                                    creeper,
                                    Math.max(
                                            0,
                                            creeper.getMaxFuseTicks() - fuseTicks),
                                    activeExplosives);
                        }

                        for (SulfurCube cube : world.getEntitiesByClass(
                                SulfurCube.class)) {
                            ItemStack body = cube
                                    .getEquipment()
                                    .getItem(EquipmentSlot.BODY);
                            if (body.getType() != Material.TNT)
                                continue;

                            updateExplosiveCountdown(
                                    cube,
                                    Math.max(
                                            0,
                                            TNT_CUBE_FUSE_TICKS - cube.getTicksLived()),
                                    activeExplosives);
                        }

                        for (TNTPrimed tnt : world.getEntitiesByClass(
                                TNTPrimed.class)) {
                            updateExplosiveCountdown(
                                    tnt,
                                    Math.max(0, tnt.getFuseTicks()),
                                    activeExplosives);
                        }
                    }

                    for (UUID id : new HashSet<>(explosiveTimerDisplays.keySet())) {
                        if (!activeExplosives.contains(id)) {
                            removeExplosiveTimer(id);
                        }
                    }
                },
                0L,
                2L);
    }

    private void updateExplosiveCountdown(
            Entity entity,
            int remainingTicks,
            Set<UUID> activeExplosives) {
        UUID id = entity.getUniqueId();
        TextDisplay display = explosiveTimerDisplays.get(id);
        Location displayLocation = entity
                .getLocation()
                .add(0, entity.getHeight() + 0.5, 0);
        if (display == null || !display.isValid()) {
            display = entity
                    .getWorld()
                    .spawn(displayLocation, TextDisplay.class, textDisplay -> {
                        textDisplay.setBillboard(Display.Billboard.CENTER);
                        textDisplay.setDefaultBackground(false);
                        textDisplay.setSeeThrough(true);
                        textDisplay.setShadowed(true);
                        textDisplay.setPersistent(false);
                    });
            explosiveTimerDisplays.put(id, display);
        }
        display.text(Component.text(
                String.format(Locale.ROOT, "%.1fs", remainingTicks / 20.0),
                NamedTextColor.YELLOW));
        display.teleport(displayLocation);
        activeExplosives.add(id);
    }

    private void removeExplosiveTimer(UUID id) {
        TextDisplay display = explosiveTimerDisplays.remove(id);
        if (display != null && display.isValid())
            display.remove();
    }

    @EventHandler
    public void onWardenAnger(WardenAngerChangeEvent event) {
        Warden warden = event.getEntity();
        Entity target = event.getTarget();
        if (target == null)
            return;

        Team wardenTeam = SnapshotPvpPlugin.getTeamE(warden);
        Team targetTeam = SnapshotPvpPlugin.getTeamG(target);

        if (wardenTeam == null || !wardenTeam.equals(targetTeam))
            return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onWardenDarkness(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim))
            return;

        PotionEffect newEffect = event.getNewEffect();
        if (newEffect == null ||
                !newEffect.getType().equals(PotionEffectType.DARKNESS))
            return;

        if (event.getCause() != EntityPotionEffectEvent.Cause.WARDEN)
            return;

        Team victimTeam = SnapshotPvpPlugin.getTeamG(victim);
        if (victimTeam == null)
            return;

        boolean hasEnemyWardenNearby = false;
        for (Warden warden : victim
                .getWorld()
                .getNearbyEntitiesByType(
                        Warden.class,
                        victim.getLocation(),
                        20.0)) {
            Team wardenTeam = SnapshotPvpPlugin.getTeamE(warden);
            if (wardenTeam != null && !wardenTeam.equals(victimTeam)) {
                hasEnemyWardenNearby = true;
                break;
            }
        }

        if (hasEnemyWardenNearby)
            return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Component currentMsg = event.deathMessage();
        if (currentMsg == null)
            return;

        String rawText = PlainTextComponentSerializer.plainText().serialize(
                currentMsg);
        // Vanilla has no translation for this key, so it shows up raw.
        if (!rawText.equals("death.attack.explosion.item"))
            return;

        Player victim = event.getEntity();
        EntityDamageEvent lastDamage = victim.getLastDamageCause();
        if (!(lastDamage instanceof EntityDamageByEntityEvent damageEvent))
            return;

        // Whoever the explosion was attributed to (onEntityDamage re-attributes
        // owned explosions to their owner), falling back to the owner tag on the
        // damager itself. Covers creepers, TNT, and anything else with an owner.
        Player owner = damageEvent.getDamageSource().getCausingEntity() instanceof Player causing
                ? causing
                : getOwner(damageEvent.getDamager());
        if (owner == null)
            return;

        ItemStack item = owner.getInventory().getItemInMainHand();

        Component victimName = victim
                .displayName()
                .hoverEvent(victim.asHoverEvent())
                .color(SnapshotPvpPlugin.getTeamColor(victim));

        Component customMsg;

        customMsg = Component.text()
                .append(victimName)
                .append(
                        Component.text(" was blown up by ", NamedTextColor.WHITE))
                .append(
                        owner
                                .displayName()
                                .hoverEvent(owner.asHoverEvent())
                                .color(SnapshotPvpPlugin.getTeamColor(owner)))
                .build();

        if (!item.getType().isAir()) {
            customMsg = customMsg
                    .append(Component.text(" using ", NamedTextColor.WHITE))
                    .append(item.displayName().hoverEvent(item.asHoverEvent()));
        }

        event.deathMessage(customMsg);
    }

    @EventHandler
    public void onEntityTransform(EntityTransformEvent e) {
        if (e.getTransformReason() == EntityTransformEvent.TransformReason.SPLIT) {
            if (CustomEggListener.getOwner(e.getEntity()) != null) {
                e.setCancelled(true);
            }
        }
    }
}