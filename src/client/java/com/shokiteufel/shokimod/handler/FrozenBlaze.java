package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * Is the player wearing the whole Frozen Blaze set? The features in the tab Fishing > Frozen Blaze depend on this.
 *
 * Origin: Feesh (Apache-2.0, MoonTheSadFisher), {@code utils/PlayerUtils.kt} ({@code isInFrozenBlaze}). Adopted is the rule: all four
 * armor slots hold a piece of the Frozen Blaze - recognized by the ID {@code FROZEN_BLAZE_HELMET/CHESTPLATE/LEGGINGS/BOOTS}, alternatively
 * by the name - and this every five ticks, not on every query. Rebuilt in Java; the only difference is that the result is not
 * needed anywhere outside the feature: if none of the features is on, the tick reads nothing at all.
 */
public final class FrozenBlaze {

    private static final int CHECK_TICKS = 5;
    private static final String[] PIECE_IDS = {
            "FROZEN_BLAZE_HELMET", "FROZEN_BLAZE_CHESTPLATE", "FROZEN_BLAZE_LEGGINGS", "FROZEN_BLAZE_BOOTS"};
    private static final String[] PIECE_NAMES = {
            "frozen blaze helmet", "frozen blaze chestplate", "frozen blaze leggings", "frozen blaze boots"};
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static boolean wearing = false;
    private static int ticks = 0;

    private FrozenBlaze() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FrozenBlaze::tick);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.frozenBlaze()) {
            wearing = false;
            seen = false;
            return;
        }
        boolean wasWearing = wearing;
        if (++ticks >= CHECK_TICKS) {
            ticks = 0;
            wearing = client.player != null && fullSet(client.player);
        }
        // The aura clock also runs when only the volume needs it (Frozen Blaze > Quiet other sounds)
        if (ModConfig.INSTANCE.fishing.frozenBlaze.auraTimer || FeatureGate.auraSounds()) {
            Player player = client.player;
            if (player == null) {
                seen = false;
            } else {
                observe(wearing, wasWearing, player.getYRot(), player.getXRot(), player.getX(), player.getY(), player.getZ(), nowMillis());
            }
        }
    }

    // ------------------------------------------------------------------ aura timer

    /**
     * This is how long the Frozen Blazing Aura lasts after the last movement: thirty seconds. After that it is off until you move again.
     *
     * Origin: Riccio Fishing Utils (GPL-3.0, Ricciow/RiccioFishingUtils-Modern, "Frozen Blaze aura timer", version 1.20.2). The rule comes from
     * there: the aura needs both - a movement of the look direction (mouse) AND one of the body -, each within the thirty seconds;
     * the remaining time is the shorter of the two. If only the look is moved, the body clock runs out, and vice versa. When the set is put on,
     * both clocks start over. How exactly Hypixel checks this has not been looked into here. The implementation is our own work (Java, one
     * observation per tick, verifiable without the game), and the wording of the display is our own.
     */
    static final long AURA_MILLIS = 30_000L;

    /** When the look last moved, when the body last moved (clock: {@link #nowMillis()}) */
    private static long lookedAt = 0L;
    private static long movedAt = 0L;
    /** Is there already a pose from the last tick to compare against? */
    private static boolean seen = false;
    private static float lastYaw;
    private static float lastPitch;
    private static double lastX;
    private static double lastY;
    private static double lastZ;

    /** A steady clock that does not jump even when the system time is changed */
    private static long nowMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    /**
     * The state of this tick. Look and body are compared separately: if the look direction changes, the look clock is new; if the position changes, the
     * body clock. The first time after a restart of the observation (no player, feature was off) only the pose is remembered.
     */
    static void observe(boolean wearingNow, boolean wasWearing, float yaw, float pitch, double x, double y, double z, long now) {
        // Freshly put on: both clocks start with full time
        if (wearingNow && !wasWearing) {
            lookedAt = now;
            movedAt = now;
        }
        if (seen) {
            if (yaw != lastYaw || pitch != lastPitch) lookedAt = now;
            if (x != lastX || y != lastY || z != lastZ) movedAt = now;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        lastX = x;
        lastY = y;
        lastZ = z;
        seen = true;
    }

    /** How long the aura still lasts: thirty seconds minus the longer of the two idle times, never below zero and never above thirty */
    static long auraLeftMillis(long now, long lookedAt, long movedAt) {
        long idle = Math.max(now - lookedAt, now - movedAt);
        return Math.min(AURA_MILLIS, Math.max(0L, AURA_MILLIS - idle));
    }

    /** Whole seconds for the display, rounded up: 0 means the aura is off */
    static int auraSeconds(long leftMillis) {
        return (int) ((Math.max(0L, leftMillis) + 999L) / 1000L);
    }

    /** The seconds the aura still lasts now (0 = off) */
    public static int auraSecondsLeft() {
        return auraSeconds(auraLeftMillis(nowMillis(), lookedAt, movedAt));
    }

    /** Is the Blazing Aura active right now? Only with the whole set and as long as there is still time on the clock. Pure - the set and the remaining time are passed in */
    static boolean auraActive(boolean wearingSet, long leftMillis) {
        return wearingSet && leftMillis > 0L;
    }

    /** Is the Blazing Aura active right now (set on, time on the clock)? For the volume while fishing */
    public static boolean auraActive() {
        return auraActive(wearing, auraLeftMillis(nowMillis(), lookedAt, movedAt));
    }

    /** Only for tests: reset observation and clocks */
    static void auraReset() {
        seen = false;
        lookedAt = 0L;
        movedAt = 0L;
    }

    /** Only for tests: the two clocks, as {@link #auraLeftMillis} needs them */
    static long lookedAtForTests() {
        return lookedAt;
    }

    static long movedAtForTests() {
        return movedAt;
    }

    /** Is the player currently wearing the whole set? Only reliable while one of the features is on - otherwise it stays false */
    public static boolean isWearing() {
        return wearing;
    }

    /** Should other players currently be hidden? */
    public static boolean hidesPlayers() {
        return wearing && ModConfig.INSTANCE.fishing.frozenBlaze.hidePlayers;
    }

    /**
     * The damage number that floats above a mob that was hit: an armor stand with a name that consists only of a number, with at most a
     * star or a few characters before and after it (sword, plus sign, heart, horse, comet, ...). Examples: "86761", "1234567" with stars left and right.
     *
     * Origin: SkyHanni (LGPL-2.1), {@code DamageIndicatorManager.isDamageSplash} - the same observation is there as a pattern
     * ({@code damagePattern}); written out here by ourselves, with the same characters, because that is the form in which Hypixel sends the names. The thousands
     * commas are removed first, and a number older than 300 ticks is no longer a damage number (they only float briefly).
     */
    private static final java.util.regex.Pattern DAMAGE = java.util.regex.Pattern.compile(
            "[✧✯]?\\d+[⚔+✧❤♞☄✷ﬗ✯]*");
    private static final int DAMAGE_MAX_AGE_TICKS = 300;

    /**
     * Should this armor stand not be drawn because it carries a damage number? Called from the injection in {@code EntityRenderer.shouldRender}
     * for every entity in every frame - first the cheap switches, then the name.
     */
    public static boolean hidesDamage(ArmorStand stand) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideDamage) return false;
        if (stand.tickCount > DAMAGE_MAX_AGE_TICKS || !stand.hasCustomName()) return false;
        Component name = stand.getCustomName();
        if (name == null) return false;
        String text = name.getString();
        if (text.isEmpty()) return false;
        return DAMAGE.matcher(TextCodes.strip(text).replace(",", "")).matches();
    }

    /**
     * "LOOT SHARE You received 2 Titanoboa Shards for assisting CuzImCrzz!" - the line that every nearby kill of the party brings.
     *
     * Origin: Feesh, {@code features/chat/HideLootshareMessages.kt}: the same line is there as a pattern
     * ({@code LOOTSHARE_ASSIST_PATTERN}), and only the "for assisting" lines are hidden. Here additionally the spelling that
     * Hypixel uses today (an exclamation mark after "LOOT SHARE", a counter in parentheses at the end) - the same one that the
     * Rare Loot reader and the hunting counter know. The "from ... catching ..." lines stay.
     */
    private static final java.util.regex.Pattern LOOTSHARE_ASSIST = java.util.regex.Pattern.compile(
            "^LOOT SHARE!? +You received .+ for assisting [A-Za-z0-9_]{1,16}!?(?: *[(][0-9]+[)])?$");

    /**
     * Should this chat line be hidden? The call comes for every line - first the cheap switches, then the text.
     * The line must be passed without color codes.
     */
    public static boolean hidesLootshare(String unformatted) {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        if (!wearing || !c.hideLootshare) return false;
        return hidesLootshare(unformatted, c.stillShowShardLootshare);
    }

    /** "... You received 3 Silkbreeze Shards for assisting ..." / "... a Titanoboa Shard for assisting ...": the shared loot is a shard */
    private static final java.util.regex.Pattern LOOTSHARE_SHARD = java.util.regex.Pattern.compile(" Shards? for assisting ");

    /** Pure: is this a lootshare line to hide? With {@code keepShards} the lines that name a shard stay ("Still show Shard LS") */
    static boolean hidesLootshare(String unformatted, boolean keepShards) {
        if (unformatted == null) return false;
        String line = unformatted.trim();
        if (!LOOTSHARE_ASSIST.matcher(line).matches()) return false;
        return !(keepShards && LOOTSHARE_SHARD.matcher(line).find());
    }

    /** The start of every line of the NPC "Tribe Member": "[NPC] Tribe Member: ..." - written in lowercase, compared ignoring case */
    private static final String TRIBE_MEMBER = "[npc] tribe member:";

    /**
     * Should this chat line be hidden because the NPC "Tribe Member" is speaking? The call comes for every line - first the cheap
     * switches, then the text. The line must be passed without color codes. Meant is the line that a chat rule with the filter
     * "[NPC] Tribe Member:" also matches; but the search is only at the start of the line, so that a player quoting the sentence in chat does not disappear.
     */
    public static boolean hidesTribeMember(String unformatted) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideTribeMember) return false;
        return isTribeMemberLine(unformatted);
    }

    /**
     * "The Agarimoo's fumes are damaging you!" - with or without the counter of a chat mod at the end ("(134)"). The user's request (4.12., screenshot of the line between fishing messages): "hide the message
     * too, just include it with the point for Tribe Member Chat Msg Hide". The apostrophe may be the straight or the typographic one.
     */
    private static final java.util.regex.Pattern AGARIMOO_FUMES = java.util.regex.Pattern.compile(
            "^The Agarimoo['\u2019]s fumes are damaging you!(?: *[(][0-9]+[)])?$", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * Pure: does this line (without color codes) belong to "Hide Tribe Member"? A line of the NPC "Tribe Member" (at the start of the line, ignoring case) or the line "The Agarimoo's
     * fumes are damaging you!" (the whole line).
     */
    static boolean isTribeMemberLine(String unformatted) {
        if (unformatted == null) return false;
        String line = unformatted.trim();
        return line.toLowerCase(Locale.ROOT).startsWith(TRIBE_MEMBER) || AGARIMOO_FUMES.matcher(line).matches();
    }

    /**
     * "Apodosis has sent you a trade request. Click here to accept!" - the name varies, there may be a rank before it ("[VIP] Apodosis ..."); at the end there may be the counter of a chat mod
     * "(70)". The user's request (4.12., two screenshots: the request and "The /trade request from [VIP] Apodosis expired!"): while fishing in the set, such requests get in the way.
     */
    private static final java.util.regex.Pattern TRADE_REQUEST = java.util.regex.Pattern.compile(
            "^(?:\\[[^\\]]+\\] )?[A-Za-z0-9_]{1,16} has sent you a trade request\\. Click here to accept!(?: *[(][0-9]+[)])?$");
    /** "The /trade request from [VIP] Apodosis expired!" - with or without rank, with or without counter */
    private static final java.util.regex.Pattern TRADE_EXPIRED = java.util.regex.Pattern.compile(
            "^The /trade request from (?:\\[[^\\]]+\\] )?[A-Za-z0-9_]{1,16} expired!(?: *[(][0-9]+[)])?$");

    /** Pure: is this one of the two lines about a trade request (the request itself, or that it has expired)? The line without color codes */
    static boolean isTradeRequestLine(String unformatted) {
        if (unformatted == null) return false;
        String line = unformatted.trim();
        return TRADE_REQUEST.matcher(line).matches() || TRADE_EXPIRED.matcher(line).matches();
    }

    /**
     * Should this chat line be hidden because it reports a trade request? The call comes for every line - first the cheap switches, then the text. The line must be passed without
     * color codes. Only these two lines: the request and "expired"; your own trade, an acceptance or a player quoting the sentence in chat stays (the whole
     * line is compared).
     */
    public static boolean hidesTradeRequests(String unformatted) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideTradeRequests) return false;
        return isTradeRequestLine(unformatted);
    }

    static boolean fullSet(Player player) {
        for (EquipmentSlot slot : SLOTS) {
            if (!isPiece(player.getItemBySlot(slot))) return false;
        }
        return true;
    }

    /** A piece of the Frozen Blaze? ID first, otherwise the name - as in Feesh, one of the four pieces for every slot */
    public static boolean isPiece(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String id = SkyBlockItems.idOf(stack);
        if (id != null) {
            for (String piece : PIECE_IDS) {
                if (piece.equals(id)) return true;
            }
        }
        String name = TextCodes.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
        for (String piece : PIECE_NAMES) {
            if (name.contains(piece)) return true;
        }
        return false;
    }
}
