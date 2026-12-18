package com.minecwork.bridgeegg;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.Plugin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registers the two recipes and keeps the bridge egg one strict.
 *
 * <p>Knockback rod: a stick in the middle and eight diamonds around it. Nothing
 * extra to validate - plain materials, so the vanilla recipe is the whole rule.</p>
 *
 * <p>Bridge egg: an egg in the middle and a <em>full stack</em> (64) of cobblestone
 * in each of the eight outer slots. Vanilla shaped recipes only match one item per
 * slot, so that requirement cannot be expressed in the recipe itself and is
 * enforced with two listeners: {@link PrepareItemCraftEvent} blanks the preview
 * (which also defeats the recipe-book quick-craft), while {@link CraftItemEvent}
 * is the final gate that refuses an invalid craft even if some other path produced
 * a result.</p>
 *
 * <p>Because vanilla crafting consumes exactly one item per slot, the eight
 * cobblestone stacks are additionally consumed in full after a successful craft.
 * Otherwise the first craft would leave 63 cobblestone behind and the player could
 * never craft a second batch without topping every slot back up to 64.</p>
 */
public final class RecipeConfig implements Listener {

    /** Cobblestone required in each of the eight outer slots. */
    public static final int COBBLESTONE_PER_SLOT = 64;

    private static final char DIAMOND = 'D';
    private static final char STICK = 'S';
    private static final char COBBLESTONE = 'C';
    private static final char EGG = 'E';

    private final Plugin plugin;
    private final ItemFactory items;

    private NamespacedKey rodKey;
    private NamespacedKey eggKey;

    /**
     * Players already told that their grid cannot craft. Cleared as soon as the
     * player withdraws from the table, so a new attempt gives fresh feedback and
     * a player shuffling items around is not spammed.
     */
    private final Set<UUID> warnedAboutGrid = ConcurrentHashMap.newKeySet();

    public RecipeConfig(Plugin plugin, ItemFactory items) {
        this.plugin = plugin;
        this.items = items;
    }

    /** Adds both recipes to the server. */
    public void registerRecipes() {
        // Drop leftovers from a previous load so /reload cannot fail with a
        // duplicate recipe or leave a half-registered one behind.
        for (NamespacedKey key : new NamespacedKey[] {rodKey, eggKey}) {
            if (key != null) {
                plugin.getServer().removeRecipe(key);
            }
        }

        rodKey = new NamespacedKey(plugin, "knockback_rod");
        eggKey = new NamespacedKey(plugin, "bridge_egg");

        plugin.getServer().addRecipe(createRodRecipe());
        plugin.getServer().addRecipe(createEggRecipe());
    }

    /**
     * Stick in the middle, one diamond in each of the eight surrounding slots,
     * yielding one Knockback V rod.
     *
     * <p>Plain materials on purpose: an ingredient that depends on NBT (such as a
     * Knockback II enchanted book) cannot be expressed in a shaped recipe, and the
     * extra validation it needs is far more fragile than it is worth.</p>
     */
    private ShapedRecipe createRodRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(rodKey, items.createKnockbackRod());
        recipe.shape("DDD", "DSD", "DDD");
        recipe.setIngredient(DIAMOND, Material.DIAMOND);
        recipe.setIngredient(STICK, Material.STICK);
        return recipe;
    }

    /**
     * Egg in the middle, a full stack of cobblestone in each of the eight
     * surrounding slots, yielding four bridge eggs.
     */
    private ShapedRecipe createEggRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(eggKey, items.createBridgeEgg(ItemFactory.EGG_RESULT_AMOUNT));
        recipe.shape("CCC", "CEC", "CCC");
        recipe.setIngredient(COBBLESTONE, Material.COBBLESTONE);
        recipe.setIngredient(EGG, Material.EGG);
        return recipe;
    }

    /** Blanks the preview when the grid does not hold the real ingredients. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareItemCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (recipe == null) {
            return;
        }
        NamespacedKey key = recipeKey(recipe);
        if (key == null) {
            return;
        }

        CraftingInventory matrix = event.getInventory();
        ItemStack[] contents = matrix.getMatrix();

        if (key.equals(rodKey)) {
            if (isValidRodMatrix(contents)) {
                matrix.setResult(items.createKnockbackRod());
            } else {
                matrix.setResult(null);
                reportRejectedGrid(event, "击退棒", "中间 1 根木棍 + 外围 8 格各 1 个钻石", contents, key);
            }
            return;
        }

        if (key.equals(eggKey)) {
            if (isValidEggMatrix(contents)) {
                matrix.setResult(items.createBridgeEgg(ItemFactory.EGG_RESULT_AMOUNT));
            } else {
                matrix.setResult(null);
                reportRejectedGrid(event, "搭桥蛋", "中间 1 个普通鸡蛋 + 外围 8 格各 1 组（64 个）圆石", contents, key);
            }
        }
    }

    /** Last line of defence: never let an invalid grid turn into a real item. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraftItem(CraftItemEvent event) {
        NamespacedKey key = recipeKey(event.getRecipe());
        if (key == null) {
            return;
        }
        if (!(event.getInventory() instanceof CraftingInventory)) {
            return;
        }
        CraftingInventory matrix = (CraftingInventory) event.getInventory();
        ItemStack[] contents = matrix.getMatrix();

        if (key.equals(rodKey)) {
            if (!isValidRodMatrix(contents)) {
                event.setCancelled(true);
            }
            return;
        }

        if (!key.equals(eggKey)) {
            return;
        }
        if (!isValidEggMatrix(contents)) {
            event.setCancelled(true);
            return;
        }

        // A full stack per outer slot must actually be spent. Vanilla only takes one
        // cobblestone per slot, so the remaining 63 are removed on the next tick,
        // after the server has finished its own bookkeeping for this craft.
        consumeRemainingCobblestone(matrix);
    }

    /** Forgets per-player warning state when they leave the crafting screen. */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player) {
            warnedAboutGrid.remove(event.getPlayer().getUniqueId());
        }
    }

    private void consumeRemainingCobblestone(CraftingInventory matrix) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            ItemStack[] slots = matrix.getMatrix();
            for (int slot = 0; slot < slots.length; slot++) {
                if (slot == 4) {
                    continue; // the egg
                }
                ItemStack item = slots[slot];
                if (item != null && item.getType() == Material.COBBLESTONE) {
                    matrix.setItem(slot, null);
                }
            }
        });
    }

    /**
     * Explains why a grid whose layout looked right produced nothing.
     *
     * <p>Without this, "requirement not met" and "recipe not installed" look
     * identical to the player: both are just an empty result slot.</p>
     */
    private void reportRejectedGrid(PrepareItemCraftEvent event, String itemName, String requirement,
                                    ItemStack[] contents, NamespacedKey key) {
        boolean debug = plugin.getConfig().getBoolean("diagnostics.log-rejected-grids", false);
        Player player = event.getViewers().isEmpty() ? null
                : (event.getViewers().get(0) instanceof Player ? (Player) event.getViewers().get(0) : null);

        if (debug) {
            plugin.getLogger().info("[grid] rejected " + itemName + " | " + describeGrid(contents)
                    + " | requirement: " + requirement);
        }

        if (player == null || !plugin.getConfig().getBoolean("diagnostics.warn-on-invalid-grid", true)) {
            return;
        }
        // One message per player per crafting session: shuffling the grid around
        // would otherwise spam the chat. It is a layout hint, not an error - it
        // also fires while the player is still assembling the grid.
        if (warnedAboutGrid.add(player.getUniqueId())) {
            ColorUtil.send(player, "【" + itemName + "】配方：" + requirement, NamedTextColor.YELLOW);
            String problems = describeProblems(contents, key);
            if (!problems.isEmpty()) {
                ColorUtil.send(player, "不满足：" + problems, NamedTextColor.RED);
            }
        }
    }

    /**
     * Names the slots that fail validation, so the player is told exactly which
     * cell is wrong instead of only what the recipe wants.
     */
    private String describeProblems(ItemStack[] contents, NamespacedKey key) {
        StringBuilder builder = new StringBuilder();
        for (int slot = 0; slot < 9; slot++) {
            String problem = null;
            if (slot == 4) {
                problem = describeCenterProblem(contents, key);
            } else if (key.equals(eggKey)) {
                problem = describeEggRingProblem(contents, slot);
            } else {
                problem = describeRodRingProblem(contents, slot);
            }
            if (problem != null) {
                if (builder.length() > 0) {
                    builder.append('；');
                }
                builder.append("第").append(slot + 1).append("格").append(problem);
            }
        }
        return builder.toString();
    }

    private String describeCenterProblem(ItemStack[] contents, NamespacedKey key) {
        ItemStack item = contents[4];
        Material wanted = key.equals(eggKey) ? Material.EGG : Material.STICK;
        String wantedName = key.equals(eggKey) ? "普通鸡蛋" : "木棍";
        if (item == null) {
            return "空，需要" + wantedName;
        }
        if (item.getType() != wanted) {
            return "是" + item.getType() + "，需要" + wantedName;
        }
        if (key.equals(rodKey) && items.isKnockbackRod(item)) {
            return "放的是成品击退棒，需要普通木棍";
        }
        if (key.equals(eggKey) && items.isBridgeEgg(item)) {
            return "放的是成品搭桥蛋，需要普通鸡蛋";
        }
        return null;
    }

    private String describeRodRingProblem(ItemStack[] contents, int slot) {
        if (slot >= contents.length) {
            return "空";
        }
        ItemStack item = contents[slot];
        if (item == null) {
            return "空";
        }
        if (item.getType() != Material.DIAMOND) {
            return "是" + item.getType() + "，需要钻石";
        }
        return null;
    }

    private String describeEggRingProblem(ItemStack[] contents, int slot) {
        if (slot >= contents.length) {
            return "空";
        }
        ItemStack item = contents[slot];
        if (item == null) {
            return "空";
        }
        if (item.getType() != Material.COBBLESTONE) {
            return "是" + item.getType() + "，需要圆石";
        }
        if (item.getAmount() != COBBLESTONE_PER_SLOT) {
            return "圆石只有 " + item.getAmount() + " 个，需要满组 " + COBBLESTONE_PER_SLOT + " 个";
        }
        return null;
    }

    /** Compact one-line dump of the 9 grid slots, for diagnosing field reports. */
    private String describeGrid(ItemStack[] contents) {
        StringBuilder builder = new StringBuilder();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (slot > 0) {
                builder.append(' ');
            }
            builder.append(slot).append(':');
            if (item == null) {
                builder.append("empty");
            } else if (items.isBridgeEgg(item)) {
                builder.append("bridgeEgg");
            } else {
                builder.append(item.getType()).append('x').append(item.getAmount());
            }
        }
        return builder.toString();
    }

    private static NamespacedKey recipeKey(Recipe recipe) {
        if (recipe instanceof org.bukkit.Keyed) {
            return ((org.bukkit.Keyed) recipe).getKey();
        }
        return null;
    }

    /** Eight slots holding one diamond each, plus one plain stick in the middle. */
    private boolean isValidRodMatrix(ItemStack[] contents) {
        if (contents.length < 9) {
            return false;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = contents[slot];
            if (slot == 4) {
                if (item == null || item.getType() != Material.STICK) {
                    return false;
                }
                // A finished rod must not be recyclable into another rod.
                if (items.isKnockbackRod(item)) {
                    return false;
                }
                continue;
            }
            if (item == null || item.getType() != Material.DIAMOND) {
                return false;
            }
        }
        return true;
    }

    /** Eight slots holding a full cobblestone stack, plus one plain egg in the middle. */
    private boolean isValidEggMatrix(ItemStack[] contents) {
        if (contents.length < 9) {
            return false;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = contents[slot];
            if (slot == 4) {
                if (item == null || item.getType() != Material.EGG) {
                    return false;
                }
                if (items.isBridgeEgg(item)) {
                    return false;
                }
                continue;
            }
            if (item == null || item.getType() != Material.COBBLESTONE) {
                return false;
            }
            if (item.getAmount() != COBBLESTONE_PER_SLOT) {
                return false;
            }
        }
        return true;
    }
}
