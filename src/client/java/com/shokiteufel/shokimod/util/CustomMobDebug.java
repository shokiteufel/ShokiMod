package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Diagnostic log for the Customize feature. Output only while Debug Logging is enabled in the config.
 *
 * The goal is to pinpoint "where the chain breaks" in a single run.
 * Logging every tick would be unreadable, so identical content is limited to once per second.
 */
public final class CustomMobDebug {

    private static final Logger LOGGER = LoggerFactory.getLogger("ShokiMod/Customize");
    private static final long THROTTLE_MS = 1000L;

    private static long lastSummary;
    private static long lastMixin;

    private CustomMobDebug() {
    }

    public static boolean enabled() {
        return ModConfig.INSTANCE != null
                && ModConfig.INSTANCE.mobVisuals != null
                && ModConfig.INSTANCE.logs.mobGlowDiagnostics;
    }

    /** Passes only once per second. Each caller uses its own slot */
    private static boolean pass(long[] slot) {
        long now = System.currentTimeMillis();
        if (now - slot[0] < THROTTLE_MS) return false;
        slot[0] = now;
        return true;
    }

    private static final long[] SUMMARY_SLOT = {0};
    private static final long[] MIXIN_SLOT = {0};
    private static final long[] TYPE_SLOT = {0};

    /**
     * @return whether this round was actually written - the rules below belong
     *         to it and are otherwise skipped
     */
    public static boolean summary(int targetCount, int namedEntities, int matches,
                                  int highlighted, boolean globalHighlight) {
        if (!enabled()) return false;
        long now = System.currentTimeMillis();
        if (now - SUMMARY_SLOT[0] < THROTTLE_MS) return false;
        SUMMARY_SLOT[0] = now;

        LOGGER.info("[1/5] Scan: own rules={}, entities with name={}, matches={}, "
                        + "highlightedEntities={}, Mob Visuals highlight switch={}",
                targetCount, namedEntities, matches, highlighted, globalHighlight);
        return true;
    }

    /** Enabled state of each rule. This mostly determines why something is not shown */
    public static void rule(String pattern, boolean enabled, boolean anyEnabled,
                            boolean highlight, boolean inList) {
        if (!enabled()) return;
        LOGGER.info("[2/5] rule \"{}\": enabled={}, inList={}, highlight()={}, anyEnabled={}",
                pattern, enabled, inList, highlight, anyEnabled);
    }

    /** When a name matched. Without seeing the actual nameStr, spelling differences go unnoticed */
    public static void matched(String pattern, String nameStr, Entity nameTag) {
        if (!enabled()) return;
        LOGGER.info("[3/5] Match \"{}\" in \"{}\" (name carrier: {} id={})",
                pattern, nameStr, nameTag.getClass().getSimpleName(), nameTag.getId());
    }

    /** Result of resolving the body. If null, registerHighlight is not called */
    public static void resolved(String pattern, Entity nameTag, Entity visual) {
        if (!enabled()) return;
        if (visual == null) {
            LOGGER.warn("[4/5] \"{}\": NO glow target found (name carrier {} id={}) "
                            + "-> registerHighlight is skipped",
                    pattern, nameTag.getClass().getSimpleName(), nameTag.getId());
        } else {
            LOGGER.info("[4/5] \"{}\": glow target = {} id={} invisible={} distance={}",
                    pattern, visual.getClass().getSimpleName(), visual.getId(),
                    visual.isInvisible(),
                    String.format("%.2f", Math.sqrt(visual.distanceToSqr(nameTag))));
        }
    }

    /** When a type-based rule matched. Shows whether swapping the visual works */
    public static void typeMatched(String label, Entity matched, Entity visual) {
        if (!enabled()) return;
        long now = System.currentTimeMillis();
        if (now - TYPE_SLOT[0] < THROTTLE_MS) return;
        TYPE_SLOT[0] = now;

        LOGGER.info("[3/5] type match \"{}\": {} id={} invisible={} -> glow target {} id={} invisible={}",
                label, matched.getClass().getSimpleName(), matched.getId(), matched.isInvisible(),
                visual.getClass().getSimpleName(), visual.getId(), visual.isInvisible());
    }

    /** Whether registerHighlight was actually reached */
    public static void registered(String pattern, Entity visual, int colorRGB) {
        if (!enabled()) return;
        LOGGER.info("[5/5] registerHighlight: \"{}\" -> {} id={} color=#{}",
                pattern, visual.getClass().getSimpleName(), visual.getId(),
                String.format("%06X", colorRGB & 0xFFFFFF));
    }

    private static long lastPlates;

    /** Name plates are drawn every frame: once per second all of one frame are written */
    public static boolean platesDue() {
        if (!enabled()) return false;
        long now = System.currentTimeMillis();
        if (now - lastPlates < THROTTLE_MS) return false;
        lastPlates = now;
        return true;
    }

    /** Where a name plate is drawn and what it hangs on: for names that float where no mob is */
    public static void plate(String label, Entity entity, double anchor, double distance,
                             double screenX, double screenY, boolean behind) {
        LOGGER.info("[PLATE] \"{}\" on {} id={} invisible={} pos={} anchor={} distance={} screen={}/{} behind={}",
                label.replace('\n', '|'), entity.getType().toShortString(), entity.getId(), entity.isInvisible(),
                String.format("%.1f/%.1f/%.1f", entity.getX(), entity.getY(), entity.getZ()),
                String.format("%.2f", anchor), String.format("%.1f", distance),
                Math.round(screenX), Math.round(screenY), behind);
        LOGGER.info("[PLATE]   id={} block at={} below={}{}", entity.getId(),
                entity.level().getBlockState(entity.blockPosition()).getBlock(),
                entity.level().getBlockState(entity.blockPosition().below()).getBlock(), shown(entity));
    }

    /** What a display entity shows and how far from its position: its name can stand where nothing is drawn */
    private static String shown(Entity entity) {
        if (!(entity instanceof Display display)) return "";
        StringBuilder out = new StringBuilder();
        if (display instanceof Display.ItemDisplay item && item.itemRenderState() != null) {
            var stack = item.itemRenderState().itemStack();
            out.append(" item=").append(stack.getItem()).append(" model=").append(stack.get(DataComponents.ITEM_MODEL));
        }
        if (display instanceof Display.BlockDisplay block && block.blockRenderState() != null) {
            out.append(" shows=").append(block.blockRenderState().blockState().getBlock());
        }
        if (display.renderState() != null) {
            var transformation = display.renderState().transformation().get(1.0F);
            out.append(" translation=").append(transformation.translation()).append(" scale=").append(transformation.scale());
        }
        return out.toString().replace('\n', ' ');
    }

    /**
     * Mixin side. If this does not appear, isCurrentlyGlowing is not being called at all
     * = the outline rendering path may have been replaced by another mod.
     */
    public static void mixinHit(Entity entity) {
        if (!enabled()) return;
        long now = System.currentTimeMillis();
        if (now - MIXIN_SLOT[0] < THROTTLE_MS) return;
        MIXIN_SLOT[0] = now;

        LOGGER.info("[MIXIN] isCurrentlyGlowing -> true for {} id={}",
                entity.getClass().getSimpleName(), entity.getId());
    }
}
