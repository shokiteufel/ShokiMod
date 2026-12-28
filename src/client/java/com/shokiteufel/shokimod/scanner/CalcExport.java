package com.shokiteufel.shokimod.scanner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.fishingprofit.FishingProfit;
import com.shokiteufel.shokimod.util.ModPaths;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Writes down what the stat, Bestiary and attribute menus show: for {@code /shoki fishingprofit}, and with Fishing > Export for the profit calculator
 * also for the program outside the game.
 *
 * <p>The Fishing Profit calculator needs the player's Magic Find, Tracking, Bestiary tiers and attribute levels. Hypixel only hands
 * those out with an API key, but shows all of them in its menus. While one of those menus is open, its slots are copied as they are
 * (name and description, colour codes removed) and written to {@code config/shokimod/calc-export.json} once the menu is closed.
 *
 * <p><b>Why raw and not interpreted:</b> how a line is worded is Hypixel's business and changes with updates. The calculator reads the
 * lines; if a wording changes, only the calculator has to follow, and an old export stays readable.
 *
 * <p>Nothing is read that the player did not open, and nothing leaves the computer: it is one file in the mod's own folder.
 */
public final class CalcExport {

    private static final Logger LOGGER = LoggerFactory.getLogger("ShokiModCalcExport");
    private static final String FILE = "calc-export.json";

    /**
     * The menus worth copying, by a word in their title: the stat pages ("Your Equipment and Stats", "Your Stats Breakdown", "Fishing Stats"),
     * the Bestiary and its pages below Fishing ("Bestiary", "Bestiary ➜ Fishing", "Fishing ➜ ..."), the attribute menu, the Hunting Box, the
     * Accessory Bag, the SkyBlock Menu with the profile card, what a stat is made of ("Magic Find ➜ Flat Bonuses") and the perks ("Tasks ➜ Event", "Essence Shop ➜ Ice Essence Shop"), and the skill trees of /hotm and /hotf.
     */
    private static final Pattern TITLE = Pattern.compile(
            // The game cuts long titles off: "Sea Creature Chance ➜ Flat Bonu"
            "Stats|Breakdown|Bestiary|Fishing\\s*\\u279C|Attribute Menu|Hunting Box|Accessory Bag|SkyBlock Menu|Flat Bon|Tasks\\s*\\u279C|Essence Shop\\s*\\u279C|Heart of the (?:Mountain|Forest)", Pattern.CASE_INSENSITIVE);
    /** Trees are scrolled, not turned: the title stays the same while other perks move into view */
    private static final Pattern TREE = Pattern.compile("^Heart of the (?:Mountain|Forest)$");
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** Looking into the open window more often than this is not worth it */
    private static final long GAP_MILLIS = 500L;
    /** More menus than this are never kept: the oldest goes first */
    private static final int MOST_SCREENS = 250;

    /** One slot of a menu: what the player reads when hovering over it */
    public static final class Entry {
        public int slot;
        public String name = "";
        public int count = 1;
        public List<String> lore = new ArrayList<>();

        boolean same(Entry other) {
            return slot == other.slot && count == other.count && name.equals(other.name) && lore.equals(other.lore);
        }
    }

    /** One menu at the moment it was last looked at */
    public static final class Screen {
        public long time;
        /** Where the player stood: some stats only count on certain islands */
        public String area = "";
        /** What the player held: the stats of a fishing rod only count while it is in the hand */
        public String held = "";
        public List<Entry> slots = new ArrayList<>();

        boolean sameSlots(Screen other) {
            if (other == null || slots.size() != other.slots.size()) return false;
            for (int i = 0; i < slots.size(); i++) {
                if (!slots.get(i).same(other.slots.get(i))) return false;
            }
            return true;
        }
    }

    /** The whole file */
    public static final class Export {
        public int version = 1;
        public String player = "";
        /** Hypixel's ID of the SkyBlock profile, empty if it was not named: another profile has other stats */
        public String profile = "";
        public long written;
        public Map<String, Screen> screens = new LinkedHashMap<>();
        /** From the mod SkyBlockPv, null if it was never asked */
        public Viewer viewer;
    }

    /** What a profile viewer knew: Bestiary family in lower case to tier, and the perks of the essence shops by Hypixel's ID. Null = that part was not there */
    public static final class Viewer {
        public long time;
        public Map<String, Integer> bestiary = new LinkedHashMap<>();
        public Map<String, Integer> upgrades = new LinkedHashMap<>();
        /** Attribute by Hypixel's ID to the number of shards in it; what is missing has none */
        public Map<String, Integer> attributes;
        public List<String> accessories;
        /** The perks of both skill trees by Hypixel's ID, 0 = switched off */
        public Map<String, Integer> mountain, forest;

        /** The parts that were there, by the names they have in the window */
        public List<String> parts() {
            List<String> parts = new ArrayList<>();
            if (!bestiary.isEmpty()) parts.add("Bestiary");
            if (attributes != null) parts.add("shards");
            if (accessories != null) parts.add("Accessory Bag");
            if (mountain != null) parts.add("HotM");
            if (forest != null) parts.add("HotF");
            return parts;
        }

        boolean same(Viewer other) {
            return bestiary.equals(other.bestiary) && upgrades.equals(other.upgrades) && Objects.equals(attributes, other.attributes)
                    && Objects.equals(accessories, other.accessories) && Objects.equals(mountain, other.mountain) && Objects.equals(forest, other.forest);
        }
    }

    /** How many parts {@link Viewer#parts} can name */
    public static final int VIEWER_PARTS = 5;

    private static Export export;
    private static boolean dirty;
    private static long lastLook;
    /** Goes up with every menu that was read; whoever calculates with them sees that there is something new */
    private static int revision;

    private CalcExport() {
    }

    /** Is any of the two readers interested: the window of /shoki fishingprofit (once it was opened), or the program outside the game? */
    private static boolean wanted() {
        return ModConfig.INSTANCE.fishing.calcExport || FishingProfit.inUse();
    }

    public static int revision() {
        return revision;
    }

    /** Is this one of the menus that get read? */
    public static boolean reads(String title) {
        return TITLE.matcher(clean(title)).find();
    }

    /** Everything read so far, on the game's own thread only */
    public static Export current(Minecraft client) {
        String player = client.getUser() == null ? "" : client.getUser().getName();
        String profile = PetState.profileId();
        if (export == null) export = load();
        // Another account, or another SkyBlock profile: nothing of the old numbers is right any more
        if (!export.player.isEmpty() && !player.isEmpty() && !export.player.equals(player)
                || !export.profile.isEmpty() && !profile.isEmpty() && !export.profile.equals(profile)) {
            export = new Export();
            revision++;
        }
        export.player = player;
        if (!profile.isEmpty()) export.profile = profile;
        return export;
    }

    /** Takes over what a profile viewer showed; saved like a menu, once no menu is open */
    public static void take(Minecraft client, Viewer found) {
        Export export = current(client);
        Viewer before = export.viewer;
        export.viewer = found;
        if (before != null && found.time - before.time < 10_000L && before.same(found)) return;
        dirty = true;
        revision++;
    }

    /** A clicked item hangs on the pointer until the server puts it back: its slot looks empty, and a copy made then would lack exactly that one */
    public static boolean clicking(AbstractContainerScreen<?> screen) {
        return !screen.getMenu().getCarried().isEmpty();
    }

    /** The title as it is kept, without colour codes */
    public static String titleOf(AbstractContainerScreen<?> screen) {
        return clean(screen.getTitle().getString());
    }

    /** What the open menu shows right now */
    public static List<Entry> slotsOf(Minecraft client, AbstractContainerScreen<?> screen) {
        return read(client, screen).slots;
    }

    /** Called at the game's tick rate: copies an open menu, and writes the file once no such menu is open any more. */
    public static void tick(Minecraft client) {
        if (client == null || client.player == null || !wanted()) return;
        long now = System.currentTimeMillis();
        if (now - lastLook < GAP_MILLIS) return;
        lastLook = now;

        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            if (dirty) save(client);
            return;
        }
        String title = clean(screen.getTitle().getString());
        if (!TITLE.matcher(title).find() || !GameState.Server.isSkyblock()) {
            if (dirty) save(client);
            return;
        }

        if (clicking(screen)) return;
        Screen seen = read(client, screen);
        // Hypixel fills a menu slot by slot; an empty one is a menu that has not arrived yet
        if (seen.slots.isEmpty()) return;
        Export export = current(client);
        Screen before = export.screens.get(title);
        if (before != null && TREE.matcher(title).matches()) keepScrolledOut(before, seen);
        if (seen.sameSlots(before)) {
            // Nothing new, but looked at again: the age shown beside the values counts from now, and the place may be another one
            if (seen.time - before.time > 10_000L || !seen.area.equals(before.area) || !seen.held.equals(before.held)) {
                before.time = seen.time;
                before.area = seen.area;
                before.held = seen.held;
                dirty = true;
                revision++;
            }
            return;
        }
        // Put at the end, so that the oldest menus are the ones to go when there are too many
        export.screens.remove(title);
        export.screens.put(title, seen);
        while (export.screens.size() > MOST_SCREENS) {
            export.screens.remove(export.screens.keySet().iterator().next());
        }
        dirty = true;
        revision++;
    }

    /** Perks that were in view before stay, behind the ones in view now */
    static void keepScrolledOut(Screen before, Screen seen) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Entry entry : seen.slots) names.add(entry.name);
        for (Entry entry : before.slots) {
            if (names.add(entry.name)) seen.slots.add(entry);
        }
    }

    /** The slots of the menu itself; the player's own inventory below it is left out. */
    private static Screen read(Minecraft client, AbstractContainerScreen<?> screen) {
        Screen out = new Screen();
        out.time = System.currentTimeMillis();
        out.area = GameState.Server.map == null ? "" : GameState.Server.map;
        ItemStack held = client.player.getMainHandItem();
        out.held = held.isEmpty() ? "" : clean(held.getHoverName().getString());
        Container own = client.player.getInventory();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == own) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Entry entry = new Entry();
            entry.slot = slot.index;
            entry.name = clean(stack.getHoverName().getString());
            entry.count = stack.getCount();
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore != null) {
                for (Component line : lore.lines()) {
                    entry.lore.add(clean(line.getString()));
                }
            }
            // The panes that only fill the frame carry neither a name nor a description
            if (entry.name.isEmpty() && entry.lore.isEmpty()) continue;
            out.slots.add(entry);
        }
        return out;
    }

    /** Written on a thread of its own: the file can be a few hundred kilobytes, and the game must not wait for the disk. */
    private static void save(Minecraft client) {
        dirty = false;
        export.written = System.currentTimeMillis();
        String json = gson().toJson(export);
        Thread writer = new Thread(() -> {
            Path target = ModPaths.resolve(FILE);
            Path draft = target.resolveSibling(FILE + ".tmp");
            try {
                // First beside it, then swapped: the calculator never sees half a file
                Files.writeString(draft, json, StandardCharsets.UTF_8);
                Files.move(draft, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOGGER.warn("[ShokiMod] Could not write {}: {}", target, e.toString());
            }
        }, "ShokiMod calc export");
        writer.setDaemon(true);
        writer.start();
    }

    /** What an earlier session wrote, so that a menu not opened today is still in the file. */
    private static Export load() {
        Path file = ModPaths.resolve(FILE);
        if (Files.isRegularFile(file)) {
            try {
                Export old = gson().fromJson(Files.readString(file, StandardCharsets.UTF_8), Export.class);
                if (old != null && old.screens != null) {
                    if (old.player == null) old.player = "";
                    if (old.profile == null) old.profile = "";
                    if (old.viewer != null && (old.viewer.bestiary == null || old.viewer.upgrades == null)) old.viewer = null;
                    return old;
                }
            } catch (IOException | JsonSyntaxException e) {
                LOGGER.warn("[ShokiMod] Could not read {}, starting a new one: {}", file, e.toString());
            }
        }
        return new Export();
    }

    private static Gson gson() {
        return new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    }

    private static String clean(String text) {
        return COLOUR_CODE.matcher(text == null ? "" : text).replaceAll("").trim();
    }
}
