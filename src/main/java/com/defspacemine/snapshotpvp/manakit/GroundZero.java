package com.defspacemine.snapshotpvp.manakit;

import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.Action;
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
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.customegg.CustomEggListener;

public class GroundZero extends ManaKit {

    // Shulker holding the kit items (slots 0-25) and the icon (slot 26).
    private static final String KIT_WORLD = "goopshotpeshvp";
    private static final int KIT_X = -188;
    private static final int KIT_Y = 13;
    private static final int KIT_Z = -185;

    // --- Tuning ---
    private static final int HITS_PER_LEAP = 7;
    private static final int PEARL_INTERVAL = 300; // ticks
    private static final double LEAP_SPEED = 2.0; // same for both jump items
    private static final double LEAP_MIN_UP = 0.4; // min upward tilt so you always lift off
    // Takeoff explosion: bigger the higher above the ground you are.
    private static final float TAKEOFF_BLAST_MIN = 0f;
    private static final float TAKEOFF_BLAST_MAX = 3f;
    private static final double TAKEOFF_BLAST_MAX_HEIGHT = 6.0; // blocks up = max size
    // Landing explosion: bigger the longer you were in the air.
    private static final float LANDING_BLAST_MIN = 3f;
    private static final float LANDING_BLAST_MAX = 8f;
    private static final int LANDING_BLAST_MAX_TICKS = 60; // airtime = max size
    private static final int LANDING_GRACE_TICKS = 4; // ignore ground right after launch
    private static final int MAX_LEAP_TICKS = 200; // safety: give up tracking a jump
    private static final boolean NEGATE_LEAP_FALL_DAMAGE = true;
    private static final int MAX_KILLSTREAK_TIER = 3;

    // --- Per-player state ---
    private final NamespacedKey hitCounter = ManaKitListener.MANA_KIT_DATA0;
    private final NamespacedKey pearlCounter = ManaKitListener.MANA_KIT_DATA1;
    private final NamespacedKey leapTickCounter = ManaKitListener.MANA_KIT_DATA2;
    private final NamespacedKey leaping = ManaKitListener.MANA_KIT_DATABOOL0;
    private final NamespacedKey landingBlast = ManaKitListener.MANA_KIT_DATABOOL1;

    // --- Item tagging ---
    private static final NamespacedKey ITEM_KEY = new NamespacedKey(
        "defspacemine",
        "ground_zero_item"
    );
    private static final String LEAP = "leap";
    private static final String EXPLOSIVE_JUMP = "explosive_jump";

    private final ItemStack leapItem;
    private final ItemStack explosiveJumpItem;

    public GroundZero() {
        super("ground_zero", "Ground Zero", "[Mobility / Explosives]", 2);

        leapItem = new ItemStack(Material.SLIME_BALL);
        {
            ItemMeta meta = leapItem.getItemMeta();
            meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            meta.setDisplayName(
                ChatColor.GREEN + "" + ChatColor.BOLD + "Giant Leap"
            );
            meta.setLore(
                List.of(ChatColor.GRAY + "Right-click to leap where you look.")
            );
            meta
                .getPersistentDataContainer()
                .set(ITEM_KEY, PersistentDataType.STRING, LEAP);
            leapItem.setItemMeta(meta);
        }

        explosiveJumpItem = new ItemStack(Material.GUNPOWDER);
        {
            ItemMeta meta = explosiveJumpItem.getItemMeta();
            meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            meta.setDisplayName(
                ChatColor.GOLD + "" + ChatColor.BOLD + "Explosive Jump"
            );
            meta.setLore(
                List.of(
                    ChatColor.GRAY + "Right-click to leap where you look.",
                    ChatColor.GRAY + "Explodes when you jump and when you land."
                )
            );
            meta
                .getPersistentDataContainer()
                .set(ITEM_KEY, PersistentDataType.STRING, EXPLOSIVE_JUMP);
            explosiveJumpItem.setItemMeta(meta);
        }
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
        pdc.set(pearlCounter, PersistentDataType.INTEGER, 0);
        endLeap(pdc);
    }

    @Override
    public void onEnterCombat(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(hitCounter, PersistentDataType.INTEGER, 0);
        // Start with a pearl: the first combat tick sees a full counter.
        pdc.set(pearlCounter, PersistentDataType.INTEGER, PEARL_INTERVAL);
        endLeap(pdc);
    }

    @Override
    public void onLeaveCombat(Player p) {
        removeTagged(p, LEAP);
        removeTagged(p, EXPLOSIVE_JUMP);
        SnapshotPvpPlugin.clearInv(p, Material.ENDER_PEARL);
        resetKit(p);
    }

    @Override
    public void onDeath(Player p, PlayerDeathEvent e) {
        endLeap(p.getPersistentDataContainer());
    }

    @Override
    public void onCombatTick(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        int hits = pdc.getOrDefault(hitCounter, PersistentDataType.INTEGER, 0);
        int pearlC =
            pdc.getOrDefault(pearlCounter, PersistentDataType.INTEGER, 0) + 1;
        boolean isLeaping = pdc.getOrDefault(
            leaping,
            PersistentDataType.BOOLEAN,
            false
        );
        boolean blast = pdc.getOrDefault(
            landingBlast,
            PersistentDataType.BOOLEAN,
            false
        );
        int airTicks = 0;

        // Killstreak: 1 = Strength, 2 = + Speed, 3 = Strength II
        if (killstreak >= 3) p.addPotionEffect(
            new PotionEffect(PotionEffectType.STRENGTH, 100, 1)
        );
        else if (killstreak >= 1) p.addPotionEffect(
            new PotionEffect(PotionEffectType.STRENGTH, 100, 0)
        );
        if (killstreak >= 2) p.addPotionEffect(
            new PotionEffect(PotionEffectType.SPEED, 100, 0)
        );

        // Every 7 hits: Giant Leap (replaces any unused one, never stacks)
        if (hits >= HITS_PER_LEAP) {
            removeTagged(p, LEAP);
            p.getInventory().addItem(leapItem.clone());
            playItemGainFeedback(p);
            hits = 0;
            pdc.set(hitCounter, PersistentDataType.INTEGER, 0);
        }

        // Every 300 ticks: a fresh ender pearl (never stacks)
        if (pearlC >= PEARL_INTERVAL) {
            SnapshotPvpPlugin.clearInv(p, Material.ENDER_PEARL);
            p.getInventory().addItem(new ItemStack(Material.ENDER_PEARL));
            playItemGainFeedback(p);
            pearlC = 0;
        }
        pdc.set(pearlCounter, PersistentDataType.INTEGER, pearlC);

        // Track an active jump until we land
        if (isLeaping) {
            int ticks =
                pdc.getOrDefault(leapTickCounter, PersistentDataType.INTEGER, 0) +
                1;
            airTicks = ticks;
            if (NEGATE_LEAP_FALL_DAMAGE) p.setFallDistance(0f);

            boolean landed =
                ticks > LANDING_GRACE_TICKS &&
                (p.isOnGround() || p.isInWater() || p.isClimbing());

            if (landed || ticks > MAX_LEAP_TICKS) {
                if (landed && blast) explode(
                    p,
                    p.getLocation(),
                    landingBlastPower(ticks)
                );
                endLeap(pdc);
                blast = false;
            } else {
                pdc.set(leapTickCounter, PersistentDataType.INTEGER, ticks);
            }
        }

        // Landing Blast goes first and is only shown while it's ready.
        String blastStatus = "";
        if (blast) {
            int shown = Math.min(airTicks, LANDING_BLAST_MAX_TICKS);
            blastStatus =
                ChatColor.GOLD +
                "" +
                "Landing Blast: " +
                (shown >= LANDING_BLAST_MAX_TICKS
                    ? ChatColor.RED
                    : ChatColor.WHITE) +
                shown +
                "/" +
                LANDING_BLAST_MAX_TICKS +
                ChatColor.GRAY +
                "  |  ";
        }
        p.sendActionBar(
            blastStatus +
                ChatColor.GREEN +
                "Giant Leap: " +
                ChatColor.WHITE +
                hits +
                "/" +
                HITS_PER_LEAP +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.AQUA +
                "Pearl: " +
                ChatColor.WHITE +
                pearlC +
                "/" +
                PEARL_INTERVAL +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.RED +
                "Killstreak: " +
                ChatColor.WHITE +
                Math.min(killstreak, MAX_KILLSTREAK_TIER) +
                "/" +
                MAX_KILLSTREAK_TIER
        );
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (!ManaKit.isPlayerOrFighterTarget(e.getEntity())) return;
        DamageType type = e.getDamageSource().getDamageType();
        // Our own explosions must not count as hits.
        if (
            type == DamageType.MOB_ATTACK ||
            type == DamageType.EXPLOSION ||
            type == DamageType.PLAYER_EXPLOSION
        ) return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(
            hitCounter,
            PersistentDataType.INTEGER,
            pdc.getOrDefault(hitCounter, PersistentDataType.INTEGER, 0) + 1
        );
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        // Already holding one: don't give another.
        if (hasTagged(p, EXPLOSIVE_JUMP)) return;
        p.getInventory().addItem(explosiveJumpItem.clone());
        playItemGainFeedback(p);
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (
            e.getAction() != Action.RIGHT_CLICK_AIR &&
            e.getAction() != Action.RIGHT_CLICK_BLOCK
        ) return;

        EquipmentSlot hand = e.getHand();
        if (hand == null) return;

        String itemType = getItemType(p.getInventory().getItem(hand));
        if (itemType == null) return;

        e.setCancelled(true);
        p.getInventory().setItem(hand, null); // single-use, never stacked

        launch(p, EXPLOSIVE_JUMP.equals(itemType));
    }

    private void launch(Player p, boolean explosive) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();

        Vector dir = p.getLocation().getDirection().normalize();
        if (dir.getY() < LEAP_MIN_UP) {
            dir.setY(LEAP_MIN_UP);
            dir.normalize();
        }
        Vector velocity = dir.multiply(LEAP_SPEED);

        pdc.set(leaping, PersistentDataType.BOOLEAN, true);
        pdc.set(leapTickCounter, PersistentDataType.INTEGER, 0);

        Location loc = p.getLocation();
        p.getWorld().spawnParticle(Particle.CLOUD, loc, 25, 0.4, 0.1, 0.4, 0.1);
        p.getWorld().playSound(loc, Sound.ENTITY_WIND_CHARGE_THROW, 1f, 0.6f);
        playAbilityFeedback(p);

        if (!explosive) {
            p.setVelocity(velocity);
            return;
        }

        pdc.set(landingBlast, PersistentDataType.BOOLEAN, true);
        explode(p, loc, takeoffBlastPower(p));
        // Applied after the explosion so its knockback can't change the range.
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) return;
                p.setVelocity(velocity);
            }
        }.runTaskLater(SnapshotPvpPlugin.instance, 2L);
    }

    /** Same mechanism as Gambler: fuse-0 TNT owned by the player. */
    private void explode(Player p, Location loc, float power) {
        TNTPrimed tnt = (TNTPrimed) loc
            .getWorld()
            .spawnEntity(loc, EntityType.TNT);
        tnt.setFuseTicks(0);
        tnt.setYield(power);
        tnt.setIsIncendiary(false);
        PersistentDataContainer pdc = tnt.getPersistentDataContainer();
        pdc.set(
            CustomEggListener.CUSTOM_DAMAGE_MULTIPLIER,
            PersistentDataType.FLOAT,
            1f
        );
        CustomEggListener.injectOwner(tnt, p);
    }

    /** 1..4, scaling with how far above the ground the player is. */
    private float takeoffBlastPower(Player p) {
        Location loc = p.getLocation();
        RayTraceResult hit = p
            .getWorld()
            .rayTraceBlocks(
                loc,
                new Vector(0, -1, 0),
                TAKEOFF_BLAST_MAX_HEIGHT,
                FluidCollisionMode.NEVER,
                true
            );
        double height = hit == null
            ? TAKEOFF_BLAST_MAX_HEIGHT
            : loc.toVector().distance(hit.getHitPosition());
        double t = Math.min(1.0, height / TAKEOFF_BLAST_MAX_HEIGHT);
        return (float) (TAKEOFF_BLAST_MIN +
            t * (TAKEOFF_BLAST_MAX - TAKEOFF_BLAST_MIN));
    }

    /** 3..8, scaling with ticks spent in the air. */
    private float landingBlastPower(int airTicks) {
        double t = Math.min(1.0, airTicks / (double) LANDING_BLAST_MAX_TICKS);
        return (float) (LANDING_BLAST_MIN +
            t * (LANDING_BLAST_MAX - LANDING_BLAST_MIN));
    }

    private void endLeap(PersistentDataContainer pdc) {
        pdc.set(leaping, PersistentDataType.BOOLEAN, false);
        pdc.set(landingBlast, PersistentDataType.BOOLEAN, false);
        pdc.set(leapTickCounter, PersistentDataType.INTEGER, 0);
    }

    private String getItemType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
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

    /** Removes only our tagged items, so same-material shulker items survive. */
    private void removeTagged(Player p, String itemType) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (itemType.equals(getItemType(inv.getItem(i)))) {
                inv.setItem(i, null);
            }
        }
    }
}