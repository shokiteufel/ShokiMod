package com.shokiteufel.shokimod.dungeonkarte;

import java.util.List;

/**
 * The room rule of the star mobs ("Only in my room"): a star mob only counts if it is in the same room as oneself. A room is a
 * group of slots of the grid (a large room has several), a mob belongs to the slot it is standing on ({@link SecretsLeiste#platz}).
 * Pure calculation without Minecraft.
 */
public final class RaumRegel {

    private RaumRegel() {
    }

    /**
     * May a mob at this spot be shown?
     *
     * @param meinRaum the slots of the room one is standing in; {@code null} if it is not known (then all are shown, so that nothing disappears
     *                 just because the scan is not that far yet or one is standing in the boss room)
     */
    public static boolean erlaubt(List<Integer> meinRaum, double mobX, double mobZ) {
        if (meinRaum == null) return true;
        int platz = SecretsLeiste.platz(mobX, mobZ);
        return platz >= 0 && meinRaum.contains(platz);
    }
}
