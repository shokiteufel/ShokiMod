package com.shokiteufel.shokimod.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.fishingprofit.FishingProfit;
import com.shokiteufel.shokimod.fishingprofit.View;
import com.shokiteufel.shokimod.handler.FishingProfitReader;
import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ModSound;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The window of {@code /shoki fishingprofit}: what an hour of fishing brings at every spot, with the player's own stats.
 *
 * <p>The pages themselves are drawn by {@link View}, which knows nothing of the game; this class only lends it a place on the screen, the mouse and the keyboard.
 */
public class FishingProfitScreen extends Screen {

    private static final int WIDEST = 680, HIGHEST = 440, MARGIN = 6;

    /** The pictures on the buttons. */
    private final Map<String, ItemStack> icons = new HashMap<>();
    private final FishingProfit state;
    private final View view;
    /** Was the game told that this window wants characters? */
    private boolean typing;

    /** @param note a line to show at the bottom, empty for none */
    public FishingProfitScreen(String note) {
        super(Component.literal("Fishing Profit"));
        state = FishingProfit.get(FishingProfitReader.WORLD);
        view = new View(state, new View.Host() {
            @Override
            public void read(View.Menu menu) {
                FishingProfitReader.start(menu);
            }

            @Override
            public void close() {
                onClose();
            }

            @Override
            public void buy(String product, int amount) {
                FishingProfitReader.buy(FishingProfitScreen.this, product, amount);
            }
        });
        view.note(note);
    }

    private int wide() {
        return Math.min(WIDEST, width - 2 * MARGIN);
    }

    private int high() {
        return Math.min(HIGHEST, height - 2 * MARGIN);
    }

    private int left() {
        return (width - wide()) / 2;
    }

    private int top() {
        return (height - high()) / 2;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        askForCharacters(view.typing());
        state.refresh(System.currentTimeMillis());
        List<String> tip = view.frame(new GameCanvas(graphics, font, icons, left(), top()), mouseX - left(), mouseY - top(), wide(), high());
        if (!tip.isEmpty()) graphics.setComponentTooltipForNextFrame(font, tip.stream().<Component>map(Component::literal).toList(), mouseX, mouseY);
    }

    /** Since 26.3 typed characters only arrive while somebody has asked for them; the game's own text fields do that when they get the focus */
    private void askForCharacters(boolean wanted) {
        if (typing == wanted) return;
        typing = wanted;
        minecraft.textInputManager().onTextInputFocusChange(this, wanted);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean right = MouseButtons.isRight(event.button());
        if ((right || MouseButtons.isLeft(event.button())) && view.mouse(event.x() - left(), event.y() - top(), right)) {
            ModSound.playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.25f);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return view.scroll(mouseX - left(), mouseY - top(), vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return view.press(keyOf(event.key())) || super.keyPressed(event);
    }

    /** The numbers come from the game: since 26.3 they are SDL's, Escape is 41 and no longer 256 */
    static View.Key keyOf(int key) {
        return switch (key) {
            case InputConstants.KEY_ESCAPE -> View.Key.ESCAPE;
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> View.Key.ENTER;
            case InputConstants.KEY_BACKSPACE -> View.Key.BACKSPACE;
            case InputConstants.KEY_DELETE -> View.Key.DELETE;
            default -> View.Key.OTHER;
        };
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return view.write(event.codepointAsString()) || super.charTyped(event);
    }

    @Override
    public void removed() {
        view.leave();
        askForCharacters(false);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The picture for a piece the view only knows by name; null as long as the item list or the head is not there yet */
    private static ItemStack named(String icon) {
        if (icon.startsWith("pet:")) {
            String full = icon.substring(4);
            int bracket = full.indexOf(" (");
            String pet = (bracket < 0 ? full : full.substring(0, bracket)).toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
            String rarity = bracket < 0 ? "" : full.substring(bracket + 2).toUpperCase(java.util.Locale.ROOT);
            int tier = rarity.startsWith("MYTHIC") ? 5 : rarity.startsWith("LEGENDARY") ? 4 : rarity.startsWith("EPIC") ? 3 : 4;
            String id = pet + ";" + tier;
            ItemStack head = ItemIcons.stackFor(id);
            return ItemIcons.isSettled(id) ? head : null;
        }
        // A piece from the game carries reforge and stars around its name
        String name = icon.substring(5).replaceAll("[^\\p{L}\\p{N}' -]", "").trim();
        while (!name.isEmpty()) {
            for (String candidate : List.of(name, name + " Helmet")) {
                List<String> ids = ItemNames.idsFor(candidate);
                if (!ids.isEmpty()) {
                    ItemStack stack = ItemIcons.stackFor(ids.get(0));
                    return ItemIcons.isSettled(ids.get(0)) ? stack : null;
                }
            }
            int space = name.indexOf(' ');
            name = space < 0 ? "" : name.substring(space + 1);
        }
        return null;
    }

    /** Draws at the place of the window; the view itself starts at 0, 0 */
    private record GameCanvas(GuiGraphicsExtractor graphics, Font font, Map<String, ItemStack> icons, int x, int y) implements View.Painter {
        @Override
        public void fill(int x1, int y1, int x2, int y2, int colour) {
            graphics.fill(x + x1, y + y1, x + x2, y + y2, colour);
        }

        @Override
        public void text(String text, int atX, int atY, int colour) {
            graphics.text(font, text, x + atX, y + atY, colour, false);
        }

        @Override
        public int width(String text) {
            return font.width(text);
        }

        @Override
        public void item(String icon, int atX, int atY, int size) {
            ItemStack stack = icons.get(icon);
            if (stack == null && (icon.startsWith("item:") || icon.startsWith("pet:"))) {
                stack = named(icon);
                if (stack != null) icons.put(icon, stack);
                else stack = new ItemStack(net.minecraft.world.item.Items.PAPER);
            }
            if (stack == null) {
                boolean own = icon.startsWith("minecraft:");
                stack = own ? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(icon))) : ItemIcons.stackFor(icon);
                // The look of some items only arrives over the network; until then there is a placeholder
                if (own || ItemIcons.isSettled(icon)) icons.put(icon, stack);
            }
            if (size == 16) {
                graphics.fakeItem(stack, x + atX, y + atY);
                return;
            }
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + atX, y + atY);
            graphics.pose().scale(size / 16f, size / 16f);
            graphics.fakeItem(stack, 0, 0);
            graphics.pose().popMatrix();
        }

        @Override
        public void clip(int x1, int y1, int x2, int y2) {
            graphics.enableScissor(x + x1, y + y1, x + x2, y + y2);
        }

        @Override
        public void unclip() {
            graphics.disableScissor();
        }
    }
}
