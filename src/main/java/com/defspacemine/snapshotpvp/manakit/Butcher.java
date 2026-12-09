package com.defspacemine.snapshotpvp.manakit;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;

public class Butcher extends ManaKit {

    private static final String SHULKER_WORLD = "goopshotpeshvp";
    private static final int SHULKER_X = -187;
    private static final int SHULKER_Y = 13;
    private static final int SHULKER_Z = -185;
    private static final int UNDERPOWERED_DURATION_TICKS = 400;
    private static final int ABSORPTION_DURATION_TICKS = 100;
    private static final int SLICE_AND_DICE_ATTACKS = 10;
    private static final NamespacedKey underpoweredTimer =
        ManaKitListener.MANA_KIT_DATA0;
    private static final NamespacedKey sliceAndDiceCounter =
        ManaKitListener.MANA_KIT_DATA1;
    private static final NamespacedKey underpoweredItemTag = new NamespacedKey(
        "defspacemine",
        "butcher_underpowered"
    );
    private static final Particle.DustOptions STREAK_BONUS_PARTICLES =
        new Particle.DustOptions(Color.fromRGB(0xFF9D22), 1.2f);

    private final ItemStack underpoweredItem;
    private final ItemStack sliceAndDicePotion;

    public Butcher() {
        super("butcher", "Butcher", "[Melee Executioner]", 2);

        underpoweredItem = new ItemStack(Material.PUFFERFISH);
        ItemMeta underpoweredMeta = underpoweredItem.getItemMeta();
        underpoweredMeta.setDisplayName(ChatColor.GOLD + "Underpowered");
        underpoweredMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        underpoweredMeta
            .getPersistentDataContainer()
            .set(underpoweredItemTag, PersistentDataType.BYTE, (byte) 1);
        underpoweredItem.setItemMeta(underpoweredMeta);

        sliceAndDicePotion = new ItemStack(Material.POTION);
        PotionMeta potionMeta = (PotionMeta) sliceAndDicePotion.getItemMeta();
        potionMeta.setDisplayName(ChatColor.GOLD + "Slice and Dice");
        potionMeta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        potionMeta.setColor(Color.fromRGB(0xFF9D22));
        potionMeta.addCustomEffect(
            new PotionEffect(PotionEffectType.HASTE, 100, 4, false, true, true),
            true
        );
        sliceAndDicePotion.setItemMeta(potionMeta);
    }

    @Override
    public ItemStack getIcon() {
        return getIconFromShulker(SHULKER_X, SHULKER_Y, SHULKER_Z);
    }

    @Override
    public void giveKit(Player player) {
        resetKit(player);
        ManaKitListener.giveItemsFromShulker(
            player,
            SHULKER_WORLD,
            SHULKER_X,
            SHULKER_Y,
            SHULKER_Z
        );
    }

    @Override
    public void resetKit(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, id);
        pdc.set(underpoweredTimer, PersistentDataType.INTEGER, 0);
        pdc.set(sliceAndDiceCounter, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onEnterCombat(Player player) {
        resetKit(player);
    }

    @Override
    public void onLeaveCombat(Player player) {
        SnapshotPvpPlugin.clearInv(player, underpoweredItem);
        SnapshotPvpPlugin.clearInv(player, sliceAndDicePotion);
        resetKit(player);
    }

    @Override
    public void onCombatTick(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        int ticksRemaining = pdc.getOrDefault(
            underpoweredTimer,
            PersistentDataType.INTEGER,
            0
        );

        if (ticksRemaining > 0) {
            player.getWorld().spawnParticle(
                Particle.DUST,
                player.getLocation().add(0, 1, 0),
                2,
                0.4,
                0.45,
                0.4,
                0,
                STREAK_BONUS_PARTICLES
            );
            pdc.set(
                underpoweredTimer,
                PersistentDataType.INTEGER,
                ticksRemaining - 1
            );
        }

        int attackCount = pdc.getOrDefault(
            sliceAndDiceCounter,
            PersistentDataType.INTEGER,
            0
        );
        if (attackCount >= SLICE_AND_DICE_ATTACKS) {
            giveAbilityItem(player, sliceAndDicePotion);
            pdc.set(sliceAndDiceCounter, PersistentDataType.INTEGER, 0);
            attackCount = 0;
        }

        int killstreak = SnapshotPvpPlugin.getPlayerScore(
            player,
            "dummyKillstreak"
        );
        String underpoweredStatus = ticksRemaining > 0
            ? "Underpowered: " + ((ticksRemaining + 19) / 20) + "s"
            : "Underpowered: " +
              SnapshotPvpPlugin.countInv(player, this::isUnderpoweredItem);
        player.sendActionBar(
            ChatColor.GOLD +
                underpoweredStatus +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.AQUA +
                "Slice and Dice: " +
                ChatColor.WHITE +
                Math.min(attackCount, SLICE_AND_DICE_ATTACKS) +
                "/" +
                SLICE_AND_DICE_ATTACKS +
                ChatColor.GRAY +
                "  |  " +
                ChatColor.RED +
                "Killstreak: " +
                ChatColor.WHITE +
                killstreak + "/2"
        );

        if (killstreak >= 1)
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1));
        if (killstreak >= 2)
            player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 100, 1));
    }

    @Override
    public void onDamageDealt(Player player, EntityDamageByEntityEvent event) {
        chargeSliceAndDice(player, event);
        applyButcherDamage(player, event);
    }

    @Override
    public void onDamageDealtShadow(
        Player player,
        EntityDamageByEntityEvent event
    ) {
        chargeSliceAndDice(player, event);
        applyButcherDamage(player, event);
    }

    private void chargeSliceAndDice(
        Player player,
        EntityDamageByEntityEvent event
    ) {
        if (!ManaKit.isPlayerOrFighterTarget(event.getEntity())) return;

        PersistentDataContainer pdc = player.getPersistentDataContainer();
        int attackCount = pdc.getOrDefault(
            sliceAndDiceCounter,
            PersistentDataType.INTEGER,
            0
        );
        pdc.set(sliceAndDiceCounter, PersistentDataType.INTEGER, attackCount + 1);
    }

    private void applyButcherDamage(
        Player player,
        EntityDamageByEntityEvent event
    ) {
        if (event.getEntity() instanceof LivingEntity target) {
            double healthFraction = Math.clamp(
                target.getHealth() / target.getMaxHealth(),
                0.0,
                1.0
            );
            double damageMultiplier = 1.0 + healthFraction * healthFraction;

            if (target instanceof Player targetPlayer) {
                int ticksRemaining = player
                    .getPersistentDataContainer()
                    .getOrDefault(
                        underpoweredTimer,
                        PersistentDataType.INTEGER,
                        0
                    );
                int streakDifference =
                    SnapshotPvpPlugin.getPlayerScore(
                        targetPlayer,
                        "dummyKillstreak"
                    ) -
                    SnapshotPvpPlugin.getPlayerScore(
                        player,
                        "dummyKillstreak"
                    );
                if (ticksRemaining > 0 && streakDifference > 0) {
                    damageMultiplier *= 1.0 + 0.5 * streakDifference;
                }
            }

            event.setDamage(event.getDamage() * damageMultiplier);
        }

        int absorptionLevel = (int) (event.getFinalDamage() / 4.0);
        if (absorptionLevel > 0) {
            player.addPotionEffect(
                new PotionEffect(
                    PotionEffectType.ABSORPTION,
                    ABSORPTION_DURATION_TICKS,
                    absorptionLevel - 1
                )
            );
        }
    }

    @Override
    public void onKill(Player player, EntityDeathEvent event) {
        activateStreakBonusEveryTwoKills(player);
    }

    @Override
    public void onKillShadow(Player player, EntityDeathEvent event) {
        onKill(player, event);
    }

    private void activateStreakBonusEveryTwoKills(Player player) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(
            player,
            "dummyKillstreak"
        );
        if (killstreak > 0 && killstreak % 2 == 0) {
            giveAbilityItem(player, underpoweredItem);
        }
    }

    @Override
    public void onInteract(Player player, PlayerInteractEvent event) {
        activateUnderpowered(player, event);
    }

    @Override
    public void onInteractShadow(Player player, PlayerInteractEvent event) {
        activateUnderpowered(player, event);
    }

    private void activateUnderpowered(
        Player player,
        PlayerInteractEvent event
    ) {
        if (
            event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND ||
            (event.getAction() != Action.RIGHT_CLICK_AIR &&
                event.getAction() != Action.RIGHT_CLICK_BLOCK) ||
            !isUnderpoweredItem(event.getItem())
        ) return;

        event.setCancelled(true);
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (
            pdc.getOrDefault(underpoweredTimer, PersistentDataType.INTEGER, 0) >
            0
        ) return;

        ItemStack heldItem = player.getInventory().getItemInMainHand();
        if (heldItem.getAmount() == 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            heldItem.setAmount(heldItem.getAmount() - 1);
        }
        pdc.set(
            underpoweredTimer,
            PersistentDataType.INTEGER,
            UNDERPOWERED_DURATION_TICKS
        );
        playAbilityFeedback(player);
    }

    private void giveAbilityItem(Player player, ItemStack item) {
        var leftovers = player.getInventory().addItem(item.clone());
        leftovers
            .values()
            .forEach(leftover ->
                player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    leftover
                )
            );
        playItemGainFeedback(player);
    }

    private boolean isUnderpoweredItem(ItemStack item) {
        return hasItemTag(item, underpoweredItemTag);
    }

    private boolean hasItemTag(ItemStack item, NamespacedKey tag) {
        return item != null &&
            item.hasItemMeta() &&
            item
                .getItemMeta()
                .getPersistentDataContainer()
                .has(tag, PersistentDataType.BYTE);
    }
}
