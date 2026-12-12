package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SkillBarCategory;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory.SkillInfo;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SkillProgress;
import com.shokiteufel.shokimod.util.SkillLevels.Skill;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The bar for the skill's progress.
 *
 * Origin of the idea: SkyHanni ("Skill Progress > Progress Bar"): a bar that fills with the progress towards the next level, in an
 * adjustable color or in rainbow (Chroma), with adjustable width and height. With "Overflow > Progress bar" it shows the progress
 * towards the next level above the cap. It is only shown while the line above it ({@link SkillProgressHud}) is there as well; in the HUD editor
 * always, with a half-full bar.
 *
 * It is a box of the HUD editor like the others (position and size), except that it draws its area itself; the background slider
 * does not apply here. The rainbow moves with the tick (SafariHud then rebuilds the box with every tick), not with the clock during drawing: the
 * drawing only reads finished numbers.
 */
public final class SkillBarHud {

    /** The border around the bar and the empty part behind it */
    private static final int FRAME = 0xFF000000;
    private static final int EMPTY = 0xFF3A3A3A;
    /** A rainbow bar has this many pieces (one hue per piece) - not one per pixel, that would be up to a thousand calls per frame */
    static final int CHROMA_SEGMENTS = 48;
    /** One full pass through the rainbow takes this many ticks (six seconds) */
    static final int CHROMA_PERIOD_TICKS = 120;

    private SkillBarHud() {
    }

    /** Should the bar be drawn now? The line above it must be there and the bar switched on */
    public static boolean shownNow() {
        ModConfig c = ModConfig.INSTANCE;
        if (!c.skillProgress.enabled || !c.skillProgress.bar.enabled) return false;
        return SkillProgressHud.hasContent(System.currentTimeMillis()) || HudEditorScreen.isOpen();
    }

    /** The share the bar shows: in the editor without a read value, half */
    static double fraction() {
        SkillProgressCategory c = ModConfig.INSTANCE.skillProgress;
        Skill skill = SkillProgress.activeSkill();
        SkillInfo info = skill == null ? null : SkillProgress.infoOf(skill);
        if (info == null) return 0.5;
        return SkillProgress.barFraction(info, c.overflow.inProgressBar);
    }

    /** The color of a piece of the rainbow: the hue runs across the width and with the ticks */
    static int chromaColour(int segment, int segments, long tick) {
        float hue = ((float) segment / segments + (tick % CHROMA_PERIOD_TICKS) / (float) CHROMA_PERIOD_TICKS) % 1.0f;
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.85f, 1.0f) & 0xFFFFFF);
    }

    public static HudPanel build() {
        SkillBarCategory bar = ModConfig.INSTANCE.skillProgress.bar;
        int[] palette = null;
        if (bar.chroma) {
            long tick = SkillProgress.tickTime();
            palette = new int[CHROMA_SEGMENTS];
            for (int s = 0; s < CHROMA_SEGMENTS; s++) palette[s] = chromaColour(s, CHROMA_SEGMENTS, tick);
        }
        return new BarPanel(fraction(), bar.width, bar.height, 0xFF000000 | ColourText.rgb(bar.colour, 0xFF0000), palette);
    }

    /** A box that has no lines but a bar: it measures and draws itself */
    private static final class BarPanel extends HudPanel {

        private final double fraction;
        private final int barWidth;
        private final int barHeight;
        private final int colour;
        /** The colors of the pieces in the rainbow, or null for a fixed color */
        private final int[] palette;

        BarPanel(double fraction, int barWidth, int barHeight, int colour, int[] palette) {
            this.fraction = fraction;
            this.barWidth = Math.max(1, barWidth);
            this.barHeight = Math.max(1, barHeight);
            this.colour = colour;
            this.palette = palette;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public int width(Font font) {
            return barWidth;
        }

        @Override
        public int height() {
            return barHeight;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int left, int top) {
            draw(graphics, left, top);
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, Font font, int left, int top, float alpha) {
            draw(graphics, left, top);
        }

        private void draw(GuiGraphicsExtractor graphics, int left, int top) {
            int right = left + barWidth;
            int bottom = top + barHeight;
            graphics.fill(left, top, right, bottom, FRAME);
            // The border is one pixel wide; with a very flat bar there is still something left to fill
            int inLeft = left + 1;
            int inTop = top + 1;
            int inRight = right - 1;
            int inBottom = bottom - 1;
            if (inRight <= inLeft || inBottom <= inTop) return;
            graphics.fill(inLeft, inTop, inRight, inBottom, EMPTY);
            int inner = inRight - inLeft;
            int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * inner);
            if (filled <= 0) return;
            if (palette == null) {
                graphics.fill(inLeft, inTop, inLeft + filled, inBottom, colour);
                return;
            }
            for (int s = 0; s < palette.length; s++) {
                int from = inLeft + (int) ((long) s * inner / palette.length);
                int to = inLeft + (int) ((long) (s + 1) * inner / palette.length);
                if (from >= inLeft + filled) break;
                graphics.fill(from, inTop, Math.min(to, inLeft + filled), inBottom, palette[s]);
            }
        }
    }
}
