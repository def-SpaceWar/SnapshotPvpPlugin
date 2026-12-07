package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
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

public class Hawkeye extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -177;

    private static final int ARROW_STOCK = 16;
    private static final int TRICK_COOLDOWN = 100; // 5s
    private static final int TRICK_COOLDOWN_FAST = 60; // 3s at KS 2+

    private static final int MODE_EXPLOSIVE = 0;
    private static final int MODE_GRAPPLE = 1;
    private static final int MODE_EMP = 2;
    private static final int MODE_SPLIT = 3;

    private final NamespacedKey modeKey = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey trickArrowTag = new NamespacedKey(
        "defspacemine",
        "hawkeye_trick_mode"
    );
    private final ItemStack infiniteArrow;

    public Hawkeye() {
        super("hawkeye", "Hawkeye", "[Ranged Marksman]", 3);
        infiniteArrow = new ItemStack(Material.ARROW, ARROW_STOCK);
        ItemMeta meta = infiniteArrow.getItemMeta();
        if (meta != null) {
            meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            infiniteArrow.setItemMeta(meta);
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
            : new ItemStack(Material.BOW);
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
        ensureArrows(p);
    }

    @Override
    public void resetKit(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(modeKey, PersistentDataType.INTEGER, MODE_EXPLOSIVE);
        p.setCooldown(Material.COMPASS, 0);
    }

    @Override
    public void onEnterCombat(Player p) {
        resetKit(p);
        ensureArrows(p);
    }

    @Override
    public void onLeaveCombat(Player p) {
        p.clearActivePotionEffects();
        resetKit(p);
        ensureArrows(p);
    }

    @Override
    public void onIdleTick(Player p) {
        ensureArrows(p);
    }

    @Override
    public void onCombatTick(Player p) {
        ensureArrows(p);
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        int mode = p
            .getPersistentDataContainer()
            .getOrDefault(modeKey, PersistentDataType.INTEGER, MODE_EXPLOSIVE);

        if (killstreak >= 1) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.SPEED, 100, 0, false, false)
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

        int cd = p.getCooldown(Material.COMPASS);
        p.sendActionBar(
            Component.text("Quiver: ", NamedTextColor.DARK_PURPLE)
                .append(modeComponent(mode))
                .append(Component.text(" (", NamedTextColor.GRAY))
                .append(
                    cd > 0
                        ? Component.text(
                              String.format("%.1fs", cd / 20.0),
                              NamedTextColor.WHITE
                          )
                        : Component.text("READY", NamedTextColor.GREEN)
                )
                .append(Component.text(")  |  ", NamedTextColor.GRAY))
                .append(Component.text("Killstreak: ", NamedTextColor.RED))
                .append(Component.text(killstreak + "/3", NamedTextColor.WHITE))
        );
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) {
            return;
        }
        if (e.getItem() == null || e.getItem().getType() != Material.COMPASS) {
            return;
        }
        e.setCancelled(true);

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int nextMode =
            (pdc.getOrDefault(modeKey, PersistentDataType.INTEGER, 0) + 1) % 4;
        pdc.set(modeKey, PersistentDataType.INTEGER, nextMode);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.3f);
    }

    @Override
    public void onShootBow(Player p, EntityShootBowEvent e) {
        if (!(e.getProjectile() instanceof AbstractArrow arrow)) return;
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        ensureArrows(p);

        if (p.hasCooldown(Material.COMPASS) || e.getForce() < 0.6f) return;

        int mode = p
            .getPersistentDataContainer()
            .getOrDefault(modeKey, PersistentDataType.INTEGER, MODE_EXPLOSIVE);
        int ks = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        p.setCooldown(
            Material.COMPASS,
            ks >= 2 ? TRICK_COOLDOWN_FAST : TRICK_COOLDOWN
        );

        if (mode == MODE_SPLIT) {
            Vector baseVel = arrow.getVelocity();
            for (double deg : new double[] { -10.0, 10.0 }) {
                Arrow extra = p.getWorld().spawn(
                    arrow.getLocation(),
                    Arrow.class,
                    a -> {
                        a.setShooter(p);
                        a.setVelocity(
                            baseVel.clone().rotateAroundY(Math.toRadians(deg))
                        );
                        a.setDamage(arrow.getDamage() * 0.8);
                        a.setPickupStatus(
                            AbstractArrow.PickupStatus.DISALLOWED
                        );
                    }
                );
                extra.setCritical(arrow.isCritical());
            }
            p.getWorld().playSound(
                p.getLocation(),
                Sound.ENTITY_ARROW_SHOOT,
                1.0f,
                1.4f
            );
            return;
        }

        arrow
            .getPersistentDataContainer()
            .set(trickArrowTag, PersistentDataType.INTEGER, mode);
    }

    @Override
    public void onProjectileHit(Player p, ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow arrow)) return;
        PersistentDataContainer pdc = arrow.getPersistentDataContainer();
        if (!pdc.has(trickArrowTag, PersistentDataType.INTEGER)) return;

        int mode = pdc.getOrDefault(
            trickArrowTag,
            PersistentDataType.INTEGER,
            -1
        );
        Location loc = arrow.getLocation();
        World world = loc.getWorld();

        if (mode == MODE_EXPLOSIVE) {
            world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.1f);
            world.spawnParticle(
                Particle.EXPLOSION,
                loc,
                2,
                0.3,
                0.3,
                0.3,
                0
            );
            DamageSource src = DamageSource.builder(DamageType.PLAYER_EXPLOSION)
                .withCausingEntity(p)
                .withDirectEntity(arrow)
                .build();
            for (Entity ent : world.getNearbyEntities(loc, 4.5, 4.5, 4.5)) {
                if (!isEnemy(p, ent)) continue;
                LivingEntity target = (LivingEntity) ent;
                target.damage(6.0, src);
                Vector kb = target
                    .getLocation()
                    .toVector()
                    .subtract(loc.toVector())
                    .setY(0);
                if (kb.lengthSquared() < 1.0E-4) kb = new Vector(0, 0, 1);
                target.setVelocity(kb.normalize().multiply(0.85).setY(0.45));
            }
            arrow.remove();
        } else if (mode == MODE_GRAPPLE) {
            if (canUseTeleportAbility(p, loc)) {
                Vector pull = loc
                    .toVector()
                    .subtract(p.getLocation().toVector());
                double dist = Math.min(20.0, pull.length());
                if (dist > 0.5) {
                    Vector vel = pull
                        .normalize()
                        .multiply(Math.min(1.65, 0.7 + dist * 0.06));
                    vel.setY(Math.max(0.55, vel.getY() + 0.35));
                    p.setVelocity(vel);
                    p.setFallDistance(0f);
                    world.playSound(
                        p.getLocation(),
                        Sound.ENTITY_FISHING_BOBBER_RETRIEVE,
                        1.0f,
                        1.2f
                    );
                }
            }
            arrow.remove();
        } else if (mode == MODE_EMP) {
            world.playSound(loc, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6f, 1.8f);
            world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                loc,
                30,
                1.5,
                1.0,
                1.5,
                0.15
            );
            for (Entity ent : world.getNearbyEntities(loc, 5.0, 4.0, 5.0)) {
                if (!isEnemy(p, ent)) continue;
                LivingEntity target = (LivingEntity) ent;
                target.addPotionEffect(
                    new PotionEffect(PotionEffectType.BLINDNESS, 50, 0)
                );
                target.addPotionEffect(
                    new PotionEffect(PotionEffectType.SLOWNESS, 60, 2)
                );
                target.addPotionEffect(
                    new PotionEffect(PotionEffectType.WEAKNESS, 80, 0)
                );
            }
            arrow.remove();
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        if (SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak") >= 3) {
            p.setCooldown(Material.COMPASS, 0);
        }
    }

    private Component modeComponent(int mode) {
        return switch (mode) {
            case MODE_EXPLOSIVE -> Component.text("Explosive", NamedTextColor.RED);
            case MODE_GRAPPLE -> Component.text("Grapple", NamedTextColor.AQUA);
            case MODE_EMP -> Component.text("EMP", NamedTextColor.YELLOW);
            default -> Component.text("Split Shot", NamedTextColor.GREEN);
        };
    }

    private void ensureArrows(Player p) {
        PlayerInventory inv = p.getInventory();
        int count = 0;
        ItemStack stack = null;
        for (ItemStack item : inv.getStorageContents()) {
            if (item != null && item.getType() == Material.ARROW) {
                count += item.getAmount();
                if (stack == null) stack = item;
            }
        }
        if (count >= ARROW_STOCK) return;
        int missing = ARROW_STOCK - count;
        if (
            stack != null &&
            stack.getMaxStackSize() - stack.getAmount() >= missing
        ) {
            stack.setAmount(stack.getAmount() + missing);
            return;
        }
        ItemStack add = infiniteArrow.clone();
        add.setAmount(missing);
        inv.addItem(add);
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