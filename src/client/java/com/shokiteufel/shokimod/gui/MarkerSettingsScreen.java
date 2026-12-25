package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Alternative presentation of the marker settings.
 *
 * In the config every option needs its own line, because MoulConfig renders only one
 * control per entry. Here switch, name and color are side by side,
 * as in the list of your own mobs.
 */
public class MarkerSettingsScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int ROW_WIDTH = 344;
    private static final int WIDGET_HEIGHT = 20;
    private static final int LIST_TOP = 48;

    private static final int COLUMN_TOGGLE = 0;
    private static final int COLUMN_LABEL = 52;
    private static final int COLUMN_TEST = 252;
    private static final int COLUMN_SWATCH = 300;

    private final Screen parent;

    /** One line ties together the switch and color of a marker */
    private record Row(String label, String hint,
                       BooleanSupplier enabled, Consumer<Boolean> setEnabled,
                       IntSupplier colour, IntConsumer setColour,
                       /** Optional: shows the effect immediately, without waiting for the occasion */
                       Runnable preview) {
    }

    public MarkerSettingsScreen(Screen parent) {
        super(Component.literal("Marker settings"));
        this.parent = parent;
    }

    /**
     * The lines, built once (in {@link #init()}) and kept: label and hint are fixed texts, and the lambdas read the
     * setting only when they are called. The frame does not build them anew each time (six lines with 17 lambdas).
     */
    private List<Row> zeilen;

    private static List<Row> rows() {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return List.of(
                new Row("Sparkling critters", "Rare critters, found by their name prefix",
                        () -> c.sparklingEnabled, v -> c.sparklingEnabled = v,
                        c::sparklingColorRGB, rgb -> c.sparklingColor = hex(rgb), null),
                new Row("Breakable walls", "Snooper walls in the Cavern, Troodon walls in the Icy biome",
                        () -> c.highlightSafariWalls, v -> c.highlightSafariWalls = v,
                        c::wallColorRGB, rgb -> c.wallColor = hex(rgb), null),
                new Row("Rockmite mounds", "Found by their hitbox instead of their texture",
                        () -> c.highlightMounds, v -> c.highlightMounds = v,
                        c::moundColorRGB, rgb -> c.moundColor = hex(rgb), null),
                new Row("Floor drops", "Foraging drops lying on the ground, found by their spawn particle",
                        () -> c.enableFloorDrops, v -> c.enableFloorDrops = v,
                        c::floorDropColorRGB, rgb -> c.floorDropColor = hex(rgb), null),
                new Row("Bee nests", "Nests in the Forest biome; harvested ones stop showing",
                        () -> c.highlightNests, v -> c.highlightNests = v,
                        c::nestColorRGB, rgb -> c.nestColor = hex(rgb), null),
                new Row("Hideonwall / floor", "Frame within 10 blocks, not through walls",
                        () -> c.markHideon, v -> c.markHideon = v,
                        c::hideonColorRGB, rgb -> c.hideonColor = hex(rgb), null),
                new Row("Duplico", "Frame within 10 blocks, not through walls",
                        () -> c.markDuplico, v -> c.markDuplico = v,
                        c::duplicoColorRGB, rgb -> c.duplicoColor = hex(rgb), null),
                // Line without a color: colour stays null, then no color field is built
                new Row("Only in matching biome", "Show Safari markers only while you are in their biome",
                        () -> c.safariBiomeOnly, v -> c.safariBiomeOnly = v,
                        null, null, null)
        );
    }

    private static String hex(int rgb) {
        return String.format("%06X", rgb & 0xFFFFFF);
    }

    @Override
    protected void init() {
        int left = width / 2 - ROW_WIDTH / 2;
        List<Row> rows = rows();
        zeilen = rows;

        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = LIST_TOP + i * ROW_HEIGHT;

            addRenderableWidget(Button.builder(onOff(row.enabled().getAsBoolean()), button -> {
                boolean next = !row.enabled().getAsBoolean();
                row.setEnabled().accept(next);
                button.setMessage(onOff(next));
            }).bounds(left + COLUMN_TOGGLE, y, 44, WIDGET_HEIGHT).build());

            if (row.preview() != null) {
                Button test = Button.builder(Component.literal("Test"),
                                button -> row.preview().run())
                        .bounds(left + COLUMN_TEST, y, 44, WIDGET_HEIGHT).build();
                test.setTooltip(Tooltip.create(Component.literal(
                        "Shows the banner right now, with the colour set here.")));
                addRenderableWidget(test);
            }

            if (row.colour() != null) {
                addRenderableWidget(new ColorSwatchButton(left + COLUMN_SWATCH, y, 44, WIDGET_HEIGHT,
                        row.colour(), () -> 255, () -> openPicker(row)));
            }
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 50, height - 32, 100, WIDGET_HEIGHT).build());
    }

    private void openPicker(Row row) {
        if (minecraft == null) return;
        minecraft.setScreenAndShow(new ColorPickerScreen(this, row.colour().getAsInt(), 255,
                (rgb, fillAlpha) -> row.setColour().accept(rgb)));
    }

    private static Component onOff(boolean on) {
        return on ? Component.literal("ON").withStyle(ChatFormatting.GREEN)
                : Component.literal("OFF").withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        int left = centerX - ROW_WIDTH / 2;
        graphics.centeredText(font, this.title, centerX, 16, 0xFFFFFFFF);
        // Fixed texts: built once per string and shared, not in every frame
        graphics.centeredText(font, FensterText.dunkelgrau("Switch and colour side by side"), centerX, 30, 0xFF808080);

        List<Row> rows = zeilen;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            graphics.text(font, FensterText.text(row.label()), left + COLUMN_LABEL, y + 2, 0xFFFFFFFF);
            graphics.text(font, FensterText.dunkelgrau(row.hint()), left + COLUMN_LABEL, y + 12, 0xFF707070);
        }
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }
}
