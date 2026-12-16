package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What of a menu has been read, and where to click for the rest. It clicks nothing itself: the slots it names light up, the player goes there.
 *
 * <p>"From" is the moment from which a page counts as read: 0 as long as something was never read, so that only the missing part lights up; the moment of opening once everything was
 * read before and the player wants it fresh.
 */
public final class MenuGuide {

    /** How a slot lights up: click it, it is done, or everything is done and the menu can be closed */
    public enum Mark {
        OPEN, DONE, LEAVE
    }

    public record Progress(int done, int total) {
        public boolean complete() {
            return total > 0 && done >= total;
        }
    }

    /** The stats whose sources can only be read from their list of flat bonuses */
    static final List<String> LISTS = List.of("Magic Find", "Tracking", "Hunting Fortune");
    private static final String ARROW = " ➜ ";
    /** The pages of the Bestiary with sea creatures on them: the ones below "Fishing", and those of three islands */
    private static final List<String> FISHING_PAGES = List.of("Fishing", "Lava", "Spooky Festival", "Fishing Festival", "Winter", "Backwater Bayou");
    private static final List<String> ISLAND_PAGES = List.of("Moonglade Marsh", "Torrhus Canyon", "Lotus Atoll");
    private static final Pattern PAGE = Pattern.compile("^\\((\\d+)/(\\d+)\\)\\s*(.+)$");
    private static final String MOUNTAIN = "Heart of the Mountain", FOREST = "Heart of the Forest", BAG = "Accessory Bag", ATTRIBUTES = "Attribute Menu";

    private MenuGuide() {
    }

    // ------------------------------------------------------------------ what is read

    public static Progress progress(View.Menu menu, CalcExport.Export export, Profile profile, long from) {
        CalcExport.Viewer viewer = export.viewer;
        if (menu == View.Menu.VIEWER) return new Progress(viewer == null || viewer.time < from ? 0 : viewer.parts().size(), CalcExport.VIEWER_PARTS);
        // What /pv already told need not be looked up in the menu; whoever opens it all the same wants it fresh
        if (from == 0 && viewer != null && switch (menu) {
            case ATTRIBUTES -> viewer.attributes != null;
            case ACCESSORIES -> viewer.accessories != null;
            case MOUNTAIN -> viewer.mountain != null;
            case FOREST -> viewer.forest != null;
            default -> false;
        }) return one(true);
        return switch (menu) {
            case STATS -> one(export.screens.entrySet().stream().anyMatch(e -> e.getValue().time >= from && e.getKey().contains("Equipment")));
            case ATTRIBUTES -> paged(export, ATTRIBUTES, from);
            case ACCESSORIES -> paged(export, BAG, from);
            case SOURCES -> new Progress((int) LISTS.stream().filter(stat -> listRead(export, stat, from)).count(), LISTS.size());
            case PERKS -> new Progress((eventRead(export, from) ? 1 : 0) + (iceRead(export, from) ? 1 : 0), 2);
            case MOUNTAIN -> one(perkSeen(export, MOUNTAIN, "subterranean fisher", from));
            case FOREST -> new Progress((perkSeen(export, FOREST, "hunter's luck", from) ? 1 : 0) + (perkSeen(export, FOREST, "fisher", from) ? 1 : 0), 2);
            case BESTIARY -> bestiary(export, profile, from);
            case VIEWER -> one(false);
        };
    }

    private static Progress one(boolean done) {
        return new Progress(done ? 1 : 0, 1);
    }

    private static Progress paged(CalcExport.Export export, String title, long from) {
        Profile.Pages pages = Profile.pages(export, title, from);
        return new Progress(pages.read(), pages.total());
    }

    private static boolean listRead(CalcExport.Export export, String stat, long from) {
        return Profile.pages(export, stat + ARROW + "Flat Bonuses", from).complete();
    }

    private static boolean seen(CalcExport.Export export, String part, long from) {
        return export.screens.entrySet().stream().anyMatch(e -> e.getValue().time >= from && e.getKey().contains(part));
    }

    private static boolean eventRead(CalcExport.Export export, long from) {
        return seen(export, "Tasks" + ARROW + "Event", from);
    }

    private static boolean iceRead(CalcExport.Export export, long from) {
        return from == 0 && export.viewer != null && !export.viewer.upgrades.isEmpty() || seen(export, "Ice Essence Shop", from);
    }

    private static boolean perkSeen(CalcExport.Export export, String title, String perk, long from) {
        CalcExport.Screen tree = export.screens.get(title);
        return tree != null && tree.time >= from && tree.slots.stream().anyMatch(slot -> name(slot).contains(perk));
    }

    private static Progress bestiary(CalcExport.Export export, Profile profile, long from) {
        int total = FISHING_PAGES.size() + ISLAND_PAGES.size();
        // However they were read, from the menu or the profile viewer: with every creature known nothing is missing
        boolean known = from == 0 && GameData.get().creatures.stream().allMatch(c -> c.maxTier == 0 || profile.bestiary.containsKey(Profile.key(c.label())));
        if (known) return new Progress(total, total);
        long done = FISHING_PAGES.stream().filter(page -> fishingRead(export, page, from)).count() + ISLAND_PAGES.stream().filter(page -> islandRead(export, page, from)).count();
        return new Progress((int) done, total);
    }

    private static boolean fishingRead(CalcExport.Export export, String page, long from) {
        return Profile.pages(export, "Fishing" + ARROW + page, from).complete();
    }

    private static boolean islandRead(CalcExport.Export export, String page, long from) {
        return Profile.pages(export, "Bestiary" + ARROW + page, from).complete();
    }

    // ------------------------------------------------------------------ where to go

    /** @param slots what the open menu shows; @return slot number to how it lights up */
    public static Map<Integer, Mark> marks(View.Menu menu, String title, List<CalcExport.Entry> slots, CalcExport.Export export, Profile profile, long from) {
        Map<Integer, Mark> marks = new HashMap<>();
        Matcher paged = PAGE.matcher(title);
        boolean pages = paged.matches();
        String page = (pages ? paged.group(3) : title).trim();
        for (CalcExport.Entry slot : slots) {
            Mark mark = markOf(menu, page, slot, export, from);
            if (mark != null) marks.put(slot.slot, mark);
        }
        if (pages && turns(menu, page)) turn(slots, export, page, Integer.parseInt(paged.group(1)), Integer.parseInt(paged.group(2)), from, marks);
        if (menu == View.Menu.MOUNTAIN || menu == View.Menu.FOREST) scroll(menu, slots, export, profile, from, marks);
        if (marks.containsValue(Mark.OPEN)) return marks;
        // Nothing left to do on this page: out of the menu, or back to where the rest is
        if (progress(menu, export, profile, from).complete()) put(slots, "close", Mark.LEAVE, marks);
        else if (page.contains(ARROW.trim()) || page.contains("Breakdown")) put(slots, "go back", Mark.OPEN, marks);
        return marks;
    }

    private static Mark markOf(View.Menu menu, String page, CalcExport.Entry slot, CalcExport.Export export, long from) {
        String name = Profile.readable(slot.name);
        return switch (menu) {
            case BESTIARY -> {
                // The first row only holds the sign that says which page this is
                if (slot.slot <= 8) yield null;
                if (page.equals("Bestiary")) {
                    if (name.equals("Fishing")) yield done(FISHING_PAGES.stream().allMatch(each -> fishingRead(export, each, from)));
                    yield ISLAND_PAGES.contains(name) ? done(islandRead(export, name, from)) : null;
                }
                yield page.equals("Bestiary" + ARROW + "Fishing") && FISHING_PAGES.contains(name) ? done(fishingRead(export, name, from)) : null;
            }
            case SOURCES -> {
                if (page.endsWith("Breakdown")) {
                    for (String stat : LISTS) {
                        if (slot.slot > 8 && name.startsWith(stat)) yield done(listRead(export, stat, from));
                    }
                    yield null;
                }
                if (page.startsWith("Stats" + ARROW)) {
                    String stat = page.substring(("Stats" + ARROW).length());
                    yield name.equals("Flat Bonuses") && LISTS.contains(stat) ? done(listRead(export, stat, from)) : null;
                }
                // The groups of the first page: the ones that contain such a stat
                if (!page.contains("Equipment") || !name.endsWith(" Stats")) yield null;
                List<String> inside = LISTS.stream().filter(stat -> slot.lore.stream().anyMatch(line -> Profile.readable(line).matches("[^A-Za-z]*" + stat + " [\\d,.]+%?"))).toList();
                yield inside.isEmpty() ? null : done(inside.stream().allMatch(stat -> listRead(export, stat, from)));
            }
            case PERKS -> {
                String lower = name(slot);
                boolean event = eventRead(export, from), ice = iceRead(export, from);
                yield lower.startsWith("ways to level") ? done(event && ice) : lower.startsWith("event task") ? done(event)
                        : lower.startsWith("essence shop task") || lower.startsWith("ice essence") ? done(ice) : null;
            }
            case STATS, ATTRIBUTES, ACCESSORIES, MOUNTAIN, FOREST, VIEWER -> null;
        };
    }

    private static Mark done(boolean done) {
        return done ? Mark.DONE : Mark.OPEN;
    }

    /** Is this a menu whose pages all have to be turned? */
    private static boolean turns(View.Menu menu, String page) {
        return switch (menu) {
            case ATTRIBUTES -> page.equals(ATTRIBUTES);
            case ACCESSORIES -> page.equals(BAG);
            case SOURCES -> LISTS.stream().anyMatch(stat -> page.equals(stat + ARROW + "Flat Bonuses"));
            case BESTIARY -> ISLAND_PAGES.stream().anyMatch(each -> page.equals("Bestiary" + ARROW + each)) || FISHING_PAGES.stream().anyMatch(each -> page.equals("Fishing" + ARROW + each));
            default -> false;
        };
    }

    /** The arrow towards the pages that are still missing, forwards first. The open page counts as read: it is, a moment later */
    private static void turn(List<CalcExport.Entry> slots, CalcExport.Export export, String title, int page, int total, long from, Map<Integer, Mark> marks) {
        boolean before = false, after = false;
        for (int each = 1; each <= total; each++) {
            CalcExport.Screen screen = export.screens.get("(" + each + "/" + total + ") " + title);
            if (each == page || screen != null && screen.time >= from) continue;
            before |= each < page;
            after |= each > page;
        }
        if (after) put(slots, "next page", Mark.OPEN, marks);
        else if (before) put(slots, "previous page", Mark.OPEN, marks);
    }

    private static void scroll(View.Menu menu, List<CalcExport.Entry> slots, CalcExport.Export export, Profile profile, long from, Map<Integer, Mark> marks) {
        for (CalcExport.Entry slot : slots) {
            String name = name(slot);
            if (menu == View.Menu.MOUNTAIN ? name.contains("subterranean fisher") : name.contains("hunter's luck") || name.contains("fisher")) marks.put(slot.slot, Mark.DONE);
        }
        if (progress(menu, export, profile, from).complete()) return;
        if (!put(slots, "scroll down", Mark.OPEN, marks)) put(slots, "scroll up", Mark.OPEN, marks);
    }

    private static boolean put(List<CalcExport.Entry> slots, String wanted, Mark mark, Map<Integer, Mark> marks) {
        for (CalcExport.Entry slot : slots) {
            if (!name(slot).equals(wanted)) continue;
            marks.put(slot.slot, mark);
            return true;
        }
        return false;
    }

    private static String name(CalcExport.Entry slot) {
        return Profile.lower(Profile.readable(slot.name));
    }

    // ------------------------------------------------------------------ the line above the menu

    public static String hint(View.Menu menu, Progress progress) {
        if (progress.complete()) return "Everything here is read. Close the menu to go back.";
        return (progress.total() > 1 ? progress.done() + " of " + progress.total() + " read. " : "") + menu.hint;
    }
}
