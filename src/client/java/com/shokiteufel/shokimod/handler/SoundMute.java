package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.MuteCategory;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Mute two sounds that are annoying while fishing.
 *
 * <p>Rebuilt from Feesh (Apache 2.0, Sleepy-Panda/Feesh, {@code features/sounds/MuteJadeDragonSound} and
 * {@code MuteReindrakeGifts}): the mixin in {@code SoundEngine.play} asks here for every sound whether it
 * should be swallowed.
 * <ul>
 *   <li><b>Jade Dragon:</b> all {@code minecraft:entity.ender_dragon.*} sounds while you are in the Moonglade Marsh
 *       in one of the two zones of its cave, "Dragon's Lair" or "Murkwater Depths".</li>
 *   <li><b>Reindrake gifts:</b> the loud sound {@code minecraft:item.totem.use} when you pick up a gift in Jerry's
 *       Workshop. It is recognized by its volume: only the one with exactly 0.5 is the
 *       gift; a real Totem of Undying sounds different and stays audible.</li>
 * </ul>
 *
 * <p>The zone is not in the tab list but in the sidebar ("⏣ Murkwater Depths"). It is
 * read once per second, and only if the Jade Dragon switch is on and you are in the Moonglade Marsh.
 */
public final class SoundMute {

    static final String JADE_DRAGON_PREFIX = "entity.ender_dragon.";
    static final String REINDRAKE_SOUND = "item.totem.use";
    /** The volume at which Hypixel plays the sound for the gift */
    static final float REINDRAKE_VOLUME = 0.5f;
    static final String DRAGON_LAIR = "Dragon's Lair";
    static final String MURKWATER_DEPTHS = "Murkwater Depths";

    private static final int SCAN_TICKS = 20;
    private static final Pattern CODE = Pattern.compile("§.");
    /** The zone stands behind a non-ASCII character, and some have an icon in between */
    private static final Pattern NON_ASCII = Pattern.compile("[^\\u0000-\\u007F]");

    private static boolean inDragonCave = false;
    private static int ticks = 0;
    private static int muted = 0;

    private SoundMute() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SoundMute::tick);
    }

    private static MuteCategory cfg() {
        return ModConfig.INSTANCE.fishing.mute;
    }

    /** How many sounds have been swallowed so far - for looking up in the log and for the test */
    public static int mutedCount() {
        return muted;
    }

    // ---- Where are you? ----

    private static void tick(Minecraft client) {
        if (!FeatureGate.mute()) {
            inDragonCave = false;
            return;
        }
        if (++ticks < SCAN_TICKS) return;
        ticks = 0;

        inDragonCave = false;
        if (!cfg().jadeDragon || client.level == null || !GameState.Server.isSkyblock()
                || !GameState.Server.isMoongladeMarsh()) {
            return;
        }
        String zone = zoneOf(ScoreboardUtils.getSidebarLines(client));
        inDragonCave = DRAGON_LAIR.equals(zone) || MURKWATER_DEPTHS.equals(zone);
    }

    /**
     * The zone from the lines of the sidebar: the line with the location symbol, without it and without anything
     * that is not ASCII. "⏣ Abandoned🐍 Quarry" becomes "Abandoned Quarry".
     */
    static String zoneOf(List<String> lines) {
        for (String raw : lines) {
            String line = CODE.matcher(raw).replaceAll("");
            if (!hasZoneSymbol(line)) continue;
            String zone = NON_ASCII.matcher(line).replaceAll("").trim();
            return zone.isEmpty() ? null : zone;
        }
        return null;
    }

    /**
     * Does the line contain one of the characters Hypixel puts in front of the zone? As with Feesh ({@code WorldUtils.zonePrefixes}): the location symbol
     * (U+23E3), the Cyrillic "ф" of the Rift and two characters from the private use area (U+E067, U+E020), which the server turns into
     * images with its resource pack. In the Moonglade Marsh the zone is preceded by U+E067 - with the location symbol alone the mod never found the cave
     * (recording by Schiggy 09 Nov, 18:00: " §7 §2Murkwater§2 Loch").
     */
    static boolean hasZoneSymbol(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '⏣' || c == 'ф' || c == '' || c == '') return true;
        }
        return false;
    }

    /** For the test: act as if you were in the cave */
    static void setInDragonCaveForTest(boolean in) {
        inDragonCave = in;
    }

    // ---- The sound ----

    /**
     * Should this sound be swallowed?
     *
     * @param id     the sound, with namespace ("minecraft:item.totem.use")
     * @param volume the volume set by whoever created it
     */
    public static boolean shouldCancel(Identifier id, float volume) {
        boolean cancel = wouldCancel(id, volume);
        if (cancel) muted++;
        return cancel;
    }

    /**
     * Would this sound be swallowed? Like {@link #shouldCancel}, only without counting it - for those who only want to know whether it is still coming (the fishing
     * volume feature does not touch a sound that the mute swallows anyway: the mute recognizes the gift by the unchanged volume 0.5).
     */
    public static boolean wouldCancel(Identifier id, float volume) {
        MuteCategory c = cfg();
        if (!c.jadeDragon && !c.reindrakeGifts) return false;
        if (id == null || !"minecraft".equals(id.getNamespace())) return false;

        String path = id.getPath();
        return (c.jadeDragon && inDragonCave && path.startsWith(JADE_DRAGON_PREFIX))
                || (c.reindrakeGifts && volume == REINDRAKE_VOLUME && REINDRAKE_SOUND.equals(path)
                && inJerrysWorkshop());
    }

    private static boolean inJerrysWorkshop() {
        return GameState.Server.isSkyblock() && ModConstants.MAP_JERRYS_WORKSHOP.equals(GameState.Server.map);
    }
}
