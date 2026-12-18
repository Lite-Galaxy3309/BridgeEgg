package com.minecwork.bridgeegg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Creates and recognises the plugin's custom items.
 *
 * <p>Both items are ordinary vanilla materials (stick / egg) that carry a
 * namespaced-key tag in their {@link PersistentDataContainer}. That keeps the UI
 * familiar and makes "is this ours?" a cheap, NBT-backed check instead of a
 * fragile display-name comparison.</p>
 */
public final class ItemFactory {

    /** Enchantment level of the crafted rod. */
    public static final int ROD_KNOCKBACK_LEVEL = 5;
    /** Crafting result amount of the bridge egg recipe. */
    public static final int EGG_RESULT_AMOUNT = 4;
    /** Full stacks of cobblestone the bridge egg recipe consumes. */
    public static final int EGG_RECIPE_COBBLESTONE_STACKS = 8;

    private static final int ROD_MODEL_DATA = 10001;
    private static final int EGG_MODEL_DATA = 10002;

    private final NamespacedKey rodKey;
    private final NamespacedKey eggKey;

    public ItemFactory(Plugin plugin) {
        this.rodKey = new NamespacedKey(plugin, "knockback_rod");
        this.eggKey = new NamespacedKey(plugin, "bridge_egg");
    }

    public NamespacedKey rodKey() {
        return rodKey;
    }

    public NamespacedKey eggKey() {
        return eggKey;
    }

    /** A stick enchanted with Knockback V, tagged as our rod. */
    public ItemStack createKnockbackRod() {
        ItemStack item = new ItemStack(Material.STICK);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("击退棒")
                .color(NamedTextColor.LIGHT_PURPLE)
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>(2);
        lore.add(Component.text("击退 V").color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("把敌人远远推开").color(NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        meta.setCustomModelData(ROD_MODEL_DATA);
        meta.getPersistentDataContainer().set(rodKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);

        // addUnsafeEnchantment: Knockback is not a legal enchantment for a stick,
        // so the safe variant would silently drop it.
        item.addUnsafeEnchantment(Enchantment.KNOCKBACK, ROD_KNOCKBACK_LEVEL);
        return item;
    }

    /**
     * A single bridge egg.
     *
     * @param amount stack size, clamped by the caller; use {@link #EGG_RESULT_AMOUNT} for the recipe result
     */
    public ItemStack createBridgeEgg(int amount) {
        ItemStack item = new ItemStack(Material.EGG, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("搭桥蛋")
                .color(NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>(4);
        lore.add(Component.text("扔出瞬间，身前 64 格长桥").color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("准星向上 → 向上搭桥").color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("准星向下 → 向下搭桥").color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("平视 → 直线平路（支持斜角）").color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        meta.setCustomModelData(EGG_MODEL_DATA);
        meta.getPersistentDataContainer().set(eggKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);

        return item;
    }

    /** Whether the stack is one of our bridge eggs. */
    public boolean isBridgeEgg(ItemStack item) {
        return isTagged(item, Material.EGG, eggKey);
    }

    /** Whether the stack is one of our knockback rods. */
    public boolean isKnockbackRod(ItemStack item) {
        return isTagged(item, Material.STICK, rodKey);
    }

    private boolean isTagged(ItemStack item, Material material, NamespacedKey key) {
        if (item == null || item.getType() != material || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        return pdc.has(key, PersistentDataType.BYTE);
    }
}
