package com.defspacemine.snapshotpvp.manakit;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.defspacemine.snapshotpvp.SnapshotPvpPlugin;
import com.defspacemine.snapshotpvp.enchantment.EnchantmentListener;

public class Poacher extends ManaKit {
    @Override
    public org.bukkit.inventory.ItemStack getIcon() {
        return getIconFromShulker(-183, 1, -185);
    }

    final int killShot = 9; // 9 attacks = 1 power toxin!
    final NamespacedKey killShotCounter = ManaKitListener.MANA_KIT_DATA0;

    private ItemStack powerfulToxin;

    public Poacher() {
        super("poacher", "Poacher", "[Ranged Sniper]", 1);

        powerfulToxin = new ItemStack(Material.TIPPED_ARROW, 1);
        powerfulToxin.addUnsafeEnchantment(Enchantment.VANISHING_CURSE, 1);
        PotionMeta meta = (PotionMeta) powerfulToxin.getItemMeta();

        meta.setDisplayName(ChatColor.WHITE + "Powerful Toxin");
        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        meta.setColor(Color.fromRGB(4485121));
        meta.addCustomEffect(new PotionEffect(
                PotionEffectType.SLOWNESS,
                1600,
                5,
                false,
                true,
                true), true);
        meta.addCustomEffect(new PotionEffect(
                PotionEffectType.MINING_FATIGUE,
                2400,
                1,
                false,
                true,
                true), true);
        meta.addCustomEffect(new PotionEffect(
                PotionEffectType.WEAKNESS,
                3200,
                1,
                false,
                true,
                true), true);
        meta.addCustomEffect(new PotionEffect(
                PotionEffectType.POISON,
                2400,
                4,
                false,
                true,
                true), true);
        meta.addCustomEffect(new PotionEffect(
                PotionEffectType.GLOWING,
                4000,
                0,
                false,
                true,
                true), true);
        powerfulToxin.setItemMeta(meta);
    }

    @Override
    public void giveKit(Player p) {
        resetKit(p);

		ManaKitListener.giveItemsFromShulker(p, "goopshotpeshvp", -183, 1, -185);
    }

    @Override
    public void resetKit(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(ManaKitListener.MANA_KIT, PersistentDataType.STRING, this.id);
        pdc.set(killShotCounter, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onCombatTick(Player p) {
        int killstreak = SnapshotPvpPlugin.getPlayerScore(p, "dummyKillstreak");
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        int killShotC = pdc.get(killShotCounter, PersistentDataType.INTEGER);

        p.sendActionBar(ChatColor.DARK_GREEN + "Kill Shot: " +
                ChatColor.WHITE + killShotC + "/" + killShot +
                ChatColor.GRAY + "  |  " +
                ChatColor.RED + "Killstreak: " +
                ChatColor.WHITE + killstreak + "/2");

        if (killstreak == 1)
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 0));
        else if (killstreak >= 2)
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1));

        PlayerInventory inv = p.getInventory();
        if (killShotC >= killShot) {
            SnapshotPvpPlugin.clearInv(p, Material.TIPPED_ARROW);
            inv.addItem(powerfulToxin);
            playItemGainFeedback(p);
            pdc.set(killShotCounter, PersistentDataType.INTEGER, 0);
        }
    }

    @Override
    public void onLeaveCombat(Player p) {
        SnapshotPvpPlugin.clearInv(p, Material.TIPPED_ARROW);
        resetKit(p);
    }

    @Override
    public void onEnterCombat(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(killShotCounter, PersistentDataType.INTEGER, 0);
    }

    @Override
    public void onDamageDealt(Player p, EntityDamageByEntityEvent e) {
        if (ManaKit.isPlayerOrFighterTarget(e.getEntity())) {
            PersistentDataContainer pdc = p.getPersistentDataContainer();
            pdc.set(killShotCounter, PersistentDataType.INTEGER,
                    pdc.get(killShotCounter, PersistentDataType.INTEGER) + 1);
        }
    }

    @Override
    public void onKill(Player p, EntityDeathEvent e) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(killShotCounter, PersistentDataType.INTEGER, killShot);
    }
}
