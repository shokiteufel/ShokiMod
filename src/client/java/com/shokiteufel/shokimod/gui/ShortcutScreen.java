package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.CommandAlias;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.Shortcut;
import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.handler.ShortcutHandler;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Two tabs: keys that send commands, and aliases that replace a short command with a longer one.
 *
 * <b>Keys:</b> one line per key with checkbox, key and text. The checkbox turns the line on and off. If several are on the same key, only the one with
 * the checkbox applies - whoever sets the checkbox on another takes it from the first. This way variants can be kept and switched with one click.
 *
 * <b>Aliases</b> (since 2.5.13, modeled on Skyblocker's shortcuts): one line per alias with checkbox, the short command and the command that is sent
 * instead - {@code /g} becomes {@code /warp garden}. What you type after the alias is appended. The same rule with the checkbox as for the keys: The same
 * alias twice, only the one with the checkbox applies. The rule itself is in {@link CommandAlias#rewrite}.
 *
 * A single window without subwindows: The lines are editable right away, and saving happens on closing.
 */
public class ShortcutScreen extends Screen {

    private enum Tab {
        KEYS, ALIASES
    }

    private static final int ROW_HEIGHT = 24;
    private static final int WIDGET_HEIGHT = 20;
    private static final int TITLE_Y = 8;
    private static final int TAB_Y = 20;
    private static final int TAB_WIDTH = 120;
    private static final int NOTE_Y = 46;
    private static final int LIST_TOP = 72;
    private static final int CHECK_WIDTH = 20;
    private static final int KEY_WIDTH = 84;
    private static final int DELETE_WIDTH = 20;
    private static final int GAP = 4;
    private static final int COMMAND_WIDTH = 236;
    private static final int ROW_WIDTH = CHECK_WIDTH + GAP + KEY_WIDTH + GAP + COMMAND_WIDTH + GAP + DELETE_WIDTH;

    // Fixed texts: one shared Component per string from the cache (FensterText), never rebuilt per frame
    private static final String KEYS_NOTE_1 = "Press a key or a mouse button to send a command or a message  ·  one send per press";
    private static final String KEYS_NOTE_2 = "Several on one key: only the ticked one fires. Ticking another switches.";
    private static final String ALIAS_NOTE_1 = "Type the alias in the chat and the command is sent instead  ·  /g becomes /warp garden";
    private static final String ALIAS_NOTE_2 = "What you type behind the alias is added at the end. The same alias twice: only the ticked one counts.";

    // Key codes (GLFW), fixed and the same as ever
    private static final int KEY_ESCAPE = 256;
    private static final int KEY_BACKSPACE = 259;
    private static final int KEY_DELETE = 261;

    private Tab tab = Tab.KEYS;
    private int page;
    /** The line that is currently waiting for its key (only in the keys tab) */
    private Shortcut capturing = null;

    public ShortcutScreen() {
        super(Component.literal("Shortcuts"));
    }

    private List<Shortcut> list() {
        return ModConfig.INSTANCE.shortcuts;
    }

    private List<CommandAlias> aliases() {
        if (ModConfig.INSTANCE.aliases == null) ModConfig.INSTANCE.aliases = new ArrayList<>();
        return ModConfig.INSTANCE.aliases;
    }

    /** How many lines the currently open tab has */
    private int count() {
        return tab == Tab.KEYS ? list().size() : aliases().size();
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 64 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (count() + rowsPerPage() - 1) / rowsPerPage());
    }

    private void switchTab(Tab next) {
        capturing = null;
        tab = next;
        page = 0;
        rebuild();
    }

    @Override
    protected void init() {
        // The aliases belong to 26.3: With the switch off there are only the keys, the window looks as it did before 2.4.10
        boolean aliasesOn = FeatureGate.update263();
        if (!aliasesOn && tab == Tab.ALIASES) tab = Tab.KEYS;
        page = Math.min(page, pageCount() - 1);

        int left = width / 2 - ROW_WIDTH / 2;
        int rows = rowsPerPage();
        int start = page * rows;

        // The two tabs; the open one is grayed out. Without aliases only the one remains, in the middle
        int tabsLeft = aliasesOn ? width / 2 - TAB_WIDTH - GAP / 2 : width / 2 - TAB_WIDTH / 2;
        Button keysTab = Button.builder(Component.literal("Key shortcuts"), button -> switchTab(Tab.KEYS))
                .bounds(tabsLeft, TAB_Y, TAB_WIDTH, WIDGET_HEIGHT).build();
        keysTab.active = tab != Tab.KEYS;
        keysTab.setTooltip(Tooltip.create(Component.literal("A key sends a command or a message.")));
        addRenderableWidget(keysTab);
        if (aliasesOn) {
            Button aliasTab = Button.builder(Component.literal("Command aliases"), button -> switchTab(Tab.ALIASES))
                    .bounds(tabsLeft + TAB_WIDTH + GAP, TAB_Y, TAB_WIDTH, WIDGET_HEIGHT).build();
            aliasTab.active = tab != Tab.ALIASES;
            aliasTab.setTooltip(Tooltip.create(Component.literal("A short command that is swapped for a longer one when you send it: /g sends /warp garden.")));
            addRenderableWidget(aliasTab);
        }

        if (tab == Tab.KEYS) initKeyRows(left, rows, start);
        else initAliasRows(left, rows, start);

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal(tab == Tab.KEYS ? "New shortcut" : "New alias"), button -> {
            capturing = null;
            if (tab == Tab.KEYS) list().add(new Shortcut());
            else aliases().add(new CommandAlias());
            page = pageCount() - 1;
            rebuild();
        }).bounds(left, y, 100, WIDGET_HEIGHT).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                capturing = null;
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + 108, y, 20, WIDGET_HEIGHT).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                capturing = null;
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 132, y, 20, WIDGET_HEIGHT).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + ROW_WIDTH - 90, y, 90, WIDGET_HEIGHT).build());
    }

    /** The keys tab: checkbox, key, command, delete */
    private void initKeyRows(int left, int rows, int start) {
        List<Shortcut> all = list();
        for (int i = 0; i < rows && start + i < all.size(); i++) {
            Shortcut shortcut = all.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            int x = left;

            Button check = Button.builder(checkLabel(shortcut.enabled), button -> {
                capturing = null;
                shortcut.enabled = !shortcut.enabled;
                // Whoever turns on takes over the key - the other one on it turns off
                if (shortcut.enabled) shortcut.takeOverKey(all);
                rebuild();
            }).bounds(x, y, CHECK_WIDTH, WIDGET_HEIGHT).build();
            check.setTooltip(Tooltip.create(Component.literal(
                    "On or off. With several on one key, only the ticked one fires - ticking another switches.")));
            addRenderableWidget(check);
            x += CHECK_WIDTH + GAP;

            boolean waiting = capturing == shortcut;
            Button key = Button.builder(waiting
                            ? Component.literal("press a key").withStyle(ChatFormatting.YELLOW)
                            : keyLabel(shortcut, all), button -> {
                        capturing = waiting ? null : shortcut;
                        rebuild();
                    }).bounds(x, y, KEY_WIDTH, WIDGET_HEIGHT).build();
            key.setTooltip(Tooltip.create(Component.literal(
                    "Click, then press the key or a mouse button (middle, right or a side button - not the left one). Esc cancels, Delete clears. A key the game already uses will do both.")));
            addRenderableWidget(key);
            x += KEY_WIDTH + GAP;

            EditBox command = new EditBox(font, x, y, COMMAND_WIDTH, WIDGET_HEIGHT, Component.literal("Command"));
            command.setMaxLength(256);
            command.setValue(shortcut.command == null ? "" : shortcut.command);
            command.setHint(Component.literal("/command or a message"));
            command.setResponder(value -> shortcut.command = value);
            addRenderableWidget(command);
            x += COMMAND_WIDTH + GAP;

            addRenderableWidget(Button.builder(Component.literal("✕").withStyle(ChatFormatting.RED), button -> {
                capturing = null;
                all.remove(shortcut);
                rebuild();
            }).bounds(x, y, DELETE_WIDTH, WIDGET_HEIGHT).build());
        }
    }

    /** The aliases tab: checkbox, short command, command that is sent instead, delete */
    private void initAliasRows(int left, int rows, int start) {
        List<CommandAlias> all = aliases();
        for (int i = 0; i < rows && start + i < all.size(); i++) {
            CommandAlias entry = all.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            int x = left;

            Button check = Button.builder(checkLabel(entry.enabled), button -> {
                entry.enabled = !entry.enabled;
                // Whoever turns on takes over the alias - another entry with the same one turns off
                if (entry.enabled) entry.takeOver(all);
                rebuild();
            }).bounds(x, y, CHECK_WIDTH, WIDGET_HEIGHT).build();
            check.setTooltip(Tooltip.create(Component.literal(
                    "On or off. With the same alias twice, only the ticked one counts - ticking another switches.")));
            addRenderableWidget(check);
            x += CHECK_WIDTH + GAP;

            EditBox alias = new EditBox(font, x, y, KEY_WIDTH, WIDGET_HEIGHT, Component.literal("Alias"));
            alias.setMaxLength(48);
            alias.setValue(entry.alias == null ? "" : entry.alias);
            alias.setHint(Component.literal("/alias"));
            alias.setResponder(value -> entry.alias = value);
            alias.setTooltip(Tooltip.create(Component.literal("What you type, for example /g. Capital letters and the slash do not matter.")));
            addRenderableWidget(alias);
            x += KEY_WIDTH + GAP;

            EditBox command = new EditBox(font, x, y, COMMAND_WIDTH, WIDGET_HEIGHT, Component.literal("Command"));
            command.setMaxLength(256);
            command.setValue(entry.command == null ? "" : entry.command);
            command.setHint(Component.literal("/command that is sent instead"));
            command.setResponder(value -> entry.command = value);
            command.setTooltip(Tooltip.create(Component.literal("What is sent instead, for example /warp garden. Anything typed behind the alias goes at the end.")));
            addRenderableWidget(command);
            x += COMMAND_WIDTH + GAP;

            addRenderableWidget(Button.builder(Component.literal("✕").withStyle(ChatFormatting.RED), button -> {
                all.remove(entry);
                rebuild();
            }).bounds(x, y, DELETE_WIDTH, WIDGET_HEIGHT).build());
        }
    }

    private static Component checkLabel(boolean on) {
        return on ? Component.literal("✔").withStyle(ChatFormatting.GREEN) : Component.empty();
    }

    /** The name of the key; if it shares one with another line, that is stated */
    private static Component keyLabel(Shortcut shortcut, List<Shortcut> all) {
        String name = ShortcutHandler.keyName(shortcut.key);
        if (shortcut.key == 0) return Component.literal(name).withStyle(ChatFormatting.DARK_GRAY);
        boolean shared = false;
        for (Shortcut other : all) {
            if (other != shortcut && other.key == shortcut.key) shared = true;
        }
        return Component.literal(shared ? name + " §8⇄" : name);
    }

    void rebuild() {
        clearWidgets();
        init();
    }

    /** While a line is waiting for its key, the next key belongs to it - any key, including Shift */
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (capturing == null) return super.keyPressed(event);

        Shortcut target = capturing;
        capturing = null;
        int code = event.key();
        if (code == KEY_DELETE || code == KEY_BACKSPACE) {
            target.key = 0;
        } else if (code != KEY_ESCAPE) {
            assign(target, code);
        }
        rebuild();
        return true;
    }

    /**
     * While a line is waiting for its key, it also binds a mouse button (since 2.9.4): middle, right and the side buttons. The left one remains the click in the window:
     * Whoever clicks "press a key" again cancels as before.
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (capturing != null && MouseButtons.isBindable(event.button())) {
            Shortcut target = capturing;
            capturing = null;
            assign(target, ShortcutHandler.mouseCode(event.button()));
            rebuild();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Puts the key on the line; whoever chooses a key that another already has and that stays enabled takes it over */
    private void assign(Shortcut target, int code) {
        target.key = code;
        if (target.enabled) target.takeOverKey(list());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, TITLE_Y, 0xFFFFFFFF);
        // Fixed texts come from the cache (one shared Component per string), "2 / 5" is only built on a new page
        graphics.centeredText(font, FensterText.dunkelgrau(tab == Tab.KEYS ? KEYS_NOTE_1 : ALIAS_NOTE_1), centerX, NOTE_Y, 0xFF808080);
        graphics.centeredText(font, FensterText.dunkelgrau(tab == Tab.KEYS ? KEYS_NOTE_2 : ALIAS_NOTE_2), centerX, NOTE_Y + 11, 0xFF808080);

        if (count() == 0) {
            graphics.centeredText(font, FensterText.grau(tab == Tab.KEYS ? "No shortcuts yet - add one below." : "No aliases yet - add one below."),
                    centerX, LIST_TOP + 12, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    /**
     * Saving happens on closing. There is no subwindow that could trigger removed() prematurely
     * - you leave this window only to leave it entirely. Both tabs are cleaned up, including the one that was not open.
     */
    @Override
    public void removed() {
        list().removeIf(Shortcut::isUntouched);
        Shortcut.normalize(list());
        aliases().removeIf(CommandAlias::isUntouched);
        CommandAlias.normalize(aliases());
        ModConfig.INSTANCE.saveNow();
        super.removed();
    }
}
