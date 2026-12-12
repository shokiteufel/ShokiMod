package com.shokiteufel.shokimod.garden;

/**
 * How many blocks per second are currently being broken (BPS, "blocks per second") - the number of the Farming HUD (Garden > Farming HUD).
 *
 * <p>The models are SkyHanni ({@code GardenCropSpeed}: the hits per second, averaged, at most 20) and Skyblocker ({@code FarmingHud}: the timestamps of the last five seconds). Here,
 * as in Skyblocker, a sliding window is kept, but without its weakness: Skyblocker divides by the gap between the first and the last hit, so after
 * stopping the number would stay until the end of the window and then jump to 0. Here the number runs back evenly after stopping.
 *
 * <p><b>Calculation:</b> the hits in the window, divided by the time since the first hit of the current round - at least one second (otherwise the first hit would show 1000 BPS), at most the
 * whole window. A round begins with the hit before which the window was empty. The game breaks at most one block per tick, hence the upper limit of 20 applies (as in SkyHanni).
 *
 * <p>Pure: the time comes in as a parameter (milliseconds), nothing reads the clock.
 */
public final class BlockRate {

    /** There is no more than one block per tick: a double-click outlier should not push the display above 20 */
    public static final double MAX = 20.0;
    /** It is never divided by anything shorter than this time: the first hit does not count as 1000 BPS */
    static final long MIN_SPAN_MILLIS = 1000L;
    public static final long DEFAULT_WINDOW_MILLIS = 5000L;

    private long[] times = new long[64];
    private int head = 0;
    private int size = 0;
    private long runStart = 0L;
    private long window = DEFAULT_WINDOW_MILLIS;

    /** The window in milliseconds (at least one second); applies equally to all following calls */
    public void window(long millis) {
        window = Math.max(MIN_SPAN_MILLIS, millis);
    }

    public long window() {
        return window;
    }

    /** A block has been broken. If the last hit was a whole window ago (or there was none), a new round begins. */
    public void record(long now) {
        prune(now);
        if (size == 0) runStart = now;
        if (size == times.length) grow();
        times[(head + size) % times.length] = now;
        size++;
    }

    /** The hits per second now; 0 as long as nothing is in the window */
    public double perSecond(long now) {
        prune(now);
        if (size == 0) return 0.0;
        long span = Math.min(window, Math.max(MIN_SPAN_MILLIS, now - runStart));
        return Math.min(MAX, size * 1000.0 / span);
    }

    /** How many hits are in the window */
    public int count(long now) {
        prune(now);
        return size;
    }

    /** Forget everything (left the garden, switched tools) */
    public void clear() {
        head = 0;
        size = 0;
        runStart = 0L;
    }

    private void prune(long now) {
        while (size > 0 && times[head] <= now - window) {
            head = (head + 1) % times.length;
            size--;
        }
    }

    private void grow() {
        long[] bigger = new long[times.length * 2];
        for (int i = 0; i < size; i++) bigger[i] = times[(head + i) % times.length];
        times = bigger;
        head = 0;
    }
}
