package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.BannerUses;
import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The banner sandbox: choose or create a design and tweak every property.
 *
 * On the left the list of designs - the templates and everything you have built yourself.
 * In the middle the properties, spread over four tabs: Layout, Shape, Font,
 * Motion. Previously all controls stood in two long columns one below the other; with
 * shapes, styles and the big entrance that would have become forty, and whoever was looking for
 * the font size scrolled past crate types. The tabs separate what
 * is not set together anyway.
 *
 * "Preview" shows the banner including entrance immediately behind the window; "Tier 1-4"
 * attaches it to a tier. Position and size are dragged in the HUD editor, here there is only
 * the slider.
 *
 * No darkening of the background, so that the preview looks as in the game.
 */
public class BannerDesignScreen extends Screen {

    /**
     * How a shared code can be recognized.
     *
     * The one is the version of the format. If a second one comes later, the
     * prefix shows what is at hand - instead of failing on an error that
     * nobody can interpret.
     */
    private static final String SHARE_PREFIX = "SHOKI1:";
    /**
     * Only the fields that are also saved.
     *
     * Without this restriction the transient fields that MoulConfig needs for buttons
     * would travel along too - and a code would carry things that mean nothing on
     * another computer.
     */
    private static final com.google.gson.Gson SHARE_GSON = new com.google.gson.GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .create();

    /** The title of the window - as a string, so that the frame does not first have to get it out of the Component */
    private static final String TITEL = "Banner sandbox";

    private static final int ROW = 22;
    private static final int LIST_LEFT = 8;
    private static final int LIST_WIDTH = 150;
    private static final int LIST_TOP = 30;
    /**
     * The width of a column. How wide it is at most and at least, and how much space the list on the right
     * needs - the columns give way when the window is narrower, so that the list still fits in.
     */
    private static final int MAX_COLUMN = 196;
    private static final int MIN_COLUMN = 140;
    private static final int USE_WIDTH = 124;
    private static final int USE_GAP = 10;
    private int columnWidth = MAX_COLUMN;
    private static final int COLUMN_GAP = 8;
    /** How wide the label strip on the left of a row is */
    private static final int LABEL_WIDTH = 90;

    /** The four tabs - each groups what belongs together */
    private enum Tab {
        LAYOUT("Layout", "Where it sits, how big, how long"),
        SHAPE("Shape", "Outline, background, frame, colour"),
        TEXT("Text", "Sizes, colours, bold and underline"),
        MOTION("Motion", "How it arrives - and the grand entrance");

        final String label;
        final String hint;

        Tab(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }
    }

    private final Screen parent;
    private int selected = 0;
    private int listPage = 0;
    /** The page of the "Use for" list, when not all messages fit at once */
    private int usePage = 0;
    /**
     * The open tab persists beyond the window.
     *
     * Whoever works on the font opens and closes the window several times. If it falls
     * back to the first tab every time, you search from the start every time.
     */
    private static Tab tab = Tab.LAYOUT;

    /** Right edge of the dark background behind list and controls: depends only on window width and column width, so computed in init() */
    private int panelRechts;
    /** "Design: Name" - rebuilt only when the name changes (name field, another design chosen) */
    private final FensterText.Gemerkt entwurfName = new FensterText.Gemerkt();

    public BannerDesignScreen(Screen parent) {
        super(Component.literal(TITEL));
        this.parent = parent;
    }

    private static ModConfig.BannerCategory banner() {
        return ModConfig.INSTANCE.chat.banner;
    }

    private List<BannerDesign> designs() {
        return banner().designs;
    }

    private BannerDesign design() {
        List<BannerDesign> all = designs();
        if (all.isEmpty()) all.addAll(BannerDesign.presets());
        selected = Math.clamp(selected, 0, all.size() - 1);
        return all.get(selected);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    protected void init() {
        BannerDesign d = design();
        int fixed = LIST_LEFT + LIST_WIDTH + 16 + COLUMN_GAP + USE_GAP + USE_WIDTH + 6;
        columnWidth = Math.clamp((width - fixed) / 2, MIN_COLUMN, MAX_COLUMN);
        panelRechts = Math.min(width, LIST_LEFT + LIST_WIDTH + 16 + columnWidth * 2 + COLUMN_GAP + USE_GAP + USE_WIDTH + 8);
        int col1 = LIST_LEFT + LIST_WIDTH + 16;
        int col2 = col1 + columnWidth + COLUMN_GAP;

        buildList(d);
        buildTabs(col1);
        buildUses(d, col2 + columnWidth + USE_GAP);

        int y1 = LIST_TOP + 26;
        int y2 = y1;
        switch (tab) {
            case LAYOUT -> buildLayout(d, col1, col2, y1, y2);
            case SHAPE -> buildShape(d, col1, col2, y1, y2);
            case TEXT -> buildText(d, col1, col2, y1, y2);
            case MOTION -> buildMotion(d, col1, col2, y1, y2);
        }

        buildFooter(d, col1, col2);
    }

    // ---- The list on the left ----

    private void buildList(BannerDesign d) {
        int rowsPerPage = Math.max(1, (height - LIST_TOP - 90) / ROW);
        int pages = Math.max(1, (designs().size() + rowsPerPage - 1) / rowsPerPage);
        listPage = Math.clamp(listPage, 0, pages - 1);
        int start = listPage * rowsPerPage;
        for (int i = 0; i < rowsPerPage && start + i < designs().size(); i++) {
            int index = start + i;
            BannerDesign entry = designs().get(index);
            String tags = BannerUses.tags(entry.name);
            String rowText = (index == selected ? "▶ " : "") + entry.name + (tags.isEmpty() ? "" : "  [" + tags + "]");
            // If it does not fit in the line, it is truncated at the end - the whole list is on the right
            if (font.width(rowText) > LIST_WIDTH - 12) {
                rowText = font.plainSubstrByWidth(rowText, LIST_WIDTH - 12 - font.width("…")) + "…";
            }
            Button row = Button.builder(Component.literal(rowText), button -> {
                selected = index;
                rebuild();
            }).bounds(LIST_LEFT, LIST_TOP + i * ROW, LIST_WIDTH, 20).build();
            addRenderableWidget(row);
        }
        int listBottom = LIST_TOP + rowsPerPage * ROW + 4;
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                listPage = Math.floorMod(listPage - 1, pages);
                rebuild();
            }).bounds(LIST_LEFT, listBottom, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                listPage = Math.floorMod(listPage + 1, pages);
                rebuild();
            }).bounds(LIST_LEFT + LIST_WIDTH - 20, listBottom, 20, 20).build());
        }

        int actionTop = listBottom + 24;
        addRenderableWidget(Button.builder(Component.literal("New"), button -> {
            BannerDesign fresh = new BannerDesign();
            fresh.name = uniqueName("New banner");
            designs().add(fresh);
            selected = designs().size() - 1;
            rebuild();
        }).bounds(LIST_LEFT, actionTop, 48, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Copy"), button -> {
            BannerDesign copy = d.copy();
            copy.name = uniqueName(d.name + " copy");
            designs().add(selected + 1, copy);
            selected = selected + 1;
            rebuild();
        }).bounds(LIST_LEFT + 51, actionTop, 48, 20).build());
        Button delete = Button.builder(Component.literal("Delete").withStyle(ChatFormatting.RED), button -> {
            if (designs().size() <= 1) return;
            designs().remove(selected);
            selected = Math.max(0, selected - 1);
            rebuild();
        }).bounds(LIST_LEFT + 102, actionTop, 48, 20).build();
        delete.active = designs().size() > 1;
        delete.setTooltip(Tooltip.create(Component.literal("Removes this design. Tiers that used it fall back to the first one.")));
        addRenderableWidget(delete);

        // Sharing: a design is just under four hundred characters and thus fits into any
        // message. The way goes through the clipboard, because it works from every
        // window - Discord, chat, notepad
        Button teilen = Button.builder(Component.literal("Share")
                        .withStyle(ChatFormatting.AQUA), button -> shareDesign(d))
                .bounds(LIST_LEFT, actionTop + 23, 74, 20).build();
        teilen.setTooltip(Tooltip.create(Component.literal(
                "Copies this design as a code you can paste anywhere.")));
        addRenderableWidget(teilen);

        Button holen = Button.builder(Component.literal("Import")
                        .withStyle(ChatFormatting.GREEN), button -> importDesign())
                .bounds(LIST_LEFT + 77, actionTop + 23, 73, 20).build();
        holen.setTooltip(Tooltip.create(Component.literal(
                "Reads a shared code from your clipboard and adds it as a new design.")));
        addRenderableWidget(holen);
    }

    // ---- The tab headers ----

    private void buildTabs(int col1) {
        Tab[] tabs = Tab.values();
        int total = columnWidth * 2 + COLUMN_GAP;
        int each = (total - (tabs.length - 1) * 2) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            boolean open = t == tab;
            Button b = Button.builder(Component.literal(open ? "▾ " + t.label : t.label)
                            .withStyle(open ? ChatFormatting.YELLOW : ChatFormatting.GRAY), button -> {
                tab = t;
                rebuild();
            }).bounds(col1 + i * (each + 2), LIST_TOP, each, 20).build();
            b.setTooltip(Tooltip.create(Component.literal(t.hint)));
            addRenderableWidget(b);
        }
    }

    // ---- The four tabs ----

    private void buildLayout(BannerDesign d, int col1, int col2, int y1, int y2) {
        EditBox name = box(col1, y1, "Name", d.name, 40, value -> {
            if (value.isBlank()) return;
            // The messages that use this design also use it under the new name
            String old = d.name;
            d.name = value;
            BannerUses.rename(old, value);
        });
        y1 += ROW;
        cycle(col1, y1, "Anchor", BannerDesign.Anchor.values(), () -> d.anchor, v -> d.anchor = v, a -> a.label,
                "Where the banner hangs. Only Free follows the X/Y from the HUD editor.");
        y1 += ROW;
        slider(col1, y1, "Overall size", 0.3f, 3f, () -> d.scale, v -> d.scale = v, "%.0f%%", 100f);
        y1 += ROW;
        slider(col1, y1, "Padding", 0f, 40f, () -> (float) d.padding, v -> d.padding = Math.round(v), "%.0f px", 1f);
        y1 += ROW;
        slider(col1, y1, "Duration", 1f, 10f, () -> d.durationMillis / 1000f,
                v -> d.durationMillis = Math.round(v * 1000f), "%.1fs", 1f);

        cycle(col2, y2, "Align", BannerDesign.Align.values(), () -> d.align, v -> d.align = v, a -> a.label,
                "Where the lines sit inside the banner.");
        y2 += ROW;
        cycle(col2, y2, "Icon", BannerDesign.Icon.values(), () -> d.icon, v -> d.icon = v, i -> i.label,
                "Whether the found item shows, and on which side.");
        y2 += ROW;
        slider(col2, y2, "Icon size", 0.5f, 4f, () -> d.iconScale, v -> d.iconScale = v, "%.1fx", 1f);
        y2 += ROW;
        toggle(col2, y2, "Show tier", () -> d.showTier, v -> d.showTier = v);
        y2 += ROW;
        // Only with the title look: all others show the catcher small above the name anyway. A choice
        // without effect would only be in the way here
        if (d.background == BannerDesign.Background.TITLE) {
            toggle(col2, y2, "Name above", () -> d.nameAbove, v -> d.nameAbove = v,
                    "Puts the player who caught it above the creature's name instead of below. "
                            + "Only the game-title look puts it below; every other look shows it above anyway.");
            y2 += ROW;
        }
        Button position = Button.builder(Component.literal("Position: HUD editor"), button -> {
            if (minecraft != null) minecraft.setScreenAndShow(new HudEditorScreen(this, true));
        }).bounds(col2, y2, columnWidth, 20).build();
        position.setTooltip(Tooltip.create(Component.literal("Drag this banner into place. Only the Free anchor follows X/Y.")));
        addRenderableWidget(position);

        setInitialFocus(name);
    }

    private void buildShape(BannerDesign d, int col1, int col2, int y1, int y2) {
        cycle(col1, y1, "Outline", BannerDesign.Shape.values(), () -> d.shape, v -> d.shape = v, s -> s.label,
                "Rectangle, rounded, pill, oval, diamond or cut corners. A banner across the whole screen stays rectangular.");
        y1 += ROW;
        slider(col1, y1, "Corner radius", 0f, 40f, () -> (float) d.cornerRadius,
                v -> d.cornerRadius = Math.round(v), "%.0f px", 1f);
        y1 += ROW;
        cycle(col1, y1, "Background", BannerDesign.Background.values(), () -> d.background,
                v -> d.background = v, b -> b.label, "What sits behind the text.");
        y1 += ROW;
        slider(col1, y1, "Background alpha", 0f, 1f, () -> d.backgroundAlpha,
                v -> d.backgroundAlpha = v, "%.0f%%", 100f);

        cycle(col2, y2, "Frame", BannerDesign.Frame.values(), () -> d.frame, v -> d.frame = v, f -> f.label,
                "The border. It follows the outline - corner brackets always sit on the box.");
        y2 += ROW;
        cycle(col2, y2, "Accent", BannerDesign.Accent.values(), () -> d.accent, v -> d.accent = v, a -> a.label,
                "A single line, bar or dot in the accent colour.");
        y2 += ROW;
        buildColourRow(d, col2, y2);
    }

    /**
     * The color of the design: a color swatch instead of a hex value. A click opens the window with the color wheel; the
     * cross next to it removes your own color again, then that of the tier applies (green, gold, purple or turquoise).
     */
    private void buildColourRow(BannerDesign d, int x, int y) {
        labels.add(new Label(x, y + 6, "Colour"));
        boolean own = d.colour != null && !d.colour.isBlank();
        int fieldX = x + LABEL_WIDTH;
        int fieldWidth = columnWidth - LABEL_WIDTH;
        int clearWidth = 20;
        int mainWidth = own ? fieldWidth - clearWidth - 2 : fieldWidth;

        Runnable open = () -> {
            if (minecraft == null) return;
            // Without a color of its own the wheel starts at green
            int start = ColourText.rgb(d.colour, 0x55FF55);
            minecraft.setScreenAndShow(ColourPopup.create(this, start, picked -> d.colour = ColourText.toHex(picked)));
        };
        String tip = "Click to pick the colour. Without one, the banner takes green, gold, purple or cyan by tier.";
        if (own) {
            ColorSwatchButton swatch = new ColorSwatchButton(fieldX, y, mainWidth, 20,
                    () -> ColourText.rgb(d.colour, 0x55FF55), () -> 255, open);
            swatch.setTooltip(Tooltip.create(Component.literal(tip)));
            addRenderableWidget(swatch);

            Button clear = Button.builder(Component.literal("x"), b -> {
                d.colour = "";
                DropBanner.preview(design());
                rebuild();
            }).bounds(fieldX + mainWidth + 2, y, clearWidth, 20).build();
            clear.setTooltip(Tooltip.create(Component.literal("Take the colour away: the banner goes back to the tier colour.")));
            addRenderableWidget(clear);
        } else {
            Button tier = Button.builder(Component.literal("Tier colour").withStyle(ChatFormatting.GRAY), b -> open.run())
                    .bounds(fieldX, y, mainWidth, 20).build();
            tier.setTooltip(Tooltip.create(Component.literal(tip)));
            addRenderableWidget(tier);
        }
    }

    private void buildText(BannerDesign d, int col1, int col2, int y1, int y2) {
        slider(col1, y1, "Headline size", 0.5f, 5f, () -> d.headlineSize, v -> d.headlineSize = v, "%.1fx", 1f);
        y1 += ROW;
        cycle(col1, y1, "Headline colour", BannerDesign.TextColour.values(), () -> d.headlineColour,
                v -> d.headlineColour = v, c -> c.label, null);
        y1 += ROW;
        styleRow(col1, y1, "Headline",
                () -> d.headlineBold, v -> d.headlineBold = v,
                () -> d.headlineItalic, v -> d.headlineItalic = v,
                () -> d.headlineUnderline, v -> d.headlineUnderline = v,
                () -> d.headlineStrike, v -> d.headlineStrike = v);
        y1 += ROW;
        cycle(col1, y1, "Text effect", BannerDesign.TextEffect.values(), () -> d.textEffect,
                v -> d.textEffect = v, e -> e.label, "Plain, a shadow, a black outline or a coloured glow.");
        y1 += ROW;
        box(col1, y1, "Prefix", d.prefix, 16, value -> d.prefix = value);
        y1 += ROW;
        box(col1, y1, "Suffix", d.suffix, 16, value -> d.suffix = value);

        slider(col2, y2, "Value size", 0.5f, 5f, () -> d.valueSize, v -> d.valueSize = v, "%.1fx", 1f);
        y2 += ROW;
        cycle(col2, y2, "Value colour", BannerDesign.TextColour.values(), () -> d.valueColour,
                v -> d.valueColour = v, c -> c.label, null);
        y2 += ROW;
        styleRow(col2, y2, "Value",
                () -> d.valueBold, v -> d.valueBold = v,
                () -> d.valueItalic, v -> d.valueItalic = v,
                () -> d.valueUnderline, v -> d.valueUnderline = v,
                () -> d.valueStrike, v -> d.valueStrike = v);
        y2 += ROW;
        toggle(col2, y2, "Show value", () -> d.showValue, v -> d.showValue = v);
        y2 += ROW;
        // What surrounds the value. Empty means: bare number - the brackets used to be
        // fixed in the code and could not be deselected
        box(col2, y2, "Value left", d.valuePrefix, 4, value -> d.valuePrefix = value);
        y2 += ROW;
        box(col2, y2, "Value right", d.valueSuffix, 4, value -> d.valueSuffix = value);
    }

    private void buildMotion(BannerDesign d, int col1, int col2, int y1, int y2) {
        cycle(col1, y1, "Animation", BannerDesign.Animation.values(), () -> d.animation,
                v -> {
                    d.animation = v;
                    rebuild();
                }, a -> a.label, "How the banner arrives.");
        y1 += ROW;
        // Only show when a crate bursts open - otherwise there would be a choice here
        // without effect, and you would later wonder why it does nothing
        if (d.animation == BannerDesign.Animation.CHEST) {
            cycle(col1, y1, "Chest", BannerDesign.Chest.values(), () -> d.chest,
                    v -> d.chest = v, c -> c.label, "Which container bursts open.");
            y1 += ROW;
        }

        toggle(col2, y2, "Item flourish", () -> d.itemFlourish, v -> d.itemFlourish = v,
                "Sends the found item flying across the screen, the way a Totem of Undying does.");
        y2 += ROW;
        cycle(col2, y2, "Particles", BannerDesign.Particles.values(), () -> d.particles,
                v -> d.particles = v, p -> p.label, "Sparks rising around you when the banner fires.");
        y2 += ROW;
        slider(col2, y2, "Particle length", 1f, 60f, () -> (float) d.particleTicks,
                v -> d.particleTicks = Math.round(v), "%.0f ticks", 1f);
        y2 += ROW;
        // The sound is set with the tier and not here. Two sounds from two sources
        // would otherwise overlap, and nobody would know which came from where
        labels.add(new Label(col2, y2 + 6, "§8Sound: per tier, in Rare Loot"));
    }

    // ---- Bottom ----

    private void buildFooter(BannerDesign d, int col1, int col2) {
        int bottom = height - 28;
        Button vorschau = Button.builder(Component.literal("Preview"),
                        button -> {
                            DropBanner.useCatchSample(false);
                            DropBanner.previewWithEffects(d);
                        })
                .bounds(col1, bottom, 70, 20).build();
        vorschau.setTooltip(Tooltip.create(Component.literal(
                "Plays it once with a drop (3x Ghost Shard), with the flourish and particles. The still preview behind this window runs without them.")));
        addRenderableWidget(vorschau);

        // The catch alert in the sandbox: a player small above, the inhabitant large below.
        // This way you set the size of the name as it really stands while fishing
        Button fang = Button.builder(Component.literal(DropBanner.catchSample() ? "✔ Catch" : "Catch"),
                        button -> {
                            DropBanner.useCatchSample(true);
                            DropBanner.previewWithEffects(d);
                            rebuild();
                        })
                .bounds(col1 + 74, bottom, 70, 20).build();
        fang.setTooltip(Tooltip.create(Component.literal(
                "Shows it the way a sea creature alert looks: the player small above, the creature's name big below. "
                        + "Raise \"Headline size\" on the Text card to make the name bigger. Applies to the still preview too.")));
        addRenderableWidget(fang);

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(col2 + columnWidth - 80, bottom, 80, 20).build());
    }

    // ---- The list on the right: which messages this design applies to ----

    /**
     * One line per message with a banner, with a tick if it uses the chosen design.
     *
     * A click on a line without a tick takes this design for the message. A click on one with a tick
     * takes it away again: the message falls back to its own default - a message always has exactly one
     * design, there would be no tick without a replacement. The four tiers of the find alert used to be T1 to
     * T4 at the bottom of the window; they are now lines of this list.
     */
    private void buildUses(BannerDesign d, int x) {
        List<BannerUses.Use> all = BannerUses.all();
        int top = LIST_TOP + 22;
        // The footer (Preview, Done) is not in the way on the right: the list ends a bit above it
        int fit = Math.max(3, (height - 34 - top) / 18);
        boolean paged = all.size() > fit;
        // With several pages the paging line needs room
        int perPage = paged ? fit - 1 : all.size();
        int pages = Math.max(1, (all.size() + perPage - 1) / perPage);
        usePage = Math.clamp(usePage, 0, pages - 1);

        labels.add(new Label(x, LIST_TOP + 6, pages > 1 ? "Use for  " + (usePage + 1) + "/" + pages : "Use for"));
        int y = top;
        for (int i = usePage * perPage; i < Math.min(all.size(), (usePage + 1) * perPage); i++) {
            BannerUses.Use use = all.get(i);
            boolean on = use.uses(d.name);
            // Green with a tick, white without: gray would look like a button that does not work
            Component text = on ? Component.literal("✔ " + use.label()).withStyle(ChatFormatting.GREEN)
                    : Component.literal(use.label());
            Button button = Button.builder(text,
                            b -> {
                                use.toggle(d.name);
                                rebuild();
                            })
                    .bounds(x, y, USE_WIDTH, 16).build();
            String tip;
            if (!on) {
                tip = "Use this design for: " + use.hint();
            } else if (use.isDefault(d.name)) {
                tip = use.hint() + " - uses this design. It is also the alert's own default.";
            } else {
                tip = use.hint() + " - uses this design. Click to go back to the alert's own default.";
            }
            button.setTooltip(Tooltip.create(Component.literal(tip)));
            addRenderableWidget(button);
            y += 18;
        }
        if (pages > 1) {
            int half = (USE_WIDTH - 4) / 2;
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
                usePage = Math.floorMod(usePage - 1, pages);
                rebuild();
            }).bounds(x, y, half, 16).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
                usePage = Math.floorMod(usePage + 1, pages);
                rebuild();
            }).bounds(x + half + 4, y, half, 16).build());
        }
    }

    /**
     * The design as a code to the clipboard.
     *
     * Packed together and rewritten into letters - raw it would be almost
     * five hundred characters of JSON with quotation marks, which break when pasted into a
     * chat. This way it is about four hundred harmless characters.
     *
     * The identifier at the start says how the rest is to be read. If the format ever
     * changes, a later version recognizes by the prefix what it has in front of it instead
     * of failing with an incomprehensible error.
     */
    private void shareDesign(BannerDesign d) {
        try {
            String json = SHARE_GSON.toJson(d);
            java.io.ByteArrayOutputStream roh = new java.io.ByteArrayOutputStream();
            try (java.util.zip.GZIPOutputStream zip = new java.util.zip.GZIPOutputStream(roh)) {
                zip.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            String code = SHARE_PREFIX + java.util.Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(roh.toByteArray());
            minecraft.keyboardHandler.setClipboard(code);
            note("Copied " + d.name + " (" + code.length() + " characters) to your clipboard",
                    ChatFormatting.GREEN);
        } catch (java.io.IOException | RuntimeException e) {
            note("Could not build the code: " + e, ChatFormatting.RED);
        }
    }

    /**
     * Fetch a shared design from the clipboard.
     *
     * A new one is always created - a code should never silently overwrite what
     * someone has just been working on. If the code carries a name that already exists,
     * it gets a number.
     */
    private void importDesign() {
        String zwischenablage = minecraft.keyboardHandler.getClipboard();
        if (zwischenablage == null || zwischenablage.isBlank()) {
            note("Your clipboard is empty", ChatFormatting.RED);
            return;
        }
        String code = zwischenablage.trim();
        if (!code.startsWith(SHARE_PREFIX)) {
            note("That is not a banner code - it should start with " + SHARE_PREFIX,
                    ChatFormatting.RED);
            return;
        }
        try {
            byte[] gepackt = java.util.Base64.getUrlDecoder()
                    .decode(code.substring(SHARE_PREFIX.length()));
            String json;
            try (java.util.zip.GZIPInputStream zip = new java.util.zip.GZIPInputStream(
                    new java.io.ByteArrayInputStream(gepackt))) {
                json = new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
            BannerDesign neu = SHARE_GSON.fromJson(json, BannerDesign.class);
            if (neu == null || neu.name == null || neu.name.isBlank()) {
                note("The code did not contain a usable design", ChatFormatting.RED);
                return;
            }
            // A code can come from an older version and not know fields at all.
            // repair sets those to the default instead of leaving them as null
            // - otherwise drawing falls over them
            neu.repair();
            neu.name = uniqueName(neu.name);
            designs().add(neu);
            selected = designs().size() - 1;
            note("Added " + neu.name, ChatFormatting.GREEN);
            rebuild();
        } catch (java.io.IOException | RuntimeException e) {
            // IllegalArgumentException - a malformed Base64 text - is already
            // a RuntimeException and must not be listed again next to it
            note("Could not read that code - is it complete?", ChatFormatting.RED);
        }
    }

    /** A short confirmation in chat, so you know whether it worked */
    private void note(String text, ChatFormatting colour) {
        if (minecraft == null || minecraft.player == null) return;
        minecraft.player.sendSystemMessage(
                Component.literal("[ShokiMod] " + text).withStyle(colour));
    }

    private String uniqueName(String base) {
        String candidate = base;
        int n = 2;
        while (banner().design(candidate) != null) candidate = base + " " + n++;
        return candidate;
    }

    // ---- Widget builder ----

    private EditBox box(int x, int y, String label, String value, int maxLength, Consumer<String> apply) {
        EditBox field = new EditBox(font, x + LABEL_WIDTH, y, columnWidth - LABEL_WIDTH, 20, Component.literal(label));
        field.setMaxLength(maxLength);
        field.setValue(value == null ? "" : value);
        field.setHint(Component.literal(label).withStyle(ChatFormatting.DARK_GRAY));
        field.setResponder(typed -> {
            apply.accept(typed);
            DropBanner.preview(design());
        });
        addRenderableWidget(field);
        labels.add(new Label(x, y + 6, label));
        return field;
    }

    private <T> void cycle(int x, int y, String label, T[] values, Supplier<T> get, Consumer<T> set,
                           Function<T, String> text, String tip) {
        Button button = Button.builder(Component.literal(label + ": " + text.apply(get.get())), b -> {
            T current = get.get();
            int index = 0;
            for (int i = 0; i < values.length; i++) if (values[i] == current) index = i;
            int next = (index + 1) % values.length;
            set.accept(values[next]);
            b.setMessage(Component.literal(label + ": " + text.apply(values[next])));
            DropBanner.preview(design());
        }).bounds(x, y, columnWidth, 20).build();
        button.setTooltip(Tooltip.create(Component.literal(
                tip == null ? "Click to step through the options" : tip)));
        addRenderableWidget(button);
    }

    private void toggle(int x, int y, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
        toggle(x, y, label, get, set, null);
    }

    private void toggle(int x, int y, String label, Supplier<Boolean> get, Consumer<Boolean> set, String tip) {
        Button button = Button.builder(toggleText(label, get.get()), b -> {
            boolean next = !get.get();
            set.accept(next);
            b.setMessage(toggleText(label, next));
            DropBanner.preview(design());
        }).bounds(x, y, columnWidth, 20).build();
        if (tip != null) button.setTooltip(Tooltip.create(Component.literal(tip)));
        addRenderableWidget(button);
    }

    private static Component toggleText(String label, boolean on) {
        return Component.literal(label + ": ").append(Component.literal(on ? "ON" : "OFF")
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    /**
     * Bold, italic, underlined, struck through - four toggles in one line.
     *
     * Four separate lines per text would be eight lines for something one wants to take in
     * at a glance. Side by side you see the style as you know it from every
     * word processor: on is green, off is gray.
     */
    private void styleRow(int x, int y, String label,
                          BooleanSupplier bold, Consumer<Boolean> setBold,
                          BooleanSupplier italic, Consumer<Boolean> setItalic,
                          BooleanSupplier underline, Consumer<Boolean> setUnderline,
                          BooleanSupplier strike, Consumer<Boolean> setStrike) {
        labels.add(new Label(x, y + 6, label + " style"));
        int left = x + LABEL_WIDTH;
        int each = (columnWidth - LABEL_WIDTH - 6) / 4;
        styleButton(left, y, each, "B", "Bold", bold, setBold);
        styleButton(left + each + 2, y, each, "I", "Italic", italic, setItalic);
        styleButton(left + (each + 2) * 2, y, each, "U", "Underline", underline, setUnderline);
        styleButton(left + (each + 2) * 3, y, each, "S", "Strikethrough", strike, setStrike);
    }

    private void styleButton(int x, int y, int width, String letter, String tip,
                             BooleanSupplier get, Consumer<Boolean> set) {
        Button b = Button.builder(styleText(letter, get.getAsBoolean()), button -> {
            boolean next = !get.getAsBoolean();
            set.accept(next);
            button.setMessage(styleText(letter, next));
            DropBanner.preview(design());
        }).bounds(x, y, width, 20).build();
        b.setTooltip(Tooltip.create(Component.literal(tip)));
        addRenderableWidget(b);
    }

    private static Component styleText(String letter, boolean on) {
        return Component.literal(letter).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    private void slider(int x, int y, String label, float min, float max, Supplier<Float> get, Consumer<Float> set,
                        String format, float displayFactor) {
        addRenderableWidget(new ValueSlider(x, y, columnWidth, label, min, max, get, set, format, displayFactor));
    }

    private class ValueSlider extends AbstractSliderButton {
        private final String label;
        private final float min;
        private final float max;
        private final Consumer<Float> set;
        private final String format;
        private final float displayFactor;

        ValueSlider(int x, int y, int width, String label, float min, float max, Supplier<Float> get,
                    Consumer<Float> set, String format, float displayFactor) {
            super(x, y, width, 20, Component.empty(), (Math.clamp(get.get(), min, max) - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.set = set;
            this.format = format;
            this.displayFactor = displayFactor;
            updateMessage();
        }

        private float current() {
            return (float) (min + value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(Locale.ROOT, format, current() * displayFactor)));
        }

        @Override
        protected void applyValue() {
            set.accept(current());
            updateMessage();
            DropBanner.preview(design());
        }
    }

    private record Label(int x, int y, String text) {
    }

    private final List<Label> labels = new java.util.ArrayList<>();

    @Override
    protected void clearWidgets() {
        super.clearWidgets();
        labels.clear();
    }

    /** No darkening: the preview should look as in the game */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    /** The chosen design for this frame; the text "Design: Name" is only rebuilt when the name has changed */
    private BannerDesign vorbereiten() {
        BannerDesign d = design();
        if (!entwurfName.gilt(0L, d.name)) {
            entwurfName.setze(0L, d.name, "Design: " + d.name);
        }
        return d;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // A dark background behind list and controls, so the text stays readable (the edge is fixed since init())
        graphics.fill(0, 0, panelRechts, height, 0xB0101010);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        BannerDesign d = vorbereiten();
        graphics.text(font, TITEL, LIST_LEFT, 10, 0xFFFFFFFF, true);
        graphics.text(font, entwurfName.text(), LIST_LEFT + LIST_WIDTH + 16, 10, 0xFFFFAA00, true);
        // With an index instead of an iterator: no iterator object per frame
        for (int i = 0; i < labels.size(); i++) {
            Label label = labels.get(i);
            graphics.text(font, label.text(), label.x(), label.y(), 0xFFCCCCCC, true);
        }
        // The preview stands as long as the window is open, and, drawn last, it lies
        // over the window - the HUD pass leaves it out here
        DropBanner.keepPreview(d);
        DropBanner.render(graphics);
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
