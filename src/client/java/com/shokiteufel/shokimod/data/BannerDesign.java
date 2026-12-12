package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;

import java.util.ArrayList;
import java.util.List;

/**
 * A banner as the sandbox builds it: every special feature is a setting.
 *
 * There used to be twenty fixed styles, each its own piece of drawing code. Now
 * there is one model, and the old styles are templates within it - anyone who likes "Side card",
 * but in green and at the top left, copies the template and turns three sliders.
 *
 * Everything here is pure storage. It is drawn in DropBanner, edited in
 * BannerDesignScreen, moved in the HUD editor.
 */
public class BannerDesign {

    /** Where the banner hangs */
    public enum Anchor {
        FREE("Free (X/Y)"),
        BAND("Band across screen"),
        TOP("Top edge"),
        HOTBAR("Above hotbar"),
        RIGHT_EDGE("Right edge"),
        CENTER("Screen centre");

        public final String label;

        Anchor(String label) {
            this.label = label;
        }
    }

    public enum Background {
        NONE("None"),
        BOX("Dark box"),
        FILL("Coloured fill"),
        SPLIT("Split dark/colour"),
        /** From the accent colour into the dark - soft instead of a hard edge */
        GRADIENT("Fading colour"),
        /**
         * Like the game's titles (/title): behind every line its own strip in the darkening
         * that is set in the game settings, the text with a shadow, and the fade-out takes
         * half a second. Shape, frame and accent do not apply there.
         */
        TITLE("Like the game's title");

        public final String label;

        Background(String label) {
            this.label = label;
        }
    }

    /**
     * The outline of background and frame.
     *
     * It is drawn row by row: for everything except the rectangle there is no fill command in the
     * game, so every pixel row gets its own width. That costs
     * as much as a hundred rectangles - so nothing you would notice - and needs no
     * image files of its own that would have to be rescaled with every banner size.
     */
    public enum Shape {
        RECTANGLE("Rectangle"),
        ROUNDED("Rounded corners"),
        PILL("Pill (round ends)"),
        OVAL("Oval"),
        DIAMOND("Diamond"),
        /** The corners cut off instead of rounded - angular, but not rectangular */
        CUT("Cut corners");

        public final String label;

        Shape(String label) {
            this.label = label;
        }
    }

    public enum Frame {
        NONE("None"),
        SINGLE("Single"),
        DOUBLE("Double"),
        THICK("Thick"),
        /** Only the four corners - the banner looks framed without being locked in */
        CORNERS("Corner brackets");

        public final String label;

        Frame(String label) {
            this.label = label;
        }
    }

    public enum Accent {
        NONE("None"),
        LEFT_BAR("Bar on the left"),
        UNDERLINE("Underline"),
        SWEEP("Underline, sweeping in"),
        EDGES("Lines top and bottom"),
        DOT("Dot before the text"),
        DIVIDER("Line between headline and value");

        public final String label;

        Accent(String label) {
            this.label = label;
        }
    }

    public enum TextColour {
        ACCENT("Accent colour"),
        WHITE("White"),
        DARK("Dark"),
        GREY("Grey");

        public final String label;

        TextColour(String label) {
            this.label = label;
        }
    }

    public enum TextEffect {
        PLAIN("Plain"),
        SHADOW("Shadow"),
        OUTLINE("Outline"),
        GLOW("Glow");

        public final String label;

        TextEffect(String label) {
            this.label = label;
        }
    }

    /** Where the lines sit in the banner */
    public enum Align {
        CENTER("Centred"),
        LEFT("Left"),
        RIGHT("Right");

        public final String label;

        Align(String label) {
            this.label = label;
        }
    }

    public enum Icon {
        NONE("No icon"),
        MIDDLE("Between headline and value"),
        LEFT("Left of the text"),
        RIGHT("Right of the text");

        public final String label;

        Icon(String label) {
            this.label = label;
        }
    }

    /**
     * The sparks that rise next to the banner.
     *
     * What is stored is the name from the game, not the type itself: this class is
     * pure storage and is not supposed to know anything from Minecraft - otherwise, when
     * sharing a design, half of Minecraft would end up travelling through the clipboard. It is
     * resolved when playing; if the game no longer knows the name one day, it simply stays
     * silent instead of crashing.
     */
    public enum Particles {
        NONE("None", ""),
        TOTEM("Totem burst", "totem_of_undying"),
        HAPPY("Green sparkles", "happy_villager"),
        CRIT("Crit sparks", "crit"),
        ENCHANT("Enchanting runes", "enchant"),
        PORTAL("Portal swirl", "portal"),
        FLAME("Flames", "flame"),
        SOUL("Soul fire", "soul_fire_flame"),
        END_ROD("End rod", "end_rod"),
        GLOW("Glow", "glow"),
        HEART("Hearts", "heart"),
        NOTE("Notes", "note"),
        FIREWORK("Firework sparks", "firework"),
        SCRAPE("Scrape", "scrape"),
        TRIAL("Trial spawner flash", "trial_spawner_detection"),
        DRAGON("Dragon breath", "dragon_breath"),
        CHERRY("Cherry petals", "cherry_leaves");

        public final String label;
        /** The identifier in the game, without "minecraft:" */
        public final String particle;

        Particles(String label, String particle) {
            this.label = label;
            this.particle = particle;
        }
    }

    /**
     * The chests that can spring open.
     *
     * All from the game, none painted: a familiar thing feels more familiar, and
     * the pictures manage without files of their own.
     */
    public enum Chest {
        ENDER("Ender Chest", "ender_chest"),
        NORMAL("Chest", "chest"),
        TRAPPED("Trapped Chest", "trapped_chest"),
        BARREL("Barrel", "barrel"),
        SHULKER("Shulker Box", "shulker_box"),
        PURPLE_SHULKER("Purple Shulker Box", "purple_shulker_box"),
        GOLD("Gold Block", "gold_block"),
        DIAMOND("Diamond Block", "diamond_block"),
        BEACON("Beacon", "beacon"),
        DRAGON_EGG("Dragon Egg", "dragon_egg");

        public final String label;
        /** The identifier in the game - the picture is obtained from it */
        public final String item;

        Chest(String label, String item) {
            this.label = label;
            this.item = item;
        }
    }

    public enum Animation {
        NONE("None"),
        SLIDE_RIGHT("Slide in from the right"),
        SLIDE_LEFT("Slide in from the left"),
        DROP("Drop from the top"),
        RISE("Rise from the bottom"),
        POP("Pop"),
        TYPEWRITER("Typewriter"),
        FLASH("Flash"),
        /**
         * The big number: a crate that springs open.
         *
         * Four stages one after the other - the crate wobbles and bursts, the item
         * shoots out and falls back to its size, the name slides in from the
         * left, and finally the value. Just under two seconds altogether; in return it
         * stays up longer than the others, otherwise it would be over before the price
         * is there.
         */
        CHEST("Chest opening");

        public final String label;

        Animation(String label) {
            this.label = label;
        }
    }

    @Expose public String name = "New banner";

    @Expose public Anchor anchor = Anchor.FREE;
    @Expose public float x = 0.5f;
    @Expose public float y = 0.3f;
    @Expose public float scale = 1.0f;
    /** Space between text and edge, in pixels */
    @Expose public int padding = 10;

    @Expose public Background background = Background.BOX;
    /** Opacity of the background, 0 to 1 */
    @Expose public float backgroundAlpha = 0.75f;
    @Expose public Shape shape = Shape.RECTANGLE;
    /** How strongly the corners are rounded or cut. Only for ROUNDED and CUT */
    @Expose public int cornerRadius = 8;
    @Expose public Frame frame = Frame.NONE;
    @Expose public Accent accent = Accent.NONE;

    /** Font sizes as multiples of the default font */
    @Expose public float headlineSize = 2.0f;
    @Expose public float valueSize = 1.2f;
    @Expose public TextColour headlineColour = TextColour.ACCENT;
    @Expose public TextColour valueColour = TextColour.WHITE;
    @Expose public TextEffect textEffect = TextEffect.SHADOW;
    @Expose public Align align = Align.CENTER;

    /**
     * Font styles as the game knows them.
     *
     * Minecraft knows no second typeface, but four styles: bold, italic,
     * underlined, strikethrough. They stand as control characters in front of the text and
     * are counted when measuring the width - bold is one point wider per
     * character, and without counting that the box would sit off.
     */
    @Expose public boolean headlineBold = false;
    @Expose public boolean headlineItalic = false;
    @Expose public boolean headlineUnderline = false;
    @Expose public boolean headlineStrike = false;
    @Expose public boolean valueBold = false;
    @Expose public boolean valueItalic = false;
    @Expose public boolean valueUnderline = false;
    @Expose public boolean valueStrike = false;

    /** Before and after the heading, for instance "[ " and " ]" */
    @Expose public String prefix = "";
    @Expose public String suffix = "";
    /**
     * What stands to the left and right of the value.
     *
     * The brackets used to be hard-coded in the code that reports the find - anyone who did not
     * want them could do nothing. Here they are now just the default.
     */
    @Expose public String valuePrefix = "(";
    @Expose public String valueSuffix = ")";
    @Expose public boolean showValue = true;
    @Expose public boolean showTier = true;
    /**
     * Who caught it stands above the name instead of below it.
     *
     * Only relevant for the title look (Background.TITLE): there the catcher is by default in the lower
     * line, as in the game's titles. All other looks show it small above anyway.
     */
    @Expose public boolean nameAbove = false;

    @Expose public Icon icon = Icon.NONE;
    @Expose public float iconScale = 2.0f;

    @Expose public Animation animation = Animation.NONE;
    /** Which chest springs open - only applies to the Chest animation */
    @Expose public Chest chest = Chest.ENDER;
    @Expose public int durationMillis = 3000;
    /** Hex such as FFD700. Empty: the colour of the tier */
    @Expose public String colour = "";

    /**
     * The big entrance outside the banner.
     *
     * The item flies large across the screen, the way the Totem of
     * Undying does, and sparks rise around the player. Both belong to the
     * design and not to the tier: anyone who passes on their banner passes on the whole
     * entrance.
     */
    @Expose public boolean itemFlourish = false;
    @Expose public Particles particles = Particles.NONE;
    /** How long the sparks rise, in game ticks (20 per second) */
    @Expose public int particleTicks = 12;

    public BannerDesign copy() {
        // Field by field, so that a copy really is one. There used to be only
        // the fields of back then here: chest, brackets around the value and everything later
        // silently fell back to the default when copying
        BannerDesign d = new BannerDesign();
        d.name = name;
        d.anchor = anchor;
        d.x = x;
        d.y = y;
        d.scale = scale;
        d.padding = padding;
        d.background = background;
        d.backgroundAlpha = backgroundAlpha;
        d.shape = shape;
        d.cornerRadius = cornerRadius;
        d.frame = frame;
        d.accent = accent;
        d.headlineSize = headlineSize;
        d.valueSize = valueSize;
        d.headlineColour = headlineColour;
        d.valueColour = valueColour;
        d.textEffect = textEffect;
        d.align = align;
        d.headlineBold = headlineBold;
        d.headlineItalic = headlineItalic;
        d.headlineUnderline = headlineUnderline;
        d.headlineStrike = headlineStrike;
        d.valueBold = valueBold;
        d.valueItalic = valueItalic;
        d.valueUnderline = valueUnderline;
        d.valueStrike = valueStrike;
        d.prefix = prefix;
        d.suffix = suffix;
        d.valuePrefix = valuePrefix;
        d.valueSuffix = valueSuffix;
        d.showValue = showValue;
        d.showTier = showTier;
        d.nameAbove = nameAbove;
        d.icon = icon;
        d.iconScale = iconScale;
        d.animation = animation;
        d.chest = chest;
        d.durationMillis = durationMillis;
        d.colour = colour;
        d.itemFlourish = itemFlourish;
        d.particles = particles;
        d.particleTicks = particleTicks;
        return d;
    }

    /** Gson leaves missing or unknown values as null - then the default applies */
    public void repair() {
        BannerDesign def = new BannerDesign();
        if (name == null || name.isBlank()) name = def.name;
        if (anchor == null) anchor = def.anchor;
        if (background == null) background = def.background;
        if (shape == null) shape = def.shape;
        if (frame == null) frame = def.frame;
        if (accent == null) accent = def.accent;
        if (headlineColour == null) headlineColour = def.headlineColour;
        if (valueColour == null) valueColour = def.valueColour;
        if (textEffect == null) textEffect = def.textEffect;
        if (align == null) align = def.align;
        if (prefix == null) prefix = "";
        if (suffix == null) suffix = "";
        if (valuePrefix == null) valuePrefix = "";
        if (valueSuffix == null) valueSuffix = "";
        if (icon == null) icon = def.icon;
        if (animation == null) animation = def.animation;
        if (chest == null) chest = def.chest;
        if (particles == null) particles = def.particles;
        if (colour == null) colour = "";
        if (Float.isNaN(x)) x = def.x;
        if (Float.isNaN(y)) y = def.y;
        if (Float.isNaN(scale) || scale <= 0) scale = def.scale;
        if (Float.isNaN(backgroundAlpha)) backgroundAlpha = def.backgroundAlpha;
        if (Float.isNaN(headlineSize) || headlineSize <= 0) headlineSize = def.headlineSize;
        if (Float.isNaN(valueSize) || valueSize <= 0) valueSize = def.valueSize;
        if (Float.isNaN(iconScale) || iconScale <= 0) iconScale = def.iconScale;
        if (durationMillis < 1000) durationMillis = def.durationMillis;
        if (padding < 0 || padding > 60) padding = def.padding;
        if (cornerRadius < 0 || cornerRadius > 64) cornerRadius = def.cornerRadius;
        if (particleTicks < 1 || particleTicks > 100) particleTicks = def.particleTicks;
    }

    // ---- The previous styles as templates ----

    private static BannerDesign preset(String name, Anchor anchor, Background bg, float bgAlpha, Frame frame, Accent accent,
                                       float headline, float value, TextColour hc, TextColour vc, TextEffect effect,
                                       String prefix, String suffix, Icon icon, Animation animation) {
        BannerDesign d = new BannerDesign();
        d.name = name;
        d.anchor = anchor;
        d.background = bg;
        d.backgroundAlpha = bgAlpha;
        d.frame = frame;
        d.accent = accent;
        d.headlineSize = headline;
        d.valueSize = value;
        d.headlineColour = hc;
        d.valueColour = vc;
        d.textEffect = effect;
        d.prefix = prefix;
        d.suffix = suffix;
        d.icon = icon;
        d.animation = animation;
        return d;
    }

    /** The templates, in the old order - names stay, so that old settings still fit */
    /** The plain catch template: up to 1.16.14 the default of the catch alert, now one template among many */
    public static final String PLAIN_CATCH = "Plain catch";
    /** The template the catch alert uses as long as nobody chooses something else */
    public static final String SEA_CREATURE = "Sea creature";
    /**
     * The template for everything that used to be a simple band across the screen (deployables, effects,
     * chat rules, ability ready): the same band, without brackets around the second line, four seconds.
     */
    public static final String ALERT_BAND = "Alert band";
    /** The same for seven seconds - that is how long the SHINY banner has always stayed up */
    public static final String ALERT_BAND_LONG = "Alert band long";

    public static List<BannerDesign> presets() {
        List<BannerDesign> out = new ArrayList<>(25);
        out.add(preset("Classic band", Anchor.BAND, Background.BOX, 0.55f, Frame.NONE, Accent.EDGES, 3.0f, 1.6f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Compact strip", Anchor.HOTBAR, Background.BOX, 0.67f, Frame.NONE, Accent.UNDERLINE, 1.5f, 1.5f, TextColour.WHITE, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Big title", Anchor.CENTER, Background.NONE, 0f, Frame.NONE, Accent.NONE, 4.0f, 2.0f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Side card", Anchor.RIGHT_EDGE, Background.BOX, 0.78f, Frame.NONE, Accent.LEFT_BAR, 1.3f, 1.0f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "", "", Icon.NONE, Animation.SLIDE_RIGHT));
        out.add(preset("Top ribbon", Anchor.TOP, Background.FILL, 0.6f, Frame.NONE, Accent.NONE, 2.0f, 1.0f, TextColour.DARK, TextColour.DARK, TextEffect.PLAIN, "", "", Icon.NONE, Animation.DROP));
        out.add(preset("Outlined text", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.4f, 1.2f, TextColour.ACCENT, TextColour.WHITE, TextEffect.OUTLINE, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Boxed", Anchor.FREE, Background.BOX, 0.75f, Frame.SINGLE, Accent.NONE, 2.0f, 1.1f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Two tone", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.DIVIDER, 2.2f, 1.4f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Pop-in", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.6f, 1.2f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.POP));
        out.add(preset("Minimal dot", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.DOT, 1.0f, 1.0f, TextColour.WHITE, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Underline sweep", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.SWEEP, 2.2f, 1.2f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Double frame", Anchor.FREE, Background.BOX, 0.7f, Frame.DOUBLE, Accent.NONE, 1.9f, 1.1f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Glow", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.6f, 1.2f, TextColour.WHITE, TextColour.ACCENT, TextEffect.GLOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Left bar stack", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.LEFT_BAR, 1.8f, 1.0f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Small tag", Anchor.FREE, Background.FILL, 0.86f, Frame.NONE, Accent.NONE, 1.1f, 1.1f, TextColour.DARK, TextColour.DARK, TextEffect.PLAIN, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Brackets", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.4f, 1.2f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "[ ", " ]", Icon.NONE, Animation.NONE));
        out.add(preset("Split bar", Anchor.FREE, Background.SPLIT, 0.78f, Frame.NONE, Accent.NONE, 1.5f, 1.5f, TextColour.WHITE, TextColour.DARK, TextEffect.PLAIN, "", "", Icon.NONE, Animation.NONE));
        out.add(preset("Typewriter", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.2f, 1.2f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.TYPEWRITER));
        out.add(preset("Flash", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.4f, 1.2f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "", "", Icon.NONE, Animation.FLASH));
        out.add(preset("Chevrons", Anchor.FREE, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.2f, 1.2f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, ">> ", " <<", Icon.NONE, Animation.NONE));
        out.add(preset("Icon card", Anchor.FREE, Background.BOX, 0.75f, Frame.SINGLE, Accent.NONE, 1.6f, 1.6f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.MIDDLE, Animation.NONE));

        // ---- The new shapes and the big entrance ----
        //
        // They are at the back, so that the old numbers stay where they were
        BannerDesign pille = preset("Pill", Anchor.FREE, Background.FILL, 0.8f, Frame.NONE, Accent.NONE, 1.6f, 1.2f, TextColour.DARK, TextColour.DARK, TextEffect.PLAIN, "  ", "  ", Icon.NONE, Animation.POP);
        pille.shape = Shape.PILL;
        pille.padding = 14;
        out.add(pille);

        BannerDesign oval = preset("Oval badge", Anchor.CENTER, Background.BOX, 0.8f, Frame.SINGLE, Accent.NONE, 2.0f, 1.2f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.POP);
        oval.shape = Shape.OVAL;
        oval.padding = 22;
        oval.headlineBold = true;
        out.add(oval);

        BannerDesign karte = preset("Rounded card", Anchor.FREE, Background.GRADIENT, 0.85f, Frame.CORNERS, Accent.DIVIDER, 1.8f, 1.2f, TextColour.WHITE, TextColour.ACCENT, TextEffect.SHADOW, "", "", Icon.LEFT, Animation.SLIDE_LEFT);
        karte.shape = Shape.ROUNDED;
        karte.cornerRadius = 10;
        karte.headlineBold = true;
        out.add(karte);

        // The dye alert, as ShokiTeufel built and shared it on 12.09.2026.
        // His values were adopted, not my idea of them
        BannerDesign farbe = preset("Dye alert", Anchor.BAND, Background.NONE, 1.0f, Frame.NONE, Accent.NONE,
                2.62f, 2.46f, TextColour.ACCENT, TextColour.WHITE, TextEffect.PLAIN, "", "", Icon.MIDDLE, Animation.CHEST);
        farbe.shape = Shape.CUT;
        farbe.scale = 1.49f;
        farbe.iconScale = 2.03f;
        farbe.showTier = false;
        farbe.valuePrefix = "";
        farbe.valueSuffix = "";
        farbe.durationMillis = 5021;
        farbe.particles = Particles.FLAME;
        farbe.particleTicks = 53;
        out.add(farbe);

        // The catch alert: only the name, clear and small.
        //
        // The other templates show off a find - crate, sparks, large text.
        // When fishing, something turns up every few minutes, and then you want to read what
        // is there, not watch a performance. So no animation, no picture, no
        // background, and a font that does not get in the way next to the game
        BannerDesign fang = preset(PLAIN_CATCH, Anchor.BAND, Background.NONE, 0f, Frame.NONE,
                Accent.NONE, 2.4f, 1.0f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW,
                "", "", Icon.NONE, Animation.NONE);
        fang.showTier = false;
        fang.valuePrefix = "";
        fang.valueSuffix = "";
        fang.durationMillis = 2500;
        out.add(fang);

        BannerDesign auftritt = preset("Grand reveal", Anchor.CENTER, Background.NONE, 0f, Frame.NONE, Accent.NONE, 2.8f, 1.6f, TextColour.ACCENT, TextColour.WHITE, TextEffect.GLOW, "", "", Icon.MIDDLE, Animation.CHEST);
        auftritt.headlineBold = true;
        auftritt.itemFlourish = true;
        auftritt.particles = Particles.TOTEM;
        auftritt.particleTicks = 20;
        out.add(auftritt);

        // Feesh's banner: it is the game's title. The name four times the size and bold in the colour of the
        // rarity, below it at double size who caught it; in the middle, two seconds at full and
        // half a second to fade out. The measurements are those of the game (Gui.extractTitle), not estimated
        BannerDesign feesh = preset("Feesh", Anchor.CENTER, Background.TITLE, 0f, Frame.NONE, Accent.NONE,
                4.0f, 2.0f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE, Animation.NONE);
        feesh.headlineBold = true;
        feesh.showTier = false;
        feesh.valuePrefix = "";
        feesh.valueSuffix = "";
        feesh.durationMillis = 2500;
        out.add(feesh);

        // The catch banner that ShokiTeufel built on 19.10.2026 and shared as a code: the look of Feesh (the
        // game's title), the catcher grey and bold above the name, higher on the screen and with dragon breath.
        // His values were adopted, not my idea of them. It is the default of the catch alert
        BannerDesign meer = preset(SEA_CREATURE, Anchor.FREE, Background.TITLE, 0.25797874f, Frame.NONE, Accent.DIVIDER,
                4.0425534f, 1.9242021f, TextColour.ACCENT, TextColour.GREY, TextEffect.SHADOW, "", "", Icon.NONE,
                Animation.NONE);
        meer.x = 0.5f;
        meer.y = 0.3f;
        meer.scale = 0.9965426f;
        meer.padding = 10;
        meer.cornerRadius = 9;
        meer.valueBold = true;
        meer.valuePrefix = "";
        meer.valueSuffix = "";
        meer.showTier = false;
        meer.nameAbove = true;
        meer.iconScale = 1.9800532f;
        meer.durationMillis = 2500;
        meer.particles = Particles.DRAGON;
        meer.particleTicks = 12;
        out.add(meer);

        // The old band that became a design with the banner change (1.16.20): all messages that showed a
        // fixed band until then use it by default and can be changed in the sandbox
        BannerDesign alarm = preset(ALERT_BAND, Anchor.BAND, Background.BOX, 0.55f, Frame.NONE, Accent.EDGES,
                3.0f, 1.6f, TextColour.ACCENT, TextColour.WHITE, TextEffect.SHADOW, "", "", Icon.NONE,
                Animation.NONE);
        alarm.valuePrefix = "";
        alarm.valueSuffix = "";
        alarm.durationMillis = 4000;
        out.add(alarm);
        BannerDesign lang = alarm.copy();
        lang.name = ALERT_BAND_LONG;
        lang.durationMillis = 7000;
        out.add(lang);
        return out;
    }

    /** The template name for the old style name, for instance CHEVRON -> "Chevrons" */
    public static String presetNameFor(String legacyStyle) {
        if (legacyStyle == null) return "Classic band";
        return switch (legacyStyle) {
            case "COMPACT" -> "Compact strip";
            case "TITLE" -> "Big title";
            case "CARD" -> "Side card";
            case "RIBBON" -> "Top ribbon";
            case "OUTLINE" -> "Outlined text";
            case "BOXED" -> "Boxed";
            case "TWO_TONE" -> "Two tone";
            case "POP" -> "Pop-in";
            case "MINIMAL" -> "Minimal dot";
            case "SWEEP" -> "Underline sweep";
            case "DOUBLE_FRAME" -> "Double frame";
            case "GLOW" -> "Glow";
            case "SIDEBAR" -> "Left bar stack";
            case "TAG" -> "Small tag";
            case "BRACKETS" -> "Brackets";
            case "SPLIT" -> "Split bar";
            case "TYPEWRITER" -> "Typewriter";
            case "FLASH" -> "Flash";
            case "CHEVRON" -> "Chevrons";
            case "ICON" -> "Icon card";
            default -> "Classic band";
        };
    }
}
