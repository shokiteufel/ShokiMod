package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Locale;

/**
 * The cast of the Fire Veil Wand and what comes after it - modeled on IQ's "Fire Veil Overlay".
 *
 * Origin: IQ (Apache-2.0, PeHenrii and DarkJota), {@code FireVeilOverlayFeature} and {@code FireVeilOverlayManager}. The numbers
 * and the rules are taken over: the spell lasts 5 seconds, the game's flames are hidden for 9 seconds (as long as something
 * of our own is drawn), and in the 2 seconds after the end "READY" is shown with one sound. The cast is detected as in IQ:
 * right-click with the wand in the main hand, by the item {@code FIRE_VEIL_WAND} or - as IQ does as a fallback - by the name.
 *
 * Unlike in IQ: the cast comes from Fabric's right-click event instead of an event of its own; what is hidden are the
 * flames that the server sends (the particle packet), not every flame that arises in the game - torches and fire in the world
 * stay as they are. The times are methods with the clock time as a parameter, so that they can be checked without waiting.
 */
public final class FireVeil {

    public static final long ABILITY_MS = 5_000L;
    public static final long HIDE_PARTICLES_MS = 9_000L;
    public static final long READY_VISIBLE_MS = 2_000L;

    private static final String WAND_ID = "FIRE_VEIL_WAND";
    private static final String WAND_NAME = "fire veil";

    private static long lastCastMs = 0L;
    private static boolean readySoundPlayed = false;
    /** The clock time of the last tick - the timer box calculates from it, see tickTime() */
    private static long tickMs = 0L;

    private FireVeil() {
    }

    public static void register() {
        // Only the main hand: after a right-click the server often still asks about the empty off hand
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (hand == InteractionHand.MAIN_HAND && FeatureGate.fireVeilCast() && isWand(player.getItemInHand(hand))) {
                recordCast(System.currentTimeMillis());
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(FireVeil::tick);
    }

    private static void tick(Minecraft client) {
        tickMs = System.currentTimeMillis();
        if (!FeatureGate.fireVeilCast()) {
            if (lastCastMs != 0L) reset();
            return;
        }
        ModConfig.IqCategory cfg = ModConfig.INSTANCE.iq;
        if (client.player == null || !soundWanted(cfg.fireVeil, cfg.fireVeilSound, cfg.fireVeilTimer, cfg.fireVeilTimerSound)) return;
        if (consumeReadySound(System.currentTimeMillis())) {
            com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, 1.6f);
        }
    }

    /**
     * Should the sound play when the wand is ready again? Each of the two features has its own sound: it applies as long as the feature is
     * on and has its sound on - so the timer too, entirely without the overlay.
     */
    static boolean soundWanted(boolean overlay, boolean overlaySound, boolean timer, boolean timerSound) {
        return (overlay && overlaySound) || (timer && timerSound);
    }

    /** Is this the Fire Veil Wand? ID first (also in the old form under ExtraAttributes), otherwise the name */
    public static boolean isWand(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (WAND_ID.equals(SkyBlockItems.idOf(stack))) return true;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null && WAND_ID.equals(data.copyTag().getCompoundOrEmpty("ExtraAttributes").getStringOr("id", ""))) return true;
        return TextCodes.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(WAND_NAME);
    }

    public static void recordCast(long now) {
        lastCastMs = now;
        readySoundPlayed = false;
    }

    public static void reset() {
        lastCastMs = 0L;
        readySoundPlayed = false;
    }

    /**
     * The clock time the timer box calculates with: that of the last tick, not that of the frame.
     *
     * In IQ the widget sets the number in every tick (twenty times a second), and the HUD draws the remembered
     * text. If the box calculated with the clock of every frame, the hundredths would jump so fast that you could not
     * read them; here the number changes in even steps, every fifty milliseconds. After the cast, its time applies
     * until the first tick comes - at first "5.00s" is shown and never more than that.
     */
    public static long tickTime() {
        return Math.max(tickMs, lastCastMs);
    }

    /** Is the spell currently active? (Then the ring is drawn) */
    public static boolean isAbilityActive(long now) {
        return lastCastMs > 0L && now - lastCastMs <= ABILITY_MS;
    }

    /** Are the game's flames currently locked away? Only when something of our own is drawn, not with "Default" */
    public static boolean hidesDefaultFlames(long now) {
        if (lastCastMs <= 0L || now - lastCastMs > HIDE_PARTICLES_MS) return false;
        ModConfig.IqCategory cfg = ModConfig.INSTANCE.iq;
        return cfg.fireVeil && cfg.fireVeilRender != ModConfig.IqCategory.FireVeilRender.DEFAULT;
    }

    /** In the two seconds after the end of the spell: "READY" */
    public static boolean isReadyVisible(long now) {
        long elapsed = now - lastCastMs;
        return lastCastMs > 0L && elapsed > ABILITY_MS && elapsed <= ABILITY_MS + READY_VISIBLE_MS;
    }

    public static boolean shouldDisplayCountdown(long now) {
        return isAbilityActive(now) || isReadyVisible(now);
    }

    public static long remainingMs(long now) {
        if (lastCastMs <= 0L) return 0L;
        return Math.max(0L, ABILITY_MS - (now - lastCastMs));
    }

    /** Once per cast: true as soon as the wand is ready again - and not again after that */
    public static boolean consumeReadySound(long now) {
        if (readySoundPlayed || !isReadyVisible(now)) return false;
        readySoundPlayed = true;
        return true;
    }
}
