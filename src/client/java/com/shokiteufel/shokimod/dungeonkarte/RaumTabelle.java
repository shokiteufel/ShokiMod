package com.shokiteufel.shokimod.dungeonkarte;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The room table: for every core hash ({@link KernHash}) the room it belongs to.
 *
 * The data is {@code rooms-modern.json} from NoammAddons (branch {@code data}, CC0-1.0, see CREDITS.md): 140 rooms with 240 hashes.
 * A room that occupies several tiles has one hash per tile. Checked on Schiggy's dungeon run (09.11., Catacombs Floor V):
 * 27 of 36 grid slots found their room, the rest were outside the floor.
 */
public final class RaumTabelle {

    private static final String RESSOURCE = "/dungeonkarte/rooms-modern.json";
    private static RaumTabelle standard;

    private final Map<Integer, RaumDaten> nachKern = new HashMap<>();
    private int raeume;

    private RaumTabelle() {
    }

    /** The table from the jar, loaded once. If it is missing, it is empty: the map then only shows what the Hypixel map provides */
    public static synchronized RaumTabelle standard() {
        if (standard == null) {
            try (InputStream in = RaumTabelle.class.getResourceAsStream(RESSOURCE)) {
                standard = in == null ? new RaumTabelle() : laden(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                standard = new RaumTabelle();
            }
        }
        return standard;
    }

    /** The table from a JSON array like that of NoammAddons */
    public static RaumTabelle laden(Reader quelle) {
        RaumTabelle t = new RaumTabelle();
        JsonArray liste = JsonParser.parseReader(quelle).getAsJsonArray();
        for (JsonElement element : liste) {
            JsonObject o = element.getAsJsonObject();
            JsonArray kerneJson = o.has("cores") ? o.getAsJsonArray("cores") : new JsonArray();
            int[] kerne = new int[kerneJson.size()];
            for (int i = 0; i < kerne.length; i++) kerne[i] = kerneJson.get(i).getAsInt();
            RaumDaten daten = new RaumDaten(o.get("name").getAsString(), RaumTyp.vonTabelle(text(o, "type")),
                    kacheln(text(o, "shape")), kerne, zahl(o, "secrets"), zahl(o, "crypts"));
            t.raeume++;
            for (int kern : kerne) t.nachKern.put(kern, daten);
        }
        return t;
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    private static int zahl(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? 0 : e.getAsInt();
    }

    /** How many tiles a shape occupies: "1x1" 1, "1x2" 2, "1x3" 3, "1x4" 4, "2x2" 4, "L" 3 */
    static int kacheln(String form) {
        if (form == null) return 0;
        return switch (form) {
            case "1x1" -> 1;
            case "1x2" -> 2;
            case "1x3", "L" -> 3;
            case "1x4", "2x2" -> 4;
            default -> 0;
        };
    }

    /** The room for a core hash; null if the table does not know it */
    public RaumDaten nachKern(int hash) {
        return nachKern.get(hash);
    }

    /** Any core hash of the room with this name (for tests with built worlds); null if it does not exist */
    public Integer kernVon(String raumName) {
        for (Map.Entry<Integer, RaumDaten> e : nachKern.entrySet()) {
            if (e.getValue().name().equals(raumName)) return e.getKey();
        }
        return null;
    }

    /** The room with this name (the first entry); null if it does not exist */
    public RaumDaten nachName(String raumName) {
        Integer kern = kernVon(raumName);
        return kern == null ? null : nachKern.get(kern);
    }

    public int anzahlRaeume() {
        return raeume;
    }

    public int anzahlKerne() {
        return nachKern.size();
    }
}
