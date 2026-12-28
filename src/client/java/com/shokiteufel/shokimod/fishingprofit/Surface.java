package com.shokiteufel.shokimod.fishingprofit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The drawing tools of the window: rectangles, text, buttons, scrolling lists, a selection list and a text field.
 *
 * <p>Everything is drawn anew in every frame, and whatever can be clicked is registered while it is drawn. So there is no second list of buttons that could get out of step with
 * the picture. It draws onto a {@link Painter}, so a test can paint the window into an image without the game.
 */
abstract class Surface {

    public interface Painter {
        void fill(int x1, int y1, int x2, int y2, int colour);

        void text(String text, int x, int y, int colour);

        int width(String text);

        /** An item of 16 by 16: "minecraft:hopper" for one of the game, otherwise SkyBlock's ID */
        default void item(String icon, int x, int y) {
            item(icon, x, y, 16);
        }

        /** The same in another size */
        void item(String icon, int x, int y, int size);

        void clip(int x1, int y1, int x2, int y2);

        void unclip();
    }

    /** What a key means here. Which number the game gives it is not known in this class: those numbers changed with 26.3 */
    public enum Key {
        ESCAPE, ENTER, BACKSPACE, DELETE, OTHER
    }

    static final int BACK = 0xF211141A, PANEL = 0xFF1A1E26, STRIPE = 0xFF1E232C, HOVER = 0xFF2A3340, PICKED = 0xFF0B3A57, FIELD = 0xFF272D38, LINE = 0xFF2E3542;
    static final int TEXT = 0xFFE6EAF0, MUTED = 0xFF8A95A6, ACCENT = 0xFF38BDF8, ACCENT_DARK = 0xFF0369A1, GOOD = 0xFF4ADE80, WARN = 0xFFFBBF24, GOLD = 0xFFFFC94D, DONE = 0xFF166534, DONE_HOVER = 0xFF1C7A40;
    static final int ROW = 12;

    private record Zone(int x1, int y1, int x2, int y2, Runnable left, Runnable right) {
    }

    private record Area(String key, int x1, int y1, int x2, int y2) {
    }

    /** A line of a choice list with a picture and a note on the right */
    record Pick(String icon, String label, String note, boolean chosen, Runnable take) {
    }

    private static final int PICK_ROW = 18;

    /** A list of choices over everything else */
    private static final class Popup {
        int x, y;
        List<Pick> picks;
        List<String> options;
        String chosen;
        Consumer<String> pick;
    }

    private static final class Edit {
        String key;
        String text;
        /** Typing over the old value: the first key replaces it */
        boolean fresh = true;
        Consumer<String> done;
        boolean live;
    }

    protected Painter c;
    protected int mouseX, mouseY;
    private final List<Zone> zones = new ArrayList<>();
    private final List<Area> areas = new ArrayList<>();
    private final Map<String, Integer> scrolled = new HashMap<>();
    private final Map<String, Integer> most = new HashMap<>();
    private final Deque<int[]> clips = new ArrayDeque<>();
    private List<String> tip = List.of();
    private Popup popup;
    private Edit edit;

    // ------------------------------------------------------------------ a frame

    /** Draws everything; @return what the mouse points at, for the game's own tooltip */
    public final List<String> frame(Painter painter, int x, int y, int width, int height) {
        c = painter;
        mouseX = x;
        mouseY = y;
        zones.clear();
        areas.clear();
        tip = List.of();
        // Under an open selection nothing reacts
        if (popup != null) mouseX = mouseY = -1;
        content(width, height);
        mouseX = x;
        mouseY = y;
        if (popup != null) drawPopup(width, height);
        return tip;
    }

    protected abstract void content(int width, int height);

    // ------------------------------------------------------------------ input

    /** @param right the right button; false is the left one, and no other button gets here */
    public final boolean mouse(double x, double y, boolean right) {
        commit();
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone zone = zones.get(i);
            if (x < zone.x1 || x >= zone.x2 || y < zone.y1 || y >= zone.y2) continue;
            Runnable act = right ? zone.right : zone.left;
            if (act == null) continue;
            act.run();
            return true;
        }
        boolean open = popup != null;
        popup = null;
        return open;
    }

    public final boolean scroll(double x, double y, double amount) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area area = areas.get(i);
            if (x < area.x1 || x >= area.x2 || y < area.y1 || y >= area.y2) continue;
            int to = scrolled.getOrDefault(area.key, 0) - (int) Math.round(amount * ROW * 3);
            scrolled.put(area.key, Math.clamp(to, 0, most.getOrDefault(area.key, 0)));
            return true;
        }
        return false;
    }

    /** @return whether the key was used; Escape closes a selection or a field first and only then the window */
    public final boolean press(Key key) {
        if (popup != null && key == Key.ESCAPE) {
            popup = null;
            return true;
        }
        if (edit == null) return false;
        switch (key) {
            case ESCAPE -> edit = null;
            case ENTER -> commit();
            case BACKSPACE -> type(edit.fresh || edit.text.isEmpty() ? "" : edit.text.substring(0, edit.text.length() - 1));
            case DELETE -> type("");
            case OTHER -> {
            }
        }
        return true;
    }

    public final boolean write(String character) {
        if (edit == null || character.isEmpty() || character.charAt(0) < ' ' || edit.text.length() > 40) return edit != null;
        type((edit.fresh ? "" : edit.text) + character);
        return true;
    }

    /** Is a field open that waits for characters? The game only sends them when it is told so */
    public final boolean typing() {
        return edit != null;
    }

    private void type(String text) {
        edit.text = text;
        edit.fresh = false;
        if (edit.live) edit.done.accept(text);
    }

    /** The window closes: what was typed still counts */
    public final void leave() {
        commit();
    }

    private void commit() {
        Edit done = edit;
        edit = null;
        if (done != null && !done.fresh && !done.live) done.done.accept(done.text);
    }

    // ------------------------------------------------------------------ pieces

    /** Does the mouse point at this, and is it not scrolled out of sight? */
    protected final boolean hover(int x1, int y1, int x2, int y2) {
        int[] clip = clips.peek();
        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2
                && (clip == null || mouseX >= clip[0] && mouseX < clip[2] && mouseY >= clip[1] && mouseY < clip[3]);
    }

    protected final void zone(int x1, int y1, int x2, int y2, Runnable left, Runnable right) {
        int[] clip = clips.peek();
        if (clip != null) {
            x1 = Math.max(x1, clip[0]);
            y1 = Math.max(y1, clip[1]);
            x2 = Math.min(x2, clip[2]);
            y2 = Math.min(y2, clip[3]);
        }
        if (x1 < x2 && y1 < y2) zones.add(new Zone(x1, y1, x2, y2, left, right));
    }

    protected final void tip(int x1, int y1, int x2, int y2, List<String> lines) {
        if (!lines.isEmpty() && hover(x1, y1, x2, y2)) tip = lines;
    }

    /** Shortens a text that does not fit, with dots at the end */
    protected final String fit(String text, int width) {
        if (c.width(text) <= width) return text;
        int end = text.length();
        while (end > 0 && c.width(text.substring(0, end) + "...") > width) end--;
        return text.substring(0, end).stripTrailing() + "...";
    }

    protected final void left(String text, int x, int y, int width, int colour) {
        c.text(fit(text, width), x, y, colour);
    }

    protected final void right(String text, int right, int y, int colour) {
        c.text(text, right - c.width(text), y, colour);
    }

    /** @return where the next button begins */
    protected final int button(String label, int x, int y, boolean on, List<String> help, Runnable left, Runnable right) {
        int x2 = x + c.width(label) + 10, y2 = y + 14;
        boolean over = hover(x, y, x2, y2);
        c.fill(x, y, x2, y2, on ? ACCENT_DARK : over ? HOVER : FIELD);
        c.fill(x, y2 - 1, x2, y2, on || over ? ACCENT : LINE);
        c.text(label, x + 5, y + 3, on || over ? 0xFFFFFFFF : TEXT);
        zone(x, y, x2, y2, left, right);
        tip(x, y, x2, y2, help);
        return x2 + 4;
    }

    /** A button that also says whether its job is done: green = yes, yellow = partly */
    protected final int check(String label, int x, int y, boolean done, boolean partly, List<String> help, Runnable left, Runnable right) {
        int x2 = x + c.width(label) + 10, y2 = y + 14;
        boolean over = hover(x, y, x2, y2);
        c.fill(x, y, x2, y2, done ? over ? DONE_HOVER : DONE : over ? HOVER : FIELD);
        c.fill(x, y2 - 1, x2, y2, done ? GOOD : partly ? WARN : over ? ACCENT : LINE);
        c.text(label, x + 5, y + 3, done ? 0xFFFFFFFF : partly ? WARN : TEXT);
        zone(x, y, x2, y2, left, right);
        tip(x, y, x2, y2, help);
        return x2 + 4;
    }

    static final int ICON = 20;

    /** An option as a picture: green while it is on, grey while it is off. "corner" is a short text in its lower right corner; @return where the next one begins */
    protected final int icon(String icon, String corner, int x, int y, boolean on, List<String> help, Runnable left, Runnable right) {
        int x2 = x + ICON + 2, y2 = y + ICON;
        boolean over = hover(x, y, x2, y2);
        c.fill(x, y, x2, y2, on ? over ? DONE_HOVER : DONE : over ? HOVER : FIELD);
        c.fill(x, y2 - 1, x2, y2, on ? GOOD : over ? ACCENT : LINE);
        c.item(icon, x + 3, y + 1);
        if (!corner.isEmpty()) {
            c.text(corner, x2 - c.width(corner), y2 - 9, 0xFF000000);
            c.text(corner, x2 - 1 - c.width(corner), y2 - 10, 0xFFFFFFFF);
        }
        zone(x, y, x2, y2, left, right);
        tip(x, y, x2, y2, help);
        return x2 + 3;
    }

    protected final int button(String label, int x, int y, boolean on, Runnable left) {
        return button(label, x, y, on, List.of(), left, null);
    }

    /** A box with a value that can be typed over */
    protected final void field(String key, String shown, int x, int y, int width, int colour, boolean live, Consumer<String> done, Runnable right) {
        boolean mine = edit != null && edit.key.equals(key);
        boolean over = hover(x, y, x + width, y + ROW - 1);
        c.fill(x, y, x + width, y + ROW - 1, mine ? PICKED : over ? HOVER : FIELD);
        if (mine) c.fill(x, y + ROW - 2, x + width, y + ROW - 1, ACCENT);
        String text = mine ? edit.text + (System.currentTimeMillis() / 500 % 2 == 0 && !edit.fresh ? "_" : "") : shown;
        if (live) left(text, x + 4, y + 2, width - 8, colour);
        else right(fit(text, width - 8), x + width - 4, y + 2, mine && edit.fresh ? ACCENT : colour);
        zone(x, y, x + width, y + ROW - 1, () -> {
            edit = new Edit();
            edit.key = key;
            edit.text = shown;
            edit.live = live;
            edit.done = done;
            if (live) {
                edit.fresh = false;
                // The hint in an empty search box is not a text to go on with
                edit.text = "";
                done.accept("");
            }
        }, right);
    }

    /** A box with a value that opens a list of choices */
    protected final void choice(String shown, List<String> options, int x, int y, int width, int colour, Consumer<String> pick, Runnable right) {
        boolean over = hover(x, y, x + width, y + ROW - 1);
        c.fill(x, y, x + width, y + ROW - 1, over ? HOVER : FIELD);
        c.text("v", x + width - 8, y + 1, MUTED);
        right(fit(shown, width - 16), x + width - 12, y + 2, colour);
        zone(x, y, x + width, y + ROW - 1, () -> {
            popup = new Popup();
            popup.x = x;
            popup.y = y + ROW;
            popup.options = options;
            popup.chosen = shown;
            popup.pick = pick;
            scrolled.put("popup", 0);
        }, right);
    }

    /** Opens a list with pictures at this place */
    protected final void picker(int x, int y, List<Pick> picks) {
        popup = new Popup();
        popup.x = x;
        popup.y = y;
        popup.picks = picks;
        scrolled.put("popup", 0);
    }

    private void drawPicks(Popup open, int width, int height) {
        int wide = 80;
        for (Pick pick : open.picks) wide = Math.max(wide, c.width(pick.label()) + c.width(pick.note()) + 40);
        int full = open.picks.size() * PICK_ROW + 4, tall = Math.min(full, Math.max(80, height - 20));
        int x = Math.clamp(open.x, 2, Math.max(2, width - wide - 4));
        int y = open.y + tall > height - 4 ? Math.max(4, height - 4 - tall) : open.y;
        c.fill(x - 1, y - 1, x + wide + 1, y + tall + 1, ACCENT);
        c.fill(x, y, x + wide, y + tall, PANEL);
        int at = begin("popup", x, y + 2, x + wide, y + tall - 2);
        for (Pick pick : open.picks) {
            // Lines outside the list are not drawn: their pictures would cost for nothing
            if (at + PICK_ROW > y && at < y + tall) {
                if (hover(x, at, x + wide, at + PICK_ROW)) c.fill(x, at, x + wide, at + PICK_ROW, HOVER);
                else if (pick.chosen()) c.fill(x, at, x + wide, at + PICK_ROW, PICKED);
                if (!pick.icon().isEmpty()) c.item(pick.icon(), x + 3, at + 1);
                c.text(pick.label(), x + 23, at + 5, pick.chosen() ? ACCENT : TEXT);
                c.text(pick.note(), x + wide - 6 - c.width(pick.note()), at + 5, MUTED);
                zone(x, Math.max(at, y), x + wide, Math.min(at + PICK_ROW, y + tall), () -> {
                    popup = null;
                    pick.take().run();
                }, null);
            }
            at += PICK_ROW;
        }
        end("popup", at);
    }

    private void drawPopup(int width, int height) {
        Popup open = popup;
        zones.clear();
        areas.clear();
        if (open.picks != null) {
            drawPicks(open, width, height);
            return;
        }
        int wide = 60;
        for (String option : open.options) wide = Math.max(wide, c.width(option) + 18);
        int full = open.options.size() * ROW + 4, tall = Math.min(full, Math.max(60, height - 40));
        int x = Math.clamp(open.x, 2, Math.max(2, width - wide - 4));
        int y = open.y + tall > height - 4 ? Math.max(4, height - 4 - tall) : open.y;
        c.fill(x - 1, y - 1, x + wide + 1, y + tall + 1, ACCENT);
        c.fill(x, y, x + wide, y + tall, PANEL);
        int at = begin("popup", x, y + 2, x + wide, y + tall - 2);
        for (String option : open.options) {
            boolean chosen = option.equals(open.chosen);
            if (hover(x, at, x + wide, at + ROW)) c.fill(x, at, x + wide, at + ROW, HOVER);
            else if (chosen) c.fill(x, at, x + wide, at + ROW, PICKED);
            c.text(option, x + 5, at + 2, chosen ? ACCENT : TEXT);
            zone(x, at, x + wide, at + ROW, () -> {
                popup = null;
                open.pick.accept(option);
            }, null);
            at += ROW;
        }
        end("popup", at);
    }

    // ------------------------------------------------------------------ scrolling

    /** Opens a scrolling part; @return the height at which its content begins right now */
    protected final int begin(String key, int x1, int y1, int x2, int y2) {
        areas.add(new Area(key, x1, y1, x2, y2));
        c.clip(x1, y1, x2, y2);
        clips.push(new int[] {x1, y1, x2, y2});
        return y1 - scrolled.getOrDefault(key, 0);
    }

    /** Closes it again; "bottom" is where the content ended */
    protected final void end(String key, int bottom) {
        int[] clip = clips.pop();
        c.unclip();
        int offset = scrolled.getOrDefault(key, 0), high = clip[3] - clip[1];
        int full = bottom + offset - clip[1], over = Math.max(0, full - high);
        most.put(key, over);
        if (offset > over) scrolled.put(key, over);
        if (over == 0) return;
        int bar = Math.max(10, high * high / full), at = clip[1] + (high - bar) * Math.min(offset, over) / over;
        c.fill(clip[2] - 2, clip[1], clip[2], clip[3], LINE);
        c.fill(clip[2] - 2, at, clip[2], at + bar, MUTED);
    }

    protected final void scrollToTop(String key) {
        scrolled.put(key, 0);
    }

    /** Is a line of this height inside the open scrolling part? What is not need not be drawn */
    protected final boolean visible(int y) {
        int[] clip = clips.peek();
        return clip == null || y + ROW > clip[1] && y < clip[3];
    }
}
