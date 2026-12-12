package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The profit tracker's list: what was found, which of it is shown in the box and
 * how each piece is turned into money.
 *
 * One line per find. On the left the name with a checkbox - a click takes it out or
 * brings it in, depending on which mode is set. To the right of it
 * the sale type: Default, Insta, Order, NPC, Custom, in a cycle. Default means
 * that the item follows the box's preset; it is shown at the top, so that you
 * see it before setting forty items one by one.
 *
 * With Custom a field for your own price per unit appears. Short forms are
 * allowed - 550k and 1.2m are read as everywhere else in this mod. If
 * the field stays empty, the market price still applies; so after an accidental
 * click there is no zero in the box.
 *
 * What is listed is what has actually arrived since the reset. A list
 * of all 5,000 SkyBlock items would be useless: you set it up for the run you
 * are currently doing.
 */
public class ProfitItemScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int NAME_WIDTH = 210;
    private static final int MODE_WIDTH = 64;
    /** The button for "what it is counted as" - narrow, there are only two characters in it */
    private static final int CRAFT_WIDTH = 40;
    /** The button for your own sound - one character wide, to the left of the item */
    private static final int SOUND_WIDTH = 20;
    private static final int PRICE_WIDTH = 72;
    private static final int LIST_TOP = 74;

    private final Screen parent;
    private String filter = "";
    private int page;

    public ProfitItemScreen(Screen parent) {
        super(Component.literal("Profit Tracker"));
        this.parent = parent;
    }

    private static ModConfig.ProfitCategory cfg() {
        return ModConfig.INSTANCE.profit;
    }

    /**
     * The order that applied when this window was opened: most valuable item first, the way the box orders them.
     *
     * It is fixed once and stays until the window is closed. Whoever changes the sale type or the tier of an item
     * changes its value - and the line then jumped away from under the mouse before you could set the next item.
     * On the next opening it is a new window and the price order applies again.
     */
    private final List<String> order = new ArrayList<>();
    private final java.util.Set<String> ordered = new java.util.HashSet<>();

    // The list, built once and kept (before, the frame built it anew up to four times per frame: copy of all IDs, names
    // lowercased, sorting). Inputs: the tracker's counts (ProfitTracker has no version counter - identity and size
    // of the count table show that finds were added or removed, and otherwise the upper limit of one second applies, in case only
    // a sign or an amount has changed), the search text of this window and every init() (every input ends in rebuild()).
    private List<String> sichtbar;
    private java.util.Map<String, Integer> sichtbarQuelle;
    private int sichtbarGroesse = -1;
    private String sichtbarFilter;
    private long sichtbarAt;
    private static final long SICHTBAR_MILLIS = 1_000L;

    /** All finds in this window's order; what is newly added while it is open is at the bottom (ordered by value among themselves) */
    private List<String> visible() {
        long now = System.currentTimeMillis();
        java.util.Map<String, Integer> quelle = ProfitTracker.activeCounts();
        if (sichtbar == null || quelle != sichtbarQuelle || quelle.size() != sichtbarGroesse
                || filter != sichtbarFilter || now - sichtbarAt >= SICHTBAR_MILLIS) {
            listeBauen(now, quelle);
        }
        return sichtbar;
    }

    private void listeBauen(long now, java.util.Map<String, Integer> quelle) {
        String needle = filter.trim().toLowerCase(Locale.ROOT);
        List<String> present = new ArrayList<>();
        List<String> fresh = new ArrayList<>();
        for (String itemId : ProfitTracker.seen()) {
            int menge = ProfitTracker.countOf(itemId);
            // Also what is in the negative (bait, keys, campfires): Whoever builds their keys
            // themselves enters here what they cost them
            if (menge == 0 || (menge < 0 && !ProfitTracker.mayBeNegative(itemId))) continue;
            present.add(itemId);
            if (!ordered.contains(itemId)) fresh.add(itemId);
        }
        // Seen for the first time (on opening: all): append at the end in price order
        if (!fresh.isEmpty()) {
            fresh.sort(Comparator.comparingDouble((String id) -> worth(id)).reversed()
                    .thenComparing(ProfitTracker::nameOf));
            for (String itemId : fresh) {
                order.add(itemId);
                ordered.add(itemId);
            }
        }

        java.util.Set<String> inList = new java.util.HashSet<>(present);
        List<String> out = new ArrayList<>();
        for (String itemId : order) {
            if (!inList.contains(itemId)) continue;
            if (!needle.isEmpty()
                    && !ProfitTracker.nameOf(itemId).toLowerCase(Locale.ROOT).contains(needle)
                    && !itemId.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            out.add(itemId);
        }
        sichtbar = out;
        sichtbarQuelle = quelle;
        sichtbarGroesse = quelle.size();
        sichtbarFilter = filter;
        sichtbarAt = now;
    }

    private static double worth(String itemId) {
        int count = ProfitTracker.countOf(itemId);
        double unit = ProfitTracker.unitPrice(itemId, count);
        return unit > 0 ? unit * count : 0;
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    @Override
    protected void init() {
        // Every rebuild means: search, switch or an item has changed - have the list rebuilt
        sichtbar = null;
        page = Math.min(page, pageCount() - 1);

        List<String> items = visible();
        int gridWidth = SOUND_WIDTH + 4 + NAME_WIDTH + 4 + MODE_WIDTH + 4 + CRAFT_WIDTH + 4 + PRICE_WIDTH;
        int left = width / 2 - gridWidth / 2;

        EditBox search = new EditBox(font, left + SOUND_WIDTH + 4, 34, NAME_WIDTH, 20,
                Component.literal("Search"));
        search.setValue(filter);
        search.setHint(Component.literal("Search").withStyle(ChatFormatting.DARK_GRAY));
        search.setResponder(value -> {
            filter = value;
            page = 0;
            rebuild();
        });
        addRenderableWidget(search);

        // The mode is next to the search field: it decides what a click
        // on a line means at all
        addRenderableWidget(Button.builder(selectionLabel(), button -> {
            cfg().selection = cfg().selection == ModConfig.ProfitSelection.ALL
                    ? ModConfig.ProfitSelection.PICKED : ModConfig.ProfitSelection.ALL;
            ModConfig.INSTANCE.saveNow();
            rebuild();
        }).bounds(left + SOUND_WIDTH + 8 + NAME_WIDTH, 34, MODE_WIDTH, 20).build());

        int start = page * rowsPerPage();
        for (int i = 0; i < rowsPerPage() && start + i < items.size(); i++) {
            String itemId = items.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;

            // On the far left the sound: A click opens the same list as for the alerts,
            // and what is chosen there plays on the next find of this item
            Button sound = Button.builder(soundLabel(itemId), button -> {
                if (minecraft != null) {
                    minecraft.setScreenAndShow(new SoundPickerScreen(this,
                            () -> ProfitTracker.soundOf(itemId),
                            picked -> ProfitTracker.setSound(itemId, picked),
                            AlertVolume.factor()));
                }
            }).bounds(left, y, SOUND_WIDTH, 20).build();
            sound.setTooltip(soundTooltip(itemId));
            addRenderableWidget(sound);

            addRenderableWidget(Button.builder(rowLabel(itemId), button -> {
                ProfitTracker.toggle(itemId);
                button.setMessage(rowLabel(itemId));
            }).bounds(left + SOUND_WIDTH + 4, y, NAME_WIDTH, 20).build());

            addRenderableWidget(Button.builder(modeLabel(itemId), button -> {
                ProfitTracker.setMode(itemId, nextMode(itemId));
                button.setMessage(modeLabel(itemId));
                rebuild();
            }).bounds(left + SOUND_WIDTH + 8 + NAME_WIDTH, y, MODE_WIDTH, 20).build());

            // What the item counts as: as it is, one tier higher, two tiers
            Button craft = Button.builder(craftLabel(itemId), button -> {
                ProfitTracker.setCountAs(itemId, nextTier(itemId));
                rebuild();
            }).bounds(left + SOUND_WIDTH + 12 + NAME_WIDTH + MODE_WIDTH, y, CRAFT_WIDTH, 20).build();
            craft.setTooltip(craftTooltip(itemId));
            addRenderableWidget(craft);

            // The field belongs only to Custom - otherwise there would be forty empty boxes
            if (ProfitTracker.hasOwnMode(itemId) && ProfitTracker.modeOf(itemId) == SellMode.CUSTOM) {
                EditBox price = new EditBox(font,
                        left + SOUND_WIDTH + 16 + NAME_WIDTH + MODE_WIDTH + CRAFT_WIDTH, y,
                        PRICE_WIDTH, 20, Component.literal("Price"));
                double own = ProfitTracker.customPrice(itemId);
                price.setValue(own > 0 ? String.valueOf((long) own) : "");
                price.setHint(Component.literal("per item").withStyle(ChatFormatting.DARK_GRAY));
                price.setResponder(value -> ProfitTracker.setCustomPrice(itemId, ItemValue.parseAmount(value)));
                addRenderableWidget(price);
            }
        }

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal("Show all"), button -> {
            if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
                cfg().picked.clear();
                for (String itemId : ProfitTracker.seen()) cfg().picked.add(itemId);
            } else {
                cfg().hidden.clear();
            }
            ModConfig.INSTANCE.saveNow();
            rebuild();
        }).bounds(left, y, 80, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Show none"), button -> {
            if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
                cfg().picked.clear();
            } else {
                cfg().hidden.clear();
                for (String itemId : ProfitTracker.seen()) cfg().hidden.add(itemId);
            }
            ModConfig.INSTANCE.saveNow();
            rebuild();
        }).bounds(left + 84, y, 80, 20).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + 168, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 192, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth - 60, y, 60, 20).build());
    }

    /** The note: bright when a sound is set, otherwise gray */
    private static Component soundLabel(String itemId) {
        boolean gesetzt = !ProfitTracker.soundOf(itemId).isEmpty();
        return Component.literal("♪")
                .withStyle(gesetzt ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY);
    }

    private static net.minecraft.client.gui.components.Tooltip soundTooltip(String itemId) {
        String datei = ProfitTracker.soundOf(itemId);
        return net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                datei.isEmpty()
                        ? "No sound - click to pick one. It plays when this item drops again."
                        : "Plays " + datei + " when this item drops. Click to change."));
    }

    /** "as is", "x1" or "x2" - and a dash as long as no tier is known */
    private static Component craftLabel(String itemId) {
        String ziel = ProfitTracker.countAsOf(itemId);
        List<String> stufen = ProfitTracker.upgradeTiers(itemId);
        if (ziel == null) {
            // No setting of its own, but a tier above pulls this item up with it
            String geerbt = ProfitTracker.inheritedTarget(itemId);
            if (geerbt != null && stufen.indexOf(geerbt) >= 0) {
                return Component.literal("(x" + (stufen.indexOf(geerbt) + 1) + ")")
                        .withStyle(ChatFormatting.DARK_AQUA);
            }
            if (geerbt != null) {
                return Component.literal("(up)").withStyle(ChatFormatting.DARK_AQUA);
            }
            return Component.literal(stufen.isEmpty() ? "-" : "as is")
                    .withStyle(ChatFormatting.DARK_GRAY);
        }
        int stelle = stufen.indexOf(ziel);
        return Component.literal(stelle < 0 ? "set" : "x" + (stelle + 1))
                .withStyle(ChatFormatting.AQUA);
    }

    /** At the mouse pointer it says what the button means - there is no room for that in the button */
    private static net.minecraft.client.gui.components.Tooltip craftTooltip(String itemId) {
        List<String> stufen = ProfitTracker.upgradeTiers(itemId);
        if (stufen.isEmpty()) {
            return net.minecraft.client.gui.components.Tooltip.create(
                    Component.literal("No crafted-up form known for this item."));
        }

        StringBuilder text = new StringBuilder("Count this item as its crafted-up form:");
        for (int i = 0; i < stufen.size(); i++) {
            long teiler = com.shokiteufel.shokimod.util.CollectionData.ratio(itemId, stufen.get(i));
            text.append("\nx").append(i + 1).append(" = ").append(ProfitTracker.nameOf(stufen.get(i)));
            if (teiler > 0) text.append(" (").append(teiler).append(" to one)");
        }
        String geerbt = ProfitTracker.inheritedTarget(itemId);
        if (geerbt != null) {
            text.append("\nNo own setting: it follows a higher form and counts up to ")
                    .append(ProfitTracker.nameOf(geerbt)).append(" with it.");
        }
        text.append("\nWhole pieces only - the rest stays as it is.");
        return net.minecraft.client.gui.components.Tooltip.create(Component.literal(text.toString()));
    }

    /** The button's next step: off, x1, x2, off again */
    private static String nextTier(String itemId) {
        List<String> stufen = ProfitTracker.upgradeTiers(itemId);
        if (stufen.isEmpty()) return null;

        String ziel = ProfitTracker.countAsOf(itemId);
        int stelle = ziel == null ? -1 : stufen.indexOf(ziel);
        return stelle + 1 < stufen.size() ? stufen.get(stelle + 1) : null;
    }

    private static Component selectionLabel() {
        boolean picked = cfg().selection == ModConfig.ProfitSelection.PICKED;
        return Component.literal(picked ? "Picked" : "All")
                .withStyle(picked ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    /** Checkbox, name, count and what the stack currently brings in */
    private Component rowLabel(String itemId) {
        boolean on = ProfitTracker.shown(itemId);
        double value = worth(itemId);
        String text = (on ? "☑ " : "☐ ") + ProfitTracker.nameOf(itemId)
                + " x" + ProfitTracker.countOf(itemId);
        String tail = value > 0 ? "  " + ItemValue.format(value)
                : value < 0 ? "  -" + ItemValue.format(-value) : "  ?";
        return Component.literal(trimToWidth(text, tail) + tail)
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    /** Better to shorten the name than to push the price out of the button */
    private String trimToWidth(String text, String tail) {
        int room = NAME_WIDTH - 12 - font.width(tail);
        if (font.width(text) <= room) return text;
        StringBuilder shortened = new StringBuilder(text);
        while (shortened.length() > 3 && font.width(shortened + "...") > room) {
            shortened.deleteCharAt(shortened.length() - 1);
        }
        return shortened + "...";
    }

    private static Component modeLabel(String itemId) {
        if (!ProfitTracker.hasOwnMode(itemId)) {
            return Component.literal("Default").withStyle(ChatFormatting.DARK_GRAY);
        }
        return switch (ProfitTracker.modeOf(itemId)) {
            case INSTANT_SELL -> Component.literal("Insta").withStyle(ChatFormatting.GREEN);
            case SELL_ORDER -> Component.literal("Order").withStyle(ChatFormatting.AQUA);
            case NPC_SELL -> Component.literal("NPC").withStyle(ChatFormatting.GOLD);
            case CUSTOM -> Component.literal("Custom").withStyle(ChatFormatting.LIGHT_PURPLE);
        };
    }

    /** Default, Insta, Order, NPC, Custom and from the start again */
    private static SellMode nextMode(String itemId) {
        if (!ProfitTracker.hasOwnMode(itemId)) return SellMode.INSTANT_SELL;
        return switch (ProfitTracker.modeOf(itemId)) {
            case INSTANT_SELL -> SellMode.SELL_ORDER;
            case SELL_ORDER -> SellMode.NPC_SELL;
            case NPC_SELL -> SellMode.CUSTOM;
            case CUSTOM -> null;
        };
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        // Fixed texts: built once per string and shared, not in every frame
        graphics.centeredText(font, FensterText.text("Profit Tracker - items"), centerX, 14, 0xFFFFFFFF);

        graphics.centeredText(font, FensterText.grau(cfg().selection == ModConfig.ProfitSelection.PICKED
                        ? "Only picked: an item shows up once you click it"
                        : "Everything but hidden: click an item to take it out"),
                centerX, 60, 0xFFAAAAAA);

        // The list is ready (rebuilt only on change, see visible()); the footer with the mode is only built when it changes
        List<String> liste = visible();
        boolean leer = liste.isEmpty();
        graphics.centeredText(font, leer
                        ? FensterText.grau("Nothing found yet - the tracker fills this list while you play")
                        : fussText(),
                centerX, height - 46, 0xFFAAAAAA);

        int seiten = Math.max(1, (liste.size() + rowsPerPage() - 1) / rowsPerPage());
        if (seiten > 1) {
            graphics.centeredText(font, FensterText.seite(page, seiten), centerX, height - 58, 0xFFAAAAAA);
        }
    }

    /** "Default follows the panel setting: INSTANT_SELL" - built only when the box's preset changes */
    private final FensterText.Gemerkt fuss = new FensterText.Gemerkt();

    private Component fussText() {
        SellMode modus = ProfitTracker.mode();
        if (!fuss.gilt(0L, modus)) {
            fuss.setze(0L, modus, Component.literal("Default follows the panel setting: " + modus)
                    .withStyle(ChatFormatting.GRAY));
        }
        return fuss.component();
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
