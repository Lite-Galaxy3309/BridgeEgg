package com.minecwork.bridgeegg;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.logging.Logger;

/**
 * Typed, validated snapshot of {@code config.yml}.
 *
 * <p>Everything is read once and cached; the values only change when the plugin
 * (re)loads the config or an admin runs {@code /bridgeegg reload}.</p>
 */
public final class BridgeConfig {

    private final int length;
    private final Material material;
    private final boolean singleLayer;
    private final long lifetimeTicks;
    private final long removeIntervalTicks;
    private final boolean removeWithoutPhysics;
    private final boolean stopAtObstacle;

    private BridgeConfig(int length, Material material, boolean singleLayer, long lifetimeTicks,
                         long removeIntervalTicks, boolean removeWithoutPhysics,
                         boolean stopAtObstacle) {
        this.length = length;
        this.material = material;
        this.singleLayer = singleLayer;
        this.lifetimeTicks = lifetimeTicks;
        this.removeIntervalTicks = removeIntervalTicks;
        this.removeWithoutPhysics = removeWithoutPhysics;
        this.stopAtObstacle = stopAtObstacle;
    }

    /** Reads and validates the config, falling back to safe values with a warning. */
    public static BridgeConfig load(FileConfiguration cfg, Logger log) {
        int length = cfg.getInt("bridge.length", 64);
        if (length < 1) {
            log.warning("bridge.length must be at least 1, using 1.");
            length = 1;
        } else if (length > 256) {
            // 256 is a hard sanity cap: bigger values are almost certainly a typo.
            log.warning("bridge.length " + length + " is unreasonably large, capping at 256.");
            length = 256;
        }

        Material material = Material.COBBLESTONE;
        String raw = cfg.getString("bridge.material", "COBBLESTONE");
        Material parsed = raw == null ? null : Material.matchMaterial(raw.trim());
        if (parsed == null || !parsed.isBlock() || parsed.isAir()) {
            log.warning("bridge.material '" + raw + "' is not a placeable block, using COBBLESTONE.");
        } else {
            material = parsed;
        }

        long lifetime = cfg.getLong("bridge.lifetime-ticks", 6000L);
        if (lifetime < 1L) {
            log.warning("bridge.lifetime-ticks must be positive, using 6000.");
            lifetime = 6000L;
        }

        long interval = cfg.getLong("bridge.remove-interval-ticks", 10L);
        if (interval < 1L) {
            interval = 1L;
        }

        return new BridgeConfig(
                length,
                material,
                cfg.getBoolean("bridge.single-layer", true),
                lifetime,
                interval,
                cfg.getBoolean("bridge.remove-without-physics", true),
                cfg.getBoolean("bridge.stop-at-obstacle", true));
    }

    /** Total blocks placed for one egg. */
    public int length() {
        return length;
    }

    /** Block the bridge is built from. */
    public Material material() {
        return material;
    }

    /** Whether only the 1-wide walking surface is placed instead of a 3-tall wall. */
    public boolean singleLayer() {
        return singleLayer;
    }

    /** Ticks a placed block stays before it may start vanishing. */
    public long lifetimeTicks() {
        return lifetimeTicks;
    }

    /** Ticks between two neighbouring blocks being removed. */
    public long removeIntervalTicks() {
        return removeIntervalTicks;
    }

    /** Whether removal skips block-update physics. */
    public boolean removeWithoutPhysics() {
        return removeWithoutPhysics;
    }

    /** Whether building stops at the first obstacle. */
    public boolean stopAtObstacle() {
        return stopAtObstacle;
    }
}
