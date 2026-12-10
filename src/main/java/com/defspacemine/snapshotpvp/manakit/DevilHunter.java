package com.defspacemine.snapshotpvp.manakit;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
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

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.customegg.CustomEggListener;

public class DevilHunter extends ManaKit {

    private static final String KIT_WORLD = "goopshotpeshvp";
    private static final int KIT_X = -188;
    private static final int KIT_Y = 16;
    private static final int KIT_Z = -185;

    // --- Tuning ---
    private static final int HITS_PER_PEARL = 10;
    private static final int ARROW_INTERVAL = 120; // ticks
    private static final int KILLS_PER_TRANSFORM = 2;
    private static final int TRANSFORM_TICKS = 20 * 20; // 20 seconds
    private static final int MAX_KILLSTREAK_TIER = 3;
    private static final double ARROW_MAX_LOW_HEALTH_BONUS = 0.5; // +50% at ~0 hp
    private static final float BLOCK_BREAK_EXPLOSION_POWER = 2f;
    // The attribute changes ease in at the start and back out at the end
    // (both inside the 20 seconds).
    private static final int RAMP_IN_TICKS = 40;
    private static final int RAMP_OUT_TICKS = 40;
    private static final int TRANSFORM_PARTICLE_MIN_INTERVAL = 8;
    private static final int TRANSFORM_PARTICLE_MAX_INTERVAL = 40;
    private static final Particle.DustOptions DEVIL_DUST = new Particle.DustOptions(
        Color.fromRGB(0x5A0000),
        1.4f
    );

    // --- Transformation attribute modifiers (all under the defspacemine namespace) ---
    private record Mod(
        Attribute attribute,
        String name,
        double amount,
        AttributeModifier.Operation operation
    ) {}

    private static final List<Mod> TRANSFORMATION_MODS = List.of(
        // +50% size
        new Mod(Attribute.SCALE, "scale", 0.5, AttributeModifier.Operation.ADD_SCALAR),
        // +1000% mining speed (x11)
        new Mod(Attribute.BLOCK_BREAK_SPEED, "mining_speed", 10.0, AttributeModifier.Operation.ADD_SCALAR),
        // +50% attack reach
        new Mod(Attribute.ENTITY_INTERACTION_RANGE, "attack_reach", 0.5, AttributeModifier.Operation.ADD_SCALAR),
        // +100% jump power
        new Mod(Attribute.JUMP_STRENGTH, "jump_strength", 1.0, AttributeModifier.Operation.ADD_SCALAR),
        // -20% movement speed
        new Mod(Attribute.MOVEMENT_SPEED, "movement_speed", -0.2, AttributeModifier.Operation.MULTIPLY_SCALAR_1),
        // -50% air drag and friction
        new Mod(Attribute.AIR_DRAG_MODIFIER, "air_drag", -0.5, AttributeModifier.Operation.ADD_SCALAR),
        new Mod(Attribute.FRICTION_MODIFIER, "friction", -0.5, AttributeModifier.Operation.ADD_SCALAR)
    );

    // --- Per-player state ---
    private final NamespacedKey hitCounter = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey arrowCounter = ManaKitListener.MANA_KIT_DATA1;
    private final NamespacedKey killCounter = ManaKitListener.MANA_KIT_DATA2;
    private final NamespacedKey transformTicks = ManaKitListener.MANA_KIT_DATA3;
    private final NamespacedKey rampInTicks = ManaKitListener.MANA_KIT_DATA4;
    private static final NamespacedKey TRANSFORM_PARTICLE_COOLDOWN = new NamespacedKey(
        "defspacemine",
        "devil_transform_particle_cooldown"
    );

    // --- Item tagging ---
    private static final NamespacedKey ITEM_KEY = new NamespacedKey(
        "defspacemine",
        "devil_hunter_item"
    );
    private static final String TRANSFORMATION = "transformation";

    private final ItemStack transformationItem;

    public DevilHunter() {
        super("devil_hunter", "Devil Hunter", "[Melee Assassin]", 0);

        transformationItem = new ItemStack(Material.BLAZE_POWDER);
        ItemMeta meta = transformationItem.getItemMeta();
        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        meta.setDisplayName(
            ChatColor.DARK_RED + "" + ChatColor.BOLD + "Devil Transformation"
        );
        meta.setLore(
            List.of(
                ChatColor.GRAY + "Right-click to transform for 20 seconds.",
                ChatColor.GRAY + "Bigger, stronger, and every block you break explodes."
            )
        );
        meta
            .getPersistentDataContainer()
            .set(ITEM_KEY, PersistentDataType.STRING, TRANSFORMATION);
        transformationItem.setItemMeta(meta);
    }

    @Override
    public ItemStack getIcon() {
        return getIconFromShulker(KIT_X, KIT_Y, KIT_Z);
    }

    @Override
    public void giveKit(Player p) {
        resetKit(p);
        ManaKitListener.giveItemsFromShulker(p, KIT_WORLD, KIT_X, KIT_Y, KIT_Z);
    }

    @Override
    public void resetKit(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(hitCounter, PersistentDataType.INTEGER, 0);
        pdc.set(arrowCounter, PersistentDataType.INTEGER, 0);
        pdc.set(killCounter, PersistentDataType.INTEGER, 0);
        endTransformation(p);
    }

    @Override
    public void onEnterCombat(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        // Start with the pearl charge full so the first combat tick hands one out.
        pdc.set(hitCounter, PersistentDataType.INTEGER, HITS_PER_PEARL);
        pdc.set(arrowCounter, PersistentDataType.INTEGER, 0);
        pdc.set(killCounter, PersistentDataType.INTEGER, 0);
        endTransformation(p);
    }

    @Override
    public void onLeaveCombat(Player p) {
        removeTagged(p, TRANSFORMATION);
        SnapshotPvpPlugin.clearInv(p, Material.ENDER_PEARL);
        SnapshotPvpPlugin.clearInv(p, Material.ARROW);
        resetKit(p);
    }

    @Override
    public void onDeath(Player p, PlayerDeathEvent e) {
        endTransformation(p);
    }

    @Override
    public void onCombatTick(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        PlayerInventory inv = p.getInventory();

        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        int hits = Math.min(
            pdc.getOrDefault(hitCounter, PersistentDataType.INTEGER, 0),
            HITS_PER_PEARL
        );
        int arrowC = pdc.getOrDefault(arrowCounter, PersistentDataType.INTEGER, 0);
        int kills = Math.min(
            pdc.getOrDefault(killCounter, PersistentDataType.INTEGER, 0),
            KILLS_PER_TRANSFORM
        );
        int transformLeft = pdc.getOrDefault(transformTicks, PersistentDataType.INTEGER, 0);

        // Killstreak: 1 = Strength I, 2 = + Regeneration I, 3 = + Haste I
        if (killstreak >= 1) p.addPotionEffect(
            new PotionEffect(PotionEffectType.STRENGTH, 100, 0)
        );
        if (killstreak >= 2) p.addPotionEffect(
            new PotionEffect(PotionEffectType.REGENERATION, 100, 0)
        );
        if (killstreak >= 3) p.addPotionEffect(
            new PotionEffect(PotionEffectType.HASTE, 100, 0)
        );

        // Ender pearl: every 10 attacks, never more than one held.
        // A full charge is banked while you're still holding one.
        if (hits >= HITS_PER_PEARL && !inv.contains(Material.ENDER_PEARL)) {
            inv.addItem(new ItemStack(Material.ENDER_PEARL));
            playItemGainFeedback(p);
            hits = 0;
        }
        pdc.set(hitCounter, PersistentDataType.INTEGER, hits);

        // Arrow: the 120-tick timer only runs while you have no arrow.
        boolean hasArrow = inv.contains(Material.ARROW);
        if (hasArrow) {
            arrowC = 0;
        } else if (++arrowC >= ARROW_INTERVAL) {
            inv.addItem(new ItemStack(Material.ARROW));
            playItemGainFeedback(p);
            hasArrow = true;
            arrowC = 0;
        }
        pdc.set(arrowCounter, PersistentDataType.INTEGER, arrowC);

        // Devil Transformation: every 2 kills, never more than one held.
        boolean hasTransformItem = hasTagged(p, TRANSFORMATION);
        if (kills >= KILLS_PER_TRANSFORM && !hasTransformItem) {
            inv.addItem(transformationItem.clone());
            playItemGainFeedback(p);
            kills -= KILLS_PER_TRANSFORM;
            hasTransformItem = true;
        }
        pdc.set(killCounter, PersistentDataType.INTEGER, kills);

        // Tick down an active transformation and animate its attributes
        if (transformLeft > 0) {
            transformLeft--;
            if (transformLeft <= 0) {
                endTransformation(p);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.6f);
            } else {
                pdc.set(transformTicks, PersistentDataType.INTEGER, transformLeft);
                spawnTransformationParticles(p, transformLeft);

                int rampIn = pdc.getOrDefault(rampInTicks, PersistentDataType.INTEGER, 0);
                boolean rampingIn = rampIn < RAMP_IN_TICKS;
                if (rampingIn) {
                    rampIn++;
                    pdc.set(rampInTicks, PersistentDataType.INTEGER, rampIn);
                    p.getWorld().spawnParticle(
                        Particle.FLAME,
                        p.getLocation().add(0, 1, 0),
                        6, 0.5, 0.8, 0.5, 0.03
                    );
                }
                // Only touch the attributes while they're actually changing.
                if (rampingIn || transformLeft <= RAMP_OUT_TICKS) {
                    updateModifiers(p, transformLeft, rampIn);
                }
            }
        }

        if (
            (hasTransformItem || transformLeft > 0) &&
            p.getWorld().getGameTime() % 10 == 0
        ) {
            p.getWorld().spawnParticle(
                Particle.DUST,
                p.getLocation().add(0, 1, 0),
                2,
                0.25,
                0.35,
                0.25,
                0,
                DEVIL_DUST
            );
        }

        String sep = ChatColor.GRAY + "  |  ";
        StringBuilder bar = new StringBuilder();
        if (transformLeft > 0) {
            bar
                .append(ChatColor.RED)
                .append(ChatColor.BOLD)
                .append("Devil Form: ")
                .append(ChatColor.WHITE)
                .append(String.format(Locale.ROOT, "%.1fs", transformLeft / 20.0))
                .append(sep);
        }
        bar
            .append(ChatColor.AQUA)
            .append("Pearl: ")
            .append(ChatColor.WHITE)
            .append(hits)
            .append("/")
            .append(HITS_PER_PEARL)
            .append(sep)
            .append(ChatColor.YELLOW)
            .append("Arrow: ")
            .append(ChatColor.WHITE)
            .append(hasArrow ? ARROW_INTERVAL : arrowC)
            .append("/")
            .append(ARROW_INTERVAL)
            .append(sep)
            .append(ChatColor.DARK_RED)
            .append("Devil: ")
            .append(
                hasTransformItem
                    ? ChatColor.GOLD + "READY"
                    : ChatColor.WHITE + "" + kills + "/" + KILLS_PER_TRANSFORM
            )
            .append(sep)
            .append(ChatColor.RED)
            .append("Killstreak: ")
            .append(ChatColor.WHITE)
            .append(killstreak)
            .append("/")
            .append(MAX_KILLSTREAK_TIER);
        p.sendActionBar(bar.toString());
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (!ManaKit.isPlayerOrFighterTarget(e.getEntity())) return;
        DamageType type = e.getDamageSource().getDamageType();
        // Our own block-break explosions must not count as attacks.
        if (
            type == DamageType.MOB_ATTACK ||
            type == DamageType.EXPLOSION ||
            type == DamageType.PLAYER_EXPLOSION
        ) return;

        // Arrows hurt more the lower the target's health is (up to +50%).
        if (
            e.getDamager() instanceof AbstractArrow &&
            e.getEntity() instanceof LivingEntity victim
        ) {
            AttributeInstance maxHealthAttr = victim.getAttribute(Attribute.MAX_HEALTH);
            double maxHealth = maxHealthAttr != null ? maxHealthAttr.getValue() : 20.0;
            double missing = Math.max(0.0, Math.min(1.0, 1.0 - victim.getHealth() / maxHealth));
            e.setDamage(e.getDamage() * (1.0 + ARROW_MAX_LOW_HEALTH_BONUS * missing));
        }

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(
            hitCounter,
            PersistentDataType.INTEGER,
            pdc.getOrDefault(hitCounter, PersistentDataType.INTEGER, 0) + 1
        );
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int kills = pdc.getOrDefault(killCounter, PersistentDataType.INTEGER, 0) + 1;
        pdc.set(
            killCounter,
            PersistentDataType.INTEGER,
            Math.min(kills, KILLS_PER_TRANSFORM)
        );
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (
            e.getAction() != Action.RIGHT_CLICK_AIR &&
            e.getAction() != Action.RIGHT_CLICK_BLOCK
        ) return;

        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        if (!TRANSFORMATION.equals(getItemType(p.getInventory().getItem(hand)))) return;

        e.setCancelled(true);
        p.getInventory().setItem(hand, null); // single-use
        startTransformation(p);
    }

    @Override
    public void onBlockBreak(Player p, BlockBreakEvent e) {
        int left = p
            .getPersistentDataContainer()
            .getOrDefault(transformTicks, PersistentDataType.INTEGER, 0);
        if (left <= 0) return;
        explode(
            p,
            e.getBlock().getLocation().add(0.5, 0.5, 0.5),
            BLOCK_BREAK_EXPLOSION_POWER
        );
    }

    private void startTransformation(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(transformTicks, PersistentDataType.INTEGER, TRANSFORM_TICKS);
        pdc.set(TRANSFORM_PARTICLE_COOLDOWN, PersistentDataType.INTEGER, 8);
        // Re-activating while already transformed keeps the current ramp-in progress.
        int rampIn = pdc.getOrDefault(rampInTicks, PersistentDataType.INTEGER, 0);
        updateModifiers(p, TRANSFORM_TICKS, rampIn);

        p.addPotionEffect(
            new PotionEffect(PotionEffectType.GLOWING, TRANSFORM_TICKS + 5, 0, false, false, true)
        );

        Location loc = p.getLocation();
        p.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(0, 1, 0), 60, 0.6, 0.8, 0.6, 0.05);
        p.getWorld().playSound(loc, Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.6f);
        p.getWorld().playSound(loc, Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.5f);
        playAbilityFeedback(p);
    }

    private void spawnTransformationParticles(Player p, int ticksLeft) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int cooldown = pdc.getOrDefault(
            TRANSFORM_PARTICLE_COOLDOWN,
            PersistentDataType.INTEGER,
            0
        );
        if (cooldown > 0) cooldown--;

        if (cooldown == 0) {
            p.getWorld().spawnParticle(
                Particle.DUST,
                p.getLocation().add(0, 1, 0),
                24,
                0.5,
                0.7,
                0.5,
                0.03,
                DEVIL_DUST
            );

            double progress = 1.0 - ticksLeft / (double) TRANSFORM_TICKS;
            int interval = TRANSFORM_PARTICLE_MIN_INTERVAL +
                (int) Math.round(
                    (TRANSFORM_PARTICLE_MAX_INTERVAL - TRANSFORM_PARTICLE_MIN_INTERVAL) *
                    progress
                );
            int minInterval = Math.max(TRANSFORM_PARTICLE_MIN_INTERVAL, interval - 3);
            cooldown = ThreadLocalRandom.current().nextInt(minInterval, interval + 4);
        }

        pdc.set(TRANSFORM_PARTICLE_COOLDOWN, PersistentDataType.INTEGER, cooldown);
    }

    /**
     * Sets every modifier to its full amount scaled by a smoothed 0..1 factor:
     * ramping up over RAMP_IN_TICKS, holding, then ramping down over the last
     * RAMP_OUT_TICKS.
     */
    private void updateModifiers(Player p, int ticksLeft, int rampInProgress) {
        double in = rampInProgress / (double) RAMP_IN_TICKS;
        double out = ticksLeft / (double) RAMP_OUT_TICKS;
        double t = Math.max(0.0, Math.min(1.0, Math.min(in, out)));
        double factor = t * t * (3.0 - 2.0 * t); // smoothstep

        for (Mod mod : TRANSFORMATION_MODS) {
            AttributeInstance instance = p.getAttribute(mod.attribute());
            if (instance == null) continue;
            NamespacedKey key = modifierKey(mod);
            instance.removeModifier(key); // modifiers are immutable: swap in a new one
            // Transient: never saved to the player's data, so a disconnect can't leave it stuck.
            instance.addTransientModifier(
                new AttributeModifier(key, mod.amount() * factor, mod.operation())
            );
        }
    }

    private void endTransformation(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        boolean wasActive =
            pdc.getOrDefault(transformTicks, PersistentDataType.INTEGER, 0) > 0;

        for (Mod mod : TRANSFORMATION_MODS) {
            AttributeInstance instance = p.getAttribute(mod.attribute());
            if (instance != null) instance.removeModifier(modifierKey(mod));
        }
        pdc.set(transformTicks, PersistentDataType.INTEGER, 0);
        pdc.set(rampInTicks, PersistentDataType.INTEGER, 0);
        pdc.remove(TRANSFORM_PARTICLE_COOLDOWN);
        if (wasActive) p.removePotionEffect(PotionEffectType.GLOWING);
    }

    private NamespacedKey modifierKey(Mod mod) {
        return new NamespacedKey("defspacemine", "devil_transformation_" + mod.name());
    }

    /** Same mechanism as Gambler/Ground Zero: fuse-0 TNT owned by the player. */
    private void explode(Player p, Location loc, float power) {
        TNTPrimed tnt = (TNTPrimed) loc.getWorld().spawnEntity(loc, EntityType.TNT);
        tnt.setFuseTicks(0);
        tnt.setYield(power);
        tnt.setIsIncendiary(false);
        tnt
            .getPersistentDataContainer()
            .set(CustomEggListener.CUSTOM_DAMAGE_MULTIPLIER, PersistentDataType.FLOAT, 1f);
        CustomEggListener.injectOwner(tnt, p);
    }

    private String getItemType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item
            .getItemMeta()
            .getPersistentDataContainer()
            .get(ITEM_KEY, PersistentDataType.STRING);
    }

    private boolean hasTagged(Player p, String itemType) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (itemType.equals(getItemType(inv.getItem(i)))) return true;
        }
        return false;
    }

    private void removeTagged(Player p, String itemType) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (itemType.equals(getItemType(inv.getItem(i)))) inv.setItem(i, null);
        }
    }
}