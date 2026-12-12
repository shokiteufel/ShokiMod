package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ShardProfitData;
import com.shokiteufel.shokimod.util.ShopPrices;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hunting Box value: reads the Hunting Box and works out what the shards in it are worth - a list of all shards of the page, the sum of the page and of the pages read
 * together, and on hovering over a shard its price in the description. The box to the left of the window is drawn by {@code HuntingBoxValueHud}.
 *
 * <p>Request of the user (28.11., with a picture of the box and the description of the Strongarm): "in the Hunting Box the price of the shards should be shown on the item, as Insta Sell and
 * Sell Order; also to the left of the window a Hunting Box Value of the page, this time of all shards, and a Total Price, with a button for Insta Sell or Sell Order, and again
 * a glow when one hovers over the shard in the display". The pattern is {@link SackValue} (list, sum, button, glow); what differs is the title, the amount line and that the
 * list is not shortened.
 *
 * <p>What is written in the window is what gets read: every shard has the line "Owned: 567 Shards" in its description - the number is the amount. An item without this line (buttons, arrows,
 * glass, the equipment that also lies there) is not a shard. The name is that of the item without the level behind it ("Abyssal Miner IV" -> "Abyssal Miner"); the Bazaar lists the shard
 * under {@code SHARD_<NAME>} ({@link BazaarIds}: "Sprawl Shard" is SHARD_SPRAWL), plus the identifiers of the item itself where it brings one along. The prices come from
 * {@link ShopPrices}, as with {@link SackValue}. The box has several pages ("(1/5) Hunting Box"); only what one has opened is read - clicks in menus that nobody triggered
 * count as a macro on Hypixel, so the mod does not page through by itself. The sum of the page applies to what one sees; in addition the mod remembers every page read for ten minutes and
 * states the sum over all pages read, with "page on" as long as pages are missing.
 *
 * <p>A feature of its own, none of the 26.3 switchover ({@link FeatureGate#huntingBoxValue()}), off by default.
 */
public final class HuntingBoxValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** A page that was read counts towards the sum over all pages for this long; after that the stock may have changed */
    static final long PAGE_KEEP_MILLIS = 10 * 60 * 1000L;
    /** The lines of the description are asked for in every frame while hovering: they stay valid for one second */
    private static final long TOOLTIP_MILLIS = 1000L;

    /** "(2/5) Hunting Box" - the page indication in front can be missing */
    private static final Pattern TITLE = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\)\\s*)?Hunting Box\\s*$", Pattern.CASE_INSENSITIVE);
    /** "Owned: 567 Shards" */
    private static final Pattern OWNED = Pattern.compile("Owned:\\s*([\\d,]+)\\s*Shards?", Pattern.CASE_INSENSITIVE);
    /** "COMMON WATER SHARD (ID C14)": the code of the shard under which the data know it */
    private static final Pattern CODE = Pattern.compile("\\(ID\\s+([A-Za-z]\\d+)\\)");
    /** "Abyssal Miner IV": the name and behind it the level as a Roman numeral */
    private static final Pattern TIER = Pattern.compile("^(.+?)\\s+[IVXL]+$");

    /** A page that was read: the shards on it and when they were read */
    record Page(List<SackValue.Stack> stacks, long readAt) {
    }

    /**
     * The result: the shards of the page (all of them, the largest value first) including sum, plus the sum over all pages read, how many shards in it remained without a price, how many
     * pages have been read and how many the box has (0: unknown).
     */
    public record Report(SackValue.Result page, long allTotal, int allUnpriced, int pagesRead, int pagesTotal) {
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean inBox = false;
    private static volatile List<SackValue.Stack> stacks = List.of();
    private static final Map<Integer, Page> pages = new TreeMap<>();
    private static volatile int totalPages = 0;
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    /** Whether the log already says for this window which shards had no price (only once the Bazaar list is there) */
    private static boolean pricesLogged = false;
    private static boolean failedOnce = false;

    private static ItemStack tipStack = ItemStack.EMPTY;
    private static long tipAt = 0L;
    private static List<Component> tipLines = List.of();

    private HuntingBoxValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HuntingBoxValue::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    // ------------------------------------------------------------------ questions about the state

    /** Is the Hunting Box currently open with at least one shard? */
    public static boolean active() {
        return inBox && !stacks.isEmpty();
    }

    /** The shards of the open page as they were last read; empty as long as nothing has been read yet */
    public static List<SackValue.Stack> stacks() {
        return stacks;
    }

    // ------------------------------------------------------------------ pure

    /** Is this the title of the Hunting Box? ("Hunting Box", "(2/5) Hunting Box"; "Attribute Menu" and "Fusion Box" are other windows) */
    static boolean isBoxTitle(String title) {
        return title != null && TITLE.matcher(title.trim()).matches();
    }

    /** The page and the number of pages from the title ({@code {2, 5}}), {@code {1, 0}} without indication (one page, number unknown); null if it is not the Hunting Box */
    static int[] pagesOf(String title) {
        if (title == null) return null;
        Matcher m = TITLE.matcher(title.trim());
        if (!m.matches()) return null;
        if (m.group(1) == null) return new int[] {1, 0};
        try {
            return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        } catch (NumberFormatException e) {
            return new int[] {1, 0};
        }
    }

    /** The amount from the lines of the description ("Owned: 567 Shards" -> 567), or -1 if there is no line "Owned:" */
    static long ownedOf(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            Matcher m = OWNED.matcher(line);
            if (!m.find()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /** The code of the shard from the lines of the description ("COMMON WATER SHARD (ID C14)" -> "C14"), or null */
    static String codeOf(List<String> lore) {
        if (lore == null) return null;
        for (String line : lore) {
            Matcher m = CODE.matcher(line);
            if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    /**
     * Pure: all identifiers under which the Bazaar may list the shard, the most likely first, without duplicates: first those from the shard data (by code or name - it knows that
     * Bogged is called SHARD_SEA_ARCHER in the Bazaar), then those of the item itself, then the ones guessed from the name (SHARD_BOGGED). A price applies from the first one the Bazaar lists.
     */
    static List<String> shardIds(String dataId, List<String> ofStack, List<String> ofName) {
        Set<String> out = new LinkedHashSet<>();
        if (dataId != null && !dataId.isBlank()) out.add(dataId);
        if (ofStack != null) out.addAll(ofStack);
        if (ofName != null) out.addAll(ofName);
        return List.copyOf(out);
    }

    /** The name of a shard without level and without an appended "Shard": "Abyssal Miner IV" -> "Abyssal Miner", "Sprawl Shard" -> "Sprawl" */
    static String shardNameOf(String hoverName) {
        if (hoverName == null) return "";
        String name = hoverName.trim();
        Matcher tier = TIER.matcher(name);
        if (tier.matches()) name = tier.group(1).trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(" shard")) name = name.substring(0, name.length() - " shard".length()).trim();
        return name;
    }

    /**
     * Pure: the result from the shards of the open page and the remembered pages.
     *
     * @param current    the shards of the page that is open
     * @param seen       all pages read (number to page)
     * @param totalPages how many pages the box has, according to the title; 0: unknown
     * @param now        now in milliseconds - pages older than {@link #PAGE_KEEP_MILLIS} no longer count
     */
    static Report report(List<SackValue.Stack> current, Map<Integer, Page> seen, int totalPages, long now, SackValue.Prices prices) {
        SackValue.Result page = SackValue.rank(current, prices, Integer.MAX_VALUE);
        long all = 0L;
        int unpriced = 0;
        int read = 0;
        for (Page p : seen.values()) {
            if (now - p.readAt() > PAGE_KEEP_MILLIS) continue;
            SackValue.Result each = SackValue.rank(p.stacks(), prices, 0);
            all += each.total();
            unpriced += each.unpriced();
            read++;
        }
        return new Report(page, all, unpriced, read, Math.max(totalPages, read));
    }

    /** A number with thousands comma and at most one decimal place ("5,671.4", "6,741", "4.5") - this is how the Bazaar writes a price */
    static String exact(double value) {
        String text = String.format(Locale.ROOT, "%,.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * Pure: the lines that go below the description of a shard: the price per piece and for all that one has - as Insta Sell and as Sell Order. An empty line before them separates them
     * from the description. Without a price it says "no price".
     *
     * @param owned   how many one has
     * @param instant the price per piece on instant sell, 0 or less: none
     * @param order   the price per piece on sell order, 0 or less: none
     */
    static List<String> tooltipLines(long owned, double instant, double order) {
        List<String> out = new ArrayList<>(3);
        out.add("");
        out.add(tooltipLine("Insta Sell", instant, owned));
        out.add(tooltipLine("Sell Order", order, owned));
        return out;
    }

    private static String tooltipLine(String label, double unit, long owned) {
        if (unit <= 0) return "§6" + label + ": §cno price";
        return "§6" + label + ": §e" + exact(unit) + " coins §7each §8(§6" + ItemValue.format(unit * owned) + " §7for "
                + String.format(Locale.ROOT, "%,d", owned) + "§8)";
    }

    // ------------------------------------------------------------------ now

    /** The result for the open page in the chosen price type, or null without a window */
    public static Report report() {
        if (!active()) return null;
        ModConfig.HuntingBoxValueCategory c = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        ShopPrices prices = new ShopPrices(c.mode == ModConfig.SackValueMode.SELL_ORDER);
        synchronized (pages) {
            return report(stacks, pages, totalPages, System.currentTimeMillis(), SackValue.pricesFrom(prices));
        }
    }

    // ------------------------------------------------------------------ tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.huntingBoxValue() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            inBox = isBoxTitle(TextCodes.strip(title));
            stacks = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            pricesLogged = false;
            if (inBox) {
                ItemValue.prefetch();
                ShardProfitData.prefetch();
                priceTicks = 0;
            }
        }
        if (!inBox) return;
        // The price lists refresh themselves when they are old; here it is only ensured that they are requested
        if (++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            ItemValue.prefetch();
            ShardProfitData.prefetch();
        }
        if (sawItems && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen, title);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[HuntingBoxValue] reading the Hunting Box failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        hoverSlot = -1;
        if (openScreen == null && !inBox) return;
        openScreen = null;
        openTitle = null;
        inBox = false;
        stacks = List.of();
        sawItems = false;
    }

    // ------------------------------------------------------------------ glow

    /** The color in which the shard one points at in the list lights up: the same green as with Sack value, the field filled evenly */
    private static final int HIGHLIGHT = 0xFF55FF55;

    /** The slot in the box on whose line in the list the pointer currently lies, or -1 */
    private static volatile int hoverSlot = -1;

    /** Set by the box, in every frame: which shard the line under the pointer refers to (-1: none) */
    public static void setHoverSlot(int slot) {
        hoverSlot = slot;
    }

    public static int hoverSlot() {
        return hoverSlot;
    }

    /**
     * Called from the injection in {@code extractSlot}, shortly before the item in the slot is drawn ({@code SlotBackgroundMixin}): the shard on whose line one points in the list gets
     * an evenly filled field behind it. Without a pointer on a line the call costs one number comparison per slot. Only slots of the box, not those of one's own inventory.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        int wanted = hoverSlot;
        if (wanted < 0 || slot.index != wanted || slot.container instanceof Inventory || !inBox) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, HIGHLIGHT);
    }

    // ------------------------------------------------------------------ reading

    private static void read(AbstractContainerScreen<?> screen, String title) {
        List<SackValue.Stack> out = new ArrayList<>();
        int items = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            items++;
            SackValue.Stack read = stackOf(stack, slot.index);
            if (read != null) out.add(read);
        }
        // The slots only fill after opening: nothing there yet, nothing to read
        if (items == 0) return;
        sawItems = true;
        List<SackValue.Stack> now = List.copyOf(out);
        stacks = now;

        int[] where = pagesOf(TextCodes.strip(title));
        if (where != null && !now.isEmpty()) {
            synchronized (pages) {
                pages.put(where[0], new Page(now, System.currentTimeMillis()));
                if (where[1] > 0) totalPages = where[1];
            }
        }
        // Once per window into the log: how much was read and how much of it had a line "Owned:". If it says "0 with an Owned line" there, the wording does not match
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[HuntingBoxValue] {}: {} items, {} with an Owned line", openTitle, items, out.size());
        }
        logUnpriced(now);
    }

    /**
     * Once per window, as soon as the Bazaar list is there: which shards had no price, with the identifiers that were asked for. This way one sees whether an identifier is missing (the Bazaar lists some
     * shards under their old name) and which one - without having to guess.
     */
    private static void logUnpriced(List<SackValue.Stack> read) {
        if (pricesLogged || read.isEmpty() || !ItemValue.BAZAAR.ready()) return;
        pricesLogged = true;
        ShopPrices prices = new ShopPrices(false);
        List<String> missing = new ArrayList<>();
        for (SackValue.Stack stack : read) {
            if (stack.amount() > 0 && prices.valueOfItem(stack.ids()) <= 0 && missing.size() < 8) missing.add(stack.name() + " " + stack.ids());
        }
        if (!missing.isEmpty()) ShokiMod.LOGGER.info("[HuntingBoxValue] {}: no Bazaar price for {} (shard data ready: {})", openTitle, missing, ShardProfitData.ready());
    }

    // ------------------------------------------------------------------ item -> shard

    /** The shard behind an item in the window (in the slot with this number), or null if it has no line "Owned:" (buttons, glass, equipment) */
    static SackValue.Stack stackOf(ItemStack stack, int slotIndex) {
        List<String> lore = SkyBlockItems.loreOf(stack);
        long owned = ownedOf(lore);
        if (owned < 0) return null;
        String name = shardNameOf(BazaarHelpers.clean(stack.getHoverName().getString()));
        if (name.isEmpty()) return null;
        return new SackValue.Stack(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), owned, idsOf(stack, name, codeOf(lore)));
    }

    /**
     * All identifiers under which the Bazaar may list the shard ({@link #shardIds}): first those from the shard data - by the code from the description ("ID C14"), otherwise by the name -,
     * then those of the item itself (where it brings one along), then SHARD_<NAME> and whatever else the name rules yield.
     */
    private static List<String> idsOf(ItemStack stack, String shardName, String code) {
        String data = code == null ? null : ShardProfitData.bazaarIdOfCode(code);
        if (data == null) data = ShardProfitData.bazaarIdOfName(shardName);
        String id = SkyBlockItems.idOf(stack);
        return shardIds(data, id == null ? List.of() : SkyBlockItems.priceCandidates(id), BazaarIds.candidates(shardName + " Shard"));
    }

    // ------------------------------------------------------------------ description

    /** For the item under the pointer: in the Hunting Box the prices are added. Called in every frame in which the description is shown - therefore remembered for one second */
    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || stack == null || stack.isEmpty() || !FeatureGate.huntingBoxValue() || !GameState.Server.isSkyblock()) return;
        ModConfig.HuntingBoxValueCategory c = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        if (!c.tooltip) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) || !isBoxTitle(TextCodes.strip(screen.getTitle().getString()))) return;

        long now = System.currentTimeMillis();
        if (stack == tipStack && now - tipAt < TOOLTIP_MILLIS) {
            lines.addAll(tipLines);
            return;
        }
        List<Component> built = List.of();
        try {
            SackValue.Stack shard = stackOf(stack, -1);
            if (shard != null) {
                double instant = new ShopPrices(false).valueOfStack(shard.ids(), shard.amount());
                double order = new ShopPrices(true).valueOfStack(shard.ids(), shard.amount());
                List<Component> text = new ArrayList<>(3);
                for (String line : tooltipLines(shard.amount(), instant, order)) text.add(Component.literal(line));
                built = text;
            }
        } catch (RuntimeException e) {
            built = List.of();
        }
        tipStack = stack;
        tipAt = now;
        tipLines = built;
        lines.addAll(built);
    }
}
