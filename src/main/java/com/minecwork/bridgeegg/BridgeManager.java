package com.minecwork.bridgeegg;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * Owns every bridge that currently exists: building it, aging it, and removing
 * the blocks from the near end to the far end.
 *
 * <p>Removal is driven by a single ticker instead of one task per bridge. Every
 * block carries its own due time, and the list is sorted on insert time that is
 * already monotonic, so the ticker can simply pop from the front.</p>
 */
public final class BridgeManager {

    private static final long REMOVE_CHECK_PERIOD_TICKS = 2L;

    /** A block that is waiting to be removed. */
    private static final class PendingBlock {
        private final Location location;
        private final long dueTick;

        PendingBlock(Location location, long dueTick) {
            this.location = location;
            this.dueTick = dueTick;
        }
    }

    private final Plugin plugin;
    private final List<PendingBlock> pending = new ArrayList<>();

    private BridgeConfig config;
    private BridgeBuilder builder;
    private BukkitTask removalTask;
    private boolean running;

    public BridgeManager(Plugin plugin, BridgeConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.builder = new BridgeBuilder(config);
    }

    /**
     * Builds a bridge for a thrown egg and schedules its blocks for removal.
     *
     * @param playerLocation the thrower's location at the moment of the throw
     * @return number of blocks that were actually placed
     */
    public int createBridge(Location playerLocation, Aim aim) {
        ensureRunning();
        List<BridgeBuilder.Placed> placed = builder.build(playerLocation, aim);
        if (placed.isEmpty()) {
            return 0;
        }

        long now = plugin.getServer().getCurrentTick();
        long interval = Math.max(1L, config.removeIntervalTicks());
        long base = now + config.lifetimeTicks();

        synchronized (pending) {
            for (int index = 0; index < placed.size(); index++) {
                // Index 0 is the block closest to the player and expires first, so the
                // whole path clears from the near end to the far end.
                pending.add(new PendingBlock(placed.get(index).location().clone(), base + index * interval));
            }
        }
        return placed.size();
    }

    /** Starts the removal ticker if it is not running yet. */
    public void ensureRunning() {
        if (running) {
            return;
        }
        running = true;
        removalTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L,
                REMOVE_CHECK_PERIOD_TICKS);
    }

    private void tick() {
        long now = plugin.getServer().getCurrentTick();
        List<PendingBlock> due = null;
        synchronized (pending) {
            if (!pending.isEmpty() && pending.get(0).dueTick <= now) {
                due = new ArrayList<>();
                while (!pending.isEmpty() && pending.get(0).dueTick <= now) {
                    due.add(pending.remove(0));
                }
            }
        }
        if (due == null) {
            return;
        }
        for (PendingBlock block : due) {
            removeBlock(block.location);
        }
    }

    private void removeBlock(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        if (!world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
            // Intentional drop: bridge blocks only live for minutes, and force-loading
            // chunks purely to delete them would cost more than leaving them behind.
            return;
        }
        Block block = world.getBlockAt(location);
        if (block.getType() == config.material()) {
            block.setType(Material.AIR, !config.removeWithoutPhysics());
        }
    }

    /** Number of bridge blocks still waiting to be removed. */
    public int pendingBlockCount() {
        synchronized (pending) {
            return pending.size();
        }
    }

    /** Stops the ticker without touching any blocks. */
    public void stopTask() {
        running = false;
        if (removalTask != null) {
            removalTask.cancel();
            removalTask = null;
        }
    }

    /**
     * Immediately removes every pending block and stops the ticker. Used on disable
     * so no orphaned bridge blocks survive a restart.
     */
    public void removeAllNow() {
        List<PendingBlock> all;
        synchronized (pending) {
            all = new ArrayList<>(pending);
            pending.clear();
        }
        for (PendingBlock block : all) {
            removeBlock(block.location);
        }
    }

    /**
     * Clears everything, adopts new settings and restarts the ticker.
     * Used by {@code /bridgeegg reload}.
     */
    public void reload(BridgeConfig config) {
        removeAllNow();
        stopTask();
        this.config = config;
        this.builder = new BridgeBuilder(config);
        ensureRunning();
    }

    /** Shuts the manager down completely. */
    public void shutdown() {
        removeAllNow();
        stopTask();
    }
}
