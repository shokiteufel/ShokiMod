package com.shokiteufel.shokimod.scanner;

import java.util.HashMap;
import java.util.Map;

/**
 * Which bait is being fished with, and which bait was sold.
 *
 * <p>Bait that comes into a sack is either one that was not used up (Caster and the like) or a find (the Seal pet brings Golden Bait while
 * another bait is on the hook). Only the bait that leaves the sack while fishing can come back unused. Bait that leaves it because it was
 * sold was not used at all.
 */
final class KoederKonto {
    /** A bait not used for this long is no longer the one on the hook */
    static final long IN_USE_NANOS = 10L * 60 * 1_000_000_000L;
    /** A sack message reaches back thirty seconds and comes late: a sale counts against it for this long */
    static final long SOLD_NANOS = 90L * 1_000_000_000L;

    private record Sale(int amount, long nanos) {
    }

    private final Map<String, Long> used = new HashMap<>();
    private final Map<String, Sale> sold = new HashMap<>();

    void used(String id, long nanos) {
        used.put(id, nanos);
    }

    boolean inUse(String id, long nanos) {
        Long last = used.get(id);
        return last != null && nanos - last <= IN_USE_NANOS;
    }

    void sold(String id, int amount, long nanos) {
        Sale before = sold.get(id);
        int open = before != null && nanos - before.nanos() <= SOLD_NANOS ? before.amount() : 0;
        sold.put(id, new Sale(open + amount, nanos));
    }

    /** @return how much of what left the sack is left after taking off what was sold */
    int withoutSold(String id, int left, long nanos) {
        Sale sale = sold.get(id);
        if (sale == null || nanos - sale.nanos() > SOLD_NANOS) return left;
        int taken = Math.min(sale.amount(), left);
        sold.put(id, new Sale(sale.amount() - taken, sale.nanos()));
        return left - taken;
    }

    void clear() {
        used.clear();
        sold.clear();
    }
}
