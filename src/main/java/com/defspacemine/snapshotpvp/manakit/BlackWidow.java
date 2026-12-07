package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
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
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public class BlackWidow extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -178;

    private static final int BITE_COOLDOWN = 120; // 6s
    private static final int VAULT_COOLDOWN = 100; // 5s
    private static final double BITE_RANGE = 12.0;

    private final NamespacedKey shockedTargetKey =
        ManaKitListener.MANA_KIT_DATASTR0;
    private final NamespacedKey shockedUntilKey = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey stealthUntilKey = ManaKitListener.MANA_KIT_DATA1;

    private final DustOptions biteBlue = new DustOptions(
        Color.fromRGB(70, 210, 255),
        1.25f
    );

    public BlackWidow() {
        super("black_widow", "Black Widow", "[Melee Assassin]", 3);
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
            : new ItemStack(Material.LIGHTNING_ROD);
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
        pdc.set(shockedTargetKey, PersistentDataType.STRING, "");
        pdc.set(shockedUntilKey, PersistentDataType.INTEGER, 0);
        pdc.set(stealthUntilKey, PersistentDataType.INTEGER, 0);
        p.setCooldown(Material.LIGHTNING_ROD, 0);
        p.setCooldown(Material.FEATHER, 0);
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
            new PotionEffect(PotionEffectType.HASTE, 100, 0, false, false)
        );

        if (killstreak >= 1) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.SPEED, 100, 1, false, false)
            );
        }
        if (killstreak >= 3) {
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

        int biteCd = p.getCooldown(Material.LIGHTNING_ROD);
        int vaultCd = p.getCooldown(Material.FEATHER);
        p.sendActionBar(
            Component.text("Widow's Bite: ", NamedTextColor.AQUA)
                .append(
                    biteCd > 0
                        ? Component.text(
                              String.format("%.1fs", biteCd / 20.0),
                              NamedTextColor.WHITE
                          )
                        : Component.text("READY", NamedTextColor.GREEN)
                )
                .append(Component.text("  |  ", NamedTextColor.GRAY))
                .append(Component.text("Vault: ", NamedTextColor.RED))
                .append(
                    vaultCd > 0
                        ? Component.text(
                              String.format("%.1fs", vaultCd / 20.0),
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

        if (mat == Material.LIGHTNING_ROD) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.LIGHTNING_ROD)) return;
            p.setCooldown(Material.LIGHTNING_ROD, BITE_COOLDOWN);
            fireWidowsBite(p);
        } else if (mat == Material.FEATHER) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.FEATHER)) return;
            p.setCooldown(Material.FEATHER, VAULT_COOLDOWN);

            Vector dir = p
                .getLocation()
                .getDirection()
                .setY(0)
                .normalize()
                .multiply(1.15)
                .setY(0.5);
            p.setVelocity(dir);
            p.setFallDistance(0f);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 30, 2));
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.INVISIBILITY, 40, 0)
            );
            p.getPersistentDataContainer().set(
                stealthUntilKey,
                PersistentDataType.INTEGER,
                Bukkit.getCurrentTick() + 40
            );
            p.getWorld().playSound(
                p.getLocation(),
                Sound.ENTITY_BREEZE_JUMP,
                0.8f,
                1.4f
            );
        }
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (
            e.getDamageSource().getDamageType() != DamageType.PLAYER_ATTACK ||
            !(e.getEntity() instanceof LivingEntity target)
        ) {
            return;
        }

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int now = Bukkit.getCurrentTick();

        // Backstab out of Vault Stealth
        int stealthUntil = pdc.getOrDefault(
            stealthUntilKey,
            PersistentDataType.INTEGER,
            0
        );
        if (now < stealthUntil) {
            pdc.set(stealthUntilKey, PersistentDataType.INTEGER, 0);
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            e.setDamage(e.getDamage() * 1.35);
            target
                .getWorld()
                .playSound(
                    target.getLocation(),
                    Sound.ENTITY_PLAYER_ATTACK_CRIT,
                    1.0f,
                    1.4f
                );
        }

        // Detonate Widow's Bite Shock Mark
        String shockedUuid = pdc.getOrDefault(
            shockedTargetKey,
            PersistentDataType.STRING,
            ""
        );
        int shockedUntil = pdc.getOrDefault(
            shockedUntilKey,
            PersistentDataType.INTEGER,
            0
        );
        if (
            now < shockedUntil &&
            shockedUuid.equals(target.getUniqueId().toString())
        ) {
            pdc.set(shockedTargetKey, PersistentDataType.STRING, "");
            pdc.set(shockedUntilKey, PersistentDataType.INTEGER, 0);
            e.setDamage(e.getDamage() + 3.5);

            Location loc = target.getLocation().add(0, 1, 0);
            World world = loc.getWorld();
            world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                loc,
                20,
                0.5,
                0.5,
                0.5,
                0.15
            );
            world.playSound(loc, Sound.ENTITY_BLAZE_HURT, 0.8f, 1.8f);

            DamageSource chainSrc = DamageSource.builder(
                DamageType.INDIRECT_MAGIC
            )
                .withCausingEntity(p)
                .withDirectEntity(p)
                .build();
            for (Entity ent : world.getNearbyEntities(loc, 4.0, 3.0, 4.0)) {
                if (!isEnemy(p, ent) || ent.equals(target)) continue;
                ((LivingEntity) ent).damage(2.5, chainSrc);
            }
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        if (SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak") >= 2) {
            p.setCooldown(Material.LIGHTNING_ROD, 0);
            p.setCooldown(Material.FEATHER, 0);
        }
    }

    private void fireWidowsBite(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World world = p.getWorld();

        double maxDist = BITE_RANGE;
        RayTraceResult blockHit = world.rayTraceBlocks(
            eye,
            dir,
            BITE_RANGE,
            FluidCollisionMode.NEVER,
            true
        );
        if (blockHit != null) {
            maxDist = eye.toVector().distance(blockHit.getHitPosition());
        }

        LivingEntity hitTarget = null;
        double closest = maxDist;
        Vector startVec = eye.toVector();

        for (Entity ent : world.getNearbyEntities(
            eye.clone().add(dir.clone().multiply(maxDist / 2.0)),
            maxDist / 2.0 + 1.5,
            maxDist / 2.0 + 1.5,
            maxDist / 2.0 + 1.5
        )) {
            if (!isEnemy(p, ent)) continue;
            LivingEntity cand = (LivingEntity) ent;
            RayTraceResult res = cand
                .getBoundingBox()
                .expand(0.5)
                .rayTrace(startVec, dir, closest);
            if (res != null) {
                double d = startVec.distance(res.getHitPosition());
                if (d < closest) {
                    closest = d;
                    hitTarget = cand;
                }
            }
        }

        for (double d = 0.5; d <= closest; d += 0.45) {
            world.spawnParticle(
                Particle.DUST,
                eye.clone().add(dir.clone().multiply(d)),
                1,
                0,
                0,
                0,
                0,
                biteBlue
            );
        }
        world.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.6f, 2.0f);

        if (hitTarget != null) {
            DamageSource src = DamageSource.builder(DamageType.INDIRECT_MAGIC)
                .withCausingEntity(p)
                .withDirectEntity(p)
                .build();
            hitTarget.damage(4.0, src);
            hitTarget.addPotionEffect(
                new PotionEffect(PotionEffectType.SLOWNESS, 30, 3)
            );
            hitTarget.addPotionEffect(
                new PotionEffect(PotionEffectType.WEAKNESS, 30, 1)
            );

            PersistentDataContainer pdc = p.getPersistentDataContainer();
            pdc.set(
                shockedTargetKey,
                PersistentDataType.STRING,
                hitTarget.getUniqueId().toString()
            );
            pdc.set(
                shockedUntilKey,
                PersistentDataType.INTEGER,
                Bukkit.getCurrentTick() + 80
            );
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