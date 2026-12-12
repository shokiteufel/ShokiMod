package com.shokiteufel.shokimod.garden;

/**
 * How fast the player is moving, in blocks per second - the line "Speed" of the Farming HUD (Garden > Farming HUD).
 *
 * <p>The model is SkyHanni's {@code MovementSpeedDisplay} ("Movement Speed", distance since the last tick times 20). Here it is calculated over the last ten ticks (half a second) instead of over
 * a single one: a single tick jumps with every stutter. Only the distance on the ground is counted (east-west and north-south), not the fall: whoever falls does not run faster. A jump
 * of more than ten blocks in one tick is a teleport (warp, plot change) and empties the measurement, so that it does not count as speed.
 *
 * <p>Pure: the measuring points come in as parameters (one per tick), nothing reads the game.
 */
public final class PlayerSpeed {

    /** Ten ticks are half a second: ten distances, eleven measuring points */
    static final int TICKS = 10;
    /** More than this many blocks in one tick is no longer running, but a jump */
    static final double TELEPORT_BLOCKS = 10.0;

    private final double[] xs = new double[TICKS + 1];
    private final double[] zs = new double[TICKS + 1];
    private int head = 0;
    private int size = 0;

    /** The measuring point of this tick */
    public void sample(double x, double z) {
        if (size > 0) {
            int last = (head + size - 1) % xs.length;
            if (Math.hypot(x - xs[last], z - zs[last]) > TELEPORT_BLOCKS) clear();
        }
        if (size == xs.length) {
            head = (head + 1) % xs.length;
            size--;
        }
        int at = (head + size) % xs.length;
        xs[at] = x;
        zs[at] = z;
        size++;
    }

    /** Blocks per second over the measured time; 0 with fewer than two measuring points */
    public double blocksPerSecond() {
        if (size < 2) return 0.0;
        int first = head;
        int last = (head + size - 1) % xs.length;
        double distance = Math.hypot(xs[last] - xs[first], zs[last] - zs[first]);
        return distance / (size - 1) * 20.0;
    }

    public void clear() {
        head = 0;
        size = 0;
    }
}
