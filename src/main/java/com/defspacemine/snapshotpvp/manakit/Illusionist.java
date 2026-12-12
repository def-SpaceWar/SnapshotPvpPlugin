package com.defspacemine.snapshotpvp.manakit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.BlindnessVisibilityListener;
import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * Illusionist [Utility Debuff]
 *
 * - Mirror Image: dash in a random direction, leaving 4-5 mannequin decoys that
 *   copy your skin, name, armor and held items. Decoys pop after 5 seconds or
 *   when an enemy hits them, leaving a lingering blindness cloud.
 * - Blindness arrow: every 10 hits charges one (max 1) tipped arrow.
 * - Vanish: every 7 hits charges a 5 second true invisibility (hidden from
 *   enemies, invisible + glowing for teammates, Speed III). Ends on attacking,
 *   dying, leaving combat or quitting.
 * - 3 arrows every 400 ticks, exactly like Squire.
 */
public class Illusionist extends ManaKit implements Listener {

    @Override
    public org.bukkit.inventory.ItemStack getIcon() {
        return getIconFromShulker(-189, 16, -185);
    }

    // ---- tuning -----------------------------------------------------------
    private static final int ARROW_RESTOCK = 400; // 3 arrows every 20 seconds
    private static final int BLIND_ARROW_HITS = 10; // hits per blindness arrow
    // Tipped arrows apply 1/8 of the listed duration: 1600 -> 200 ticks (10s)
    private static final int BLIND_ARROW_LISTED_TICKS = 1600;
    private static final int VANISH_HITS = 7; // hits per vanish charge
    private static final int VANISH_TICKS = 100; // 5 seconds
    private static final int MIRROR_COOLDOWN = 400; // 20 seconds

    private static final int DECOY_MIN = 4;
    private static final int DECOY_MAX = 5;
    private static final int DECOY_LIFETIME = 100; // 5 seconds
    private static final int SLIDE_TICKS = 5; // decoys spread out over this
    private static final double RING_RADIUS = 3.0;
    private static final double DASH_SPEED = 0.75; // blocks per tick

    private static final double CLOUD_RADIUS = 3.0;
    private static final int CLOUD_TICKS = 80;
    private static final int CLOUD_BLIND_TICKS = 40;

    // ---- per-player state (PDC) -------------------------------------------
    final NamespacedKey arrowRestockCounter = ManaKitListener.MANA_KIT_DATA0;
    final NamespacedKey blindHitCounter = ManaKitListener.MANA_KIT_DATA1;
    final NamespacedKey vanishHitCounter = ManaKitListener.MANA_KIT_DATA2;
    final NamespacedKey mirrorCooldownCounter = ManaKitListener.MANA_KIT_DATA3;
    // Bukkit.getCurrentTick() the vanish ends at, 0 when not vanished
    final NamespacedKey vanishUntilKey = ManaKitListener.MANA_KIT_DATA4;

    // ---- item / entity tags -----------------------------------------------
    private static final NamespacedKey ITEM_ID = ManaKitListener.MANA_KIT_DATASTR0;
    private static final NamespacedKey DECOY_OWNER = ManaKitListener.MANA_KIT_DATASTR1;
    private static final NamespacedKey LOCATOR_MODIFIER = new NamespacedKey(
        "defspacemine",
        "illusionist_locator"
    );
    private static final String ID_MIRROR = "mirror";
    private static final String ID_VANISH = "vanish";
    private static final String ID_BLIND_ARROW = "blind_arrow";

    private static final EquipmentSlot[] COPIED_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET,
        EquipmentSlot.HAND,
        EquipmentSlot.OFF_HAND,
    };

    private final Random random = new Random();
    // owner uuid -> their live decoys
    private final Map<UUID, List<Mannequin>> activeDecoys = new HashMap<>();

    private final ItemStack arrows;
    private final ItemStack blindArrow;
    private final ItemStack mirrorItem;
    private final ItemStack vanishItem;

    public Illusionist() {
        super("illusionist", "Illusionist", "[Utility Debuff]", 0);

        arrows = new ItemStack(Material.ARROW, 3);
        arrows.addUnsafeEnchantment(Enchantment.VANISHING_CURSE, 1);

        blindArrow = new ItemStack(Material.TIPPED_ARROW, 1);
        PotionMeta arrowMeta = (PotionMeta) blindArrow.getItemMeta();
        arrowMeta.displayName(
            Component.text("Blindness Arrow", NamedTextColor.DARK_GRAY, TextDecoration.BOLD).decoration(
                TextDecoration.ITALIC,
                false
            )
        );
        arrowMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        arrowMeta.setColor(Color.fromRGB(0x2B2B3A));
        arrowMeta.addCustomEffect(
            new PotionEffect(
                PotionEffectType.BLINDNESS,
                BLIND_ARROW_LISTED_TICKS,
                0,
                false,
                true,
                true
            ),
            true
        );
        arrowMeta.getPersistentDataContainer().set(
            ITEM_ID,
            PersistentDataType.STRING,
            ID_BLIND_ARROW
        );
        blindArrow.setItemMeta(arrowMeta);

        mirrorItem = createAbilityItem(
            Material.AMETHYST_SHARD,
            ID_MIRROR,
            "Mirror Image",
            NamedTextColor.LIGHT_PURPLE,
            "Right-click to dash and leave decoys behind."
        );
        vanishItem = createAbilityItem(
            Material.PHANTOM_MEMBRANE,
            ID_VANISH,
            "Vanish",
            NamedTextColor.DARK_PURPLE,
            "Right-click to turn invisible to enemies."
        );

        JavaPlugin plugin = JavaPlugin.getPlugin(SnapshotPvpPlugin.class);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private ItemStack createAbilityItem(
        Material material,
        String id,
        String name,
        TextColor color,
        String lore
    ) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(
            Component.text(name, color, TextDecoration.BOLD).decoration(
                TextDecoration.ITALIC,
                false
            )
        );
        meta.lore(
            List.of(
                Component.text(lore, NamedTextColor.GRAY).decoration(
                    TextDecoration.ITALIC,
                    false
                )
            )
        );
        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        meta.getPersistentDataContainer().set(
            ITEM_ID,
            PersistentDataType.STRING,
            id
        );
        item.setItemMeta(meta);
        return item;
    }

    private static boolean isAbilityItem(ItemStack item, String id) {
        if (item == null || !item.hasItemMeta()) return false;
        return id.equals(
            item
                .getItemMeta()
                .getPersistentDataContainer()
                .get(ITEM_ID, PersistentDataType.STRING)
        );
    }

    private static int countAbilityItem(Player p, String id) {
        return SnapshotPvpPlugin.countInv(p, item -> isAbilityItem(item, id));
    }

    // ---- kit lifecycle ------------------------------------------------------

    @Override
    public void giveKit(Player p) {
        resetKit(p);

        ManaKitListener.giveItemsFromShulker(
            p,
            "goopshotpeshvp",
            -189,
            16,
            -185
        );
    }

    @Override
    public void resetKit(Player p) {
        if (isVanishActive(p)) endVanish(p);
        removeDecoys(p);

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, 0);
        pdc.set(blindHitCounter, PersistentDataType.INTEGER, 0);
        pdc.set(vanishHitCounter, PersistentDataType.INTEGER, 0);
        pdc.set(mirrorCooldownCounter, PersistentDataType.INTEGER, 0);
        pdc.set(vanishUntilKey, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onEnterCombat(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, ARROW_RESTOCK);
        pdc.set(blindHitCounter, PersistentDataType.INTEGER, 0);
        pdc.set(vanishHitCounter, PersistentDataType.INTEGER, 0);
        pdc.set(
            mirrorCooldownCounter,
            PersistentDataType.INTEGER,
            MIRROR_COOLDOWN
        );
        pdc.set(vanishUntilKey, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onLeaveCombat(Player p) {
        removeDecoys(p);
        if (isVanishActive(p)) endVanish(p);
        SnapshotPvpPlugin.clearInv(p, Material.ARROW);
        SnapshotPvpPlugin.clearInv(p, blindArrow);
        SnapshotPvpPlugin.clearInv(p, mirrorItem);
        SnapshotPvpPlugin.clearInv(p, vanishItem);
        resetKit(p);
    }

    @Override
    public void onDeath(Player p, PlayerDeathEvent e) {
        removeDecoys(p);
        if (isVanishActive(p)) endVanish(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        ManaKitListener listener = ManaKitListener.instance;
        if (listener == null || listener.getPlayerKit(p) != this) return;
        removeDecoys(p);
        if (isVanishActive(p)) endVanish(p);
    }

    // ---- tick -----------------------------------------------------------------

    @Override
    public void onCombatTick(Player p) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int now = Bukkit.getCurrentTick();

        int arrowC = pdc.getOrDefault(
            arrowRestockCounter,
            PersistentDataType.INTEGER,
            0
        );
        int blindC = pdc.getOrDefault(
            blindHitCounter,
            PersistentDataType.INTEGER,
            0
        );
        int vanishC = pdc.getOrDefault(
            vanishHitCounter,
            PersistentDataType.INTEGER,
            0
        );
        int mirrorC = pdc.getOrDefault(
            mirrorCooldownCounter,
            PersistentDataType.INTEGER,
            0
        );
        int vanishUntil = pdc.getOrDefault(
            vanishUntilKey,
            PersistentDataType.INTEGER,
            0
        );

        // Vanish upkeep: time limit, or stale state (e.g. relog, helper cleared)
        if (
            vanishUntil != 0 &&
            (now >= vanishUntil || !BlindnessVisibilityListener.isVanished(p))
        ) {
            endVanish(p);
            vanishUntil = 0;
        }

        boolean hasMirror = countAbilityItem(p, ID_MIRROR) > 0;
        boolean hasVanish = countAbilityItem(p, ID_VANISH) > 0;
        boolean hasBlind = countAbilityItem(p, ID_BLIND_ARROW) > 0;

        // Action bar
        String mirrorStatus = hasMirror
            ? ChatColor.GREEN + "READY"
            : ChatColor.WHITE + "" + mirrorC + "/" + MIRROR_COOLDOWN;
        String blindStatus = hasBlind
            ? ChatColor.GREEN + "READY"
            : ChatColor.WHITE + "" + blindC + "/" + BLIND_ARROW_HITS;
        String vanishStatus = hasVanish
            ? ChatColor.GREEN + "READY"
            : ChatColor.WHITE + "" + vanishC + "/" + VANISH_HITS;

        String bar =
            ChatColor.LIGHT_PURPLE +
            "Mirror: " +
            mirrorStatus +
            ChatColor.GRAY +
            "  |  " +
            ChatColor.DARK_GRAY +
            "Blind Arrow: " +
            blindStatus +
            ChatColor.GRAY +
            "  |  " +
            ChatColor.DARK_PURPLE +
            "Vanish: " +
            vanishStatus +
            ChatColor.GRAY +
            "  |  " +
            ChatColor.AQUA +
            "Arrows: " +
            ChatColor.WHITE +
            arrowC +
            "/" +
            ARROW_RESTOCK +
            ChatColor.GRAY +
            "  |  " +
            ChatColor.RED +
            "Killstreak: " +
            ChatColor.WHITE +
            killstreak +
            "/3";
        if (vanishUntil != 0) {
            bar =
                ChatColor.BLUE +
                "Vanished: " +
                ChatColor.WHITE +
                (vanishUntil - now) +
                ChatColor.GRAY +
                "  |  " +
                bar;
        }
        p.sendActionBar(bar);

        // Killstreak passives
        if (killstreak == 1) p.addPotionEffect(
            new PotionEffect(PotionEffectType.HASTE, 100, 0)
        );
        else if (killstreak >= 2) p.addPotionEffect(
            new PotionEffect(PotionEffectType.HASTE, 100, 1)
        );
        if (killstreak >= 3) p.addPotionEffect(
            new PotionEffect(PotionEffectType.RESISTANCE, 100, 0)
        );

        PlayerInventory inv = p.getInventory();
        boolean gainedItem = false;

        // Plain arrows: 3 every 400 ticks, same loop as Squire
        pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, arrowC + 1);
        if (arrowC >= ARROW_RESTOCK) {
            SnapshotPvpPlugin.clearInv(p, Material.ARROW);
            inv.addItem(arrows.clone());
            gainedItem = true;
            pdc.set(arrowRestockCounter, PersistentDataType.INTEGER, 0);
        }

        // Blindness arrow: never more than one
        if (blindC >= BLIND_ARROW_HITS && !hasBlind) {
            inv.addItem(blindArrow.clone());
            gainedItem = true;
            blindC -= BLIND_ARROW_HITS;
            pdc.set(blindHitCounter, PersistentDataType.INTEGER, blindC);
        }

        // Vanish charge: never more than one
        if (vanishC >= VANISH_HITS && !hasVanish) {
            inv.addItem(vanishItem.clone());
            gainedItem = true;
            vanishC -= VANISH_HITS;
            pdc.set(vanishHitCounter, PersistentDataType.INTEGER, vanishC);
        }

        // Mirror Image: cooldown only runs while the item is not in the inventory
        if (!hasMirror) {
            if (mirrorC < MIRROR_COOLDOWN) {
                mirrorC++;
                pdc.set(
                    mirrorCooldownCounter,
                    PersistentDataType.INTEGER,
                    mirrorC
                );
            }
            if (mirrorC >= MIRROR_COOLDOWN) {
                inv.addItem(mirrorItem.clone());
                gainedItem = true;
            }
        }

        if (gainedItem) playItemGainFeedback(p);

        if (now % 4 == 0) ensureBlindArrowFirst(p);
    }

    /**
     * Vanilla bows consume the first arrow stack in inventory order, so keep
     * the blindness arrow ahead of plain arrows or it would never be fired.
     */
    private void ensureBlindArrowFirst(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        int blindSlot = -1;
        int plainSlot = -1;
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null) continue;
            if (isAbilityItem(item, ID_BLIND_ARROW)) {
                if (blindSlot == -1) blindSlot = i;
            } else if (item.getType() == Material.ARROW) {
                if (plainSlot == -1) plainSlot = i;
            }
        }
        if (blindSlot != -1 && plainSlot != -1 && plainSlot < blindSlot) {
            ItemStack blind = contents[blindSlot];
            ItemStack plain = contents[plainSlot];
            inv.setItem(blindSlot, plain);
            inv.setItem(plainSlot, blind);
        }
    }

    // ---- combat hooks -----------------------------------------------------------

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        // Attacking breaks vanish
        if (isVanishActive(p)) endVanish(p);

        if (!ManaKit.isPlayerOrFighterTarget(e.getEntity())) return;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int blindC = pdc.getOrDefault(
            blindHitCounter,
            PersistentDataType.INTEGER,
            0
        );
        int vanishC = pdc.getOrDefault(
            vanishHitCounter,
            PersistentDataType.INTEGER,
            0
        );
        // Capped so progress isn't lost while a charge is already held
        pdc.set(
            blindHitCounter,
            PersistentDataType.INTEGER,
            Math.min(BLIND_ARROW_HITS, blindC + 1)
        );
        pdc.set(
            vanishHitCounter,
            PersistentDataType.INTEGER,
            Math.min(VANISH_HITS, vanishC + 1)
        );
    }

    @Override
    public void onInteract(Player p, PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (
            e.getAction() != Action.RIGHT_CLICK_AIR &&
            e.getAction() != Action.RIGHT_CLICK_BLOCK
        ) return;

        ItemStack item = e.getItem();
        if (item == null) return;

        if (isAbilityItem(item, ID_MIRROR)) {
            e.setCancelled(true);
            item.setAmount(item.getAmount() - 1);
            p
                .getPersistentDataContainer()
                .set(mirrorCooldownCounter, PersistentDataType.INTEGER, 0);
            castMirrorImage(p);
        } else if (isAbilityItem(item, ID_VANISH)) {
            e.setCancelled(true);
            if (startVanish(p)) item.setAmount(item.getAmount() - 1);
        }
    }

    // ---- vanish -----------------------------------------------------------------

    private boolean isVanishActive(Player p) {
        return (
            p
                .getPersistentDataContainer()
                .getOrDefault(vanishUntilKey, PersistentDataType.INTEGER, 0) !=
            0
        );
    }

    private boolean startVanish(Player p) {
        if (isVanishActive(p)) return false;
        BlindnessVisibilityListener visibility =
            BlindnessVisibilityListener.instance;
        if (visibility == null) return false;

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(
            vanishUntilKey,
            PersistentDataType.INTEGER,
            Bukkit.getCurrentTick() + VANISH_TICKS
        );

        playAbilityFeedback(p);

        // Teammates still see you: invisible body, glowing outline
        visibility.setGlowing(p, VANISH_TICKS);
        p.addPotionEffect(
            new PotionEffect(
                PotionEffectType.INVISIBILITY,
                VANISH_TICKS,
                0,
                false,
                false,
                false
            )
        );
        p.addPotionEffect(
            new PotionEffect(PotionEffectType.SPEED, VANISH_TICKS, 2, false, false, true)
        );
        // Enemies cannot see you at all
        visibility.setVanished(p, true);
        refreshLocator(p);
        return true;
    }

    private void endVanish(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(vanishUntilKey, PersistentDataType.INTEGER, 0);

        BlindnessVisibilityListener visibility =
            BlindnessVisibilityListener.instance;
        if (visibility != null) {
            visibility.setVanished(p, false);
            visibility.setGlowing(p, 0);
        }

        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        p.removePotionEffect(PotionEffectType.SPEED);
        refreshLocator(p);
    }

    // ---- mirror image -------------------------------------------------------

    private void castMirrorImage(Player p) {
        removeDecoys(p);

        World world = p.getWorld();
        Location origin = p.getLocation();
        int decoyCount = DECOY_MIN + random.nextInt(DECOY_MAX - DECOY_MIN + 1);
        int bodies = decoyCount + 1; // decoys plus the real player
        int playerSlot = random.nextInt(bodies);
        double startAngle = random.nextDouble() * Math.PI * 2;
        double step = (Math.PI * 2) / bodies;

        List<Mannequin> decoys = new ArrayList<>();
        Map<UUID, Location> targets = new LinkedHashMap<>();
        Location dashTarget = origin;

        for (int slot = 0; slot < bodies; slot++) {
            Location target = resolveSlot(origin, startAngle + step * slot);
            if (slot == playerSlot) {
                dashTarget = target;
                continue;
            }
            Mannequin decoy = spawnDecoy(p, origin);
            decoys.add(decoy);
            targets.put(decoy.getUniqueId(), target);
        }

        activeDecoys.put(p.getUniqueId(), decoys);
        refreshLocator(p);
        playAbilityFeedback(p);
        world.playSound(origin, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.0f);

        new MirrorTask(p, decoys, targets, origin, dashTarget).runTaskTimer(
            SnapshotPvpPlugin.instance,
            0L,
            1L
        );
    }

    private Mannequin spawnDecoy(Player owner, Location at) {
        Mannequin decoy = at
            .getWorld()
            .spawn(at, Mannequin.class, m -> {
                m.setProfile(
                    ResolvableProfile.resolvableProfile(owner.getPlayerProfile())
                );
                m.customName(Component.text(owner.getName()));
                m.setCustomNameVisible(true);
                m.setDescription(null); // hide the default "NPC" line
                m.setImmovable(true);
                m.setInvulnerable(false); // hits must register to pop it
                m.setCollidable(false);
                m.setSilent(true);
                m.setPersistent(false);
                m
                    .getPersistentDataContainer()
                    .set(
                        DECOY_OWNER,
                        PersistentDataType.STRING,
                        owner.getUniqueId().toString()
                    );
            });
        SnapshotPvpPlugin.addToTeam(owner, decoy);
        syncGear(owner, decoy);
        return decoy;
    }

    /** Copies armor and both hands from the owner onto the decoy. */
    private void syncGear(Player owner, Mannequin decoy) {
        EntityEquipment from = owner.getEquipment();
        EntityEquipment to = decoy.getEquipment();
        for (EquipmentSlot slot : COPIED_SLOTS) {
            ItemStack want = from.getItem(slot);
            ItemStack have = to.getItem(slot);
            if (!want.isSimilar(have)) to.setItem(slot, want.clone());
        }
    }

    /**
     * A standing spot {@code angle} radians around the origin. Backs off to
     * smaller radii when walls or missing floor are in the way.
     */
    private Location resolveSlot(Location origin, double angle) {
        World world = origin.getWorld();
        Vector dir = new Vector(Math.cos(angle), 0, Math.sin(angle));
        for (double r = RING_RADIUS; r >= 1.0; r -= 1.0) {
            if (
                blockedAt(world, origin, dir, r, 0.5) ||
                blockedAt(world, origin, dir, r, 1.5)
            ) continue;
            Location spot = findStandable(
                origin.clone().add(dir.clone().multiply(r))
            );
            if (spot != null) return spot;
        }
        return origin.clone();
    }

    private boolean blockedAt(
        World world,
        Location origin,
        Vector dir,
        double distance,
        double height
    ) {
        RayTraceResult hit = world.rayTraceBlocks(
            origin.clone().add(0, height, 0),
            dir,
            distance + 0.5,
            FluidCollisionMode.NEVER,
            true
        );
        return hit != null;
    }

    private Location findStandable(Location base) {
        World world = base.getWorld();
        int x = base.getBlockX();
        int z = base.getBlockZ();
        for (int y = base.getBlockY() + 1; y >= base.getBlockY() - 3; y--) {
            Block feet = world.getBlockAt(x, y, z);
            Block head = world.getBlockAt(x, y + 1, z);
            Block below = world.getBlockAt(x, y - 1, z);
            if (
                feet.isPassable() &&
                !feet.isLiquid() &&
                head.isPassable() &&
                !head.isLiquid() &&
                !below.isPassable()
            ) {
                return new Location(
                    world,
                    base.getX(),
                    below.getBoundingBox().getMaxY(),
                    base.getZ(),
                    base.getYaw(),
                    base.getPitch()
                );
            }
        }
        return null;
    }

    private final class MirrorTask extends BukkitRunnable {

        private final Player owner;
        private final List<Mannequin> decoys;
        private final Map<UUID, Location> targets;
        private final Location origin;
        private final Vector dashDirection;
        private final int dashTicks;
        private int ticks = 0;

        MirrorTask(
            Player owner,
            List<Mannequin> decoys,
            Map<UUID, Location> targets,
            Location origin,
            Location dashTarget
        ) {
            this.owner = owner;
            this.decoys = decoys;
            this.targets = targets;
            this.origin = origin;

            Vector flat = dashTarget.toVector().subtract(origin.toVector());
            flat.setY(0);
            double distance = flat.length();
            if (distance < 0.1) {
                this.dashDirection = null;
                this.dashTicks = 0;
            } else {
                this.dashDirection = flat.normalize();
                this.dashTicks = (int) Math.ceil(distance / DASH_SPEED);
            }
        }

        @Override
        public void run() {
            // Popped, replaced, or cleaned up elsewhere
            if (activeDecoys.get(owner.getUniqueId()) != decoys) {
                cancel();
                return;
            }
            if (
                !owner.isOnline() ||
                owner.isDead() ||
                !owner.getScoreboardTags().contains("combat")
            ) {
                removeDecoys(owner);
                cancel();
                return;
            }

            ticks++;

            if (dashDirection != null && ticks <= dashTicks) {
                Vector velocity = dashDirection.clone().multiply(DASH_SPEED);
                velocity.setY(Math.max(owner.getVelocity().getY(), 0.1));
                owner.setVelocity(velocity);
            }

            for (Mannequin decoy : new ArrayList<>(decoys)) {
                if (!decoy.isValid()) {
                    decoys.remove(decoy);
                    continue;
                }
                if (ticks <= SLIDE_TICKS) {
                    Location target = targets.get(decoy.getUniqueId());
                    if (target != null) {
                        double t = ticks / (double) SLIDE_TICKS;
                        double eased = 1 - (1 - t) * (1 - t);
                        decoy.teleport(
                            new Location(
                                origin.getWorld(),
                                origin.getX() + (target.getX() - origin.getX()) * eased,
                                origin.getY() + (target.getY() - origin.getY()) * eased,
                                origin.getZ() + (target.getZ() - origin.getZ()) * eased,
                                origin.getYaw(),
                                origin.getPitch()
                            )
                        );
                    }
                }
                syncGear(owner, decoy);
            }

            if (decoys.isEmpty()) {
                activeDecoys.remove(owner.getUniqueId());
                refreshLocator(owner);
                cancel();
                return;
            }

            if (ticks >= DECOY_LIFETIME) {
                for (Mannequin decoy : new ArrayList<>(decoys)) popDecoy(decoy);
                cancel();
            }
        }
    }

    // ---- decoy hits / removal -------------------------------------------------

    private UUID getDecoyOwner(Entity entity) {
        String raw = entity
            .getPersistentDataContainer()
            .get(DECOY_OWNER, PersistentDataType.STRING);
        if (raw == null) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Decoys never take real damage. A hit from an enemy pops them; teammates
     * and the owner can't. Cancelled at LOW so ManaKitListener skips the hit
     * entirely, meaning hitting a decoy never charges the attacker's kit.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onDecoyDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Mannequin decoy)) return;
        UUID ownerId = getDecoyOwner(decoy);
        if (ownerId == null) return;

        e.setCancelled(true);
        if (!(e instanceof EntityDamageByEntityEvent byEntity)) return;

        Entity attacker = byEntity.getDamageSource().getCausingEntity();
        if (attacker == null) attacker = byEntity.getDamager();
        Player owner = Bukkit.getPlayer(ownerId);
        if (
            owner != null && SnapshotPvpPlugin.isSameTeam(attacker, owner)
        ) return;

        popDecoy(decoy);
    }

    /** Removes the decoy and leaves a blindness cloud where it stood. */
    private void popDecoy(Mannequin decoy) {
        UUID ownerId = getDecoyOwner(decoy);
        Location where = decoy.getLocation();
        decoy.remove();

        Player owner = ownerId == null ? null : Bukkit.getPlayer(ownerId);
        if (ownerId != null) {
            List<Mannequin> list = activeDecoys.get(ownerId);
            if (list != null) {
                list.remove(decoy);
                if (list.isEmpty()) {
                    activeDecoys.remove(ownerId);
                    if (owner != null) refreshLocator(owner);
                }
            }
        }
        if (owner != null) spawnBlindnessCloud(owner, where);
    }

    /** Silently removes all of a player's decoys (no cloud). */
    private void removeDecoys(Player p) {
        List<Mannequin> list = activeDecoys.remove(p.getUniqueId());
        if (list != null) for (Mannequin decoy : list) decoy.remove();
        refreshLocator(p);
    }

    private void spawnBlindnessCloud(Player owner, Location center) {
        World world = center.getWorld();
        world.spawnParticle(
            Particle.LARGE_SMOKE,
            center.clone().add(0, 1, 0),
            30,
            0.4,
            0.6,
            0.4,
            0.02
        );
        world.playSound(center, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1.0f, 1.2f);

        Particle.DustOptions dust = new Particle.DustOptions(
            Color.fromRGB(0x2B2B3A),
            1.8f
        );
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks >= CLOUD_TICKS) {
                    cancel();
                    return;
                }
                if (ticks % 5 == 0) {
                    world.spawnParticle(
                        Particle.DUST,
                        center.clone().add(0, 0.3, 0),
                        14,
                        CLOUD_RADIUS / 2,
                        0.3,
                        CLOUD_RADIUS / 2,
                        0,
                        dust
                    );
                    for (Player target : world.getNearbyPlayers(
                        center,
                        CLOUD_RADIUS
                    )) {
                        if (SnapshotPvpPlugin.isSameTeam(target, owner)) continue;
                        if (target.getGameMode() == GameMode.SPECTATOR) continue;
                        target.addPotionEffect(
                            new PotionEffect(
                                PotionEffectType.BLINDNESS,
                                CLOUD_BLIND_TICKS,
                                0,
                                false,
                                true,
                                true
                            )
                        );
                    }
                }
                ticks++;
            }
        }.runTaskTimer(SnapshotPvpPlugin.instance, 0L, 1L);
    }

    // ---- locator bar ------------------------------------------------------------

    /**
     * Zeroes the player's waypoint transmit range while decoys are out or
     * while vanished, so the locator bar can't point at the real player.
     * Uses a transient modifier so it never persists across a relog.
     */
    private void refreshLocator(Player p) {
        AttributeInstance attribute = p.getAttribute(
            Attribute.WAYPOINT_TRANSMIT_RANGE
        );
        if (attribute == null) return;

        boolean hide =
            isVanishActive(p) || activeDecoys.containsKey(p.getUniqueId());
        boolean hidden = attribute.getModifier(LOCATOR_MODIFIER) != null;
        if (hide && !hidden) {
            attribute.addTransientModifier(
                new AttributeModifier(
                    LOCATOR_MODIFIER,
                    -1.0,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1
                )
            );
        } else if (!hide && hidden) {
            attribute.removeModifier(LOCATOR_MODIFIER);
        }
    }
}