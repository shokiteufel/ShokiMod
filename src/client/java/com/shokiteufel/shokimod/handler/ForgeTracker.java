package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ForgeCategory;
import com.shokiteufel.shokimod.data.ModConfig.ForgeSlot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Remembers what is in the forge and when it will be finished.
 *
 * The time is only in the tab list in the Dwarven Mines (widget "Forges", see {@link ForgeTab}) - but the box is supposed to show it on
 * every map. That is why every slot that is read is saved with the time of its end: whoever puts an item in and leaves
 * the mines sees it keep running, even after a restart of the game. Reading only happens when the tab list changes
 * (one call per change, no timer), writing only when something really changes on a slot.
 *
 * Limits: the time on other maps is a calculation, not a measurement - an item that you collect in the mines only shows as
 * empty again once the tab list shows it there. And the forge belongs to the profile: whoever switches profiles gets the other
 * one's slots until they have been in the mines (that is what the button "Forget saved times" is for).
 */
public final class ForgeTracker {

    public static final String EMPTY = "EMPTY";
    public static final String LOCKED = "LOCKED";
    public static final String BUSY = "BUSY";

    /** A finished item stays in the "only shortly before the end" box for this much longer (and is considered worth reporting for that long) */
    public static final long READY_STAYS_MS = 10 * 60_000L;
    /** If the new end is further than this past the old one, a new item has been put in (no estimate drifts that far) */
    private static final long NEW_PIECE_MS = 2 * 60_000L;

    /**
     * A slot as the box shows it. {@code remainingMs} only applies while it is running, {@code readySinceMs} only when it is finished:
     * how long it has been that way.
     */
    public record Row(int slot, String item, boolean empty, boolean ready, long remainingMs, long readySinceMs) {
    }

    /** What the forge warning should report: a slot is about to finish or is finished */
    public enum Meldeart { GLEICH, FERTIG }

    /** A due message. {@code restMs} applies to GLEICH */
    public record Meldung(int slot, String item, Meldeart art, long restMs) {
    }

    /** Lines that are not understood are written to the log once, not on every change of the tab list */
    private static final Set<String> reported = new HashSet<>();
    private static boolean sampleLogged = false;

    /** How saving is done - a hook, so that the tracker can be tested without a disk (the config writes via the Fabric folder) */
    static Runnable speichern = () -> ModConfig.INSTANCE.saveNow();

    // ------------------------------------------------------------------ pace of the display

    /**
     * As long as the tab shows the Forge widget (last confirmed at most this many milliseconds ago - by a change of the list or
     * by {@link #lebenszeichen}), the box calculates with the measured pace; after that in real time. {@link #widgetWeg} ends it immediately.
     */
    static final long LEBEND_MS = 8_000L;
    /** The pace at which the display counts stays between these limits (forge seconds per real second) */
    private static final double TEMPO_MIN = 0.5;
    private static final double TEMPO_MAX = 6.0;
    /** Two changes this close together say nothing: the tab delivers the slot lines about three seconds apart */
    private static final long WECHSEL_MIN_MS = 3_000L;

    /** The running state of a slot from the tab: what it last said, and from when on the remaining time is calculated from there */
    private static final class Lauf {
        final String item;
        long angezeigt;
        long ankerAt;
        long ankerRest;
        long wechselAt;
        boolean wechselBekannt;

        Lauf(String item, long angezeigt, long now, long ankerRest) {
            this.item = item;
            this.angezeigt = angezeigt;
            this.ankerAt = now;
            this.ankerRest = ankerRest;
            this.wechselAt = now;
        }
    }

    private static final Lauf[] laeufe = new Lauf[ForgeCategory.MAX_SLOTS];
    private static double tempo = 1.0;
    private static boolean tempoGemessen;
    private static boolean gesehen;
    private static long zuletztGesehen;

    /**
     * What the box last showed as the remaining time of a slot and when (-1: nothing). If the pace of the display changes (farming starts
     * again), the calculation is too high for the length of one change, and the correction would be a jump of up to a minute. Instead,
     * the display then runs faster by {@link #GLEIT_PLUS} seconds per second until it has caught up with the value again.
     */
    private static final long[] sichtbar = newMinusEins();
    private static final long[] sichtbarAt = new long[ForgeCategory.MAX_SLOTS];
    private static final double GLEIT_PLUS = 4.0;

    private static long[] newMinusEins() {
        long[] a = new long[ForgeCategory.MAX_SLOTS];
        java.util.Arrays.fill(a, -1L);
        return a;
    }

    /** The remaining time as the box shows it: never downward faster than {@code Tempo + GLEIT_PLUS}, upward (new item) immediately */
    private static long gleiten(int index, long ziel, long now) {
        long vorher = sichtbar[index];
        long out = ziel;
        if (vorher >= 0L && ziel < vorher && lebendig(now)) {
            long frei = vorher - (long) ((tempo + GLEIT_PLUS) * Math.max(0L, now - sichtbarAt[index]));
            out = Math.max(ziel, frei);
        }
        sichtbar[index] = out;
        sichtbarAt[index] = now;
        return out;
    }

    private static boolean lebendig(long now) {
        return gesehen && now - zuletztGesehen <= LEBEND_MS;
    }

    /** The pace at which the display is currently counting: forge seconds per real second (1 = real time) */
    static double tempo() {
        return tempo;
    }

    private static void messen(long gefallen, long dauer, long now) {
        if (dauer < WECHSEL_MIN_MS || gefallen <= 0L) return;
        double r = Math.max(TEMPO_MIN, Math.min(TEMPO_MAX, (double) gefallen / dauer));
        // A new pace applies from now on, not retroactively: first anchor all slots at their current state, otherwise the display jumps
        for (Lauf x : laeufe) {
            if (x == null) continue;
            x.ankerRest = hochgerechnet(x, now);
            x.ankerAt = now;
        }
        tempo = tempoGemessen ? 0.5 * tempo + 0.5 * r : r;
        tempoGemessen = true;
    }

    /** The remaining time of a run at a given moment: counted down from the anchor at the pace, within what the display allows */
    private static long hochgerechnet(Lauf l, long at) {
        double rest = l.ankerRest - tempo * (at - l.ankerAt);
        long[] grenzen = ForgeTab.spanne(l.angezeigt);
        return Math.max(grenzen[0], Math.min(grenzen[1], (long) rest));
    }

    /**
     * The remaining time of a slot. If the tab shows the widget, it counts down from the last anchor at the measured pace and stays
     * within the range the display allows (at "56m": between 55m and 56m) - so it does not jump on a change; otherwise it is
     * the remembered end in real time.
     */
    private static long restMs(int index, long now) {
        ForgeSlot slot = data().get(index);
        Lauf l = laeufe[index];
        if (l == null || !lebendig(now) || !BUSY.equals(slot.state)) return slot.finishAt - now;
        return hochgerechnet(l, now);
    }

    /**
     * The tab no longer shows the widget (different location): what applied last becomes the end in real time. The pace was that of the display in the mines
     * (farming shortens the time), outside it keeps counting in real time.
     */
    private static void abschliessen() {
        List<ForgeSlot> stored = data();
        for (int i = 0; i < laeufe.length; i++) {
            Lauf l = laeufe[i];
            laeufe[i] = null;
            ForgeSlot slot = stored.get(i);
            if (l == null || !BUSY.equals(slot.state) || !slot.item.equals(l.item)) continue;
            slot.finishAt = zuletztGesehen + hochgerechnet(l, zuletztGesehen);
        }
        tempo = 1.0;
        tempoGemessen = false;
        gesehen = false;
        speichern.run();
    }

    private ForgeTracker() {
    }

    private static ForgeCategory cfg() {
        return ModConfig.INSTANCE.mining.forge;
    }

    /** The seven slots, always complete - even with a freshly created config that load() has not filled up yet */
    private static List<ForgeSlot> data() {
        List<ForgeSlot> list = cfg().slotData;
        if (list == null) {
            list = new ArrayList<>();
            cfg().slotData = list;
        }
        while (list.size() < ForgeCategory.MAX_SLOTS) list.add(new ForgeSlot());
        return list;
    }

    // ------------------------------------------------------------------ reading

    /** The tab list has changed: if the Forge widget is in it, the slots are remembered */
    public static void processTabList(List<String> lines) {
        List<ForgeTab.Slot> slots = ForgeTab.parse(lines);
        if (slots.isEmpty()) {
            widgetWeg();
            return;
        }
        processSlots(slots, System.currentTimeMillis());
    }

    /**
     * The tab list has changed, and the Forge widget is no longer in it (different location): the pace of the display is over, what applied
     * last keeps running in real time.
     */
    static void widgetWeg() {
        if (gesehen) abschliessen();
    }

    /**
     * Every tick on which the tab list was read and has NOT changed: so the widget is still there as it was last. Without this,
     * a display that does not change for half a minute (at rest it only changes every minute) could not be told apart from a widget that has
     * disappeared. If the signal stops (connection lost, game hangs), the widget counts as gone after {@link #LEBEND_MS}.
     */
    public static void lebenszeichen() {
        lebenszeichen(System.currentTimeMillis());
    }

    static void lebenszeichen(long now) {
        if (gesehen && now - zuletztGesehen <= LEBEND_MS) zuletztGesehen = now;
    }

    /** Transfer the slots that were read into storage - separate from reading, so that it can be tested with its own clock */
    static void processSlots(List<ForgeTab.Slot> slots, long now) {
        if (!sampleLogged) {
            sampleLogged = true;
            StringBuilder sample = new StringBuilder();
            for (ForgeTab.Slot s : slots) sample.append(sample.length() == 0 ? "" : " | ").append(s.number()).append(") ").append(s.raw());
            ShokiMod.LOGGER.info("[Forge] tab list shows {} slots: {}", slots.size(), sample);
        }

        // If the widget was gone in between (different location), the last pace is over: first close out the old runs
        if (gesehen && now - zuletztGesehen > LEBEND_MS) abschliessen();
        zuletztGesehen = now;
        gesehen = true;

        List<ForgeSlot> stored = data();
        boolean changed = false;
        for (ForgeTab.Slot read : slots) {
            ForgeSlot slot = stored.get(read.number() - 1);
            if (read.kind() != ForgeTab.Kind.RUNNING) {
                laeufe[read.number() - 1] = null;
                sichtbar[read.number() - 1] = -1L;
            }
            changed |= switch (read.kind()) {
                case LOCKED -> set(slot, read.number(), LOCKED, "", 0L);
                case EMPTY -> set(slot, read.number(), EMPTY, "", 0L);
                case READY -> {
                    // Finished: if we already had an end for the same item that was earlier, it stays; otherwise now applies
                    boolean same = BUSY.equals(slot.state) && slot.item.equals(read.item()) && slot.finishAt > 0L;
                    boolean moved = set(slot, read.number(), BUSY, read.item(), same ? Math.min(slot.finishAt, now) : now);
                    // An item we did not see running is shown as finished in the tab list: whoever stands there sees it - no message
                    // for it. If it was running, however (same), the warning reports the end, unless it has already been reported.
                    if (!same && (!slot.announced || !slot.warned)) {
                        slot.announced = true;
                        slot.warned = true;
                        moved = true;
                    }
                    yield moved;
                }
                // If the forge window has already pinned this item down to the second, the tab list no longer changes the end
                case RUNNING -> tabRunning(slot, read, now);
                case UNKNOWN -> {
                    // Remember at most fifty different lines: if a line that is not understood keeps changing, this would otherwise grow endlessly
                    if (reported.size() < 50 && reported.add(read.raw())) {
                        ShokiMod.LOGGER.warn("[Forge] slot {} not understood: '{}' - please send logs/latest.log", read.number(), read.raw());
                    }
                    yield false;
                }
            };
        }
        if (changed) speichern.run();
    }

    /**
     * A running slot from the tab. Seen for the first time (or a new item, or the time has gone up): the first estimate sets the
     * anchor. If the display changes to a smaller value, the remaining time is known exactly at that moment (the new anchor), and the pace follows from the
     * interval to the last change. Same display: nothing to do, the box calculates by itself between the anchors.
     *
     * @return whether there is something to save
     */
    private static boolean laeuft(ForgeSlot slot, ForgeTab.Slot read, long now) {
        int index = read.number() - 1;
        long angezeigt = read.shownMs();
        boolean gleich = BUSY.equals(slot.state) && slot.item.equals(read.item());
        Lauf l = laeufe[index];
        if (!gleich || l == null || !l.item.equals(read.item()) || angezeigt > l.angezeigt) {
            long vorher = gleich ? restMs(index, now) : 0L;
            long rest = ForgeTab.erstSchaetzung(vorher, angezeigt);
            laeufe[index] = new Lauf(read.item(), angezeigt, now, rest);
            sichtbar[index] = -1L;
            return set(slot, read.number(), BUSY, read.item(), now + rest);
        }
        if (angezeigt < l.angezeigt) {
            if (l.wechselBekannt) messen(l.angezeigt - angezeigt, now - l.wechselAt, now);
            long vorher = l.angezeigt;
            l.angezeigt = angezeigt;
            l.ankerAt = now;
            l.ankerRest = ForgeTab.nachWechsel(vorher, angezeigt);
            l.wechselAt = now;
            l.wechselBekannt = true;
            return set(slot, read.number(), BUSY, read.item(), now + l.ankerRest);
        }
        return false;
    }

    // ------------------------------------------------------------------ The window "The Forge" (exact time)

    /** If the end from the window is this close to the new one, it stays (the description is rewritten continuously, the seconds wobble) */
    private static final long WINDOW_SAME_MS = 1_500L;
    /** If the tab names an item that takes longer than the exact end from the window by more than this, it is a new item - the window then no longer applies */
    private static final long EXACT_TOLERANCE_MS = 5 * 60_000L;
    /** A tab time this far below the exact remainder is no longer the delay of the tab: the time has really been shortened */
    private static final long EXACT_SHORTER_MS = 5_000L;

    /** What the window last said was the remaining time of a slot (-1: nothing): if it says the same on the next read, the description has not been rewritten */
    private static final long[] fensterRest = newMinusEins();

    /**
     * The forge window has been read (title "The Forge", {@link ForgeWindow}). The time there is to the second; the end is {@code now + remaining time} and then stays
     * that way: the tab list rounds up and jumps minute by minute while farming, it no longer changes an end pinned down by the window ({@link #exactHolds}). Ghost kills
     * are not factored in here (the user's request, 25.11.). The window applies wherever it opens - also outside the Dwarven Mines, also via "/call fred".
     *
     * An empty slot in the window turns an occupied one into an empty one (collected) - but only if the window is already filled ({@code populated}), otherwise every slot would be empty at the
     * moment of opening. Whether an empty slot is also locked is not something the window says here; a slot that was never seen or is locked stays as it is.
     *
     * @return whether there is something to save
     */
    static boolean processWindow(List<ForgeWindowParser.Entry> entries, boolean populated, long now) {
        if (!populated || entries == null) return false;
        List<ForgeSlot> stored = data();
        boolean changed = false;
        for (ForgeWindowParser.Entry e : entries) {
            int index = e.number() - 1;
            if (index < 0 || index >= stored.size()) continue;
            ForgeSlot slot = stored.get(index);
            changed |= switch (e.kind()) {
                case RUNNING -> anchorFromWindow(slot, e, now);
                case READY -> readyFromWindow(slot, e, now);
                case NONE -> goneFromWindow(slot, e);
                case UNKNOWN -> {
                    if (reported.size() < 50 && reported.add("window " + e.raw())) {
                        ShokiMod.LOGGER.warn("[Forge] window slot {} not understood: '{}' {} - please send logs/latest.log", e.number(), e.item(), e.raw());
                    }
                    yield false;
                }
            };
        }
        if (changed) speichern.run();
        return changed;
    }

    /** The window was closed: on the next opening the first read counts as fresh again */
    static void windowClosed() {
        java.util.Arrays.fill(fensterRest, -1L);
    }

    /** A running slot from the window: the exact end {@code now + remaining time} */
    private static boolean anchorFromWindow(ForgeSlot slot, ForgeWindowParser.Entry e, long now) {
        int index = e.number() - 1;
        // The same remaining time as on the last read: the description has not been rewritten. Recalculating the end would make it drift further with every read
        if (fensterRest[index] == e.remainingMs() && BUSY.equals(slot.state) && slot.exact) return false;
        fensterRest[index] = e.remainingMs();
        laeufe[index] = null;
        sichtbar[index] = -1L;

        long finishAt = now + e.remainingMs();
        boolean same = BUSY.equals(slot.state) && ForgeWindowParser.sameItem(slot.item, e.item());
        // The name from the tab list stays if it is the same item: the two sources may write it differently
        String name = same ? slot.item : e.item();
        if (same && slot.exact && Math.abs(finishAt - slot.finishAt) <= WINDOW_SAME_MS) return false;
        boolean wasExact = slot.exact;
        boolean changed = set(slot, e.number(), BUSY, name, finishAt);
        slot.exact = true;
        if (!wasExact) {
            ShokiMod.LOGGER.info("[Forge] window slot {}: {} ready at {} (exact, from the Forge window)", e.number(), name, java.time.Instant.ofEpochMilli(finishAt));
        }
        return changed || !wasExact;
    }

    /** A finished slot from the window: whoever stands in front of it sees it - no message for it */
    private static boolean readyFromWindow(ForgeSlot slot, ForgeWindowParser.Entry e, long now) {
        int index = e.number() - 1;
        fensterRest[index] = -1L;
        laeufe[index] = null;
        sichtbar[index] = -1L;
        boolean same = BUSY.equals(slot.state) && ForgeWindowParser.sameItem(slot.item, e.item());
        String name = same ? slot.item : e.item();
        long finishAt = same && slot.finishAt > 0L ? Math.min(slot.finishAt, now) : now;
        boolean changed = set(slot, e.number(), BUSY, name, finishAt);
        if (!slot.announced || !slot.warned) {
            slot.announced = true;
            slot.warned = true;
            changed = true;
        }
        boolean wasExact = slot.exact;
        slot.exact = true;
        return changed || !wasExact;
    }

    /** A slot without an item in the window: if there was something in it, it has been collected. Otherwise the slot stays as it is (the window does not distinguish empty from locked) */
    private static boolean goneFromWindow(ForgeSlot slot, ForgeWindowParser.Entry e) {
        if (!BUSY.equals(slot.state)) return false;
        int index = e.number() - 1;
        fensterRest[index] = -1L;
        laeufe[index] = null;
        sichtbar[index] = -1L;
        return set(slot, e.number(), EMPTY, "", 0L);
    }

    /**
     * Has the window already pinned this item down to the second, and does what the tab says now match? Then the end stays. It does not match if the tab names a different
     * item, a time that is more than five minutes above the exact remainder (a new item that did not go through the window) or one that lies below it: then
     * the forge is running faster than real time (farming ghosts), and the widget is the current value.
     */
    private static boolean exactHolds(ForgeSlot slot, ForgeTab.Slot read, long now) {
        if (!slot.exact || !BUSY.equals(slot.state) || !ForgeWindowParser.sameItem(slot.item, read.item())) return false;
        long rest = slot.finishAt - now;
        long[] range = ForgeTab.spanne(read.shownMs());
        return range[0] <= rest + EXACT_TOLERANCE_MS && range[1] >= rest - EXACT_SHORTER_MS;
    }

    /**
     * A running slot from the tab: if an exact end from the window still applies, it stays; otherwise {@link #laeuft} calculates from the tab time, and the end is an
     * estimate again (no longer "exact").
     */
    private static boolean tabRunning(ForgeSlot slot, ForgeTab.Slot read, long now) {
        if (exactHolds(slot, read, now)) return holdExact(read.number());
        boolean wasExact = slot.exact;
        slot.exact = false;
        return laeuft(slot, read, now) || wasExact;
    }

    /** The tab is not evaluated for this item: no run, no gliding calculation - the exact end runs in real time */
    private static boolean holdExact(int number) {
        laeufe[number - 1] = null;
        sichtbar[number - 1] = -1L;
        return false;
    }

    /** Set a slot. Returns whether something has changed - an end that differs by only one second does not count */
    private static boolean set(ForgeSlot slot, int number, String state, String item, long finishAt) {
        boolean same = state.equals(slot.state) && item.equals(slot.item) && Math.abs(finishAt - slot.finishAt) <= 1000L;
        if (same) return false;
        boolean wasBusy = BUSY.equals(slot.state);
        // A new item (different item, not occupied before, or an end far past the old one) may report again
        boolean newPiece = BUSY.equals(state) && (!wasBusy || !item.equals(slot.item) || finishAt > slot.finishAt + NEW_PIECE_MS);
        if (newPiece || !BUSY.equals(state)) {
            slot.warned = false;
            slot.announced = false;
        }
        boolean neu = !state.equals(slot.state) || !item.equals(slot.item);
        // A different item or an empty slot: the exact end from the window no longer applies to it
        if (neu || !BUSY.equals(state)) slot.exact = false;
        slot.state = state;
        slot.item = item;
        slot.finishAt = finishAt;
        // Only log what is new: otherwise it would fill up with every change of the display (every half minute per slot)
        if (neu) {
            ShokiMod.LOGGER.info("[Forge] slot {}: {}{}", number, state, BUSY.equals(state)
                    ? " " + item + ", ready at " + java.time.Instant.ofEpochMilli(finishAt) : (wasBusy ? " (was busy)" : ""));
        }
        return true;
    }

    // ------------------------------------------------------------------ showing

    /**
     * The slots for the box: slot 1 to {@code slots}, locked and never-seen ones are left out.
     * An item whose end has passed is shown as finished - whether it has already been collected, the mod only knows once the tab list shows it again.
     */
    public static List<Row> rows(long now) {
        if (gesehen && !lebendig(now)) abschliessen();
        List<Row> out = new ArrayList<>();
        List<ForgeSlot> stored = data();
        int shown = Math.max(1, Math.min(ForgeCategory.MAX_SLOTS, cfg().slots));
        for (int i = 0; i < shown && i < stored.size(); i++) {
            ForgeSlot slot = stored.get(i);
            if (EMPTY.equals(slot.state)) {
                out.add(new Row(i + 1, "", true, false, 0L, 0L));
            } else if (BUSY.equals(slot.state)) {
                long rest = gleiten(i, restMs(i, now), now);
                out.add(new Row(i + 1, slot.item, false, rest <= 0L, Math.max(0L, rest), Math.max(0L, -rest)));
            }
        }
        return out;
    }

    /** The minutes of the "shortly before the end" window, adjusted to 1 to 5 */
    static long shortlyMillis() {
        return Math.max(1, Math.min(ForgeCategory.MAX_SHORTLY_MINUTES, cfg().shortlyMinutes)) * 60_000L;
    }

    /**
     * The slots the box actually shows. With "Only shortly before", only the occupied ones that are in their last minutes or have not been
     * finished for long - otherwise all from {@link #rows}. With "Hud keeps open when done", a finished slot stays until the mod notices that it was collected (then it is
     * empty and drops out), instead of leaving after {@link #READY_STAYS_MS}. Empty means: the box stays hidden.
     */
    public static List<Row> panelRows(long now) {
        List<Row> all = rows(now);
        if (!cfg().onlyShortly) return all;
        long window = shortlyMillis();
        boolean keepOpen = cfg().keepOpenWhenDone;
        List<Row> out = new ArrayList<>();
        for (Row row : all) {
            if (row.empty()) continue;
            boolean keep = row.ready() ? keepOpen || row.readySinceMs() <= READY_STAYS_MS : row.remainingMs() <= window;
            if (keep) out.add(row);
        }
        return out;
    }

    /** Is there something to show? Otherwise the box stays hidden - whoever has never used the forge never sees an empty one */
    public static boolean hasRows(long now) {
        return !panelRows(now).isEmpty();
    }

    // ------------------------------------------------------------------ reporting

    /** How long before the end the advance warning comes, in milliseconds: 10 seconds to 10 minutes; 0 if the advance warning is off */
    static long beforeMillis(ForgeCategory c) {
        if (!c.alertEarly) return 0L;
        return Math.max(ForgeCategory.MIN_ALERT_SECONDS, Math.min(ForgeCategory.MAX_ALERT_SECONDS, c.alertBeforeSeconds)) * 1000L;
    }

    /**
     * What has to be reported now, and marks it as reported: per item there is at most one "almost ready" (as long before as
     * configured, 10 seconds to 10 minutes; omitted without advance warning) and one "ready". An item that was already finished longer than {@link #READY_STAYS_MS} before the window
     * (restart after a long break, warning only just switched on) reports nothing anymore - otherwise there would be a message about yesterday's things at startup.
     *
     * The messages are stored with the slot (warned/announced) and so survive a restart. Saving only happens after changes.
     */
    public static List<Meldung> faellige(long now) {
        if (gesehen && !lebendig(now)) abschliessen();
        List<Meldung> out = new ArrayList<>();
        ForgeCategory c = cfg();
        long before = beforeMillis(c);
        boolean changed = false;
        List<ForgeSlot> stored = data();
        for (int i = 0; i < stored.size(); i++) {
            ForgeSlot slot = stored.get(i);
            if (!BUSY.equals(slot.state) || slot.finishAt <= 0L) continue;
            long rest = restMs(i, now);
            if (rest <= 0L) {
                if (slot.announced) continue;
                slot.announced = true;
                slot.warned = true;
                changed = true;
                if (c.alertWhenReady && -rest <= READY_STAYS_MS) out.add(new Meldung(i + 1, slot.item, Meldeart.FERTIG, 0L));
            } else if (before > 0L && rest <= before && !slot.warned) {
                slot.warned = true;
                changed = true;
                out.add(new Meldung(i + 1, slot.item, Meldeart.GLEICH, rest));
            }
        }
        if (changed) speichern.run();
        return out;
    }

    // ------------------------------------------------------------------ state (/shoki forge)

    /**
     * The state of the forge warning in lines, for {@code /shoki forge}: the switches, whether the warning is currently being checked, and per slot what the mod knows - item, remaining time,
     * whether it has already warned and reported, whether the end comes from the forge window. Meant for the case "the warning does not come": whoever sends the lines shows what the mod
     * sees at that moment (off, not in SkyBlock, already reported, no slot occupied ...), without anyone having to guess.
     *
     * @param inSkyblock whether the mod is currently in SkyBlock (the warning is only checked there)
     */
    public static List<String> status(long now, boolean inSkyblock) {
        ForgeCategory c = cfg();
        List<String> out = new ArrayList<>();
        out.add("enabled=" + c.enabled + ", alert=" + c.alert + ", early=" + c.alertEarly + " (" + beforeMillis(c) / 1000L + "s), when ready=" + c.alertWhenReady
                + ", banner=" + c.banner + ", sound=" + c.sound);
        out.add("in SkyBlock=" + inSkyblock + ", the alert is checked=" + (c.enabled && c.alert && inSkyblock) + ", tab widget alive=" + lebendig(now));
        List<ForgeSlot> stored = data();
        boolean any = false;
        for (int i = 0; i < stored.size(); i++) {
            ForgeSlot slot = stored.get(i);
            String line;
            if (BUSY.equals(slot.state)) {
                long rest = restMs(i, now);
                String time = rest > 0L ? ForgeAlert.inTime(rest) + " left" : "ready since " + ForgeAlert.inTime(-rest);
                line = slot.item + ", " + time + ", warned=" + slot.warned + ", announced=" + slot.announced + ", exact=" + slot.exact;
            } else if (EMPTY.equals(slot.state)) {
                line = "empty";
            } else if (LOCKED.equals(slot.state)) {
                line = "locked";
            } else {
                continue;
            }
            any = true;
            out.add("slot " + (i + 1) + ": " + line);
        }
        if (!any) out.add("no slot seen yet - open the Forge window or go to the Dwarven Mines (tab list)");
        return out;
    }

    // ------------------------------------------------------------------ forgetting

    /** Delete all remembered slots - the button "Forget saved times" */
    public static void forget() {
        for (ForgeSlot slot : data()) {
            slot.state = "";
            slot.item = "";
            slot.finishAt = 0L;
            slot.warned = false;
            slot.announced = false;
            slot.exact = false;
        }
        reported.clear();
        sampleLogged = false;
        java.util.Arrays.fill(laeufe, null);
        java.util.Arrays.fill(sichtbar, -1L);
        java.util.Arrays.fill(fensterRest, -1L);
        tempo = 1.0;
        tempoGemessen = false;
        gesehen = false;
        speichern.run();
        ShokiMod.LOGGER.info("[Forge] saved times forgotten");
    }
}
