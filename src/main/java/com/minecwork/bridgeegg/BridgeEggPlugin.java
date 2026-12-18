package com.minecwork.bridgeegg;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Entry point: loads settings, registers recipes/listeners and wires the
 * admin command.
 */
public final class BridgeEggPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    private ItemFactory items;
    private BridgeManager bridges;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();

        items = new ItemFactory(this);
        BridgeConfig settings = BridgeConfig.load(getConfig(), getLogger());

        bridges = new BridgeManager(this, settings);
        bridges.ensureRunning();

        RecipeConfig recipes = new RecipeConfig(this, items);
        recipes.registerRecipes();

        getServer().getPluginManager().registerEvents(recipes, this);
        getServer().getPluginManager().registerEvents(new EggListener(this, items, bridges), this);

        if (getCommand("bridgeegg") != null) {
            getCommand("bridgeegg").setExecutor(this);
            getCommand("bridgeegg").setTabCompleter(this);
        }

        getLogger().info("BridgeEgg enabled: length=" + settings.length()
                + ", material=" + settings.material()
                + ", lifetime=" + settings.lifetimeTicks() + " ticks"
                + ", remove-interval=" + settings.removeIntervalTicks() + " ticks");
    }

    @Override
    public void onDisable() {
        if (bridges != null) {
            // Bridge blocks should not outlive the plugin, so they are cleared now
            // instead of being orphaned until someone restarts the server.
            bridges.shutdown();
        }
        getLogger().info("BridgeEgg disabled.");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            ColorUtil.send(sender, "用法: /" + label + " <reload|clear|info|check>", NamedTextColor.YELLOW);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload": {
                reloadConfig();
                BridgeConfig settings = BridgeConfig.load(getConfig(), getLogger());
                bridges.reload(settings);
                ColorUtil.send(sender, "配置已重载，现有桥面已清除。", NamedTextColor.GREEN);
                return true;
            }
            case "clear": {
                int removed = bridges.pendingBlockCount();
                bridges.removeAllNow();
                ColorUtil.send(sender, "已清除 " + removed + " 个待消失的桥面方块。", NamedTextColor.GREEN);
                return true;
            }
            case "info": {
                ColorUtil.send(sender, "桥面方块待消失数量: " + bridges.pendingBlockCount(), NamedTextColor.AQUA);
                return true;
            }
            case "check": {
                // Built for field reports: prints what the server actually sees on the
                // held item, so "the recipe does not work" can be told apart from
                // "the item in hand is not what I think it is".
                if (sender instanceof Player) {
                    describeHeldItem((Player) sender);
                } else {
                    ColorUtil.send(sender, "/" + label + " check 需要在游戏内由玩家执行。", NamedTextColor.RED);
                }
                return true;
            }
            default:
                ColorUtil.send(sender, "未知子命令: " + args[0], NamedTextColor.RED);
                return true;
        }
    }

    /** Prints the held item's material + enchantments + Knockback level. */
    private void describeHeldItem(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType() == Material.AIR) {
            ColorUtil.send(player, "手上没有物品，请握着要检查的物品再执行一次。", NamedTextColor.RED);
        } else {
            ColorUtil.send(player, "手上物品：" + held.getType() + " x" + held.getAmount(), NamedTextColor.AQUA);
            Map<Enchantment, Integer> enchants = describeEnchantments(held);
            if (enchants.isEmpty()) {
                ColorUtil.send(player, "  → 没有任何附魔", NamedTextColor.GRAY);
            } else {
                for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
                    ColorUtil.send(player, "  → " + entry.getKey().getKey() + " " + entry.getValue(),
                            NamedTextColor.GRAY);
                }
            }
            if (held.getType() == Material.STICK) {
                ColorUtil.send(player, "这是普通木棍，可作为击退棒配方的中心材料。", NamedTextColor.YELLOW);
            }
        }

        int sticks = 0;
        int diamonds = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null) {
                continue;
            }
            if (item.getType() == Material.STICK) {
                sticks += item.getAmount();
            } else if (item.getType() == Material.DIAMOND) {
                diamonds += item.getAmount();
            }
        }
        ColorUtil.send(player, "背包里：木棍 " + sticks + " 个（需要 1），钻石 " + diamonds
                + " 个（需要 8）", NamedTextColor.AQUA);
        ColorUtil.send(player, "击退棒配方：中间 1 根木棍 + 外围 8 格各 1 个钻石", NamedTextColor.GRAY);
        ColorUtil.send(player, "搭桥蛋配方：中间 1 个普通鸡蛋 + 外围 8 格各 64 个圆石", NamedTextColor.GRAY);
    }

    /**
     * Reads enchantments from the item itself, plus stored enchantments when the
     * item is an enchanted book. Enchanted books keep their enchantments in the
     * StoredEnchantments component, not in the regular Enchantments one.
     */
    private static Map<Enchantment, Integer> describeEnchantments(ItemStack item) {
        Map<Enchantment, Integer> all = new LinkedHashMap<>();
        if (!item.hasItemMeta()) {
            return all;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return all;
        }
        all.putAll(meta.getEnchants());
        if (meta instanceof EnchantmentStorageMeta) {
            all.putAll(((EnchantmentStorageMeta) meta).getStoredEnchants());
        }
        return all;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : Arrays.asList("reload", "clear", "info", "check")) {
            if (option.startsWith(prefix)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
