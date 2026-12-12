package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The counterpart between what chat reports and what the packet core counts as a find. No Minecraft types.
 *
 * <p><b>Drop lines</b> ("RARE DROP! ..."): if the drop is in chat, it has dropped. Normally the inventory's slot update
 * comes along with it, and then the find counts once, with its exact ID. If it does not come (the server swallowed it, the inventory was
 * just being rearranged), the chat line applies. The matching runs via packet numbers, in both orders:
 * <ul>
 *   <li>Line first: it waits {@code fenster} packets; if a find of these goods comes within that time, it is confirmed. Otherwise it is added
 *       ({@link #takt}).</li>
 *   <li>Find first: it remembers that no line has confirmed it yet; the line finds it looking back {@code fenster} packets.</li>
 *   <li>Find after the line was added: it is already booked and does not count again ({@link #fund} returns less). The gap
 *       shows that the window was too small, and the window grows to this gap (like the core's click window).</li>
 * </ul>
 *
 * <p>The gap between chat line and slot update has not yet been measured on the recordings (no recording contains a drop line).
 * The initial values are the largest measured server gaps ({@code Kern.TOD_FENSTER_STANDARD} and {@code Kern.KLICK_FENSTER_STANDARD});
 * every pairing and every addition is in the log, so that the first recording with a drop line delivers the number.
 *
 * <p><b>Stash</b>: "You have successfully transferred your items from this stash to your sacks!" empties the stash into the sacks; the
 * next sack message belongs to the stash. Which message that is, the message itself says: it summarizes the last {@code N} seconds,
 * and belongs to the stash if the stash line lies within this period.
 */
public final class FundBuch {

    /** A drop line that has to be added because the inventory did not confirm it. */
    public record Rettung(List<String> ids, int menge, long zeilenNr) {
    }

    private static final class Posten {
        final List<String> ids;
        int menge;
        final long nr;
        /** Clock of the packet (nanoTime), or 0 if none is known (then only the packet window applies) */
        final long nanos;

        Posten(List<String> ids, int menge, long nr, long nanos) {
            this.ids = ids;
            this.menge = menge;
            this.nr = nr;
            this.nanos = nanos;
        }
    }

    /**
     * How far apart in time line and slot update may be at most: whatever reaches further applies - packets or this time.
     *
     * The packets alone were not enough in dense fights: in Slayer up to 500 packets per second run, and the inventory addition of the loot was
     * 566 packets (one second) before the line "CRAZY RARE DROP! (Severed Hand)" - the window was 84 packets wide, the addition already forgotten, the
     * line waited in vain and was added: the same loot twice in the tracker (user 20.11.; likewise Foul Flesh x3, in each case a gap of one to
     * two seconds). The same applies to the waiting time of a line whose update only comes after the packet window. As with the core's click window
     * ({@code Kern.KLICK_FENSTER_NANOS}): without a clock (tests, older calls) only the packet window applies.
     */
    public static final long ZEIT_FENSTER_NANOS = 3_000_000_000L;

    private int fenster;
    private final int spaet;
    private final List<Posten> offen = new ArrayList<>();
    private final List<Posten> unbelegt = new ArrayList<>();
    private final List<Posten> nachgetragen = new ArrayList<>();

    private boolean stashDa;
    private long stashNanos;

    /**
     * @param fenster this many packets may lie between drop line and slot update (initial value, grows with every late pairing)
     * @param spaet   this long (in packets from the line) an added entry is kept, in order to detect a late slot update
     */
    public FundBuch(int fenster, int spaet) {
        this.fenster = fenster;
        this.spaet = Math.max(spaet, fenster);
    }

    public int fenster() {
        return fenster;
    }

    // ------------------------------------------------------------------ Drop lines

    /**
     * The chat line reports a drop.
     *
     * @param ids   the possible IDs of the goods
     * @param menge the reported amount
     * @param nr    packet number of the line
     * @return how much of it an already counted find has confirmed (0 if the line has to wait)
     */
    public int dropZeile(List<String> ids, int menge, long nr) {
        return dropZeile(ids, menge, nr, 0L);
    }

    /**
     * Like {@link #dropZeile(List, int, long)}, with the clock of the line ({@code nanos}, 0 = unknown): a find counts as evidence as long as the packet window
     * OR the time window ({@link #ZEIT_FENSTER_NANOS}) still covers it.
     */
    public int dropZeile(List<String> ids, int menge, long nr, long nanos) {
        if (ids == null || ids.isEmpty() || menge <= 0) {
            return 0;
        }
        verfall(nr, nanos);
        int rest = menge;
        for (Iterator<Posten> it = unbelegt.iterator(); it.hasNext() && rest > 0; ) {
            Posten g = it.next();
            if (ids.contains(g.ids.get(0))) {
                int n = Math.min(g.menge, rest);
                g.menge -= n;
                rest -= n;
                if (g.menge <= 0) {
                    it.remove();
                }
            }
        }
        if (rest > 0) {
            offen.add(new Posten(List.copyOf(ids), rest, nr, nanos));
        }
        return menge - rest;
    }

    /**
     * The core has counted a find.
     *
     * @return how much of it still counts: less than {@code menge} if an addition from the chat line has already booked the find
     */
    public int fund(String id, int menge, long nr) {
        return fund(id, menge, nr, 0L);
    }

    /** Like {@link #fund(String, int, long)}, with the clock of the find ({@code nanos}, 0 = unknown) */
    public int fund(String id, int menge, long nr, long nanos) {
        if (id == null || menge <= 0) {
            return menge;
        }
        verfall(nr, nanos);
        int rest = menge;
        // 1. A waiting line: the find confirms it and counts normally, with its exact ID
        rest -= abziehen(offen, id, rest);
        // 2. An already added line: booked is booked, the find just comes late
        int nachgebucht = 0;
        for (Iterator<Posten> it = nachgetragen.iterator(); it.hasNext() && rest - nachgebucht > 0; ) {
            Posten b = it.next();
            if (b.ids.contains(id)) {
                int n = Math.min(b.menge, rest - nachgebucht);
                b.menge -= n;
                nachgebucht += n;
                int abstand = (int) Math.min(Integer.MAX_VALUE, nr - b.nr);
                if (abstand > fenster) {
                    fenster = abstand;
                }
                if (b.menge <= 0) {
                    it.remove();
                }
            }
        }
        rest -= nachgebucht;
        // 3. What no line has confirmed is remembered by the look-back for the next line
        if (rest > 0) {
            unbelegt.add(new Posten(List.of(id), rest, nr, nanos));
        }
        return menge - nachgebucht;
    }

    /**
     * Closes the lines whose slot update has been awaited in vain for long enough.
     *
     * @param nr packet number of the last packet
     * @return the lines that have to be added
     */
    public List<Rettung> takt(long nr) {
        return schliessen(nr, 0L, false);
    }

    /** Like {@link #takt(long)}, with the clock of the last event ({@code nanos}, 0 = unknown): a line waits as long as the packet or time window still covers it */
    public List<Rettung> takt(long nr, long nanos) {
        return schliessen(nr, nanos, false);
    }

    /** When leaving the world: everything still waiting counts as no longer confirmable. */
    public List<Rettung> alleSchliessen(long nr) {
        List<Rettung> r = schliessen(nr, 0L, true);
        unbelegt.clear();
        nachgetragen.clear();
        return r;
    }

    private List<Rettung> schliessen(long nr, long nanos, boolean alle) {
        if (offen.isEmpty()) {
            return List.of();
        }
        List<Rettung> out = new ArrayList<>(2);
        for (Iterator<Posten> it = offen.iterator(); it.hasNext(); ) {
            Posten o = it.next();
            if (alle || (nr - o.nr > fenster && zeitUm(o.nanos, nanos, ZEIT_FENSTER_NANOS))) {
                out.add(new Rettung(o.ids, o.menge, o.nr));
                if (!alle) {
                    nachgetragen.add(new Posten(o.ids, o.menge, o.nr, o.nanos));
                }
                it.remove();
            }
        }
        return out;
    }

    /** Has the time limit expired? If one of the two clocks is missing, time says nothing - then the packets alone decide */
    private static boolean zeitUm(long vonNanos, long jetztNanos, long fristNanos) {
        if (vonNanos == 0L || jetztNanos == 0L) {
            return true;
        }
        return jetztNanos - vonNanos > fristNanos;
    }

    private static int abziehen(List<Posten> liste, String id, int menge) {
        int genommen = 0;
        for (Iterator<Posten> it = liste.iterator(); it.hasNext() && genommen < menge; ) {
            Posten o = it.next();
            if (o.ids.contains(id)) {
                int n = Math.min(o.menge, menge - genommen);
                o.menge -= n;
                genommen += n;
                if (o.menge <= 0) {
                    it.remove();
                }
            }
        }
        return genommen;
    }

    /**
     * This long an added entry is kept in order to detect its late slot update: at least {@code spaet}, and always twice as
     * long as the window. With a fixed {@code spaet} the window could never learn beyond {@code spaet} (an update later than
     * {@code spaet} no longer found its added entry and counted double, every time). This way the retention grows with the window.
     */
    private long behalten() {
        return Math.max(spaet, 2L * fenster);
    }

    private void verfall(long nr, long nanos) {
        // It is only forgotten when packets AND time have exceeded the limit
        unbelegt.removeIf(g -> nr - g.nr > fenster && zeitUm(g.nanos, nanos, ZEIT_FENSTER_NANOS));
        long frist = behalten();
        nachgetragen.removeIf(b -> nr - b.nr > frist && zeitUm(b.nanos, nanos, 2L * ZEIT_FENSTER_NANOS));
    }

    /** How many lines are currently waiting for their slot update (diagnostics, tests). */
    public int wartend() {
        return offen.size();
    }

    // ------------------------------------------------------------------ Stash

    /** The line "transferred your items from this stash to your sacks" is in chat. */
    public void stashZeile(long nanos) {
        stashDa = true;
        stashNanos = nanos;
    }

    /**
     * Does this sack message belong to the stash? Yes, if the stash line lies within the period the message summarizes.
     *
     * @param nanos       clock of the message
     * @param fensterNanos the period the message names ("Last 5s")
     */
    public boolean stashGehoert(long nanos, long fensterNanos) {
        return stashDa && nanos >= stashNanos && nanos - stashNanos <= fensterNanos;
    }

    /** When leaving the world. */
    public void leeren() {
        offen.clear();
        unbelegt.clear();
        nachgetragen.clear();
        stashDa = false;
    }
}
