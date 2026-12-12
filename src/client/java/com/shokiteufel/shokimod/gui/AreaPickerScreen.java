package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ChatRule;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.KnownAreas;
import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Multiple selection of the areas in which a chat rule should apply.
 *
 * If nothing is ticked, the rule applies everywhere - that is how Skyblocker does it too.
 */
public class AreaPickerScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int COLUMNS = 3;
    private static final int COLUMN_WIDTH = 150;
    private static final int LIST_TOP = 56;

    private final Screen parent;
    /** The list being edited - for chat rules that of the rule, for the HUD that of the box */
    private final List<String> selection;
    private final String emptyHint;
    private final Runnable onChange;
    private int page;

    public AreaPickerScreen(Screen parent, ChatRule rule) {
        this(parent, "Areas", rule.areas, "Nothing selected - the rule works everywhere", null);
    }

    /**
     * The same picker for every area list.
     *
     * @param onChange is called after every change - saving belongs there
     */
    public AreaPickerScreen(Screen parent, String title, List<String> selection,
                            String emptyHint, Runnable onChange) {
        super(Component.literal(title));
        this.parent = parent;
        this.selection = selection;
        this.emptyHint = emptyHint;
        this.onChange = onChange;
    }

    private void changed() {
        if (onChange != null) onChange.run();
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int perPage() {
        return rowsPerPage() * COLUMNS;
    }

    /**
     * The area list, built once and kept: KnownAreas.all() creates set and list anew on every call, and the
     * window asks for it several times per frame. It is only rebuilt when an area is added (KnownAreas.observe appends
     * entered areas to the list of discovered ones, otherwise nobody changes it) or the config has a different list -
     * and on every rebuild of the window ({@link #init()}).
     */
    private List<String> gebiete;
    private List<String> gebieteQuelle;
    private int gebieteStand = -1;
    /** "2 area(s) selected" - rebuilt only when the number of ticks changes */
    private final FensterText.Gemerkt auswahl = new FensterText.Gemerkt();
    /** "... 3 area(s) added by visiting them" - rebuilt only when an area is added */
    private final FensterText.Gemerkt entdeckt = new FensterText.Gemerkt();

    private List<String> areas() {
        List<String> quelle = ModConfig.INSTANCE.chat.discoveredAreas;
        int stand = quelle == null ? 0 : quelle.size();
        if (gebiete == null || quelle != gebieteQuelle || stand != gebieteStand) {
            gebiete = KnownAreas.all();
            gebieteQuelle = quelle;
            gebieteStand = stand;
        }
        return gebiete;
    }

    /** The composed texts of the screen: built only when their sources have changed */
    private void texteAktualisieren() {
        int gewaehlt = selection.size();
        if (!auswahl.gilt(gewaehlt)) {
            auswahl.setze(gewaehlt, Component.literal(gewaehlt == 0 ? emptyHint : gewaehlt + " area(s) selected")
                    .withStyle(gewaehlt == 0 ? ChatFormatting.GRAY : ChatFormatting.GREEN));
        }
        int dazu = KnownAreas.discoveredCount();
        if (!entdeckt.gilt(dazu)) {
            entdeckt.setze(dazu, Component.literal("▸ marks where you are now  ·  " + dazu
                    + " area(s) added by visiting them").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private int pageCount() {
        return Math.max(1, (areas().size() + perPage() - 1) / perPage());
    }

    @Override
    protected void init() {
        // Every rebuild reads the list fresh, as before
        gebiete = null;
        page = Math.min(page, pageCount() - 1);

        List<String> areas = areas();
        int gridWidth = COLUMNS * (COLUMN_WIDTH + 4) - 4;
        int left = width / 2 - gridWidth / 2;
        int start = page * perPage();

        for (int i = 0; i < perPage() && start + i < areas.size(); i++) {
            String area = areas.get(start + i);
            int column = i % COLUMNS;
            int row = i / COLUMNS;
            int x = left + column * (COLUMN_WIDTH + 4);
            int y = LIST_TOP + row * ROW_HEIGHT;

            addRenderableWidget(Button.builder(areaLabel(area), button -> {
                toggle(area);
                button.setMessage(areaLabel(area));
            }).bounds(x, y, COLUMN_WIDTH, 20).build());
        }

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal("Clear all"), button -> {
            selection.clear();
            changed();
            rebuild();
        }).bounds(left, y, 90, 20).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + 98, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 122, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth - 90, y, 90, 20).build());
    }

    private void toggle(String area) {
        if (!selection.removeIf(entry -> entry.equalsIgnoreCase(area))) selection.add(area);
        changed();
    }

    private Component areaLabel(String area) {
        boolean selected = selection.stream().anyMatch(entry -> entry.equalsIgnoreCase(area));
        boolean here = area.equals(GameState.Server.map);

        Component name = Component.literal((here ? "▸ " : "") + area)
                .withStyle(selected ? ChatFormatting.GREEN
                        : here ? ChatFormatting.WHITE : ChatFormatting.GRAY);
        return selected ? Component.literal("✔ ").withStyle(ChatFormatting.GREEN).append(name) : name;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, 14, 0xFFFFFFFF);

        // Both lines sit ready in cached fields; rebuilt only when their sources change
        texteAktualisieren();
        graphics.centeredText(font, auswahl.component(), centerX, 28, 0xFFAAAAAA);
        graphics.centeredText(font, entdeckt.component(), centerX, 40, 0xFF808080);

        if (pageCount() > 1) {
            // "2 / 5" is only rebuilt when the page or the number of pages changes
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
