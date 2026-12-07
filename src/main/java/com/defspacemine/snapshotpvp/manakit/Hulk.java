package com.defspacemine.snapshotpvp.manakit;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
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
import org.bukkit.util.Vector;

public class Hulk extends ManaKit {

    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -185;
    public static final int SHULKER_Y = 1;
    public static final int SHULKER_Z = -179;

    private static final int MAX_RAGE = 100;
    private static final int LEAP_COOLDOWN = 120; // 6s
    private static final int CLAP_COOLDOWN = 200; // 10s
    private static final int CLAP_RAGE_COST = 35;

    private final NamespacedKey rageKey = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey leapingKey = ManaKitListener.MANA_KIT_DATABOOL0;

    private final NamespacedKey dmgModKey = new NamespacedKey(
        "defspacemine",
        "hulk_dmg"
    );
    private final NamespacedKey kbModKey = new NamespacedKey(
        "defspacemine",
        "hulk_kb"
    );
    private final NamespacedKey scaleModKey = new NamespacedKey(
        "defspacemine",
        "hulk_scale"
    );
    private final DustOptions gammaGreen = new DustOptions(
        Color.fromRGB(70, 225, 70),
        1.5f
    );

    public Hulk() {
        super("hulk", "Hulk", "[Melee Tank]", 2);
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
            : new ItemStack(Material.SLIME_BLOCK);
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
        pdc.set(rageKey, PersistentDataType.INTEGER, 0);
        pdc.set(leapingKey, PersistentDataType.BOOLEAN, false);
        p.setCooldown(Material.SLIME_BLOCK, 0);
        p.setCooldown(Material.GREEN_DYE, 0);
        clearAttributes(p);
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
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int rage = pdc.getOrDefault(rageKey, PersistentDataType.INTEGER, 0);

        if (rage > 0 && p.getTicksLived() % 10 == 0) {
            rage--;
            pdc.set(rageKey, PersistentDataType.INTEGER, rage);
        }

        applyRageAttributes(p, rage);

        // Hulk Leap impact check
        if (pdc.getOrDefault(leapingKey, PersistentDataType.BOOLEAN, false)) {
            p.setFallDistance(0f);
            if (p.isOnGround() && p.getVelocity().getY() <= 0.05) {
                pdc.set(leapingKey, PersistentDataType.BOOLEAN, false);
                triggerGammaCrater(p);
            }
        }

        if (
            killstreak >= 1 && !p.hasPotionEffect(PotionEffectType.HEALTH_BOOST)
        ) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.HEALTH_BOOST, -1, 1)
            );
        }
        if (
            killstreak >= 2 && !p.hasPotionEffect(PotionEffectType.REGENERATION)
        ) {
            p.addPotionEffect(
                new PotionEffect(PotionEffectType.REGENERATION, -1, 0)
            );
        }
        if (killstreak >= 3) {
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

        int leapCd = p.getCooldown(Material.SLIME_BLOCK);
        int clapCd = p.getCooldown(Material.GREEN_DYE);

        p.sendActionBar(
            Component.text("Rage: ", NamedTextColor.GREEN)
                .append(
                    Component.text(
                        rage + "%",
                        rage >= 70 ? NamedTextColor.RED : NamedTextColor.WHITE
                    )
                )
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
                .append(Component.text("Clap: ", NamedTextColor.DARK_GREEN))
                .append(
                    clapCd > 0
                        ? Component.text(
                              String.format("%.1fs", clapCd / 20.0),
                              NamedTextColor.WHITE
                          )
                        : (rage >= CLAP_RAGE_COST
                              ? Component.text("READY", NamedTextColor.GREEN)
                              : Component.text("LOW", NamedTextColor.DARK_GRAY))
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

        if (mat == Material.SLIME_BLOCK) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.SLIME_BLOCK)) return;
            p.setCooldown(Material.SLIME_BLOCK, LEAP_COOLDOWN);
            p.getPersistentDataContainer().set(
                leapingKey,
                PersistentDataType.BOOLEAN,
                true
            );

            Vector dir = p
                .getLocation()
                .getDirection()
                .setY(0)
                .normalize()
                .multiply(1.15)
                .setY(1.0);
            p.setVelocity(dir);
            p.getWorld().playSound(
                p.getLocation(),
                Sound.ENTITY_RAVAGER_ROAR,
                0.8f,
                0.7f
            );
        } else if (mat == Material.GREEN_DYE) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.GREEN_DYE)) return;
            PersistentDataContainer pdc = p.getPersistentDataContainer();
            int rage = pdc.getOrDefault(rageKey, PersistentDataType.INTEGER, 0);
            if (rage < CLAP_RAGE_COST) {
                p.playSound(
                    p.getLocation(),
                    Sound.ENTITY_VILLAGER_NO,
                    0.6f,
                    0.9f
                );
                return;
            }
            pdc.set(rageKey, PersistentDataType.INTEGER, rage - CLAP_RAGE_COST);
            p.setCooldown(Material.GREEN_DYE, CLAP_COOLDOWN);
            triggerThunderclap(p);
        }
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (!ManaKit.isPlayerOrFighterTarget(e.getEntity())) return;
        addRage(p, 4);
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        addRage(p, 6);
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        addRage(p, 30);
    }

    private void triggerGammaCrater(Player p) {
        Location center = p.getLocation();
        World world = p.getWorld();
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.65f);
        world.spawnParticle(
            Particle.DUST,
            center.clone().add(0, 0.3, 0),
            35,
            2.2,
            0.3,
            2.2,
            0,
            gammaGreen
        );

        for (Entity ent : world.getNearbyEntities(center, 5.0, 3.0, 5.0)) {
            if (!isEnemy(p, ent)) continue;
            LivingEntity target = (LivingEntity) ent;
            target.damage(6.0, p);
            Vector kb = target
                .getLocation()
                .toVector()
                .subtract(center.toVector())
                .setY(0);
            if (kb.lengthSquared() < 1.0E-4) kb = new Vector(0, 0, 1);
            target.setVelocity(kb.normalize().multiply(0.8).setY(0.75));
        }
    }

    private void triggerThunderclap(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        World world = p.getWorld();

        world.playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.1f, 0.6f);
        for (double d = 1.5; d <= 9.0; d += 1.5) {
            Location pt = eye.clone().add(look.clone().multiply(d));
            world.spawnParticle(
                Particle.CLOUD,
                pt,
                8,
                d * 0.25,
                0.5,
                d * 0.25,
                0.08
            );
            world.spawnParticle(
                Particle.DUST,
                pt,
                4,
                d * 0.2,
                0.4,
                d * 0.2,
                0,
                gammaGreen
            );
        }

        for (Entity ent : world.getNearbyEntities(eye, 9.5, 5.0, 9.5)) {
            Vector toEnt = ent.getLocation().toVector().subtract(eye.toVector());
            if (toEnt.lengthSquared() < 0.01 || toEnt.length() > 9.5) continue;
            if (look.dot(toEnt.clone().normalize()) < 0.45) continue;

            if (ent instanceof Projectile proj) {
                proj.setVelocity(look.clone().multiply(1.4));
                continue;
            }
            if (!isEnemy(p, ent)) continue;
            LivingEntity target = (LivingEntity) ent;
            target.damage(5.0, p);
            target.addPotionEffect(
                new PotionEffect(PotionEffectType.SLOWNESS, 40, 2)
            );
            target.setVelocity(look.clone().multiply(1.6).setY(0.45));
        }
    }

    private void addRage(Player p, int amount) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int rage = pdc.getOrDefault(rageKey, PersistentDataType.INTEGER, 0);
        pdc.set(rageKey, PersistentDataType.INTEGER, Math.min(MAX_RAGE, rage + amount));
    }

    private void applyRageAttributes(Player p, int rage) {
        double ratio = rage / (double) MAX_RAGE;
        setModifier(p, Attribute.ATTACK_DAMAGE, dmgModKey, ratio * 4.0);
        setModifier(p, Attribute.KNOCKBACK_RESISTANCE, kbModKey, ratio * 0.6);
        setModifier(p, Attribute.SCALE, scaleModKey, ratio * 0.25);
    }

    private void setModifier(
        Player p,
        Attribute attr,
        NamespacedKey key,
        double value
    ) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst
            .getModifiers()
            .stream()
            .filter(m -> m.getKey().equals(key))
            .forEach(inst::removeModifier);
        if (value > 0.001) {
            inst.addModifier(
                new AttributeModifier(
                    key,
                    value,
                    AttributeModifier.Operation.ADD_NUMBER
                )
            );
        }
    }

    private void clearAttributes(Player p) {
        setModifier(p, Attribute.ATTACK_DAMAGE, dmgModKey, 0);
        setModifier(p, Attribute.KNOCKBACK_RESISTANCE, kbModKey, 0);
        setModifier(p, Attribute.SCALE, scaleModKey, 0);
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