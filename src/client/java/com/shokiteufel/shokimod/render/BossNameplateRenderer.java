package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

// Shows name and HP on two lines, following the boss's visual entity detected by EntityHighlightManager.
// The position is the center of the mob's hitbox (feet + half the height) projected to screen coordinates,
// so it does not overlap the vanilla name tag (above the head).
//
// Why this is drawn on the HUD instead of as in-world text (TextGizmo):
// Gizmos are processed within the world render pass, so the Glow (entity outline) post effect
// would draw over them (especially noticeable on 26.2, where Gizmos are submitted inside the main pass).
// The HUD is drawn after all world rendering and post effects, so it is reliably on top.
//
// Choosing targets and building strings happens on the tick side (EntityHighlightManager); this only draws each frame.
public class BossNameplateRenderer {

    /** Label split into its lines - filled on the first frame, only read afterwards */
    private static final java.util.Map<String, String[]> SPLIT_CACHE = new java.util.HashMap<>();
    // Line separator
    private static final String LINE_SEPARATOR = "\n";
    // Base GUI scale of the nameplate. Drawing with a factor of this value divided by the actual GUI scale
    // keeps the on-screen size the same even when the GUI scale setting changes.
    // The configured size (default 1.0) is applied as a multiplier on top of this appearance
    private static final double REFERENCE_GUI_SCALE = 4.0;
    // projectPointToScreen returns normalized device coordinates. z > 1 means behind the camera
    private static final double NDC_BEHIND_CAMERA_Z = 1.0;

    public static void render(GuiGraphicsExtractor graphics, Minecraft client, float partialTicks) {
        if (EntityHighlightManager.nameplateEntities.isEmpty()) return;

        Font font = client.font;
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 cameraPos = camera.position();
        float screenWidth = client.getWindow().getGuiScaledWidth();
        float screenHeight = client.getWindow().getGuiScaledHeight();
        // Cancel out the GUI scale so the size stays the same when the setting changes
        float textScale = (float) (REFERENCE_GUI_SCALE / client.getWindow().getGuiScale())
                * ModConfig.INSTANCE.mobVisuals.nameplateScale;

        boolean logPlates = com.shokiteufel.shokimod.util.CustomMobDebug.platesDue();

        for (Map.Entry<Entity, String> entry : EntityHighlightManager.nameplateEntities.entrySet()) {
            Entity entity = entry.getKey();
            if (entity.isRemoved()) continue;

            // Use interpolated coordinates to follow the mob smoothly between ticks as well
            Vec3 center = entity.getPosition(partialTicks).add(0, EntityHighlightManager.renderAnchorHeight(entity), 0);
            // Skip when at the same position as the camera, since the projection breaks down
            if (cameraPos.distanceToSqr(center) < 1.0E-4) continue;

            Vec3 ndc = client.gameRenderer.projectPointToScreen(center);
            float centerX = (float) (ndc.x * 0.5 + 0.5) * screenWidth;
            float centerY = (float) (0.5 - ndc.y * 0.5) * screenHeight;
            boolean behind = ndc.z > NDC_BEHIND_CAMERA_Z;
            if (logPlates) {
                com.shokiteufel.shokimod.util.CustomMobDebug.plate(entry.getValue(), entity,
                        EntityHighlightManager.renderAnchorHeight(entity), Math.sqrt(cameraPos.distanceToSqr(center)),
                        centerX, centerY, behind);
            }
            // Targets behind the camera would show up mirrored on screen after projection, so do not draw them
            if (behind) continue;

            String[] lines = splitLines(entry.getValue());

            graphics.pose().pushMatrix();
            // Move to the mob's center first, then scale down. The other order would scale the position too and shift it
            graphics.pose().translate(centerX, centerY);
            graphics.pose().scale(textScale, textScale);
            // From here on, scaled coordinates. Shift up so the center of the two lines sits at the origin
            int topY = -lines.length * font.lineHeight / 2;
            for (int i = 0; i < lines.length; i++) {
                graphics.text(font, lines[i], -com.shokiteufel.shokimod.util.TextCache.breite(font, lines[i]) / 2, topY + i * font.lineHeight, 0xFFFFFFFF, true);
            }
            graphics.pose().popMatrix();
        }
    }

    // Builds the display string with the name on line 1 and HP on line 2.
    // If HP is not yet known (e.g. right after a scan), returns only the name
    public static String buildLabel(String coloredName, String rawHealth) {
        if (!ModConfig.INSTANCE.mobVisuals.showNameplateHealth) return coloredName;
        return withSecondLine(coloredName, rawHealth);
    }

    private static String withSecondLine(String coloredName, String raw) {
        String line = formatHealth(raw);
        return line.isEmpty() ? coloredName : coloredName + LINE_SEPARATOR + line;
    }

    // Finds the § color code matching the highlight color (ARGB) and uses it for the name part
    public static String colorCode(int argb) {
        // Covers every color a MobVisual has. A missing one would
        // turn just the nameplate white, mismatching Highlight/Tracer
        return switch (argb & 0xFFFFFF) {
            case 0x555555 -> "§8";
            case 0xAAAAAA -> "§7";
            case 0xFF5555 -> "§c";
            case 0xAA00AA -> "§5";
            case 0xFFAA00 -> "§6";
            case 0x5555FF -> "§9";
            case 0xFF55FF -> "§d";
            case 0x55FFFF -> "§b";
            case 0x55FF55 -> "§a";
            case 0xFFFF55 -> "§e";
            case 0xFFFFFF -> "§f";
            default       -> "§f";
        };
    }

    // Color by the remaining amount
    private static String formatHealth(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        // Only for Magma Boss, the string taken from the sidebar, color codes included, is used as is
        if (raw.startsWith(ModConstants.RAW_HEALTH_PREFIX)) return raw.substring(ModConstants.RAW_HEALTH_PREFIX.length());

        String[] parts = raw.split("/");
        if (parts.length != 2) return "§a" + raw.replace("/", "§f/§a");

        double current = parseHealthValue(parts[0]);
        double max = parseHealthValue(parts[1]);
        String color = "§a";
        if (current >= 0 && max > 0) {
            if (current < max * 0.2) color = "§c";
            else if (current < max * 0.5) color = "§e";
        }
        return color + parts[0] + "§f/§a" + parts[1];
    }

    // Converts abbreviated notation such as "1.2M" or "850k" back to a number
    private static double parseHealthValue(String s) {
        try {
            s = s.trim().replace(",", "");
            if (s.isEmpty()) return 0;
            double mult = 1.0;
            char last = s.charAt(s.length() - 1);
            if (last == 'M' || last == 'm') { mult = 1_000_000.0; s = s.substring(0, s.length() - 1); }
            else if (last == 'k' || last == 'K') { mult = 1_000.0; s = s.substring(0, s.length() - 1); }
            return Double.parseDouble(s) * mult;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The lines of a nameplate, split once.
     *
     * This loop runs every frame over every highlighted target. The text almost never
     * changes meanwhile, but splitting it cost a new array every time.
     */
    private static String[] splitLines(String label) {
        String[] cached = SPLIT_CACHE.get(label);
        if (cached != null) return cached;
        // There are never more than a handful of different labels; should it still fill
        // up, the cache starts over instead of growing
        if (SPLIT_CACHE.size() > 64) SPLIT_CACHE.clear();
        String[] lines = label.split(LINE_SEPARATOR);
        SPLIT_CACHE.put(label, lines);
        return lines;
    }
}
