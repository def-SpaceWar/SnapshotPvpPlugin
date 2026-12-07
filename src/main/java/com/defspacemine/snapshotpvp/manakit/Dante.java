package com.defspacemine.snapshotpvp.manakit;

import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.Color;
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
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

public class Dante extends ManaKit {
    @Override
    public org.bukkit.inventory.ItemStack getIcon() {
        return getIconFromShulker(SHULKER_X, SHULKER_Y, SHULKER_Z);
    }

    // === CONFIGURABLE SHULKER BOX LOCATION ===
    public static final String SHULKER_WORLD = "goopshotpeshvp";
    public static final int SHULKER_X = -188;
    public static final int SHULKER_Y = 16;
    public static final int SHULKER_Z = -185;

    // === TIMERS & BALANCE VALUES ===
    public static final int ARROW_STOCK = 32; // Minimum arrows maintained at all times
    private static final int PEARL_RESTOCK_TICKS = 200; // 10 seconds
    private static final int SHIELD_RESTOCK_TICKS = 300; // 15 seconds
    private static final double REVENGE_REFLECT_RATIO = 0.25; // 25% instant damage return
    private static final double REVENGE_STORE_RATIO = 0.30; // 30% stored into next sword hit
    private static final double MAX_REVENGE_BONUS = 6.0; // Cap on stored Revenge strike damage

    private final NamespacedKey pearlCounter = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey shieldCounter = ManaKitListener.MANA_KIT_DATA1;
    private final NamespacedKey devilActiveKey = ManaKitListener.MANA_KIT_DATABOOL0;
    private final NamespacedKey revengeStoredKey = ManaKitListener.MANA_KIT_DATADBL0;

    private final NamespacedKey deflectShieldTag = new NamespacedKey(
        "defspacemine",
        "devil_deflect_shield"
    );

    private final DustOptions devilRed = new DustOptions(
        Color.fromRGB(190, 15, 25),
        1.3f
    );
    private final DustOptions devilDark = new DustOptions(
        Color.fromRGB(45, 0, 15),
        1.2f
    );

    private final ItemStack infiniteArrow;
    private final ItemStack enderPearl;
    private final ItemStack deflectShield;

    public Dante() {
        super("dante", "Dante", "[Melee Damage]", 3);

        infiniteArrow = new ItemStack(Material.ARROW, ARROW_STOCK);
        ItemMeta arrowMeta = infiniteArrow.getItemMeta();
        if (arrowMeta != null) {
            arrowMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            infiniteArrow.setItemMeta(arrowMeta);
        }

        enderPearl = new ItemStack(Material.ENDER_PEARL, 1);
        ItemMeta pearlMeta = enderPearl.getItemMeta();
        if (pearlMeta != null) {
            pearlMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            enderPearl.setItemMeta(pearlMeta);
        }

        deflectShield = new ItemStack(Material.SHIELD, 1);
        ItemMeta shieldMeta = deflectShield.getItemMeta();
        if (shieldMeta != null) {
            shieldMeta.displayName(
                Component.text("Deflecting Shield", NamedTextColor.RED)
                    .decoration(TextDecoration.BOLD, true)
                    .decoration(TextDecoration.ITALIC, false)
            );
            shieldMeta.lore(
                List.of(
                    Component.text(
                        "Block an attack to redirect its damage",
                        NamedTextColor.GRAY
                    ).decoration(TextDecoration.ITALIC, false),
                    Component.text(
                        "back to the enemy (breaks on deflect).",
                        NamedTextColor.DARK_RED
                    ).decoration(TextDecoration.ITALIC, false)
                )
            );
            shieldMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            shieldMeta
                .getPersistentDataContainer()
                .set(deflectShieldTag, PersistentDataType.BYTE, (byte) 1);
            deflectShield.setItemMeta(shieldMeta);
        }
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
        pdc.set(pearlCounter, PersistentDataType.INTEGER, 0);
        pdc.set(shieldCounter, PersistentDataType.INTEGER, 0);
        pdc.set(devilActiveKey, PersistentDataType.BOOLEAN, false);
        pdc.set(revengeStoredKey, PersistentDataType.DOUBLE, 0.0);

        clearKitConsumables(p, p.getInventory());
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
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        PlayerInventory inv = p.getInventory();

        int pearlTicks = pdc.getOrDefault(
            pearlCounter,
            PersistentDataType.INTEGER,
            0
        );
        int shieldTicks = pdc.getOrDefault(
            shieldCounter,
            PersistentDataType.INTEGER,
            0
        );
        boolean wasDevil = pdc.getOrDefault(
            devilActiveKey,
            PersistentDataType.BOOLEAN,
            false
        );
        double revengeStored = pdc.getOrDefault(
            revengeStoredKey,
            PersistentDataType.DOUBLE,
            0.0
        );

        // 1. Ender Pearl Restock (every 200 ticks)
        pearlTicks++;
        if (pearlTicks >= PEARL_RESTOCK_TICKS) {
            clearMaterialIncludingOffHand(p, inv, Material.ENDER_PEARL);
            inv.addItem(enderPearl.clone());
            pearlTicks = 0;
        }
        pdc.set(pearlCounter, PersistentDataType.INTEGER, pearlTicks);

        // 2. Deflecting Shield Restock (every 300 ticks)
        boolean hasShield = hasDeflectShield(inv);
        if (!hasShield) {
            shieldTicks++;
            if (shieldTicks >= SHIELD_RESTOCK_TICKS) {
                inv.addItem(deflectShield.clone());
                p.playSound(
                    p.getLocation(),
                    Sound.ITEM_ARMOR_EQUIP_IRON,
                    0.9f,
                    1.2f
                );
                shieldTicks = 0;
                hasShield = true;
            }
            pdc.set(shieldCounter, PersistentDataType.INTEGER, shieldTicks);
        }

        // 3. Devil Transformation (Killstreak >= 2)
        boolean isDevil = killstreak >= 2;
        if (isDevil) {
            if (!wasDevil) {
                pdc.set(devilActiveKey, PersistentDataType.BOOLEAN, true);
                triggerDevilTransformEffects(p);
            }

            p.addPotionEffect(
                new PotionEffect(PotionEffectType.STRENGTH, 100, 0)
            );
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1));

            if (p.getTicksLived() % 4 == 0) {
                Location loc = p.getLocation().add(0, 1.0, 0);
                World world = p.getWorld();
                world.spawnParticle(
                    Particle.DUST,
                    loc,
                    4,
                    0.35,
                    0.5,
                    0.35,
                    0,
                    devilRed
                );
                world.spawnParticle(
                    Particle.DUST,
                    loc,
                    3,
                    0.3,
                    0.4,
                    0.3,
                    0,
                    devilDark
                );
                world.spawnParticle(
                    Particle.FLAME,
                    loc,
                    2,
                    0.25,
                    0.4,
                    0.25,
                    0.02
                );
            }
        } else if (wasDevil) {
            pdc.set(devilActiveKey, PersistentDataType.BOOLEAN, false);
            pdc.set(revengeStoredKey, PersistentDataType.DOUBLE, 0.0);
        }

        // 4. Action Bar Display
        String shieldDisplay = hasShield
            ? ChatColor.GREEN + "READY"
            : ChatColor.WHITE + "" + shieldTicks + "/" + SHIELD_RESTOCK_TICKS;

        String devilDisplay = isDevil
            ? ChatColor.DARK_RED +
              "" +
              ChatColor.BOLD +
              "DEVIL" +
              ChatColor.RESET +
              (revengeStored > 0.05
                  ? ChatColor.RED +
                    String.format(" (+%.1f Rev)", revengeStored)
                  : "") +
              ChatColor.GRAY +
              "  |  "
            : "";

        p.sendActionBar(
            devilDisplay +
                ChatColor.DARK_AQUA +
                "Pearl: " +
                ChatColor.WHITE +
                pearlTicks +
                "/" +
                PEARL_RESTOCK_TICKS +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.YELLOW +
                "Shield: " +
                shieldDisplay +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.RED +
                "Killstreak: " +
                ChatColor.WHITE +
                killstreak +
                "/2"
        );
    }

    @Override
    public void onShootBow(Player p, EntityShootBowEvent e) {
        if (e.getProjectile() instanceof AbstractArrow arrow) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
        ensureArrows(p);
    }

    @Override
    public void onDamageTaken(Player p, EntityDamageByEntityEvent e) {
        // Prevent infinite reflect loops against indirect magic
        if (
            e.getDamageSource().getDamageType() == DamageType.INDIRECT_MAGIC
        ) return;

        LivingEntity attacker = resolveAttacker(e);
        if (
            attacker == null ||
            attacker.equals(p) ||
            SnapshotPvpPlugin.isSameTeam(p, attacker)
        ) return;

        double incomingDamage = e.getDamage();
        if (incomingDamage <= 0) return;

        // 1. Deflecting Shield Check
        if (p.isBlocking() && isHoldingDeflectShield(p.getInventory())) {
            boolean blockedFront =
                e.getFinalDamage() <= 0.01 ||
                isAttackerInFront(p, e.getDamager().getLocation());

            if (blockedFront) {
                e.setCancelled(true);
                consumeDeflectShield(p.getInventory());

                DamageSource deflectSource = DamageSource.builder(
                    DamageType.INDIRECT_MAGIC
                )
                    .withCausingEntity(p)
                    .withDirectEntity(p)
                    .build();

                attacker.damage(incomingDamage, deflectSource);

                Location pLoc = p.getLocation().add(0, 1.0, 0);
                Location aLoc = attacker.getLocation().add(0, 1.0, 0);
                p.getWorld().playSound(
                    pLoc,
                    Sound.ITEM_SHIELD_BLOCK,
                    1.2f,
                    0.7f
                );
                p.getWorld().playSound(
                    pLoc,
                    Sound.ITEM_SHIELD_BREAK,
                    0.9f,
                    1.2f
                );
                p.getWorld().spawnParticle(
                    Particle.CRIT,
                    pLoc,
                    18,
                    0.3,
                    0.4,
                    0.3,
                    0.15
                );
                attacker
                    .getWorld()
                    .spawnParticle(
                        Particle.DAMAGE_INDICATOR,
                        aLoc,
                        10,
                        0.3,
                        0.4,
                        0.3,
                        0.1
                    );
                return;
            }
        }

        // 2. Devil Transformation: Revenge Passive
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        if (killstreak >= 2) {
            double reflectDamage = incomingDamage * REVENGE_REFLECT_RATIO;
            DamageSource revengeSource = DamageSource.builder(
                DamageType.INDIRECT_MAGIC
            )
                .withCausingEntity(p)
                .withDirectEntity(p)
                .build();
            attacker.damage(reflectDamage, revengeSource);

            PersistentDataContainer pdc = p.getPersistentDataContainer();
            double stored = pdc.getOrDefault(
                revengeStoredKey,
                PersistentDataType.DOUBLE,
                0.0
            );
            double updated = Math.min(
                MAX_REVENGE_BONUS,
                stored + (incomingDamage * REVENGE_STORE_RATIO)
            );
            pdc.set(revengeStoredKey, PersistentDataType.DOUBLE, updated);

            attacker
                .getWorld()
                .spawnParticle(
                    Particle.DUST,
                    attacker.getLocation().add(0, 1.0, 0),
                    10,
                    0.25,
                    0.4,
                    0.25,
                    0,
                    devilRed
                );
            attacker
                .getWorld()
                .playSound(
                    attacker.getLocation(),
                    Sound.ENTITY_BLAZE_HURT,
                    0.6f,
                    0.6f
                );
        }
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (
            e.getDamageSource().getDamageType() == DamageType.INDIRECT_MAGIC
        ) return;
        if (!(e.getEntity() instanceof LivingEntity target)) return;

        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        if (killstreak < 2) return;

        ItemStack held = p.getInventory().getItemInMainHand();
        if (held.getType() != Material.NETHERITE_SWORD) return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        double stored = pdc.getOrDefault(
            revengeStoredKey,
            PersistentDataType.DOUBLE,
            0.0
        );
        if (stored <= 0.05) return;

        e.setDamage(e.getDamage() + stored);
        pdc.set(revengeStoredKey, PersistentDataType.DOUBLE, 0.0);

        Location tLoc = target.getLocation().add(0, 1.0, 0);
        target
            .getWorld()
            .spawnParticle(Particle.DUST, tLoc, 16, 0.3, 0.5, 0.3, 0, devilRed);
        target
            .getWorld()
            .spawnParticle(Particle.FLAME, tLoc, 8, 0.2, 0.3, 0.2, 0.04);
        target
            .getWorld()
            .playSound(tLoc, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
    }

    // ------------------------------------------------------------------
    // HELPERS
    // ------------------------------------------------------------------
    private void ensureArrows(Player p) {
        PlayerInventory inv = p.getInventory();
        int currentArrows = 0;
        ItemStack existingStack = null;

        ItemStack offHand = inv.getItemInOffHand();
        if (offHand.getType() == Material.ARROW) {
            currentArrows += offHand.getAmount();
            existingStack = offHand;
        }

        for (ItemStack item : inv.getStorageContents()) {
            if (item != null && item.getType() == Material.ARROW) {
                currentArrows += item.getAmount();
                if (existingStack == null) {
                    existingStack = item;
                }
            }
        }

        if (currentArrows >= ARROW_STOCK) return;

        int missing = ARROW_STOCK - currentArrows;
        if (existingStack != null) {
            int space =
                existingStack.getMaxStackSize() - existingStack.getAmount();
            if (space >= missing) {
                existingStack.setAmount(existingStack.getAmount() + missing);
                return;
            }
        }

        ItemStack toAdd = infiniteArrow.clone();
        toAdd.setAmount(missing);
        inv.addItem(toAdd);
    }

    private void triggerDevilTransformEffects(Player p) {
        Location loc = p.getLocation().add(0, 1.0, 0);
        World world = p.getWorld();
        world.playSound(loc, Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.3f);
        world.spawnParticle(Particle.DUST, loc, 35, 0.6, 0.8, 0.6, 0, devilRed);
        world.spawnParticle(Particle.FLAME, loc, 25, 0.5, 0.7, 0.5, 0.08);
        p.sendMessage(
            ChatColor.DARK_RED +
                "" +
                ChatColor.BOLD +
                "DEVIL TRANSFORMATION ACTIVATED! " +
                ChatColor.GRAY +
                "(Strength I, Swiftness II, Revenge)"
        );
    }

    private LivingEntity resolveAttacker(EntityDamageByEntityEvent e) {
        Entity causing = e.getDamageSource().getCausingEntity();
        if (causing instanceof LivingEntity living) return living;
        if (e.getDamager() instanceof LivingEntity living) return living;
        if (
            e.getDamager() instanceof Projectile proj &&
            proj.getShooter() instanceof LivingEntity living
        ) {
            return living;
        }
        return null;
    }

    private boolean isAttackerInFront(Player p, Location sourceLoc) {
        Vector facing = p.getLocation().getDirection().setY(0);
        Vector toSource = sourceLoc
            .toVector()
            .subtract(p.getLocation().toVector())
            .setY(0);
        if (
            facing.lengthSquared() < 1.0E-4 ||
            toSource.lengthSquared() < 1.0E-4
        ) {
            return true;
        }
        return facing.normalize().dot(toSource.normalize()) > -0.15;
    }

    private boolean isDeflectShield(ItemStack item) {
        if (
            item == null ||
            item.getType() != Material.SHIELD ||
            !item.hasItemMeta()
        ) return false;
        return item
            .getItemMeta()
            .getPersistentDataContainer()
            .has(deflectShieldTag, PersistentDataType.BYTE);
    }

    private boolean isHoldingDeflectShield(PlayerInventory inv) {
        return (
            isDeflectShield(inv.getItemInMainHand()) ||
            isDeflectShield(inv.getItemInOffHand())
        );
    }

    private boolean hasDeflectShield(PlayerInventory inv) {
        if (isDeflectShield(inv.getItemInOffHand())) return true;
        for (ItemStack item : inv.getStorageContents()) {
            if (isDeflectShield(item)) return true;
        }
        return false;
    }

    private void consumeDeflectShield(PlayerInventory inv) {
        if (isDeflectShield(inv.getItemInOffHand())) {
            inv.setItemInOffHand(null);
            return;
        }
        if (isDeflectShield(inv.getItemInMainHand())) {
            inv.setItemInMainHand(null);
            return;
        }
        for (int i = 0; i < inv.getSize(); i++) {
            if (isDeflectShield(inv.getItem(i))) {
                inv.setItem(i, null);
                return;
            }
        }
    }

    private void clearKitConsumables(Player p, PlayerInventory inv) {
        clearMaterialIncludingOffHand(p, inv, Material.ENDER_PEARL);
        clearMaterialIncludingOffHand(p, inv, Material.SHIELD);
    }

    private void clearMaterialIncludingOffHand(
        Player p,
        PlayerInventory inv,
        Material mat
    ) {
        SnapshotPvpPlugin.clearInv(p, mat);
        if (inv.getItemInOffHand().getType() == mat) {
            inv.setItemInOffHand(null);
        }
    }
}