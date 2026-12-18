package com.minecwork.bridgeegg;

import org.bukkit.util.Vector;

/**
 * Where a bridge egg builds its path.
 *
 * <p>The aim is captured when the egg lands: the player's pitch decides the
 * vertical shape and the yaw decides the horizontal direction (all eight
 * compass directions, so diagonal throws work).</p>
 */
public final class Aim {

    /** Pitch magnitude (degrees) below which the bridge stays flat. */
    public static final double FLAT_PITCH_LIMIT = 35.0D;

    /** Horizontal direction of a bridge, including all four diagonals. */
    public enum HorizontalDirection {
        NORTH(0, -1),
        NORTH_EAST(1, -1),
        EAST(1, 0),
        SOUTH_EAST(1, 1),
        SOUTH(0, 1),
        SOUTH_WEST(-1, 1),
        WEST(-1, 0),
        NORTH_WEST(-1, -1);

        private final int dx;
        private final int dz;

        HorizontalDirection(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        public int dx() {
            return dx;
        }

        public int dz() {
            return dz;
        }

        /**
         * Maps a Minecraft yaw to one of eight directions.
         *
         * <p>Yaw 0 = south (+Z), 90 = west (-X), 180 = north (-Z), 270 = east (+X).
         * Each sector is 45 degrees wide and both diagonals are reachable.</p>
         */
        public static HorizontalDirection fromYaw(float yaw) {
            float normalized = yaw % 360.0F;
            if (normalized < 0.0F) {
                normalized += 360.0F;
            }
            int sector = (int) Math.floor((normalized + 22.5F) / 45.0F) % 8;
            switch (sector) {
                case 0:
                    return SOUTH;
                case 1:
                    return SOUTH_WEST;
                case 2:
                    return WEST;
                case 3:
                    return NORTH_WEST;
                case 4:
                    return NORTH;
                case 5:
                    return NORTH_EAST;
                case 6:
                    return EAST;
                default:
                    return SOUTH_EAST;
            }
        }
    }

    /** Vertical shape of the bridge. */
    public enum Staircase {
        /** Looking down: every other step also drops one block. */
        DOWN,
        /** Looking up: every other step also climbs one block. */
        UP,
        /** Looking ahead: a straight, level line. */
        FLAT
    }

    private final Staircase staircase;
    private final HorizontalDirection direction;

    private Aim(Staircase staircase, HorizontalDirection direction) {
        this.staircase = staircase;
        this.direction = direction;
    }

    public static Aim of(Staircase staircase, HorizontalDirection direction) {
        return new Aim(staircase, direction);
    }

    /** Builds an aim from the player's crosshair. */
    public static Aim fromPlayer(float pitch, float yaw) {
        Staircase staircase;
        if (pitch <= -FLAT_PITCH_LIMIT) {
            staircase = Staircase.UP;
        } else if (pitch >= FLAT_PITCH_LIMIT) {
            staircase = Staircase.DOWN;
        } else {
            staircase = Staircase.FLAT;
        }
        return new Aim(staircase, HorizontalDirection.fromYaw(yaw));
    }

    /**
     * Offset of the {@code step}-th block relative to the first one.
     *
     * <p>DOWN and UP use a staircase rhythm: a diagonal step (forward + vertical,
     * so the blocks stay connected and walkable) followed by a straight step. That
     * spends the configured length evenly: half the blocks advance, half change
     * height, and the result is a 45-degree staircase.</p>
     */
    public Vector offset(int step) {
        int dx = direction.dx();
        int dz = direction.dz();
        switch (staircase) {
            case DOWN: {
                int cycles = step / 2;
                int dy = -(step - cycles);
                return new Vector((double) (dx * cycles), (double) dy, (double) (dz * cycles));
            }
            case UP: {
                int cycles = step / 2;
                int dy = step - cycles;
                return new Vector((double) (dx * cycles), (double) dy, (double) (dz * cycles));
            }
            case FLAT:
            default:
                return new Vector((double) (dx * step), 0.0D, (double) (dz * step));
        }
    }

    public Staircase staircase() {
        return staircase;
    }

    public HorizontalDirection direction() {
        return direction;
    }

    @Override
    public String toString() {
        return staircase + "/" + direction;
    }
}
