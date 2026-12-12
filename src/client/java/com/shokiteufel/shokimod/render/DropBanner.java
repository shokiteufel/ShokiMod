package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.BannerDesign.Accent;
import com.shokiteufel.shokimod.data.BannerDesign.Align;
import com.shokiteufel.shokimod.data.BannerDesign.Anchor;
import com.shokiteufel.shokimod.data.BannerDesign.Animation;
import com.shokiteufel.shokimod.data.BannerDesign.Background;
import com.shokiteufel.shokimod.data.BannerDesign.Frame;
import com.shokiteufel.shokimod.data.BannerDesign.Icon;
import com.shokiteufel.shokimod.data.BannerDesign.Shape;
import com.shokiteufel.shokimod.data.BannerDesign.TextColour;
import com.shokiteufel.shokimod.data.BannerDesign.TextEffect;
import com.shokiteufel.shokimod.util.ItemIcons;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * The popup for rare finds - drawn according to a {@link BannerDesign}.
 *
 * One drawing path for all banners: the design says where it sits, what outline it
 * has, what is behind it, what the text looks like and how it comes in. The
 * former twenty styles are templates of the same model, no longer separate code.
 *
 * All of the mod's banners go through here: every message has a design, chosen in the sandbox (BannerUses).
 * No timer: only a timestamp, from which opacity, position and
 * animation progress follow when drawing. The design is read when drawing - whoever turns the controls in the
 * sandbox or editor sees it immediately.
 */
public final class DropBanner {

    private static final long FADE_MILLIS = 900L;
    /** The fade-out of the game's titles: ten ticks */
    private static final long TITLE_FADE_MILLIS = 500L;
    private static final long SLIDE_MILLIS = 250L;
    private static final long POP_MILLIS = 220L;
    private static final long SWEEP_MILLIS = 350L;
    private static final long TYPE_MILLIS = 450L;
    private static final long FLASH_MILLIS = 160L;
    /**
     * The four phases of the chest animation, as points in time counted from the start.
     *
     * Until CHEST_BURST the chest wobbles, then it bursts. From CHEST_ITEM the item
     * shoots out, from CHEST_NAME the name slides in, from CHEST_VALUE the value
     * is there. The overlap is intentional: the chest is still fading while the item
     * is already coming - otherwise there would be a gap in which nothing happens.
     */
    private static final long CHEST_BURST = 2100L;
    /**
     * The item only comes after the bursting.
     *
     * Formerly this point in time was before it - the overlap was meant to avoid a
     * gap, but showed the find before the chest had given it up. That takes the
     * point out of the whole thing. Now it starts while the chest is fading: late
     * enough that it opens first, early enough that nothing stalls.
     */
    private static final long CHEST_ITEM = CHEST_BURST + 90L;
    private static final long CHEST_NAME = CHEST_BURST + 520L;
    private static final long CHEST_VALUE = CHEST_BURST + 880L;
    /** This is how long the whole show takes - it must not fade out before */
    private static final long CHEST_TOTAL = CHEST_BURST + 1100L;

    /**
     * This is how long to wait for stragglers before playing.
     *
     * The lines from a bundle arrive close together, but not at the same
     * instant. Without this pause the first one would already be running while the others are still
     * coming in - and "from cheap to expensive" could no longer be kept, because the
     * first one is already running. Nobody notices a fifth of a second.
     */
    private static final long GRACE_MILLIS = 200L;
    /** More than this covers half the screen */
    private static final int MAX_STACK = 5;
    /** Space between two stacked popups */
    private static final int STACK_GAP = 6;
    /** At most this many may be queued */
    private static final int MAX_WAITING = 20;

    /** A popup with everything it needs - these used to be static fields */
    private static final class Shown {
        BannerDesign design;
        String headline = "";
        /** Small gray line above the headline (for example who caught it) */
        String byline = "";
        String worth = "";
        String tierLabel = "";
        int tint = 0xFFFFFF;
        ItemStack icon;
        /** The ID behind the image: as long as the image is only a stand-in (a pet head still coming from the network), it is looked up again */
        String iconId;
        boolean iconReady = true;
        long displayMillis = 3000L;
        /** What it is ordered by. Irrelevant for everything except loot */
        double value;
        /** 0 means: still waiting */
        long startedAt;
        /** Whether the big entrance is part of starting */
        boolean withEffects = true;
        /** Additional factor on the opacity (when crumbling it drops to zero per tile); otherwise 1 */
        float alphaScale = 1.0f;
        /** Start and duration of the crumbling (0: none) */
        long crumbleAt;
        long crumbleMillis;
        /** The rectangle in which the panel was last drawn - the crumbling divides it up by this; only valid when {@code rectKnown} */
        boolean rectKnown;
        int rx0, ry0, rx1, ry1;
        /**
         * The result of "Double or Nothing" waiting for this panel: {@code crumbleAfter} milliseconds AFTER ITS START it crumbles (-1: none), then the title comes. The panel
         * counts itself, because it can be queued behind others: if the clock ran from when the result arrived, the title would appear before the find (user report on 2.11.4).
         */
        long crumbleAfter = -1L;
        long crumbleFor;
        String outText = "";
        String outSub = "";
        int outRgb;
        long outTitleDelay;
        long outTitleMillis;
        /** The texts and their widths: built when the design or find changes, not on every frame */
        final Texte texte = new Texte();
    }

    /**
     * The texts of a popup - headline, value, tier, the lines of the title style together with their widths and Components. They depend only on
     * design and find; the frame asks for them every frame, and they are only rebuilt when a source changes (comparison of
     * the strings by identity: a change in the settings window sets a new object, otherwise it stays the same).
     */
    private static final class Texte {
        private BannerDesign design;
        private Font font;
        private String prefix, suffix, valuePrefix, valueSuffix, headline, byline, worth, tierLabel, colourText;
        private int flags = -1;
        private int tint;

        String headStyle = "";
        String head = "";
        String value = "";
        String tier = "";
        /** The headline without the control characters in front - a piece of it is shown while typing */
        private String rumpf = "";
        int farbe;
        int headBreite;
        int bylineBreite;
        int valueBreite;
        int tierBreite;
        /** Title style: the line above the head, the one below */
        String oben = "";
        String unten = "";

        private int tippAnzahl = -1;
        private boolean tippCursor;
        private String tippText = "";

        final Zeile kopfZeile = new Zeile();
        final Zeile untenZeile = new Zeile();
        final Zeile obenZeile = new Zeile();

        private static int flagsVon(BannerDesign d) {
            return (d.headlineBold ? 1 : 0) | (d.headlineItalic ? 2 : 0) | (d.headlineUnderline ? 4 : 0) | (d.headlineStrike ? 8 : 0)
                    | (d.valueBold ? 16 : 0) | (d.valueItalic ? 32 : 0) | (d.valueUnderline ? 64 : 0) | (d.valueStrike ? 128 : 0)
                    | (d.showValue ? 256 : 0) | (d.showTier ? 512 : 0) | (d.nameAbove ? 1024 : 0);
        }

        void pruefen(BannerDesign d, Shown b, Font f) {
            if (design == d && font == f && flags == flagsVon(d) && tint == b.tint
                    && prefix == d.prefix && suffix == d.suffix && valuePrefix == d.valuePrefix && valueSuffix == d.valueSuffix
                    && colourText == d.colour
                    && headline == b.headline && byline == b.byline && worth == b.worth && tierLabel == b.tierLabel) {
                return;
            }
            design = d;
            font = f;
            flags = flagsVon(d);
            tint = b.tint;
            prefix = d.prefix;
            suffix = d.suffix;
            valuePrefix = d.valuePrefix;
            valueSuffix = d.valueSuffix;
            colourText = d.colour;
            headline = b.headline;
            byline = b.byline;
            worth = b.worth;
            tierLabel = b.tierLabel;

            headStyle = style(d.headlineBold, d.headlineItalic, d.headlineUnderline, d.headlineStrike);
            String valueStyle = style(d.valueBold, d.valueItalic, d.valueUnderline, d.valueStrike);
            head = headStyle + d.prefix + b.headline + d.suffix;
            value = d.showValue && !b.worth.isEmpty() ? valueStyle + d.valuePrefix + b.worth + d.valueSuffix : "";
            tier = d.showTier ? b.tierLabel : "";
            rumpf = head.substring(headStyle.length());
            farbe = parseColour(d.colour, b.tint);
            headBreite = f.width(head);
            bylineBreite = b.byline.isEmpty() ? 0 : f.width(b.byline);
            valueBreite = value.isEmpty() ? 0 : f.width(value);
            tierBreite = tier.isEmpty() ? 0 : f.width(tier);
            tippAnzahl = -1;

            // Title style: the catcher gets the same brackets as the value (in the game it used to come in as the value and looked that way)
            String nameLine = b.byline.isEmpty() ? "" : valueStyle + d.valuePrefix + b.byline + d.valueSuffix;
            String worthLine = value;
            if (d.nameAbove) {
                oben = nameLine;
                unten = worthLine;
            } else {
                oben = "";
                unten = !worthLine.isEmpty() ? worthLine : d.showValue ? nameLine : "";
            }
        }

        /** The headline while typing: the control characters stay, only the visible text is shortened */
        String tippen(int gezeigt, boolean cursor) {
            if (gezeigt != tippAnzahl || cursor != tippCursor) {
                tippAnzahl = gezeigt;
                tippCursor = cursor;
                tippText = headStyle + rumpf.substring(0, gezeigt) + (cursor ? "_" : "");
            }
            return tippText;
        }
    }

    /** A Component with color together with its width, rebuilt only for different text, a different color or a different font */
    private static final class Zeile {
        private String quelle;
        private int rgb = -1;
        private Font font;
        Component text;
        int breite;

        Component holen(String s, int rgb, Font f) {
            if (text == null || quelle != s || this.rgb != rgb || font != f) {
                quelle = s;
                this.rgb = rgb;
                font = f;
                text = Component.literal(s).withStyle(st -> st.withColor(rgb));
                breite = f.width(text);
            }
            return text;
        }
    }

    /** Helper fields for the shape calculation: the render thread is the only one that needs them - one field instead of a new one per screen row */
    private static final int[] SPAN_A = new int[2];
    private static final int[] SPAN_B = new int[2];
    /** The chest: the item is built once per ID */
    private static String truheKennung;
    private static ItemStack truheStueck;

    /** Arrived but not yet started - in order of arrival */
    private static final java.util.List<Shown> waiting = new java.util.ArrayList<>();
    /** Currently running on screen */
    private static final java.util.List<Shown> running = new java.util.ArrayList<>();
    private static long lastArrival = 0L;

    private DropBanner() {
    }

    /**
     * Shows a banner.
     *
     * @param chosen the design; null takes the first template
     * @param rgb    the color of the tier - applies if the design has none of its own
     */
    public static void show(BannerDesign chosen, String headlineText, String worthText, String tierText,
                            int rgb, ItemStack iconStack) {
        show(chosen, headlineText, worthText, tierText, rgb, iconStack, 0d);
    }

    /**
     * The same, with the value of the find - used for ordering.
     *
     * Queued instead of shown: what becomes of it is decided a moment
     * later in {@link #start}, once it is certain whether anything else is coming.
     */
    public static void show(BannerDesign chosen, String headlineText, String worthText, String tierText,
                            int rgb, ItemStack iconStack, double value) {
        show(chosen, "", headlineText, worthText, tierText, rgb, iconStack, value);
    }

    /** The same with a small gray line above the headline */
    public static void show(BannerDesign chosen, String bylineText, String headlineText, String worthText,
                            String tierText, int rgb, ItemStack iconStack, double value) {
        show(chosen, bylineText, headlineText, worthText, tierText, rgb, iconStack, value, 0L);
    }

    /**
     * The same with its own display duration in milliseconds. Zero or less means: the design's.
     *
     * For the chat rules: there the duration is set per rule, and it takes precedence.
     */
    public static void show(BannerDesign chosen, String bylineText, String headlineText, String worthText,
                            String tierText, int rgb, ItemStack iconStack, double value, long millis) {
        show(chosen, bylineText, headlineText, worthText, tierText, rgb, iconStack, value, millis, null);
    }

    /**
     * The same with the ID behind the image.
     *
     * If the image is still a stand-in, the popup keeps looking for it while showing and swaps it in as soon as it is there.
     */
    public static void show(BannerDesign chosen, String bylineText, String headlineText, String worthText,
                            String tierText, int rgb, ItemStack iconStack, double value, long millis, String iconId) {
        Shown s = new Shown();
        s.iconId = iconId;
        s.iconReady = iconId == null || ItemIcons.isSettled(iconId);
        s.byline = bylineText == null ? "" : bylineText;
        s.design = chosen == null ? BannerDesign.presets().get(0) : chosen;
        s.headline = headlineText == null ? "" : headlineText;
        s.worth = worthText == null ? "" : worthText;
        s.tierLabel = tierText == null ? "" : tierText;
        s.tint = rgb & 0xFFFFFF;
        s.icon = iconStack;
        s.displayMillis = Math.max(millis > 0 ? millis : s.design.durationMillis, FADE_MILLIS + 300L);
        // A chest that pops open needs its time. If the usual duration
        // stayed, it would be faded out before the value appears
        if (s.design.animation == Animation.CHEST) {
            s.displayMillis = Math.max(s.displayMillis, CHEST_TOTAL + FADE_MILLIS + 600L);
        }
        s.value = value;
        waiting.add(s);
        // Whoever is queued so long that nobody remembers what for no longer helps anyone
        while (waiting.size() > MAX_WAITING) discard(waiting.remove(0));
        lastArrival = System.currentTimeMillis();
    }

    /**
     * The handle to the popup that was just queued (the newest of the waiting ones) - to be fetched right after {@link #show}. With it, a result of "Double or Nothing" finds EXACTLY this panel:
     * a search by the item ID hit the wrong one with a queue (two finds of the same item) or one that was not even running yet (user report on 2.11.4).
     */
    public static Object lastShown() {
        return waiting.isEmpty() ? null : waiting.get(waiting.size() - 1);
    }

    /**
     * Attaches the result of "Double or Nothing" to a popup (its handle from {@link #lastShown}): {@code crumbleAfter} milliseconds after ITS start it crumbles ({@code crumbleMillis}
     * long, a grid of tiles that tip downward at staggered times and fade out), and {@code titleDelay} milliseconds after that the big title begins. This way the find is always there first - even
     * if it is queued behind others. If it is pushed out before it ran, the title comes right away ({@link #discard}).
     *
     * @return whether the popup still existed and takes the result (otherwise the caller must show the title itself: it was already gone, already fading out or has a result)
     */
    public static boolean armOutcome(Object handle, long crumbleAfter, long crumbleMillis, String title, String subtitle, int rgb, long titleDelay, long titleMillis) {
        Shown s = find(handle);
        if (s == null || s.crumbleAfter >= 0L || s.crumbleAt > 0L) return false;
        long now = System.currentTimeMillis();
        // If it is already fading out, the crumbling would fade it back in fully: then rather the title right away
        if (s.startedAt > 0L && now - s.startedAt > s.displayMillis - FADE_MILLIS) return false;
        s.crumbleAfter = Math.max(0L, crumbleAfter);
        s.crumbleFor = Math.max(200L, crumbleMillis);
        s.outText = title == null ? "" : title;
        s.outSub = subtitle == null ? "" : subtitle;
        s.outRgb = rgb & 0xFFFFFF;
        s.outTitleDelay = Math.max(0L, titleDelay);
        s.outTitleMillis = titleMillis;
        // It has to stay long enough to crumble
        s.displayMillis = Math.max(s.displayMillis, s.crumbleAfter + s.crumbleFor + 200L);
        return true;
    }

    /** The time has come: the panel crumbles (if it has a rectangle), and the title is scheduled */
    private static void beginOutcome(Shown s, long now) {
        long delay = s.outTitleDelay;
        event("crumbles now, " + (now - s.startedAt) + " ms after it started" + (s.rectKnown ? "" : " (no box to crumble: fades out instead)")
                + "; " + running.size() + " running, " + waiting.size() + " waiting");
        if (s.rectKnown) {
            s.crumbleAt = now;
            s.crumbleMillis = s.crumbleFor;
            s.displayMillis = (now - s.startedAt) + s.crumbleFor;
        } else {
            // A banner in title style has no panel that could crumble: it fades out, and the title comes right away
            delay = 0L;
            s.displayMillis = Math.min(s.displayMillis, (now - s.startedAt) + FADE_MILLIS);
        }
        s.crumbleAfter = -1L;
        showTitle(s.outText, s.outSub, s.outRgb, delay, s.outTitleMillis);
    }

    /** A popup that will never (or no longer) be seen and still carried its result: its title comes anyway, right away */
    private static void discard(Shown s) {
        if (s == null || s.crumbleAfter < 0L) return;
        s.crumbleAfter = -1L;
        event("was removed before it could crumble (queue cut or replaced): title at once");
        showTitle(s.outText, s.outSub, s.outRgb, 0L, s.outTitleMillis);
    }

    /** The popup for a handle - waiting or running - or null if it no longer exists */
    private static Shown find(Object handle) {
        if (handle == null) return null;
        for (int i = 0; i < waiting.size(); i++) {
            if (waiting.get(i) == handle) return waiting.get(i);
        }
        for (int i = 0; i < running.size(); i++) {
            if (running.get(i) == handle) return running.get(i);
        }
        return null;
    }

    /**
     * The waiting banners that carry a result start now - next to what is already running (appended at the bottom), at most up to {@link #MAX_STACK} at once.
     *
     * @param playEffects whether the design's entrance (sound, flying item) comes with it as at every start
     * @return how many have started
     */
    static int promoteArmed(long now, boolean playEffects) {
        int n = 0;
        for (java.util.Iterator<Shown> it = waiting.iterator(); it.hasNext() && running.size() < MAX_STACK; ) {
            Shown s = it.next();
            if (s.crumbleAfter < 0L) continue;
            it.remove();
            s.startedAt = now;
            running.add(s);
            if (playEffects) effects(s);
            event("carries a result, starts at once beside " + (running.size() - 1) + " running (" + waiting.size() + " still waiting)");
            n++;
        }
        return n;
    }

    /** Notes about the process, for the diagnostic memory of the find (the mod fetches them every tick: {@link #pollEvent}) - the drawing itself can only be seen in the game */
    private static final java.util.ArrayDeque<String> events = new java.util.ArrayDeque<>();

    private static void event(String text) {
        events.addLast(text);
        while (events.size() > 40) events.pollFirst();
    }

    /** The next note, or null */
    public static String pollEvent() {
        return events.pollFirst();
    }

    static boolean isRunning(Object handle) {
        return handle != null && running.contains(handle);
    }

    static int runningCount() {
        return running.size();
    }

    static int waitingCount() {
        return waiting.size();
    }

    /** Only for tests: forget everything */
    static void clearForTest() {
        waiting.clear();
        running.clear();
        titles.clear();
        events.clear();
        titleCursor = 0L;
    }

    /** A hash number between 0 and 1 per tile: the crumbling looks the same on every frame, but does not roll the dice anew */
    private static float scatter(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535f;
    }

    /**
     * The panel while crumbling: each tile of the grid shows its section of the panel (the whole panel is drawn per tile, clipped to the tile) and tips downward
     * at its own time - slowly at first, then faster - fading out as it does. The shift takes the section along ({@code enableScissor} converts it using the position of the drawing surface).
     */
    private static int renderCrumbling(GuiGraphicsExtractor g, Shown s, int offsetY, long now) {
        int x0 = s.rx0;
        int y0 = s.ry0;
        int x1 = s.rx1;
        int y1 = s.ry1;
        int w = Math.max(1, x1 - x0);
        int h = Math.max(1, y1 - y0);
        float t = clamp((now - s.crumbleAt) / (float) s.crumbleMillis, 0f, 1f);
        int cols = Math.clamp(w / 24, 5, 10);
        int rows = Math.clamp(h / 18, 2, 4);
        int cw = (w + cols - 1) / cols;
        int ch = (h + rows - 1) / rows;
        try {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    float start = scatter(c, r) * 0.55f;
                    float p = clamp((t - start) / 0.45f, 0f, 1f);
                    if (p >= 0.98f) continue;
                    int dx = Math.round((scatter(r + 11, c + 5) - 0.5f) * 30f * p);
                    int dy = Math.round(p * p * (h * 0.8f + 70f));
                    s.alphaScale = 1.0f - p;
                    g.pose().pushMatrix();
                    g.pose().translate(dx, dy);
                    g.enableScissor(x0 + c * cw, y0 + r * ch, Math.min(x1, x0 + (c + 1) * cw), Math.min(y1, y0 + (r + 1) * ch));
                    renderOne(g, s, offsetY);
                    g.disableScissor();
                    g.pose().popMatrix();
                }
            }
        } finally {
            s.alphaScale = 1.0f;
        }
        return h;
    }

    /** A large text in the middle of the screen, without a panel: "DELETED!!" in red, "DOUBLED!!!" in green (Double or Nothing) */
    private static final class Titel {
        String text;
        String sub;
        int rgb;
        /** Earliest start */
        long startAt;
        long millis;
        /** 0 until it has started; then its actual start (it waits for the one before) */
        long shownAt;
    }

    private static final java.util.List<Titel> titles = new java.util.ArrayList<>();
    /** When the most recently started title ends: titles appear one after another, never on top of each other */
    private static long titleCursor = 0L;

    /**
     * Shows a large title without a panel: jumps in big, stays, fades out. Several appear one after another.
     *
     * @param text      the title (drawn in bold)
     * @param subtitle  a small line below it (color codes allowed), or empty
     * @param delayMillis it starts no earlier than after this many milliseconds (so that it only comes once the panel has crumbled)
     * @param millis    how long it stays, from its start
     */
    public static void showTitle(String text, String subtitle, int rgb, long delayMillis, long millis) {
        Titel t = new Titel();
        t.text = text == null ? "" : text;
        t.sub = subtitle == null ? "" : subtitle;
        t.rgb = rgb & 0xFFFFFF;
        t.startAt = System.currentTimeMillis() + Math.max(0L, delayMillis);
        t.millis = Math.max(600L, millis);
        titles.add(t);
        while (titles.size() > 8) titles.remove(0);
    }

    private static void renderTitles(GuiGraphicsExtractor g, long now) {
        Font font = Minecraft.getInstance().font;
        int width = g.guiWidth();
        int height = g.guiHeight();
        for (int i = titles.size() - 1; i >= 0; i--) {
            Titel t = titles.get(i);
            if (t.shownAt > 0L && now - t.shownAt > t.millis) titles.remove(i);
        }
        long cursor = titleCursor;
        for (int i = 0; i < titles.size(); i++) {
            Titel t = titles.get(i);
            long begin;
            if (t.shownAt > 0L) {
                begin = t.shownAt;
            } else {
                // It waits for the one before; the start is only fixed once it is here
                begin = Math.max(t.startAt, cursor);
                if (now >= begin) {
                    t.shownAt = begin;
                    titleCursor = begin + t.millis;
                    event("title \"" + t.text + "\" begins" + (now - begin > 250L ? " (" + (now - begin) + " ms late)" : "") + ", " + (titles.size() - 1) + " more waiting");
                }
                cursor = begin + t.millis;
            }
            long age = now - begin;
            if (age < 0) break;
            float in = Math.min(1.0f, age / 170f);
            float out = age > t.millis - 450L ? Math.max(0f, (t.millis - age) / 450f) : 1.0f;
            // Jumps in big and settles: from 1.5 to 1
            float pop = in < 1.0f ? 1.5f - 0.5f * in : 1.0f;
            int a = Math.round(255 * Math.min(1.0f, in * 2.0f) * out);
            if (a < 6) continue;
            int colour = (a << 24) | t.rgb;
            float scale = 5.0f * pop;
            float cy = height * 0.30f;
            g.pose().pushMatrix();
            g.pose().translate(width / 2f, cy);
            g.pose().scale(scale, scale);
            g.centeredText(font, "§l" + t.text, 0, -4, colour);
            g.pose().popMatrix();
            if (!t.sub.isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(width / 2f, cy + 4 * 5.0f + 8);
                g.pose().scale(1.8f, 1.8f);
                g.centeredText(font, t.sub, 0, 0, (a << 24) | 0xFFFFFF);
                g.pose().popMatrix();
            }
        }
    }

    /**
     * What becomes of the waiting ones - the one place where the setting counts.
     *
     * Ordering happens here and not on arrival: only when nothing more has come for a
     * while is it certain what belongs together.
     */
    private static void start(long now) {
        ModConfig.BannerCategory.MultiDrop wie = ModConfig.INSTANCE.chat.banner.multiDrop;
        // A banner that carries its result of "Double or Nothing" does not queue up: behind boss banners (spawn, cocoon, death) it would be queued so long that the result came far after the
        // find and piled up with the next ones (user report on 2.11.5). In "only the newest" mode it stays that the newest pushes out the others
        if (wie != ModConfig.BannerCategory.MultiDrop.NEWEST) promoteArmed(now, true);
        if (waiting.isEmpty()) return;
        switch (wie) {
            case NEWEST -> {
                Shown neuestes = waiting.get(waiting.size() - 1);
                neuestes.startedAt = now;
                // Whoever is pushed out this way may still carry a result: its title then comes right away
                for (Shown s : running) discard(s);
                for (Shown s : waiting) {
                    if (s != neuestes) discard(s);
                }
                running.clear();
                running.add(neuestes);
                waiting.clear();
                effects(neuestes);
            }
            case STACKED -> {
                waiting.sort(java.util.Comparator.comparingDouble(s -> s.value));
                // Only take out those that really start: whoever no longer fits on the
                // screen stays and moves up as soon as one above
                // expires. Clearing everything wholesale would have swallowed it
                java.util.Iterator<Shown> es = waiting.iterator();
                Shown reichstes = null;
                while (es.hasNext() && running.size() < MAX_STACK) {
                    Shown s = es.next();
                    s.startedAt = now;
                    running.add(s);
                    es.remove();
                    if (reichstes == null || s.value > reichstes.value) reichstes = s;
                }
                // All at once means: one entrance, namely that of the most valuable one.
                // Five totems on top of each other would not be an entrance but a thunderstorm
                effects(reichstes);
            }
            // One after another: the next one only comes once the running one is done
            default -> {
                if (!running.isEmpty()) return;
                waiting.sort(wie == ModConfig.BannerCategory.MultiDrop.RICH_FIRST
                        ? java.util.Comparator.comparingDouble((Shown s) -> s.value).reversed()
                        : java.util.Comparator.comparingDouble(s -> s.value));
                Shown naechstes = waiting.remove(0);
                naechstes.startedAt = now;
                running.add(naechstes);
                effects(naechstes);
            }
        }
    }

    private static void effects(Shown s) {
        if (s != null && s.withEffects) SpecialEffects.play(s.design, s.icon);
    }

    /**
     * Sandbox and command: an example in the desired design, longer than in the game.
     *
     * Without the big entrance: the preview restarts on every slider movement, and
     * an item flying across the screen at every millimeter makes adjusting
     * impossible. Whoever wants to see it uses {@link #previewWithEffects}.
     */
    public static void preview(BannerDesign chosen) {
        preview(chosen, false);
    }

    /** The same with the entrance - for the button that is explicitly meant to show it */
    public static void previewWithEffects(BannerDesign chosen) {
        preview(chosen, true);
    }

    /**
     * Which sample the preview shows: a find from loot (Ghost Shard) or a catch
     * while fishing (player small above, creature large below, the way the catch alert
     * writes it). The sandbox switches this, so that the name of a catch can be set up
     * the way it then appears in the game.
     */
    private static boolean catchSample = false;

    public static void useCatchSample(boolean on) {
        catchSample = on;
    }

    public static boolean catchSample() {
        return catchSample;
    }

    private static void preview(BannerDesign chosen, boolean mitAuftritt) {
        // The preview stands on its own - whatever is still waiting has no business here
        waiting.clear();
        running.clear();
        if (catchSample) {
            show(chosen, "Schiggy", "2x Yeti", "", "", 0xFF55FF, ItemStack.EMPTY, 0d);
        } else {
            show(chosen, "3x Ghost Shard", "10.5k", "Tier 1", 0xFFD700, ItemIcons.stackFor("SHARD_GHOST"));
        }
        Shown s = waiting.get(0);
        s.displayMillis = Math.max(s.displayMillis, 4500L);
        s.startedAt = System.currentTimeMillis();
        s.withEffects = mitAuftritt;
        running.add(s);
        waiting.clear();
        if (mitAuftritt) effects(s);
    }

    /**
     * The sandbox: the preview stays as long as the window is open.
     *
     * Shortly before it would fade out, it starts over - so the animations also run
     * again and again, and you can see what you have just set.
     */
    public static void keepPreview(BannerDesign chosen) {
        Shown s = running.isEmpty() ? null : running.get(0);
        if (s == null || s.design != chosen
                || System.currentTimeMillis() - s.startedAt > s.displayMillis - FADE_MILLIS) {
            preview(chosen, false);
        }
    }

    public static boolean visible() {
        return !running.isEmpty();
    }

    /**
     * Draws what is currently running - and lets what is waiting move up.
     *
     * Stacking goes downward, in the order in which {@link #start} queued
     * them: the first sits where formerly the only one sat, each
     * further one below it.
     */
    public static void render(GuiGraphicsExtractor g) {
        // Without a running and without a waiting popup and without a title there is nothing to do: no clock, no lambda, no object in this frame
        if (running.isEmpty() && waiting.isEmpty() && titles.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (int i = running.size() - 1; i >= 0; i--) {
            Shown laeuft = running.get(i);
            if (now - laeuft.startedAt > laeuft.displayMillis) {
                discard(laeuft);
                running.remove(i);
            }
        }
        if (!waiting.isEmpty() && now - lastArrival >= GRACE_MILLIS) start(now);

        int offset = 0;
        for (Shown s : running) {
            if (s.crumbleAfter >= 0L && now - s.startedAt >= s.crumbleAfter) beginOutcome(s, now);
            offset += (s.crumbleAt > 0L ? renderCrumbling(g, s, offset, now) : renderOne(g, s, offset)) + STACK_GAP;
        }
        if (!titles.isEmpty()) renderTitles(g, now);
    }

    /** A single popup. Returns its height so that the next one below fits */
    private static int renderOne(GuiGraphicsExtractor g, Shown banner, int offsetY) {
        if (banner.design == null) return 0;

        if (!banner.iconReady) {
            banner.icon = ItemIcons.stackFor(banner.iconId);
            banner.iconReady = ItemIcons.isSettled(banner.iconId);
        }

        long age = System.currentTimeMillis() - banner.startedAt;
        long displayMillis = banner.displayMillis;

        float alpha = 1.0f;
        long fadeStart = displayMillis - FADE_MILLIS;
        if (age > fadeStart && banner.crumbleAt == 0L) alpha = 1.0f - (age - fadeStart) / (float) FADE_MILLIS;
        alpha *= banner.alphaScale;

        Font font = Minecraft.getInstance().font;
        int width = g.guiWidth();
        int height = g.guiHeight();
        BannerDesign d = banner.design;
        Texte tex = banner.texte;
        tex.pruefen(d, banner, font);
        if (d.background == Background.TITLE) return renderTitle(g, banner, age, offsetY, tex);
        int colour = tex.farbe;
        float scale = clamp(d.scale, 0.3f, 4.0f);
        Shape shape = d.shape == null ? Shape.RECTANGLE : d.shape;
        Align align = d.align == null ? Align.CENTER : d.align;
        int padding = Math.clamp(d.padding, 0, 60);

        // ---- Texts and sizes ----
        //
        // The styles are placed as control characters before the text. The game reads them when
        // drawing and when measuring alike - bold is one pixel wider per character,
        // and the panel needs exactly this width
        String head = tex.head;
        String value = tex.value;
        String tier = tex.tier;
        float hs = clamp(d.headlineSize, 0.5f, 6.0f) * scale;
        float vs = clamp(d.valueSize, 0.5f, 6.0f) * scale;
        float ts = Math.max(0.8f, scale);
        String byline = banner.byline;
        float bs = Math.max(0.7f, scale * 0.7f);

        // ---- The chest, when it is its turn ----
        //
        // It is drawn before everything else and outside the panel: it
        // does not belong to the text but precedes it.
        boolean kiste = d.animation == Animation.CHEST;
        float itemAuf = 1.0f;
        float nameAuf = 1.0f;
        boolean zeigeWert = true;
        if (kiste) {
            // Before bursting only the chest, after that the item
            if (age < CHEST_ITEM) {
                itemAuf = 0f;
            } else {
                // Shoot out and fall back: first beyond the target size,
                // then settle onto it
                float t = Math.min(1.0f, (age - CHEST_ITEM) / 320f);
                itemAuf = t < 0.6f ? t / 0.6f * 1.35f : 1.35f - (t - 0.6f) / 0.4f * 0.35f;
            }
            nameAuf = age < CHEST_NAME ? 0f
                    : Math.min(1.0f, (age - CHEST_NAME) / 260f);
            zeigeWert = age >= CHEST_VALUE;
        }

        float pop = 1.0f;
        if (d.animation == Animation.POP) {
            float progress = Math.min(1.0f, age / (float) POP_MILLIS);
            pop = progress < 0.6f ? 0.4f + progress : 1.3f - (progress - 0.6f) * 0.75f;
        }
        String shownHead = head;
        boolean typing = false;
        if (d.animation == Animation.TYPEWRITER) {
            // Only the visible text is shortened, the control characters stay -
            // otherwise the style is lost in the middle of typing
            int laenge = head.length() - tex.headStyle.length();
            float progress = Math.min(1.0f, age / (float) TYPE_MILLIS);
            int shown = Math.min(laenge, Math.round(laenge * progress));
            shownHead = tex.tippen(shown, progress < 1.0f);
            typing = progress < 1.0f;
        }

        int headW = (int) (tex.headBreite * hs * pop);
        int headH = (int) (10 * hs * pop);
        int bylineW = byline.isEmpty() ? 0 : (int) (tex.bylineBreite * bs);
        int bylineH = byline.isEmpty() ? 0 : (int) (10 * bs);
        int valueW = value.isEmpty() ? 0 : (int) (tex.valueBreite * vs);
        int valueH = value.isEmpty() ? 0 : (int) (10 * vs);
        int tierW = tier.isEmpty() ? 0 : (int) (tex.tierBreite * ts);
        int tierH = tier.isEmpty() ? 0 : (int) (10 * ts);
        int iconSize = d.icon == Icon.NONE || banner.icon == null ? 0 : (int) (16 * clamp(d.iconScale, 0.5f, 6.0f) * scale);
        int gap = (int) (4 * scale);
        boolean iconBeside = (d.icon == Icon.LEFT || d.icon == Icon.RIGHT) && iconSize > 0;

        // The text block: headline, (image), value, tier one below the other
        int textW = Math.max(Math.max(headW, bylineW), Math.max(valueW, tierW));
        int textH = (bylineH > 0 ? bylineH + gap / 2 : 0) + headH + (valueH > 0 ? gap + valueH : 0) + (tierH > 0 ? gap + tierH : 0);
        int blockW;
        int blockH;
        if (d.icon == Icon.MIDDLE && iconSize > 0) {
            blockW = Math.max(textW, iconSize);
            blockH = textH + gap + iconSize;
        } else if (iconBeside) {
            blockW = iconSize + gap * 2 + textW;
            blockH = Math.max(textH, iconSize);
        } else {
            blockW = textW;
            blockH = textH;
        }
        int accentPad = d.accent == Accent.LEFT_BAR ? (int) (6 * scale) : d.accent == Accent.DOT ? (int) (8 * scale) : 0;
        int boxW = blockW + padding * 2 + accentPad;
        int boxH = blockH + padding * 2;

        // ---- Position ----
        //
        // Across the full width there is no rounding: an oval that fills the
        // screen is no longer a shape but an accident
        boolean fullWidth = d.anchor == Anchor.BAND || d.anchor == Anchor.TOP;
        Shape umriss = fullWidth ? Shape.RECTANGLE : shape;

        // Round shapes need more space than a rectangle: in the corner of an oval there
        // is no room, and without extra padding the text would stick out over the edge
        if (umriss == Shape.OVAL || umriss == Shape.DIAMOND) {
            boxW = (int) (boxW * 1.45f);
            boxH = (int) (boxH * 1.35f);
        }

        int cx;
        int cy;
        switch (d.anchor) {
            case CENTER -> {
                cx = width / 2;
                cy = height / 2;
            }
            case HOTBAR -> {
                cx = width / 2;
                cy = (int) (height * 0.62f);
            }
            case BAND -> {
                cx = width / 2;
                cy = height / 4 + boxH / 2;
            }
            case TOP -> {
                cx = width / 2;
                cy = boxH / 2 + 4;
            }
            case RIGHT_EDGE -> {
                cx = width - boxW / 2;
                cy = height / 3 + boxH / 2;
            }
            default -> {
                cx = (int) (width * clamp(d.x, 0f, 1f));
                cy = (int) (height * clamp(d.y, 0f, 1f));
            }
        }

        // Stacked: each further one sits below the previous one
        cy += offsetY;

        float slide = Math.min(1.0f, age / (float) SLIDE_MILLIS);
        if (d.animation == Animation.SLIDE_RIGHT) cx += (int) ((1.0f - slide) * (width - cx + boxW));
        if (d.animation == Animation.SLIDE_LEFT) cx -= (int) ((1.0f - slide) * (cx + boxW));
        if (d.animation == Animation.DROP) cy -= (int) ((1.0f - slide) * (cy + boxH));
        if (d.animation == Animation.RISE) cy += (int) ((1.0f - slide) * (height - cy + boxH));

        int left = fullWidth ? 0 : cx - boxW / 2;
        int right = fullWidth ? width : cx + boxW / 2;
        int top = cy - boxH / 2;
        int bottom = cy + boxH / 2;
        int radius = Math.clamp(d.cornerRadius, 0, 64);
        banner.rx0 = left;
        banner.ry0 = top;
        banner.rx1 = right;
        banner.ry1 = bottom;
        banner.rectKnown = true;

        // ---- Background and frame ----
        if (d.animation == Animation.FLASH && age < FLASH_MILLIS) {
            g.fill(0, 0, width, height, argb((1.0f - age / (float) FLASH_MILLIS) * 0.45f, colour));
        }
        float bgAlpha = alpha * clamp(d.backgroundAlpha, 0f, 1f);
        switch (d.background) {
            case BOX -> fillShape(g, umriss, left, top, right, bottom, radius,
                    argb(bgAlpha, 0x101010), argb(bgAlpha, 0x101010));
            case FILL -> fillShape(g, umriss, left, top, right, bottom, radius,
                    argb(bgAlpha, colour), argb(bgAlpha, colour));
            case GRADIENT -> fillShape(g, umriss, left, top, right, bottom, radius,
                    argb(bgAlpha, colour), argb(bgAlpha, 0x101010));
            case SPLIT -> {
                int mid = left + (right - left) * 3 / 5;
                fillShape(g, umriss, left, top, right, bottom, radius,
                        argb(bgAlpha, 0x101010), argb(bgAlpha, 0x101010));
                // The right half lies on top and is clipped to the shape,
                // so that it does not stick out over the edge on an oval
                fillShapeClipped(g, umriss, left, top, right, bottom, radius, mid, right,
                        argb(bgAlpha, colour), argb(bgAlpha, colour));
            }
            default -> {
            }
        }
        int frameColour = argb(alpha, colour);
        switch (d.frame) {
            case SINGLE -> strokeShape(g, umriss, left, top, right, bottom, radius, 2, frameColour);
            case THICK -> strokeShape(g, umriss, left, top, right, bottom, radius,
                    Math.max(3, (int) (4 * scale)), frameColour);
            case DOUBLE -> {
                strokeShape(g, umriss, left, top, right, bottom, radius, 1, frameColour);
                strokeShape(g, umriss, left + 4, top + 4, right - 4, bottom - 4,
                        Math.max(0, radius - 2), 1, argb(alpha, 0xFFFFFF));
            }
            case CORNERS -> corners(g, left, top, right, bottom,
                    Math.max(6, (int) (10 * scale)), Math.max(1, (int) (2 * scale)), frameColour);
            default -> {
            }
        }
        if (d.accent == Accent.EDGES) {
            g.fill(left, top, right, top + 1, argb(alpha, colour));
            g.fill(left, bottom - 1, right, bottom, argb(alpha, colour));
        }
        if (d.accent == Accent.LEFT_BAR) g.fill(left, top, left + (int) (3 * scale) + 1, bottom, argb(alpha, colour));

        // The chest: wobbles, grows, bursts. Drawn on top of the panel, so that
        // it does not disappear behind its background
        if (kiste && age < CHEST_BURST + 220L) {
            drawChest(g, d.chest, cx, cy - boxH / 4, scale, age, alpha);
        }

        // ---- Content ----
        int contentLeft = left + (boxW - blockW - accentPad) / 2 + accentPad + ((right - left) - boxW) / 2;
        int textLeft = contentLeft;
        int textTop = top + (boxH - blockH) / 2;
        if (iconBeside) {
            int gezeigt = Math.round(iconSize * itemAuf);
            int iconLeft = d.icon == Icon.LEFT ? contentLeft : contentLeft + textW + gap * 2;
            if (gezeigt > 0) {
                drawIcon(g, banner.icon, iconLeft + (iconSize - gezeigt) / 2,
                        top + (boxH - gezeigt) / 2, gezeigt);
            }
            textLeft = d.icon == Icon.LEFT ? contentLeft + iconSize + gap * 2 : contentLeft;
            textTop = top + (boxH - textH) / 2;
        }
        int headCentre = lineCentre(align, textLeft, textW, headW);
        int bylineSpace = bylineH > 0 ? bylineH + gap / 2 : 0;
        if (d.accent == Accent.DOT) {
            int dot = Math.max(3, (int) (4 * scale));
            int dotY = textTop + bylineSpace + headH / 2;
            g.fill(textLeft - accentPad, dotY - dot / 2, textLeft - accentPad + dot, dotY + dot / 2, argb(alpha, colour));
        }

        int y = textTop;
        if (bylineH > 0 && !typing) {
            drawText(g, font, byline, lineCentre(align, textLeft, textW, bylineW), y, bs,
                    0xAAAAAA, TextEffect.PLAIN, alpha, colour);
        }
        y += bylineSpace;
        if (nameAuf > 0f) {
            // Slide in from the left while becoming clear. For all other
            // animations nameAuf is one, so nothing changes there
            int versatz = Math.round((1.0f - nameAuf) * -60 * scale);
            drawText(g, font, shownHead, headCentre + versatz, y, hs * pop,
                    textColour(d.headlineColour, colour), d.textEffect,
                    alpha * nameAuf, colour);
        }
        y += headH;

        if (d.accent == Accent.UNDERLINE || d.accent == Accent.SWEEP) {
            int half = headW / 2 + (int) (6 * scale);
            if (d.accent == Accent.SWEEP) half = (int) (half * Math.min(1.0f, age / (float) SWEEP_MILLIS));
            g.fill(headCentre - half, y + 1, headCentre + half, y + 1 + Math.max(1, (int) (2 * scale)), argb(alpha, colour));
        }
        if (d.icon == Icon.MIDDLE && iconSize > 0) {
            y += gap;
            // With the chest, the item shoots out instead of just standing there
            int gezeigt = Math.round(iconSize * itemAuf);
            if (gezeigt > 0) {
                drawIcon(g, banner.icon, lineCentre(align, textLeft, textW, iconSize) - gezeigt / 2,
                        y + (iconSize - gezeigt) / 2, gezeigt);
            }
            y += iconSize;
        }
        if (valueH > 0 && !typing && zeigeWert) {
            y += gap;
            if (d.accent == Accent.DIVIDER) {
                int half = textW / 2 + (int) (6 * scale);
                int mitte = textLeft + textW / 2;
                g.fill(mitte - half, y - gap / 2, mitte + half, y - gap / 2 + 1, argb(alpha, colour));
            }
            int valueX = lineCentre(align, textLeft, textW, valueW);
            if (d.background == Background.SPLIT) valueX = left + (right - left) * 4 / 5;
            drawText(g, font, value, valueX, y, vs, textColour(d.valueColour, colour), d.textEffect, alpha, colour);
            y += valueH;
        }
        if (tierH > 0) {
            y += gap;
            drawText(g, font, tier, lineCentre(align, textLeft, textW, tierW), y, ts,
                    0xAAAAAA, TextEffect.PLAIN, alpha, colour);
        }
        return boxH;
    }

    /**
     * A banner like the game's titles (/title) - this is how Feesh shows its finds.
     *
     * It is drawn with the call the game uses for its own titles
     * ({@code textWithBackdrop}): behind each line a dark strip with the dimming you choose
     * in the accessibility settings, the text with a shadow. Plus the game's dimensions
     * (Gui.extractTitle): the center of the screen, the upper line from ten font pixels above it, the
     * lower one from five below - both in the font size of the line -, and after 2 seconds half a
     * second of linear fading out. Four times and twice as large are the game's defaults; the design
     * may change them.
     *
     * The lower line is the value, and if that is missing, who caught it. Whoever sets the design that way
     * ({@link BannerDesign#nameAbove}) gets the catcher above the name instead, in the same font
     * and with the same spacing as otherwise below it; the value then stays at the bottom. The design's tier, shape, frame, accent,
     * image and animation do not exist here: the game does not have them for its titles either.
     *
     * @return the height the banner occupies - for those that sit below it
     */
    private static int renderTitle(GuiGraphicsExtractor g, Shown banner, long age, int offsetY, Texte tex) {
        BannerDesign d = banner.design;
        Font font = Minecraft.getInstance().font;
        int colour = tex.farbe;
        float scale = clamp(d.scale, 0.3f, 4.0f);

        long fadeStart = banner.displayMillis - TITLE_FADE_MILLIS;
        float alpha = age > fadeStart ? 1.0f - (age - fadeStart) / (float) TITLE_FADE_MILLIS : 1.0f;
        int a = Math.clamp((int) (alpha * 255), 0, 255);
        if (a <= 0) return 0;

        // The lines (head, below, above) are built ready in texts
        String head = tex.head;
        String sub = tex.unten;
        String above = tex.oben;
        float hs = clamp(d.headlineSize, 0.5f, 6.0f) * scale;
        float vs = clamp(d.valueSize, 0.5f, 6.0f) * scale;
        // The catcher above: between the bottom edge of its line and the top edge of the name there is the same
        // visible distance as at the bottom between name and line - five pixels of the small font plus two of the
        // large one (the letters of the name are eight pixels high, not nine, and end two pixels above the center)
        float aboveGap = 5f * vs + 2f * hs;

        int cx;
        int cy;
        if (d.anchor == Anchor.FREE) {
            cx = (int) (g.guiWidth() * clamp(d.x, 0f, 1f));
            cy = (int) (g.guiHeight() * clamp(d.y, 0f, 1f));
        } else {
            cx = g.guiWidth() / 2;
            cy = g.guiHeight() / 2;
        }
        cy += offsetY;

        // Keep it on screen: if the block is high up or low down, this pushes it back a bit instead of
        // cutting off the line above the name or the one below it. In a small window the position is a
        // fraction of the height, but the font has a fixed size - without this the catcher would stick out at the top
        float topExtent = 10f * hs + (above.isEmpty() ? 0f : aboveGap + 9f * vs);
        float bottomExtent = sub.isEmpty() ? 0f : 14f * vs;
        float lowest = topExtent + 2f;
        float highest = g.guiHeight() - bottomExtent - 2f;
        if (lowest <= highest) cy = Math.round(Math.clamp((float) cy, lowest, highest));

        // White with the opacity: the color of the name is in the text itself, just as with the game's title
        int white = (a << 24) | 0xFFFFFF;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);

        g.pose().pushMatrix();
        g.pose().scale(hs, hs);
        int headRgb = textColour(d.headlineColour, colour);
        Component headText = tex.kopfZeile.holen(head, headRgb, font);
        int headWidth = tex.kopfZeile.breite;
        g.textWithBackdrop(font, headText, -headWidth / 2, -10, headWidth, white);
        g.pose().popMatrix();

        if (!sub.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().scale(vs, vs);
            int valueRgb = textColour(d.valueColour, colour);
            Component subText = tex.untenZeile.holen(sub, valueRgb, font);
            int subWidth = tex.untenZeile.breite;
            g.textWithBackdrop(font, subText, -subWidth / 2, 5, subWidth, white);
            g.pose().popMatrix();
        }

        if (!above.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().scale(vs, vs);
            int nameRgb = textColour(d.valueColour, colour);
            Component aboveText = tex.obenZeile.holen(above, nameRgb, font);
            int aboveWidth = tex.obenZeile.breite;
            int aboveY = Math.round((-10f * hs - aboveGap - 9f * vs) / vs);
            g.textWithBackdrop(font, aboveText, -aboveWidth / 2, aboveY, aboveWidth, white);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
        int extra = above.isEmpty() ? 0 : (int) (9f * vs + aboveGap);
        return (int) (12 * hs + Math.max(4 * hs, sub.isEmpty() ? 0f : 16 * vs)) + extra;
    }

    /**
     * The chest that pops open.
     *
     * Three phases in one: it grows, trembles briefly - the closer the
     * bursting, the stronger - and then falls apart by quickly
     * inflating and vanishing. An ordinary chest is drawn; no image
     * of its own is needed for this, and a familiar thing feels more
     * trustworthy than a painted one anyway.
     */
    private static void drawChest(GuiGraphicsExtractor g, BannerDesign.Chest art,
                                  int cx, int cy, float scale, long age, float alpha) {
        // Grow longer, matching the longer suspense before
        float wachsen = Math.min(1.0f, age / 700f);
        float groesse = 48f * scale * wachsen;
        float deckkraft = alpha;

        if (age >= CHEST_BURST) {
            // Falling apart: quickly bigger and becoming transparent
            float t = Math.min(1.0f, (age - CHEST_BURST) / 220f);
            groesse = 48f * scale * (1.0f + t * 1.6f);
            deckkraft = alpha * (1.0f - t);
        }
        if (deckkraft <= 0.01f || groesse < 1f) return;

        // Trembling: increases the closer the bursting comes
        int ruettel = 0;
        if (age < CHEST_BURST) {
            // To the fourth power instead of the second: with a two-second build-up the
            // trembling would otherwise start far too early and be there half the time. This way
            // the chest stays calm for a long time and only starts to shake at the end
            float naehe = Math.min(1.0f, age / (float) CHEST_BURST);
            float staerke = naehe * naehe * naehe * naehe * 5f * scale;
            ruettel = Math.round((float) Math.sin(age / 26.0) * staerke);
        }

        // What the design wants. If the game does not know the ID - for instance after a
        // rename -, the ender chest remains as a fallback
        // Build the item once per ID (registry lookup, new strings and a new stack every frame are unnecessary)
        String kennung = art == null ? "ender_chest" : art.item;
        if (truheStueck == null || truheKennung != kennung) {
            net.minecraft.world.item.Item gewaehlt = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.Identifier.tryParse("minecraft:" + kennung))
                    .orElse(net.minecraft.world.item.Items.ENDER_CHEST);
            truheStueck = new ItemStack(gewaehlt);
            truheKennung = kennung;
        }
        ItemStack truhe = truheStueck;
        int kante = Math.round(groesse);
        float s = kante / 16f;
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        g.fakeItem(truhe, Math.round((cx + ruettel - kante / 2f) / s),
                Math.round((cy - kante / 2f) / s));
        g.pose().popMatrix();

        // A bright glow at the moment of bursting
        if (age >= CHEST_BURST - 60 && age < CHEST_BURST + 160) {
            float t = Math.abs(age - CHEST_BURST) / 160f;
            float hell = Math.max(0f, 1.0f - t) * 0.5f * alpha;
            int r = Math.round(groesse * 0.9f);
            g.fill(cx - r, cy - r, cx + r, cy + r, argb(hell, 0xFFFFAA));
        }
    }

    // ---- Shapes ----

    /**
     * How wide the shape is in this screen row.
     *
     * Row by row, because the game can only fill rectangles: an oval is nothing
     * but a hundred rectangles of different widths on top of each other. That costs as
     * much as a hundred rectangles - that is, nothing - and needs no image files of its own,
     * which would have to be re-stretched for every banner size.
     *
     * @param out receives start and end, measured from the left edge
     * @return false if this row carries nothing at all - at the top and bottom of the oval
     */
    private static boolean span(Shape shape, int w, int h, int y, int radius, int[] out) {
        out[0] = 0;
        out[1] = w;
        if (w <= 0 || h <= 0 || y < 0 || y >= h) return false;
        if (shape == Shape.OVAL || shape == Shape.DIAMOND) {
            double b = h / 2.0;
            double a = w / 2.0;
            double dy = Math.abs((y + 0.5) - b);
            double halb = shape == Shape.OVAL
                    ? a * Math.sqrt(Math.max(0.0, 1.0 - (dy * dy) / (b * b)))
                    : a * (1.0 - dy / b);
            if (halb <= 0.5) return false;
            out[0] = (int) Math.round(a - halb);
            out[1] = (int) Math.round(a + halb);
        } else if (shape == Shape.PILL || shape == Shape.ROUNDED || shape == Shape.CUT) {
            int r = shape == Shape.PILL ? h / 2 : Math.max(0, Math.min(radius, Math.min(w, h) / 2));
            int dy = Math.min(y, h - 1 - y);
            if (dy < r) {
                int einzug;
                if (shape == Shape.CUT) {
                    einzug = r - dy;
                } else {
                    double k = r - dy - 0.5;
                    einzug = (int) Math.round(r - Math.sqrt(Math.max(0.0, (double) r * r - k * k)));
                }
                out[0] = einzug;
                out[1] = w - einzug;
            }
        }
        return out[1] > out[0];
    }

    /** Fill the shape, in one color at the top and the other at the bottom */
    private static void fillShape(GuiGraphicsExtractor g, Shape shape, int left, int top, int right, int bottom,
                                  int radius, int colourTop, int colourBottom) {
        fillShapeClipped(g, shape, left, top, right, bottom, radius, left, right, colourTop, colourBottom);
    }

    /** The same, but only between two vertical cuts - for the split background */
    private static void fillShapeClipped(GuiGraphicsExtractor g, Shape shape, int left, int top, int right, int bottom,
                                         int radius, int clipLeft, int clipRight, int colourTop, int colourBottom) {
        int w = right - left;
        int h = bottom - top;
        if (w <= 0 || h <= 0) return;
        if (shape == Shape.RECTANGLE && colourTop == colourBottom) {
            g.fill(Math.max(left, clipLeft), top, Math.min(right, clipRight), bottom, colourTop);
            return;
        }
        int[] s = SPAN_A;
        for (int y = 0; y < h; y++) {
            if (!span(shape, w, h, y, radius, s)) continue;
            int x0 = Math.max(left + s[0], clipLeft);
            int x1 = Math.min(left + s[1], clipRight);
            if (x1 <= x0) continue;
            g.fill(x0, top + y, x1, top + y + 1,
                    blend(colourTop, colourBottom, h == 1 ? 0f : y / (float) (h - 1)));
        }
    }

    /**
     * Trace the outline.
     *
     * The shape is drawn once large and once smaller by the line width;
     * what remains is the ring in between. This way the edge is right for every shape, without
     * a separate calculation for oval, diamond and rounded corner.
     */
    private static void strokeShape(GuiGraphicsExtractor g, Shape shape, int left, int top, int right, int bottom,
                                    int radius, int thick, int colour) {
        int w = right - left;
        int h = bottom - top;
        if (w <= 0 || h <= 0) return;
        int t = Math.max(1, thick);
        if (shape == Shape.RECTANGLE) {
            frame(g, left, top, right, bottom, t, colour);
            return;
        }
        int[] aussen = SPAN_A;
        int[] innen = SPAN_B;
        for (int y = 0; y < h; y++) {
            if (!span(shape, w, h, y, radius, aussen)) continue;
            boolean hatInnen = y >= t && y < h - t
                    && span(shape, w - 2 * t, h - 2 * t, y - t, Math.max(0, radius - t), innen);
            if (!hatInnen) {
                g.fill(left + aussen[0], top + y, left + aussen[1], top + y + 1, colour);
                continue;
            }
            int i0 = Math.max(aussen[0], t + innen[0]);
            int i1 = Math.min(aussen[1], t + innen[1]);
            if (i0 > aussen[0]) g.fill(left + aussen[0], top + y, left + i0, top + y + 1, colour);
            if (i1 < aussen[1]) g.fill(left + i1, top + y, left + aussen[1], top + y + 1, colour);
        }
    }

    /** Four angles in the corners - framed, but not locked in */
    private static void corners(GuiGraphicsExtractor g, int left, int top, int right, int bottom,
                                int length, int thick, int colour) {
        int l = Math.min(length, Math.min(right - left, bottom - top) / 2);
        g.fill(left, top, left + l, top + thick, colour);
        g.fill(left, top, left + thick, top + l, colour);
        g.fill(right - l, top, right, top + thick, colour);
        g.fill(right - thick, top, right, top + l, colour);
        g.fill(left, bottom - thick, left + l, bottom, colour);
        g.fill(left, bottom - l, left + thick, bottom, colour);
        g.fill(right - l, bottom - thick, right, bottom, colour);
        g.fill(right - thick, bottom - l, right, bottom, colour);
    }

    // ---- Helpers ----

    /** The control characters for the chosen styles, for example "§l§n" */
    private static String style(boolean bold, boolean italic, boolean underline, boolean strike) {
        StringBuilder out = new StringBuilder(8);
        if (bold) out.append("§l");
        if (italic) out.append("§o");
        if (underline) out.append("§n");
        if (strike) out.append("§m");
        return out.toString();
    }

    /** Where the center of this line is, depending on the alignment */
    private static int lineCentre(Align align, int textLeft, int textW, int lineW) {
        return switch (align) {
            case LEFT -> textLeft + lineW / 2;
            case RIGHT -> textLeft + textW - lineW / 2;
            default -> textLeft + textW / 2;
        };
    }

    private static int textColour(TextColour choice, int accent) {
        return switch (choice) {
            case WHITE -> 0xFFFFFF;
            case DARK -> 0x101010;
            case GREY -> 0xAAAAAA;
            default -> accent;
        };
    }

    private static void drawIcon(GuiGraphicsExtractor g, ItemStack icon, int x, int y, int size) {
        if (icon == null) return;
        float s = size / 16f;
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        g.fakeItem(icon, (int) (x / s), (int) (y / s));
        g.pose().popMatrix();
    }

    private static void drawText(GuiGraphicsExtractor g, Font font, String text, int centreX, int y, float size,
                                 int rgb, TextEffect effect, float alpha, int accent) {
        if (text == null || text.isEmpty()) return;
        int colour = argb(alpha, rgb);
        int x = (int) (centreX / size) - com.shokiteufel.shokimod.util.TextCache.breite(font, text) / 2;
        int sy = (int) (y / size);

        g.pose().pushMatrix();
        g.pose().scale(size, size);
        switch (effect) {
            case OUTLINE -> {
                int edge = argb(alpha, 0x000000);
                g.text(font, text, x - 1, sy, edge, false);
                g.text(font, text, x + 1, sy, edge, false);
                g.text(font, text, x, sy - 1, edge, false);
                g.text(font, text, x, sy + 1, edge, false);
                g.text(font, text, x, sy, colour, false);
            }
            case GLOW -> {
                int haze = argb(alpha * 0.28f, accent);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        if (dx != 0 || dy != 0) g.text(font, text, x + dx, sy + dy, haze, false);
                    }
                }
                g.text(font, text, x, sy, colour, false);
            }
            case SHADOW -> g.text(font, text, x, sy, colour, true);
            default -> g.text(font, text, x, sy, colour, false);
        }
        g.pose().popMatrix();
    }

    private static void frame(GuiGraphicsExtractor g, int left, int top, int right, int bottom, int thick, int colour) {
        g.fill(left, top, right, top + thick, colour);
        g.fill(left, bottom - thick, right, bottom, colour);
        g.fill(left, top, left + thick, bottom, colour);
        g.fill(right - thick, top, right, bottom, colour);
    }

    /** "FFD700", "#ffd700" or the text of the color picker - empty or unreadable means: color of the tier */
    public static int parseColour(String text, int fallback) {
        return com.shokiteufel.shokimod.data.ColourText.rgb(text, fallback);
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static int argb(float alpha, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Mix two colors, with opacity - for the soft gradient */
    private static int blend(int a, int b, float t) {
        if (a == b) return a;
        float k = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = (a >> shift) & 0xFF;
            int cb = (b >> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * k) << shift;
        }
        return out;
    }
}
