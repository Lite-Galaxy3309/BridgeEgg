package com.minecwork.bridgeegg;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Turns a thrown bridge egg into a bridge.
 *
 * <p>The bridge is built the instant the egg leaves the hand, starting one block
 * in front of the player and running along the crosshair. The projectile's
 * landing point is never consulted, so throwing is instant and the path always
 * begins right where the player is standing.</p>
 *
 * <p>Because the launch event itself is the trigger, there is no bookkeeping to
 * keep in sync: one throw builds exactly one bridge, and a thrown egg can never
 * build a second one. Cancelled launches are ignored, since the egg never
 * actually leaves the hand in that case.</p>
 */
public final class EggListener implements Listener {

    private final Plugin plugin;
    private final ItemFactory items;
    private final BridgeManager bridges;

    public EggListener(Plugin plugin, ItemFactory items, BridgeManager bridges) {
        this.plugin = plugin;
        this.items = items;
        this.bridges = bridges;
    }

    /** Builds the bridge the moment a bridge egg is thrown. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.isCancelled()) {
            // Some other plugin stopped the throw, so no egg left the hand.
            return;
        }
        Projectile projectile = event.getEntity();
        if (!(projectile instanceof Egg)) {
            return;
        }
        if (!(projectile.getShooter() instanceof Player)) {
            return; // dispensers and other non-player throwers are not ours
        }
        Player player = (Player) projectile.getShooter();
        if (!isHoldingBridgeEgg(player)) {
            return;
        }

        // Aim and origin both come from the player at throw time; the egg is only
        // the visual effect from here on.
        Location eye = player.getLocation();
        Aim aim = Aim.fromPlayer(eye.getPitch(), eye.getYaw());

        int placed = bridges.createBridge(eye, aim);
        if (placed <= 0) {
            ColorUtil.send(player, "搭桥失败：正前方没有可放置的空间。", NamedTextColor.RED);
            return;
        }
        if (plugin.getConfig().getBoolean("messages.send-feedback", true)) {
            ColorUtil.send(player, "已架桥 " + placed + " 格（" + describe(aim) + "）。", NamedTextColor.AQUA);
        }
    }

    /**
     * True when either hand holds a bridge egg.
     *
     * <p>The launch event fires before the thrown stack is decremented, so the
     * item is still visible here. Main hand is checked first because that is the
     * hand a plain right-click throws from.</p>
     */
    private boolean isHoldingBridgeEgg(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (items.isBridgeEgg(main)) {
            return true;
        }
        return items.isBridgeEgg(player.getInventory().getItemInOffHand());
    }

    private static String describe(Aim aim) {
        String shape;
        switch (aim.staircase()) {
            case UP:
                shape = "向上";
                break;
            case DOWN:
                shape = "向下";
                break;
            case FLAT:
            default:
                shape = "平铺";
                break;
        }
        return shape + "/" + aim.direction();
    }
}
