package com.minecwork.bridgeegg;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Places one bridge: a connected run of {@code length} blocks that follows the
 * thrower's aim and is at most one block tall and one block wide when
 * {@code single-layer} is enabled.
 */
public final class BridgeBuilder {

    private final BridgeConfig config;

    public BridgeBuilder(BridgeConfig config) {
        this.config = config;
    }

    /** Block data that was replaced, kept so a future feature can restore it. */
    public static final class Placed {
        private final Location location;
        private final org.bukkit.block.data.BlockData data;

        Placed(Location location, org.bukkit.block.data.BlockData data) {
            this.location = location;
            this.data = data;
        }

        public Location location() {
            return location;
        }

        public org.bukkit.block.data.BlockData data() {
            return data;
        }
    }

    /**
     * Builds the bridge.
     *
     * @param playerLocation the thrower's location; the first block is placed one
     *                       block in front of them (never in their own feet block,
     *                       so the path is never cut short)
     * @param aim            shape and direction taken from the thrower's crosshair
     * @return every block that was placed, ordered from the near end to the far end
     */
    public List<Placed> build(Location playerLocation, Aim aim) {
        List<Placed> placed = new ArrayList<>(config.length());
        if (playerLocation == null || playerLocation.getWorld() == null) {
            return placed;
        }
        World world = playerLocation.getWorld();
        Material material = config.material();
        if (!material.isBlock() || material.isAir()) {
            return placed;
        }

        // Start at the block the player stands on, shifted one step along the aim,
        // so the bridge begins in front of the player and extends away from them.
        int originX = playerLocation.getBlockX() + aim.direction().dx();
        int originY = playerLocation.getBlockY();
        int originZ = playerLocation.getBlockZ() + aim.direction().dz();

        boolean first = true;
        for (int step = 0; step < config.length(); step++) {
            Vector offset = aim.offset(step);
            int x = originX + offset.getBlockX();
            int y = originY + offset.getBlockY();
            int z = originZ + offset.getBlockZ();

            // A staircase aimed downwards from the bottom of the world would walk
            // out of the buildable range, where getBlockAt() yields no block.
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                break;
            }

            Block target = world.getBlockAt(x, y, z);
            if (!isPlaceable(target)) {
                if (config.stopAtObstacle()) {
                    break;
                }
                continue;
            }

            if (first) {
                // The player is standing exactly here (or has just jumped off it);
                // never use it as the anchor, or the path gets short at a cliff edge.
                if (target.equals(playerLocation.getBlock())) {
                    continue;
                }
                first = false;
            }

            world.getChunkAt(x >> 4, z >> 4); // keep the chunk loaded for block writes

            boolean placedHere = false;
            if (config.singleLayer()) {
                placedHere = place(world, x, y, z, material, placed);
            } else {
                placedHere |= place(world, x, y, z, material, placed);
                placedHere |= place(world, x, y + 1, z, material, placed);
                placedHere |= place(world, x, y + 2, z, material, placed);
            }

            if (!placedHere && config.stopAtObstacle()) {
                break;
            }
        }

        return placed;
    }

    private boolean place(World world, int x, int y, int z, Material material, List<Placed> placed) {
        Block block = world.getBlockAt(x, y, z);
        if (!isPlaceable(block)) {
            return false;
        }
        org.bukkit.block.data.BlockData previous = block.getBlockData();
        block.setType(material, false);
        placed.add(new Placed(block.getLocation(), previous));
        return true;
    }

    /** Air, water, grass, snow layers and other replaceable blocks. */
    private static boolean isPlaceable(Block block) {
        if (block == null) {
            return false;
        }
        if (block.isEmpty()) {
            return true;
        }
        Material type = block.getType();
        return type == Material.WATER || type == Material.LAVA || type.isAir() || block.isReplaceable();
    }
}
