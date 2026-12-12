package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;

import java.util.Iterator;
import java.util.Map;

/**
 * The volume per sound file in the folder (config/shokimod/sounds), set in the "Sound Settings" window under Alerts.
 *
 * It applies to the file, not to a rule: CustomSoundPlayer.play sends every sound of a file through this factor, no matter
 * who plays it - chat rule, rare find, contest, deployable. If a file is too loud overall, you turn it down once and
 * not in every rule. The factor comes on top of the Alert Volume (AlertVolume) and the volume of the individual rule and replaces
 * neither.
 *
 * Only what differs from 100 is saved - a file without an entry plays as always. The range is 0 to 100: the slider
 * makes a file quieter, never louder, because the player caps every volume at 1.0 (CustomSoundPlayer.applyVolume).
 */
public final class SoundVolumes {

    public static final int FULL = 100;

    private SoundVolumes() {
    }

    private static Map<String, Integer> table() {
        return ModConfig.INSTANCE.chat.soundVolumes;
    }

    private static int clamp(int percent) {
        return Math.max(0, Math.min(FULL, percent));
    }

    /** The volume of this file in percent, 0 to 100; 100 without an entry */
    public static int percent(String fileName) {
        if (fileName == null || fileName.isBlank()) return FULL;
        Map<String, Integer> map = table();
        if (map == null || map.isEmpty()) return FULL;

        Integer found = map.get(fileName);
        if (found == null) {
            // Windows does not distinguish between upper and lower case in file names
            for (Map.Entry<String, Integer> entry : map.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(fileName)) {
                    found = entry.getValue();
                    break;
                }
            }
        }
        return found == null ? FULL : clamp(found);
    }

    /** The factor for the player, 0.0 to 1.0 */
    public static float factor(String fileName) {
        return percent(fileName) / 100f;
    }

    /** Sets the volume of a file; 100 deletes the entry */
    public static void set(String fileName, int percent) {
        if (fileName == null || fileName.isBlank()) return;
        Map<String, Integer> map = table();
        if (map == null) return;

        remove(map, fileName);
        int value = clamp(percent);
        if (value < FULL) map.put(fileName, value);
    }

    public static void reset(String fileName) {
        Map<String, Integer> map = table();
        if (map != null && fileName != null) remove(map, fileName);
    }

    public static void resetAll() {
        Map<String, Integer> map = table();
        if (map != null) map.clear();
    }

    /** How many files differ from 100 */
    public static int changed() {
        Map<String, Integer> map = table();
        return map == null ? 0 : map.size();
    }

    private static void remove(Map<String, Integer> map, String fileName) {
        for (Iterator<String> it = map.keySet().iterator(); it.hasNext(); ) {
            if (it.next().equalsIgnoreCase(fileName)) it.remove();
        }
    }
}
