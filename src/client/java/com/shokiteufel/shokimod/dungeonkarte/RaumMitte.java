package com.shokiteufel.shokimod.dungeonkarte;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where in a room the checkmark or the text goes - following NoammAddons ({@code UniqueRoom.addTile}, {@code getCheckmarkPosition}): in the center
 * of the room ("Center Checkmark/Text" on) or in its upper left corner (off). The calculation uses the room centers in the 11 x 11 grid
 * (even row, even column); the connections within a large room do not count.
 *
 * Pure calculation, without Minecraft. The result is {column, row} in the grid, in Noamm "checkPos" (column first).
 */
public final class RaumMitte {

    private RaumMitte() {
    }

    /** Only the room centers (even row and column) of the slots of a room, as {row, column}, in the order of the slots */
    static List<int[]> zellen(List<Integer> plaetze) {
        List<int[]> aus = new ArrayList<>();
        for (int p : plaetze) {
            int zeile = p / Raster.KANTE;
            int spalte = p % Raster.KANTE;
            if ((zeile & 1) == 0 && (spalte & 1) == 0) {
                aus.add(new int[] {zeile, spalte});
            }
        }
        return aus;
    }

    /** The upper left cell: the smallest column, if equal the smallest row */
    public static int[] linksOben(List<Integer> plaetze) {
        List<int[]> z = zellen(plaetze);
        if (z.isEmpty()) {
            int p = plaetze.get(0);
            return new int[] {p % Raster.KANTE, p / Raster.KANTE};
        }
        int[] beste = z.get(0);
        for (int[] c : z) {
            if (c[1] < beste[1] || (c[1] == beste[1] && c[0] < beste[0])) {
                beste = c;
            }
        }
        return new int[] {beste[1], beste[0]};
    }

    /**
     * The center as Noamm calculates it: rows and columns are grouped by the number of their cells and the largest group is decisive.
     * If the largest row group has no tie, the row is that of the largest group and the column is the rounded mean of all
     * columns; otherwise the columns decide, and lastly the mean of the two largest groups.
     */
    public static int[] mitte(List<Integer> plaetze) {
        List<int[]> z = zellen(plaetze);
        if (z.isEmpty()) {
            return linksOben(plaetze);
        }
        // groupBy preserves the order of first occurrence, sortedByDescending is stable
        Map<Integer, Integer> spalten = new LinkedHashMap<>();
        Map<Integer, Integer> zeilen = new LinkedHashMap<>();
        for (int[] c : z) {
            spalten.merge(c[1], 1, Integer::sum);
            zeilen.merge(c[0], 1, Integer::sum);
        }
        List<Map.Entry<Integer, Integer>> xRooms = nachGroesse(spalten);
        List<Map.Entry<Integer, Integer>> zRooms = nachGroesse(zeilen);

        if (z.size() == 1) {
            return new int[] {xRooms.get(0).getKey(), zRooms.get(0).getKey()};
        }
        if (zRooms.size() == 1 || !zRooms.get(0).getValue().equals(zRooms.get(1).getValue())) {
            int summe = 0;
            for (Map.Entry<Integer, Integer> e : xRooms) summe += e.getKey();
            return new int[] {summe / xRooms.size(), zRooms.get(0).getKey()};
        }
        if (xRooms.size() == 1 || !xRooms.get(0).getValue().equals(xRooms.get(1).getValue())) {
            int summe = 0;
            for (Map.Entry<Integer, Integer> e : zRooms) summe += e.getKey();
            return new int[] {xRooms.get(0).getKey(), summe / zRooms.size()};
        }
        return new int[] {(xRooms.get(0).getKey() + xRooms.get(1).getKey()) / 2, (zRooms.get(0).getKey() + zRooms.get(1).getKey()) / 2};
    }

    private static List<Map.Entry<Integer, Integer>> nachGroesse(Map<Integer, Integer> gruppen) {
        List<Map.Entry<Integer, Integer>> l = new ArrayList<>(gruppen.entrySet());
        l.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return l;
    }

    /** Like {@link #mitte} or {@link #linksOben}, depending on the setting */
    public static int[] stelle(List<Integer> plaetze, boolean mittig) {
        return mittig ? mitte(plaetze) : linksOben(plaetze);
    }
}
