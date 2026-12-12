package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractSoundInstanceAccessor;
import com.shokiteufel.shokimod.util.FishingLog;
import com.shokiteufel.shokimod.util.ModSound;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The time above your own fishing hook, large on the screen.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Fishing Hook Display"). Hypixel places an armor stand above the hook whose name counts down from about 3.0
 * and reads "!!!" as soon as you can reel in. The rule from there: the name is either a number in yellow and bold ("3.0")
 * or a "!!!" in any color; every other armor stand next to the hook (damage numbers, mob names) is not it. The
 * implementation is our own work: Java, one search per tick near your own hook instead of events for every name change, and
 * the wording of the settings is our own.
 *
 * The search only runs while the feature is on, you are in SkyBlock, have a hook in the water (or in the lava) and are holding the rod.
 */
public final class FishingHookDisplay {

    /** How far around the hook the armor stand is searched for - Hypixel places it directly above */
    static final double SEARCH_RANGE = 2.0;
    /** A number in yellow and bold: the name as Hypixel writes it, in color codes (color before formatting) */
    private static final Pattern TIME = Pattern.compile("^(?:§r)?§e§l(\\d+(?:\\.\\d+)?)$");
    private static final Pattern ALERT = Pattern.compile("^(?:§.)*!!!$");

    /** What a name says: an alert, or a remaining time in seconds */
    record Reading(boolean alert, double seconds, String legacy) {
    }

    /** Hypixel's bite sound: the pling of a note block (confirmed in the Fishing log of 28.11.: pitch 1.00, volume 1.00, about 30 ms before the "!!!") */
    static final String BITE_NAMESPACE = "minecraft";
    static final String BITE_PATH = "block.note_block.pling";
    /** How old the hook has to be before a pling counts as a bite (the cast itself makes a sound too) */
    private static final int BITE_MIN_AGE_TICKS = 10;

    /** The hook at which the bite sound was heard, or -1 */
    private static int soundAlertHook = -1;
    private static int shownId = -1;
    private static String shownText = null;
    /** Counts up with every tick so that the box is rebuilt just as often and the alert does not come a quarter of a second too late */
    private static long tickClock = 0L;

    private FishingHookDisplay() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FishingHookDisplay::tick);
    }

    /** The clock of the last tick - the box rebuilds itself according to it (SafariHud, tick-bound) */
    public static long tickTime() {
        return tickClock;
    }

    /**
     * Reads a name: a remaining time, an alert - or null if the name is neither of these.
     *
     * @param legacy the name in color codes, as {@link ScoreboardUtils#toLegacyString} delivers it
     */
    static Reading read(String legacy) {
        if (legacy == null) return null;
        Matcher time = TIME.matcher(legacy);
        if (time.matches()) {
            try {
                return new Reading(false, Double.parseDouble(time.group(1)), legacy);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (ALERT.matcher(legacy).matches()) return new Reading(true, 0.0, legacy);
        return null;
    }

    /**
     * What is shown on the screen: on an alert - or when the remaining time has reached the configured time - your own alert text
     * (with & as the color character), otherwise Hypixel's text unchanged.
     */
    static String textFor(Reading reading, float reelInTime, String customAlert) {
        if (reading == null) return null;
        String custom = customAlert == null ? "" : customAlert.replace('&', '§');
        if (reading.alert() || reading.seconds() <= reelInTime) return custom.isEmpty() ? reading.legacy() : custom;
        return reading.legacy();
    }

    private static void clear() {
        shownId = -1;
        shownText = null;
    }

    /**
     * A sound has started (from the mixin on {@code SoundManager.play}, every sound passes through here): for the Fishing log. Without the log it is just one comparison.
     */
    public static void onSound(SoundInstance sound) {
        if (sound == null) return;
        boolean log = FishingLog.enabled();
        boolean alert = ModConfig.INSTANCE.fishing.hookDisplay.soundAlert && FeatureGate.hookDisplay();
        if (!log && !alert) return;
        // A tool must never crash the game itself
        try {
            // A sound that the mod plays itself (ModSound) never counts as a bite - even if it is a pling with the same values
            boolean own = ModSound.active();
            if (alert && !own) heardBite(sound, log);
            if (log) FishingHookProbe.sound(sound, own);
        } catch (RuntimeException | LinkageError e) {
            // Then the alert or the line is simply missing
        }
    }

    /** Is this Hypixel's bite sound? The pling of a note block with pitch 1.00 and volume 1.00; a sequence of sounds with other values is something else */
    static boolean isBiteSound(String namespace, String path, float pitch, float volume) {
        return BITE_NAMESPACE.equals(namespace) && BITE_PATH.equals(path) && Math.abs(pitch - 1.0f) < 0.01f && Math.abs(volume - 1.0f) < 0.01f;
    }

    /**
     * What is shown in the overlay when the bite sound was heard: the alert, even if the armor stand shows nothing (or still the time). Without the sound it stays
     * as it is.
     */
    static Reading withSoundAlert(Reading reading, boolean heard) {
        if (!heard) return reading;
        if (reading != null && reading.alert()) return reading;
        return new Reading(true, 0.0, "§c§l!!!");
    }

    /** The sound has started: if it is the bite sound at my own hook, the next tick remembers the alert */
    private static void heardBite(SoundInstance sound, boolean log) {
        Identifier id = sound.getIdentifier();
        // The cheap check first: the path. Every sound in the game passes through here
        if (id == null || !BITE_PATH.equals(id.getPath())) return;
        if (!(sound instanceof AbstractSoundInstance) || !(sound instanceof AbstractSoundInstanceAccessor accessor)) return;
        float pitch = accessor.shokimod$pitch();
        float volume = accessor.shokimod$volume();
        if (!isBiteSound(id.getNamespace(), id.getPath(), pitch, volume)) return;

        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || !GameState.Server.isSkyblock()) return;
        FishingHook hook = OwnHook.of(player);
        if (hook == null || hook.isRemoved() || !player.getMainHandItem().is(Items.FISHING_ROD)) return;
        // The cast itself makes a sound too - a bite only comes after a while
        if (hook.tickCount < BITE_MIN_AGE_TICKS) return;
        soundAlertHook = hook.getId();
        if (log) FishingLog.line("BITE", "bite sound heard for hook id=" + hook.getId() + " (" + hook.tickCount + " ticks old) - the alert is shown from now on");
    }

    /** What the rod in the hand is called, for the Fishing log: the SkyBlock ID, otherwise the name */
    private static String describeItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "nothing";
        String id = SkyBlockItems.idOf(stack);
        return id != null ? id : stack.getHoverName().getString();
    }

    private static void tick(Minecraft client) {
        tickClock++;
        boolean log = FishingLog.enabled();
        if (log) {
            // The log also records when the Hook display is switched off: it remembers the hook and the time for the sounds
            FishingHookProbe.watch(client);
        } else {
            FishingLog.forget();
        }
        if (!FeatureGate.hookDisplay()) {
            clear();
            if (log) {
                FishingHookProbe.state("off", "Hook display is off (its own switch: " + ModConfig.INSTANCE.fishing.hookDisplay.enabled
                        + ", the 26.3 switch: " + FeatureGate.update263() + ") - nothing is read");
            }
            return;
        }
        LocalPlayer player = client.player;
        if (player == null || client.level == null || !GameState.Server.isSkyblock()) {
            clear();
            if (log) FishingHookProbe.state("not-skyblock", "no player, no world or not in SkyBlock (map: " + GameState.Server.map + ")");
            return;
        }
        // The field player.fishing alone is not enough: if you cast again right after reeling in, the removal of the old hook clears the pointer to the new one
        // (Fishing log of 28.11.). OwnHook then searches the world for your own hook
        // Without a rod in hand the display shows nothing (see below), so there is no need to search the world for the hook either: that was an entity query on every
        // tick, even while mining and farming. While the Fishing log is running the order stays, so that it keeps naming the exact reason
        if (!log && !player.getMainHandItem().is(Items.FISHING_ROD)) {
            clear();
            return;
        }
        FishingHook hook = OwnHook.of(player);
        if (hook == null || hook.isRemoved()) {
            clear();
            if (log) FishingHookProbe.state("no-hook", "no hook out (player.fishing is null and no hook of mine is in the world)");
            return;
        }
        if (!player.getMainHandItem().is(Items.FISHING_ROD)) {
            clear();
            if (log) {
                String held = describeItem(player.getMainHandItem());
                FishingHookProbe.state("no-rod:" + held, "a hook is out (id=" + hook.getId() + ") but the main hand is not a fishing rod: " + held
                        + " (off hand: " + describeItem(player.getOffhandItem()) + ") - the display is cleared");
            }
            return;
        }
        if (log) {
            String medium = hook.isInLava() ? "in lava" : hook.isInWater() ? "in water" : "in the air";
            String held = describeItem(player.getMainHandItem());
            // Not named by the field, only found through the search: up to 2.6.18 this would have been an unrecognized hook
            boolean bySearch = OwnHook.foundBySearch(player, hook);
            FishingHookProbe.state("tracking:" + hook.getId() + ":" + medium + ":" + held + (bySearch ? ":search" : ""), String.format(Locale.ROOT,
                    "tracking hook id=%d, %s, holding %s, the hook is %d ticks old%s", hook.getId(), medium, held, hook.tickCount,
                    bySearch ? " - FOUND BY SEARCH, player.fishing does not name it" : ""));
        }

        ArmorStand best = null;
        Reading bestReading = null;
        double bestDistance = Double.MAX_VALUE;
        for (ArmorStand stand : client.level.getEntitiesOfClass(ArmorStand.class, hook.getBoundingBox().inflate(SEARCH_RANGE))) {
            Component name = stand.getCustomName();
            if (name == null) continue;
            Reading reading = read(ScoreboardUtils.toLegacyString(name));
            if (reading == null) continue;
            double distance = stand.distanceToSqr(hook);
            if (distance < bestDistance) {
                best = stand;
                bestReading = reading;
                bestDistance = distance;
            }
        }
        ModConfig.HookDisplayCategory cfg = ModConfig.INSTANCE.fishing.hookDisplay;
        // The bite sound at this hook raises the alert, even if the armor stand shows nothing readable
        Reading effective = withSoundAlert(bestReading, cfg.soundAlert && soundAlertHook == hook.getId());
        if (effective == null) {
            clear();
            if (log) FishingHookProbe.scene(client, hook, null, null, null);
            return;
        }
        shownId = best == null ? -1 : best.getId();
        shownText = textFor(effective, cfg.customReelInTime, cfg.customAlertText);
        if (log) FishingHookProbe.scene(client, hook, best, effective, shownText);
    }

    /** The text that should currently be on the screen - or null if the hook has nothing to say */
    public static String shown() {
        return shownText;
    }

    /**
     * Should this armor stand not be drawn? The text above it is already on the screen. Called from the injection in
     * {@code EntityRenderer.shouldRender} - for every armor stand in every frame, so just one comparison.
     */
    public static boolean hides(ArmorStand stand) {
        return shownText != null && stand.getId() == shownId && ModConfig.INSTANCE.fishing.hookDisplay.hideArmorStand;
    }
}
