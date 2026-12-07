package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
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

public class Vision extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -176;

    private static final int TOGGLE_COOLDOWN = 40; // 2s
    private static final int WALL_PHASE_COOLDOWN = 80; // 4s
    private static final int BEAM_COOLDOWN = 160; // 8s
    private static final int BEAM_COOLDOWN_FAST = 100; // 5s at KS 2+

    private final NamespacedKey phasedKey = ManaKitListener.MANA_KIT_DATABOOL0;
    private final NamespacedKey kbModKey = new NamespacedKey(
        "defspacemine",
        "vision_dense_kb"
    );
    private final DustOptions mindGold = new DustOptions(
        Color.fromRGB(255, 220, 60),
        1.35f
    );
    private final DustOptions phaseCyan = new DustOptions(
        Color.fromRGB(160, 235, 255),
        1.1f
    );

    public Vision() {
        super("vision", "Vision", "[Utility Movement]", 4);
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
            : new ItemStack(Material.GOLD_NUGGET);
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
        pdc.set(phasedKey, PersistentDataType.BOOLEAN, false);
        p.setCooldown(Material.AMETHYST_SHARD, 0);
        p.setCooldown(Material.GOLD_NUGGET, 0);
        setDenseKnockback(p, false);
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
    public void onCombatTick(Player p) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        boolean phased = p
            .getPersistentDataContainer()
            .getOrDefault(phasedKey, PersistentDataType.BOOLEAN, false);

        setDenseKnockback(p, !phased);

        if (phased) {
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.INVISIBILITY,
                    40,
                    0,
                    false,
                    false
                )
            );
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.SPEED, 40, 1, false, false)
            );
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.SLOW_FALLING,
                    40,
                    0,
                    false,
                    false
                )
            );
            if (p.getTicksLived() % 6 == 0) {
                p.getWorld().spawnParticle(
                    Particle.DUST,
                    p.getLocation().add(0, 1, 0),
                    3,
                    0.25,
                    0.4,
                    0.25,
                    0,
                    phaseCyan
                );
            }
        } else {
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.RESISTANCE,
                    40,
                    1,
                    false,
                    false
                )
            );
            if (killstreak < 3) {
                p.addPotionEffect(
                    new PotionEffect(
                        PotionEffectType.SLOWNESS,
                        40,
                        0,
                        false,
                        false
                    )
                );
            }
        }

        if (
            killstreak >= 1 && !p.hasPotionEffect(PotionEffectType.REGENERATION)
        ) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.REGENERATION, -1, 0)
            );
        }

        int beamCd = p.getCooldown(Material.GOLD_NUGGET);
        p.sendActionBar(
            Component.text("Form: ", NamedTextColor.AQUA)
                .append(
                    phased
                        ? Component.text("PHASE", NamedTextColor.LIGHT_PURPLE)
                        : Component.text("DENSE", NamedTextColor.DARK_RED)
                )
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Mind Beam: ", NamedTextColor.GOLD))
                .append(
                    beamCd > 0
                        ? Component.text(
                              String.format("%.1fs", beamCd / 20.0),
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
        if (e.getItem() == null) return;
        Material mat = e.getItem().getType();

        if (mat == Material.AMETHYST_SHARD) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.AMETHYST_SHARD)) return;

            PersistentDataContainer pdc = p.getPersistentDataContainer();
            boolean phased = pdc.getOrDefault(
                phasedKey,
                PersistentDataType.BOOLEAN,
                false
            );

            // Sneak + right-click while phased attempts to phase through a wall
            if (phased && p.isSneaking()) {
                if (tryWallPhase(p)) {
                    p.setCooldown(Material.AMETHYST_SHARD, WALL_PHASE_COOLDOWN);
                }
                return;
            }

            pdc.set(phasedKey, PersistentDataType.BOOLEAN, !phased);
            p.setCooldown(Material.AMETHYST_SHARD, TOGGLE_COOLDOWN);
            p.getWorld().playSound(
                p.getLocation(),
                !phased
                    ? Sound.BLOCK_AMETHYST_BLOCK_CHIME
                    : Sound.BLOCK_ANVIL_LAND,
                0.7f,
                !phased ? 1.5f : 0.8f
            );
        } else if (mat == Material.GOLD_NUGGET) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.GOLD_NUGGET)) return;
            int ks = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
            p.setCooldown(
                Material.GOLD_NUGGET,
                ks >= 2 ? BEAM_COOLDOWN_FAST : BEAM_COOLDOWN
            );
            channelMindBeam(p);
        }
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (e.getDamageSource().getDamageType() == DamageType.INDIRECT_MAGIC) {
            return;
        }
        boolean phased = p
            .getPersistentDataContainer()
            .getOrDefault(phasedKey, PersistentDataType.BOOLEAN, false);
        e.setDamage(e.getDamage() * (phased ? 0.65 : 1.25));
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        boolean phased = p
            .getPersistentDataContainer()
            .getOrDefault(phasedKey, PersistentDataType.BOOLEAN, false);
        if (
            phased &&
            e.getDamager() instanceof Projectile &&
            ThreadLocalRandom.current().nextBoolean()
        ) {
            e.setCancelled(true);
            p.getWorld().playSound(
                p.getLocation(),
                Sound.ENTITY_ENDERMAN_TELEPORT,
                0.5f,
                1.8f
            );
            p.getWorld().spawnParticle(
                Particle.DUST,
                p.getLocation().add(0, 1, 0),
                10,
                0.3,
                0.5,
                0.3,
                0,
                phaseCyan
            );
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        if (SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak") >= 3) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.ABSORPTION, 200, 1)
            );
        }
    }

    private boolean tryWallPhase(Player p) {
        Location start = p.getLocation();
        Vector dir = start.getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) return false;
        dir.normalize();

        boolean sawWall = false;
        for (double d = 1.0; d <= 4.5; d += 0.5) {
            Location check = start.clone().add(dir.clone().multiply(d));
            boolean open =
                check.getBlock().isPassable() &&
                check.clone().add(0, 1, 0).getBlock().isPassable();
            if (!open) {
                sawWall = true;
            } else if (sawWall && canUseTeleportAbility(p, check)) {
                p.teleport(check);
                p.getWorld().playSound(
                    check,
                    Sound.ITEM_CHORUS_FRUIT_TELEPORT,
                    0.9f,
                    1.5f
                );
                p.getWorld().spawnParticle(
                    Particle.DUST,
                    check.clone().add(0, 1, 0),
                    20,
                    0.3,
                    0.5,
                    0.3,
                    0,
                    phaseCyan
                );
                return true;
            }
        }
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.3f);
        return false;
    }

    private void channelMindBeam(Player p) {
        p.getWorld().playSound(
            p.getEyeLocation(),
            Sound.BLOCK_BEACON_ACTIVATE,
            0.9f,
            1.7f
        );

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (
                    tick >= 30 ||
                    !p.isOnline() ||
                    p.isDead() ||
                    !p.getScoreboardTags().contains("combat")
                ) {
                    cancel();
                    return;
                }

                Location eye = p.getEyeLocation();
                Vector dir = eye.getDirection().normalize();
                World world = p.getWorld();

                double maxDist = 16.0;
                RayTraceResult blockHit = world.rayTraceBlocks(
                    eye,
                    dir,
                    16.0,
                    FluidCollisionMode.NEVER,
                    true
                );
                if (blockHit != null) {
                    maxDist = eye.toVector().distance(blockHit.getHitPosition());
                }

                for (double d = 0.6; d <= maxDist; d += 0.6) {
                    world.spawnParticle(
                        Particle.DUST,
                        eye.clone().add(dir.clone().multiply(d)),
                        1,
                        0.03,
                        0.03,
                        0.03,
                        0,
                        mindGold
                    );
                }

                if (tick % 3 == 0) {
                    Vector startVec = eye.toVector();
                    Location mid = eye
                        .clone()
                        .add(dir.clone().multiply(maxDist / 2.0));
                    double r = (maxDist / 2.0) + 1.5;

                    for (Entity ent : world.getNearbyEntities(mid, r, r, r)) {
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

                        if (
                            target
                                .getBoundingBox()
                                .expand(0.45)
                                .rayTrace(startVec, dir, maxDist) != null
                        ) {
                            DamageSource src = DamageSource.builder(
                                DamageType.INDIRECT_MAGIC
                            )
                                .withCausingEntity(p)
                                .withDirectEntity(p)
                                .build();
                            target.setNoDamageTicks(0);
                            target.damage(1.5, src);
                            target.addPotionEffect(
                                new PotionEffect(PotionEffectType.GLOWING, 40, 0)
                            );
                        }
                    }
                }
                tick++;
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 1L);
    }

    private void setDenseKnockback(Player p, boolean dense) {
        AttributeInstance inst = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (inst == null) return;
        inst
            .getModifiers()
            .stream()
            .filter(m -> m.getKey().equals(kbModKey))
            .forEach(inst::removeModifier);
        if (dense) {
            inst.addModifier(
                new AttributeModifier(
                    kbModKey,
                    0.75,
                    AttributeModifier.Operation.ADD_NUMBER
                )
            );
        }
    }
}