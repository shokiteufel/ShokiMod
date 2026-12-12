package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.CustomMob;
import com.shokiteufel.shokimod.data.MobVisual;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * List of user-defined mobs, and importing from the surroundings.
 *
 * There are two ways to import: mobs with a name are taken from their name tags, mobs without one
 * by their entity type. Most Critter Safari mobs fall into the latter group.
 */
public class CustomMobScreen extends Screen {

    private static final int ROW_HEIGHT = 24;
    private static final int ROW_WIDTH = 412;
    private static final int WIDGET_HEIGHT = 20;
    private static final int LIST_TOP = 62;

    // Display name and search condition are held separately, so one row is split into four
    private static final int COLUMN_TOGGLE = 0;
    private static final int COLUMN_LABEL = 36;
    private static final int COLUMN_DEFAULT = 156;
    private static final int COLUMN_MATCH = 190;
    private static final int COLUMN_FLAGS = 270;
    private static final int COLUMN_SWATCH = 352;
    private static final int COLUMN_DELETE = 390;
    private static final int LABEL_WIDTH = 116;
    private static final int MATCH_WIDTH = 76;

    private enum Tab {
        LIST("Your list"),
        NAMED("Named mobs"),
        TYPED("Unnamed mobs");

        final String title;

        Tab(String title) {
            this.title = title;
        }
    }

    private final Screen parent;
    private Tab tab;
    private int page;
    private boolean hideNpcs = true;
    private List<Candidate> candidates = new ArrayList<>();
    /** "Named mobs within 48 blocks ..." - neu gebaut nur, wenn sich die Radius-Eingabe in der Config ändert */
    private final FensterText.Gemerkt hinweisNamed = new FensterText.Gemerkt();

    /** A candidate grouped from the surroundings. Name mode uses pattern, type mode uses the rest */
    private record Candidate(String label, String pattern, String typeId, boolean invisible,
                             String variant, int color, int count, double distance) {
        boolean isTypeMode() {
            return pattern == null;
        }
    }

    public CustomMobScreen(Screen parent, boolean pickMode) {
        super(Component.literal("Customize"));
        this.parent = parent;
        this.tab = pickMode ? Tab.NAMED : Tab.LIST;
    }

    private List<CustomMob> targets() {
        return ModConfig.INSTANCE.mobVisuals.customTargets;
    }

    private double radius() {
        return ModConfig.INSTANCE.mobVisuals.pickRadiusBlocks();
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 64 - LIST_TOP) / ROW_HEIGHT);
    }

    private int itemCount() {
        return tab == Tab.LIST ? targets().size() : candidates.size();
    }

    private int pageCount() {
        return Math.max(1, (itemCount() + rowsPerPage() - 1) / rowsPerPage());
    }

    @Override
    protected void init() {
        if (tab != Tab.LIST) {
            scanNearby();
        }
        page = Math.min(page, pageCount() - 1);

        int left = width / 2 - ROW_WIDTH / 2;
        int rows = rowsPerPage();
        int start = page * rows;

        for (int i = 0; i < rows && start + i < itemCount(); i++) {
            int y = LIST_TOP + i * ROW_HEIGHT;
            if (tab == Tab.LIST) {
                addManageRow(targets().get(start + i), left, y);
            } else {
                addPickRow(candidates.get(start + i), left, y);
            }
        }

        buildTabs(left);
        buildFooter(left);
    }

    private void buildTabs(int left) {
        int tabWidth = ROW_WIDTH / 3;
        int x = left;
        for (Tab t : Tab.values()) {
            Button b = Button.builder(Component.literal(t.title), button -> {
                tab = t;
                page = 0;
                rebuild();
            }).bounds(x, 26, tabWidth - 2, WIDGET_HEIGHT).build();
            b.active = tab != t;
            addRenderableWidget(b);
            x += tabWidth;
        }
    }

    private void addPickRow(Candidate candidate, int x, int y) {
        boolean already = isKnown(candidate);
        String suffix = (candidate.count() > 1 ? "  §7×" + candidate.count() : "")
                + "  §8" + Math.round(candidate.distance()) + "m"
                + (already ? "  §2✔" : "");

        Button add = Button.builder(Component.literal(candidate.label() + suffix), button -> {
            addCandidate(candidate);
            rebuild();
        }).bounds(x, y, ROW_WIDTH, WIDGET_HEIGHT).build();
        add.active = !already;
        add.setTooltip(Tooltip.create(Component.literal(already
                ? "Already in your list"
                : candidate.isTypeMode()
                        ? "Matches by entity type" + (candidate.variant().isEmpty()
                                ? "" : " and variant " + candidate.variant())
                        : "Matches by name: \"" + candidate.pattern() + "\"")));
        addRenderableWidget(add);
    }

    private void addManageRow(CustomMob mob, int x, int y) {
        addRenderableWidget(Button.builder(onOff(mob.enabled), button -> {
            mob.enabled = !mob.enabled;
            button.setMessage(onOff(mob.enabled));
        }).bounds(x + COLUMN_TOGGLE, y, 36, WIDGET_HEIGHT).build());

        // Display name. This text also appears on the nameplate. Independent of the search condition
        EditBox labelBox = new EditBox(font, x + COLUMN_LABEL, y, LABEL_WIDTH, WIDGET_HEIGHT,
                Component.literal("Display name"));
        labelBox.setMaxLength(48);
        labelBox.setValue(mob.label == null ? "" : mob.label);
        labelBox.setHint(Component.literal("shown name"));
        labelBox.setResponder(value -> mob.label = value);
        addRenderableWidget(labelBox);

        // Zurücksetzen auf den Namen, den ShokiMod beim Übernehmen geliefert hat
        Button reset = Button.builder(Component.literal("Def"), button -> {
            mob.label = mob.fallbackLabel();
            rebuild();
        }).bounds(x + COLUMN_DEFAULT, y, 30, WIDGET_HEIGHT).build();
        reset.setTooltip(Tooltip.create(Component.literal(
                "Reset the shown name to \"" + mob.fallbackLabel() + "\"")));
        reset.active = !mob.fallbackLabel().equals(mob.label);
        addRenderableWidget(reset);

        if (mob.isNameMode()) {
            // Search condition. Changing it does not change the display name
            EditBox matchBox = new EditBox(font, x + COLUMN_MATCH, y, MATCH_WIDTH, WIDGET_HEIGHT,
                    Component.literal("Match"));
            matchBox.setMaxLength(64);
            matchBox.setValue(mob.pattern);
            matchBox.setHint(Component.literal("word(s) of the name"));
            matchBox.setResponder(value -> mob.pattern = value);
            addRenderableWidget(matchBox);
        } else {
            // Type-based entries are not editable; only show what they match
            Button info = Button.builder(
                    Component.literal("§7" + shortTypeName(mob)), button -> {
                    }).bounds(x + COLUMN_MATCH, y, MATCH_WIDTH, WIDGET_HEIGHT).build();
            info.active = false;
            info.setTooltip(Tooltip.create(Component.literal(
                    "Entity type: " + mob.typeId
                            + (mob.invisibleOnly ? "  |  invisible only" : "")
                            + (mob.variant.isEmpty() ? "" : "  |  variant: " + mob.variant))));
            addRenderableWidget(info);
        }

        // Die drei Anzeigen dieses einen Mobs. Grün heißt an
        addFlag(x + COLUMN_FLAGS, y, "N", "Name plate", mob.showName, value -> mob.showName = value);
        addFlag(x + COLUMN_FLAGS + 20, y, "H", "Highlight (glow)", mob.showHighlight, value -> mob.showHighlight = value);
        addFlag(x + COLUMN_FLAGS + 40, y, "L", "Line to the nearest one", mob.showLine, value -> mob.showLine = value);
        addFlag(x + COLUMN_FLAGS + 60, y, "B", "Box around the hitbox", mob.showBox, value -> mob.showBox = value);

        addRenderableWidget(new ColorSwatchButton(x + COLUMN_SWATCH, y, 36, WIDGET_HEIGHT,
                () -> mob.color, () -> 255, () -> openColorPicker(mob)));

        addRenderableWidget(Button.builder(
                Component.literal("✕").withStyle(ChatFormatting.RED), button -> {
                    targets().remove(mob);
                    rebuild();
                }).bounds(x + COLUMN_DELETE, y, 20, WIDGET_HEIGHT).build());
    }

    private void addFlag(int x, int y, String letter, String what, boolean on,
                         java.util.function.Consumer<Boolean> set) {
        boolean[] state = {on};
        Button flag = Button.builder(flagLabel(letter, state[0]), button -> {
            state[0] = !state[0];
            set.accept(state[0]);
            button.setMessage(flagLabel(letter, state[0]));
        }).bounds(x, y, 18, WIDGET_HEIGHT).build();
        flag.setTooltip(Tooltip.create(Component.literal(what + " for this mob")));
        addRenderableWidget(flag);
    }

    private static Component flagLabel(String letter, boolean on) {
        return Component.literal(letter).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    /** "entity.minecraft.tropical_fish" -> "tropical_fish (pink)" */
    private static String shortTypeName(CustomMob mob) {
        String id = mob.typeId == null ? "" : mob.typeId;
        int dot = id.lastIndexOf('.');
        String shortId = dot >= 0 ? id.substring(dot + 1) : id;
        if (!mob.variant.isEmpty()) shortId += " (" + mob.variant.toLowerCase() + ")";
        if (mob.invisibleOnly) shortId += " [inv]";
        return shortId;
    }

    private void buildFooter(int left) {
        int y = height - 30;

        if (tab == Tab.LIST) {
            addRenderableWidget(Button.builder(Component.literal("Add empty"), button -> {
                targets().add(CustomMob.byName("", CustomMob.DEFAULT_COLOR));
                rebuild();
            }).bounds(left, y, 100, WIDGET_HEIGHT).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Rescan"), button -> rebuild())
                    .bounds(left, y, 80, WIDGET_HEIGHT).build());

            if (tab == Tab.NAMED) {
                addRenderableWidget(Button.builder(
                        Component.literal(hideNpcs ? "NPCs: hidden" : "NPCs: shown"), button -> {
                            hideNpcs = !hideNpcs;
                            rebuild();
                        }).bounds(left + 84, y, 110, WIDGET_HEIGHT).build());
            }
        }

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + ROW_WIDTH - 132, y, 20, WIDGET_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + ROW_WIDTH - 108, y, 20, WIDGET_HEIGHT).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + ROW_WIDTH - 80, y, 80, WIDGET_HEIGHT).build());
    }

    private void openColorPicker(CustomMob mob) {
        if (minecraft == null) return;
        minecraft.setScreenAndShow(new ColorPickerScreen(this, mob.color, 255,
                (rgb, fillAlpha) -> mob.color = rgb));
    }

    private boolean isKnown(Candidate candidate) {
        if (candidate.isTypeMode()) {
            return targets().stream().anyMatch(m -> !m.isNameMode()
                    && candidate.typeId().equals(m.typeId)
                    && candidate.invisible() == m.invisibleOnly
                    && candidate.variant().equalsIgnoreCase(m.variant));
        }
        return targets().stream().anyMatch(m -> m.isNameMode()
                && m.pattern != null && m.pattern.equalsIgnoreCase(candidate.pattern()));
    }

    private void addCandidate(Candidate candidate) {
        if (isKnown(candidate)) return;
        // The list heading contains color codes, so strip them from the display name being saved
        String plainLabel = CustomMob.normalize(candidate.label());
        targets().add(candidate.isTypeMode()
                ? CustomMob.byType(candidate.typeId(), plainLabel, candidate.invisible(),
                        candidate.variant(), candidate.color())
                : CustomMob.byName(candidate.pattern(), candidate.color()));
    }

    /** Collects the surroundings. Depending on the tab, splits them into named and unnamed */
    private void scanNearby() {
        candidates = new ArrayList<>();
        if (minecraft == null || minecraft.level == null || minecraft.player == null) return;

        // With a large radius an AABB search would crawl through even empty sections,
        // so filter the loaded entities by distance. This costs the same regardless of the radius
        double reach = radius();
        double reachSqr = reach * reach;
        Map<String, Candidate> merged = new LinkedHashMap<>();

        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity == minecraft.player) continue;
            double distanceSqr = entity.distanceToSqr(minecraft.player);
            if (distanceSqr > reachSqr) continue;
            double distance = Math.sqrt(distanceSqr);
            boolean named = entity.getCustomName() != null;

            if (tab == Tab.NAMED) {
                if (!named) continue;
                String cleaned = CustomMob.cleanPattern(entity.getCustomName().getString());
                if (cleaned.isEmpty()) continue;
                if (hideNpcs && looksLikeNpc(entity)) continue;
                merge(merged, cleaned, new Candidate(cleaned, cleaned, null, false, "",
                        CustomMob.DEFAULT_COLOR, 1, distance));
            } else {
                // Named ones are handled by the name tab. Here the rest are grouped by type
                if (named) continue;
                if (entity instanceof Player) continue;
                if (entity instanceof ArmorStand stand && stand.isMarker()) continue;

                String typeId = entity.getType().getDescriptionId();
                String variant = CustomMob.variantOf(entity);
                boolean invisible = entity.isInvisible();

                // ShokiMod kennt viele dieser Mobs bereits beim Namen. Dann übernehmen wir
                // dessen Bezeichnung und Farbe als Vorgabe, statt "Tropical Fish" anzuzeigen.
                String known = EntityHighlightManager.describe(entity);
                String display = known != null
                        ? known
                        : entity.getType().getDescription().getString()
                                + (variant.isEmpty() ? "" : " §7(" + variant.toLowerCase() + ")")
                                + (invisible ? " §8[invisible]" : "");
                int color = CustomMob.DEFAULT_COLOR;
                String key = typeId + "|" + invisible + "|" + variant;
                merge(merged, key, new Candidate(display, null, typeId, invisible, variant,
                        color, 1, distance));
            }
        }

        candidates = new ArrayList<>(merged.values());
        candidates.sort((a, b) -> Double.compare(a.distance(), b.distance()));
    }

    private static void merge(Map<String, Candidate> merged, String key, Candidate fresh) {
        Candidate previous = merged.get(key);
        merged.put(key, previous == null ? fresh
                : new Candidate(previous.label(), previous.pattern(), previous.typeId(),
                        previous.invisible(), previous.variant(), previous.color(),
                        previous.count() + 1, Math.min(previous.distance(), fresh.distance())));
    }

    /**
     * Roughly filters out NPCs and signs.
     * Hypixel NPCs are player entities and signs are armor stands without a body,
     * so they are told apart by whether there is an ordinary mob nearby.
     */
    private boolean looksLikeNpc(Entity nameTag) {
        if (nameTag instanceof Player) return true;
        AABB box = nameTag.getBoundingBox().inflate(4.0);
        List<LivingEntity> mobs = minecraft.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> !(e instanceof ArmorStand) && e != minecraft.player && !(e instanceof Player));
        return mobs.isEmpty();
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private static Component onOff(boolean on) {
        return on ? Component.literal("ON").withStyle(ChatFormatting.GREEN)
                : Component.literal("OFF").withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, 10, 0xFFFFFFFF);

        // Feste Texte kommen aus dem Zwischenspeicher (je Zeichenkette ein geteiltes Component), nicht aus einem neuen Aufbau je Bild
        graphics.centeredText(font, hinweis(), centerX, LIST_TOP - 24, 0xFF808080);

        // Spaltenüberschriften, damit klar ist welches Feld was tut
        if (tab == Tab.LIST && !targets().isEmpty()) {
            int left = centerX - ROW_WIDTH / 2;
            graphics.text(font, FensterText.dunkelgrau("Shown name"),
                    left + COLUMN_LABEL, LIST_TOP - 11, 0xFF808080);
            graphics.text(font, FensterText.dunkelgrau("Matches"),
                    left + COLUMN_MATCH, LIST_TOP - 11, 0xFF808080);
            graphics.text(font, FensterText.dunkelgrau("Color"),
                    left + COLUMN_SWATCH, LIST_TOP - 11, 0xFF808080);
        }

        if (itemCount() == 0) {
            graphics.centeredText(font, leerMeldung(), centerX, LIST_TOP + 12, 0xFFAAAAAA);
        }

        if (pageCount() > 1) {
            // "2 / 5" wird nur neu gebaut, wenn sich Seite oder Seitenzahl ändern
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    /**
     * Der Hinweis unter dem Titel. Je Reiter ein fester Text; nur der des Namen-Reiters enthält den Radius, und der kommt aus
     * einer frei getippten Zeichenkette der Config (pickRadiusBlocks liest sie mit parseDouble) - deshalb über ihre Identität
     * gemerkt statt in jedem Bild gelesen und umgerechnet.
     */
    private Component hinweis() {
        return switch (tab) {
            case LIST -> FensterText.dunkelgrau("Applies to highlight, tracer and nameplate – anywhere, not just one area.");
            case NAMED -> {
                String eingabe = ModConfig.INSTANCE.mobVisuals.pickRadius;
                if (!hinweisNamed.gilt(0L, eingabe)) {
                    hinweisNamed.setze(0L, eingabe, Component.literal(
                            "Named mobs within " + (int) radius() + " blocks. Click to keep one.")
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
                yield hinweisNamed.component();
            }
            case TYPED -> FensterText.dunkelgrau("Mobs without a name, grouped by entity type. Click to keep one.");
        };
    }

    /** Was bei leerer Liste dasteht - je Reiter ein fester Text */
    private Component leerMeldung() {
        return switch (tab) {
            case LIST -> FensterText.grau("No entries yet – use the two tabs above.");
            case NAMED -> FensterText.grau("Nothing named nearby.");
            case TYPED -> FensterText.grau("Nothing unnamed nearby.");
        };
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }

    @Override
    public void removed() {
        targets().removeIf(m -> (m.pattern == null || m.pattern.isBlank())
                && (m.typeId == null || m.typeId.isEmpty()));
        ModConfig.INSTANCE.saveNow();
    }
}
