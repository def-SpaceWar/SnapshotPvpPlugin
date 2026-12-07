package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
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

public class CaptainAmerica extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -181;

    private static final int THROW_COOLDOWN = 100; // 5s
    private static final int RALLY_COOLDOWN = 320; // 16s

    private final NamespacedKey shockwaveTickKey = ManaKitListener.MANA_KIT_DATA0;
    private final DustOptions capRed = new DustOptions(
        Color.fromRGB(210, 30, 30),
        1.25f
    );
    private final DustOptions capBlue = new DustOptions(
        Color.fromRGB(35, 95, 225),
        1.25f
    );
    private final DustOptions capWhite = new DustOptions(
        Color.fromRGB(245, 245, 255),
        1.15f
    );

    public CaptainAmerica() {
        super("captain_america", "Captain America", "[Melee Tank]", 2);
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
            : new ItemStack(Material.SHIELD);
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
        pdc.set(shockwaveTickKey, PersistentDataType.INTEGER, 0);
        p.setCooldown(Material.IRON_NUGGET, 0);
        p.setCooldown(Material.BELL, 0);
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

        p.addPotionEffect(
            new PotionEffect(PotionEffectType.SPEED, 100, 0, false, false)
        );
        p.addPotionEffect(
            new PotionEffect(PotionEffectType.JUMP_BOOST, 100, 0, false, false)
        );

        if (killstreak >= 1) {
            p.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.STRENGTH,
                    100,
                    0,
                    false,
                    false
                )
            );
        }
        if (
            killstreak >= 3 && !p.hasPotionEffect(PotionEffectType.REGENERATION)
        ) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.REGENERATION, -1, 0)
            );
        }

        int throwCd = p.getCooldown(Material.IRON_NUGGET);
        int rallyCd = p.getCooldown(Material.BELL);
        p.sendActionBar(
            Component.text("Shield Throw: ", NamedTextColor.BLUE)
                .append(
                    throwCd > 0
                        ? Component.text(
                              String.format("%.1fs", throwCd / 20.0),
                              NamedTextColor.WHITE
                          )
                        : Component.text("READY", NamedTextColor.GREEN)
                )
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Assemble: ", NamedTextColor.GOLD))
                .append(
                    rallyCd > 0
                        ? Component.text(
                              String.format("%.1fs", rallyCd / 20.0),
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

        if (mat == Material.IRON_NUGGET) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.IRON_NUGGET)) return;
            p.setCooldown(Material.IRON_NUGGET, THROW_COOLDOWN);
            throwVibraniumShield(p);
        } else if (mat == Material.BELL) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.BELL)) return;
            p.setCooldown(Material.BELL, RALLY_COOLDOWN);
            triggerAssemble(p);
        }
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        if (!p.isBlocking() || e.getFinalDamage() > 0.05) return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int now = Bukkit.getCurrentTick();
        int nextAllowed = pdc.getOrDefault(
            shockwaveTickKey,
            PersistentDataType.INTEGER,
            0
        );
        if (now < nextAllowed) return;
        pdc.set(shockwaveTickKey, PersistentDataType.INTEGER, now + 40);

        Location loc = p.getLocation().add(0, 1, 0);
        World world = p.getWorld();
        world.playSound(loc, Sound.ITEM_SHIELD_BLOCK, 1.2f, 0.7f);
        world.spawnParticle(Particle.DUST, loc, 18, 1.5, 0.3, 1.5, 0, capBlue);

        DamageSource src = DamageSource.builder(DamageType.INDIRECT_MAGIC)
            .withCausingEntity(p)
            .withDirectEntity(p)
            .build();
        for (Entity ent : world.getNearbyEntities(loc, 3.5, 2.5, 3.5)) {
            if (!isEnemy(p, ent)) continue;
            LivingEntity target = (LivingEntity) ent;
            target.damage(2.5, src);
            Vector kb = target
                .getLocation()
                .toVector()
                .subtract(loc.toVector())
                .setY(0);
            if (kb.lengthSquared() < 1.0E-4) kb = new Vector(0, 0, 1);
            target.setVelocity(kb.normalize().multiply(0.9).setY(0.35));
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        if (SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak") >= 3) {
            p.setCooldown(Material.BELL, 0);
        }
    }

    private void throwVibraniumShield(Player p) {
        int ks = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        final int maxBounces = ks >= 2 ? 5 : 3;
        final double damage = ks >= 2 ? 7.5 : 6.0;
        final Set<UUID> hit = new HashSet<>();

        p.getWorld().playSound(
            p.getEyeLocation(),
            Sound.ITEM_TRIDENT_THROW,
            1.0f,
            1.3f
        );

        new BukkitRunnable() {
            Location pos = p.getEyeLocation().clone();
            Vector dir = pos.getDirection().normalize();
            LivingEntity bounceTarget = null;
            boolean returning = false;
            int bounces = 0;
            int ticks = 0;

            @Override
            public void run() {
                if (
                    ticks++ > 45 ||
                    !p.isOnline() ||
                    p.isDead() ||
                    !p.getScoreboardTags().contains("combat")
                ) {
                    cancel();
                    return;
                }

                World world = pos.getWorld();
                if (returning) {
                    Location home = p.getEyeLocation();
                    Vector toHome = home.toVector().subtract(pos.toVector());
                    if (toHome.lengthSquared() < 1.8) {
                        world.playSound(
                            home,
                            Sound.ITEM_SHIELD_BLOCK,
                            0.7f,
                            1.5f
                        );
                        cancel();
                        return;
                    }
                    dir = toHome.normalize();
                } else if (
                    bounceTarget != null &&
                    bounceTarget.isValid() &&
                    !bounceTarget.isDead()
                ) {
                    dir = bounceTarget
                        .getLocation()
                        .add(0, bounceTarget.getHeight() * 0.5, 0)
                        .toVector()
                        .subtract(pos.toVector())
                        .normalize();
                }

                double speed = 1.15;
                if (!returning) {
                    RayTraceResult blockHit = world.rayTraceBlocks(
                        pos,
                        dir,
                        speed,
                        FluidCollisionMode.NEVER,
                        true
                    );
                    if (blockHit != null) {
                        world.playSound(
                            pos,
                            Sound.BLOCK_ANVIL_LAND,
                            0.5f,
                            1.8f
                        );
                        returning = true;
                    }
                }

                pos.add(dir.clone().multiply(speed));
                DustOptions dust =
                    ticks % 3 == 0
                        ? capRed
                        : (ticks % 3 == 1 ? capWhite : capBlue);
                world.spawnParticle(
                    Particle.DUST,
                    pos,
                    3,
                    0.15,
                    0.05,
                    0.15,
                    0,
                    dust
                );

                if (!returning && ticks > 14 && bounces == 0) {
                    returning = true;
                }

                if (!returning) {
                    for (Entity ent : world.getNearbyEntities(pos, 1.3, 1.3, 1.3)) {
                        if (!isEnemy(p, ent)) continue;
                        if (!hit.add(ent.getUniqueId())) continue;
                        LivingEntity victim = (LivingEntity) ent;

                        DamageSource src = DamageSource.builder(
                            DamageType.INDIRECT_MAGIC
                        )
                            .withCausingEntity(p)
                            .withDirectEntity(p)
                            .build();
                        victim.damage(damage, src);
                        victim.setVelocity(
                            dir.clone().multiply(0.6).setY(0.25)
                        );
                        world.playSound(
                            victim.getLocation(),
                            Sound.ITEM_SHIELD_BLOCK,
                            1.0f,
                            1.2f
                        );

                        bounces++;
                        bounceTarget = findNextBounce(p, victim.getLocation(), hit);
                        if (bounces >= maxBounces || bounceTarget == null) {
                            returning = true;
                        }
                        break;
                    }
                }
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 1L);
    }

    private LivingEntity findNextBounce(
        Player owner,
        Location from,
        Set<UUID> alreadyHit
    ) {
        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Entity ent : from.getWorld().getNearbyEntities(from, 7.0, 5.0, 7.0)) {
            if (!isEnemy(owner, ent) || alreadyHit.contains(ent.getUniqueId())) {
                continue;
            }
            double dSq = from.distanceSquared(ent.getLocation());
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = (LivingEntity) ent;
            }
        }
        return best;
    }

    private void triggerAssemble(Player p) {
        Location center = p.getLocation();
        World world = p.getWorld();
        world.playSound(center, Sound.BLOCK_BELL_USE, 1.3f, 1.0f);
        world.playSound(center, Sound.EVENT_RAID_HORN, 0.7f, 1.2f);
        world.spawnParticle(
            Particle.DUST,
            center.clone().add(0, 1.2, 0),
            30,
            2.5,
            0.5,
            2.5,
            0,
            capBlue
        );

        for (Player ally : world.getNearbyPlayers(center, 12.0)) {
            if (
                ally.equals(p) || SnapshotPvpPlugin.isSameTeam(p, ally)
            ) {
                ally.addPotionEffect(
                    new PotionEffect(PotionEffectType.SPEED, 120, 0)
                );
                ally.addPotionEffect(
                    new PotionEffect(PotionEffectType.RESISTANCE, 120, 0)
                );
                ally.addPotionEffect(
                    new PotionEffect(PotionEffectType.ABSORPTION, 120, 1)
                );
            }
        }
    }

    private boolean isEnemy(Player owner, Entity entity) {
        if (!(entity instanceof LivingEntity target)) return false;
        if (entity instanceof ArmorStand || target.isDead() || target.equals(owner)) {
            return false;
        }
        if (
            target instanceof Player other &&
            other.getGameMode() == GameMode.SPECTATOR
        ) return false;
        return !SnapshotPvpPlugin.isSameTeam(owner, target);
    }
}