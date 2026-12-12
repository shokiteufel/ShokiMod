package com.shokiteufel.shokimod.dungeonkarte;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Where NoammAddons places its dungeon map: position (x, y in screen points of the GUI) and size (factor) from its config.
 *
 * The Funny Map places itself on this spot and replaces its map there. The file is at {@code config/<NoammAddons>/config.json}
 * (the folder name is inserted when Noamm is built, so every folder whose name contains "noamm" is taken); if there are several
 * configs, the name of the selected one is in {@code currentConfig.json} and the file in {@code configs/<Name>.json}. In it, under
 * {@code hud}, there is {@code name, x, y, scale} for each display; the map is called "Dungeon Map".
 *
 * Limit: Noamm only writes its config every five minutes and on exit. Whoever has only just moved the map there will see the
 * Funny Map at the new spot only after a while (or after the next exit).
 */
public final class NoammLage {

    public static final String HUD_NAME = "Dungeon Map";

    /** The name of the switch in Noamm that shows the line below the map (default there: off) */
    private static final String EXTRA_INFO = "Show Extra Info Under Map";

    /** Noamm lays out all HUD displays in a reference resolution of 960 x 540 points (its class Resolution) */
    private static final float REFERENZ_BREITE = 960f;
    private static final float REFERENZ_HOEHE = 540f;

    /** Position and size of a HUD display of Noamm; {@code extraInfo}: the line below the map is on (the frame is then 140 high instead of 128) */
    public record Lage(float x, float y, float scale, boolean extraInfo) {
        public Lage(float x, float y, float scale) {
            this(x, y, scale, false);
        }
    }

    private NoammLage() {
    }

    /**
     * The factor with which Noamm puts its coordinates onto the screen: x, y and size in its config are valid in the reference resolution
     * 960 x 540 and are converted with {@code min(Breite / 960, Hoehe / 540)} of the GUI. Whoever takes them unconverted ends up next to
     * Noamm's map at every GUI size other than 2 on a Full HD screen (Schiggy, 09.11.: "they don't lie on top of each other").
     */
    public static float referenzFaktor(int guiBreite, int guiHoehe) {
        if (guiBreite <= 0 || guiHoehe <= 0) return 1f;
        return Math.min(guiBreite / REFERENZ_BREITE, guiHoehe / REFERENZ_HOEHE);
    }

    /** The position of the display {@code hudName} from the text of a Noamm config; null if it is not in it */
    public static Lage ausJson(String json, String hudName) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement wurzel = JsonParser.parseString(json);
            if (!wurzel.isJsonObject()) return null;
            JsonElement hud = wurzel.getAsJsonObject().get("hud");
            if (hud == null || !hud.isJsonArray()) return null;
            JsonArray liste = hud.getAsJsonArray();
            for (JsonElement e : liste) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                JsonElement name = o.get("name");
                if (name == null || !hudName.equals(name.getAsString())) continue;
                float x = zahl(o, "x", 20f);
                float y = zahl(o, "y", 20f);
                float scale = zahl(o, "scale", 1f);
                return scale > 0f ? new Lage(x, y, scale, extraInfo(wurzel.getAsJsonObject(), hudName)) : null;
            }
        } catch (RuntimeException e) {
            // no readable config: then there is no position
        }
        return null;
    }

    /**
     * All settings of the map from the text of a Noamm config: the part {@code config[Dungeon Map].configSettings}. Null if the file has no
     * entry for the map (then the Funny Map's own settings apply); an entry without individual values yields its defaults.
     */
    public static KartenEinstellungen einstellungenAusJson(String json, String hudName) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement wurzel = JsonParser.parseString(json);
            if (!wurzel.isJsonObject()) return null;
            JsonElement config = wurzel.getAsJsonObject().get("config");
            if (config == null || !config.isJsonArray()) return null;
            for (JsonElement e : config.getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                JsonObject feature = e.getAsJsonObject();
                JsonElement name = feature.get("name");
                if (name == null || !hudName.equals(name.getAsString())) continue;
                JsonElement einst = feature.get("configSettings");
                return KartenEinstellungen.ausNoamm(einst != null && einst.isJsonObject() ? einst.getAsJsonObject() : null);
            }
        } catch (RuntimeException e) {
            // no readable config: then there are no settings
        }
        return null;
    }

    /** The settings of the map from Noamm's current config; null if Noamm is not there or the map is not in it */
    public static KartenEinstellungen einstellungenLesen(Path configOrdner) {
        Path datei = configDatei(configOrdner);
        if (datei == null) return null;
        try {
            return einstellungenAusJson(Files.readString(datei, StandardCharsets.UTF_8), HUD_NAME);
        } catch (IOException e) {
            return null;
        }
    }

    /** Is the line below the map switched on? Under {@code config[Name of the display].configSettings}; if the entry is missing, Noamm's default applies: off */
    private static boolean extraInfo(JsonObject wurzel, String hudName) {
        JsonElement config = wurzel.get("config");
        if (config == null || !config.isJsonArray()) return false;
        for (JsonElement e : config.getAsJsonArray()) {
            if (!e.isJsonObject()) continue;
            JsonObject feature = e.getAsJsonObject();
            JsonElement name = feature.get("name");
            if (name == null || !hudName.equals(name.getAsString())) continue;
            JsonElement einstellungen = feature.get("configSettings");
            if (einstellungen == null || !einstellungen.isJsonObject()) return false;
            JsonElement wert = einstellungen.getAsJsonObject().get(EXTRA_INFO);
            return wert != null && wert.isJsonPrimitive() && wert.getAsJsonPrimitive().isBoolean() && wert.getAsBoolean();
        }
        return false;
    }

    private static float zahl(JsonObject o, String key, float vorgabe) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? vorgabe : e.getAsFloat();
    }

    /** The config file that Noamm is currently using; null if none can be found */
    public static Path configDatei(Path configOrdner) {
        if (configOrdner == null || !Files.isDirectory(configOrdner)) return null;
        try (Stream<Path> inhalt = Files.list(configOrdner)) {
            for (Path ordner : (Iterable<Path>) inhalt::iterator) {
                if (!Files.isDirectory(ordner)) continue;
                if (!ordner.getFileName().toString().toLowerCase(Locale.ROOT).contains("noamm")) continue;
                Path gewaehlt = gewaehlteConfig(ordner);
                if (gewaehlt != null) return gewaehlt;
                Path standard = ordner.resolve("config.json");
                if (Files.isRegularFile(standard)) return standard;
            }
        } catch (IOException e) {
            // folder not readable: no file
        }
        return null;
    }

    private static Path gewaehlteConfig(Path ordner) {
        Path zeiger = ordner.resolve("currentConfig.json");
        if (!Files.isRegularFile(zeiger)) return null;
        try {
            JsonElement e = JsonParser.parseString(Files.readString(zeiger, StandardCharsets.UTF_8));
            if (!e.isJsonPrimitive()) return null;
            String name = e.getAsString();
            if (name.isBlank() || "default".equals(name) || !name.matches("^[A-Za-z0-9_-]{1,32}$")) return null;
            Path datei = ordner.resolve("configs").resolve(name + ".json");
            return Files.isRegularFile(datei) ? datei : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * A value that changes as soon as Noamm writes its config or selects a different config (the time of the last modification of the
     * file in use and of the pointer to it); 0 if there is no file. Noamm writes when its HUD editor is closed (/na hud),
     * on exit and every five minutes - whoever asks here every second sees a moved map right away.
     */
    public static long aenderung(Path configOrdner) {
        return aenderungVon(configDatei(configOrdner));
    }

    private static Path gemerkterOrdner;
    private static Path gemerkteDatei;
    private static long gemerktSeit;
    private static boolean gemerkt;
    /** This is how long the result of the listing is valid (also "no file") */
    private static final long GEMERKT_NANOS = 30_000_000_000L;

    /**
     * Like {@link #configDatei}, but the result is valid for 30 seconds. The Funny Map asks every second (also outside the dungeon), and
     * listing the config folder costs one file access per entry on the game thread: measured 0.9 ms at 55, 3.5 ms at 150 and 7.9 ms
     * at 400 entries - every second, as long as NoammAddons cannot be reached live.
     */
    public static synchronized Path configDateiGemerkt(Path ordner) {
        long jetzt = System.nanoTime();
        if (!gemerkt || !java.util.Objects.equals(ordner, gemerkterOrdner) || jetzt - gemerktSeit > GEMERKT_NANOS) {
            gemerkteDatei = configDatei(ordner);
            gemerkterOrdner = ordner;
            gemerktSeit = jetzt;
            gemerkt = true;
        }
        return gemerkteDatei;
    }

    /** Discard what was remembered: on a world change and in tests */
    public static synchronized void gemerktesVergessen() {
        gemerkt = false;
        gemerkteDatei = null;
        gemerkterOrdner = null;
    }

    /** Like {@link #aenderung}, with the remembered result of the listing: two queries of file times per call instead of a whole folder */
    public static long aenderungGemerkt(Path configOrdner) {
        return aenderungVon(configDateiGemerkt(configOrdner));
    }

    private static long aenderungVon(Path datei) {
        if (datei == null) return 0L;
        long stand = zeit(datei);
        // The pointer to the selected config is in Noamm's folder, next to the default config or two levels up next to configs/
        Path ordner = datei.getParent();
        if (ordner != null && "configs".equals(ordner.getFileName().toString()) && ordner.getParent() != null) ordner = ordner.getParent();
        if (ordner != null) stand = Math.max(stand, zeit(ordner.resolve("currentConfig.json")));
        return stand;
    }

    private static long zeit(Path datei) {
        try {
            return Files.getLastModifiedTime(datei).toMillis();
        } catch (IOException | RuntimeException e) {
            return 0L;
        }
    }

    /** The position of the dungeon map from Noamm's current config; null if Noamm is not there or the map is not in it */
    public static Lage lesen(Path configOrdner) {
        Path datei = configDatei(configOrdner);
        if (datei == null) return null;
        try {
            return ausJson(Files.readString(datei, StandardCharsets.UTF_8), HUD_NAME);
        } catch (IOException e) {
            return null;
        }
    }
}
