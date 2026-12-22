package com.shokiteufel.shokimod.util;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The pets the pet menu has shown - with their exact experience.
 *
 * Every pet item in the menu carries "petInfo" with an ID (uniqueId) and experience precise to the decimal place. The tab list also states the
 * experience of the active pet (above the max level "+171,772.5 XP", below it "33,915/179.7k XP"): if you convert it to the
 * total experience, it matches the pet in the menu exactly - in the log from 26.10.2026: tab 25,353,230 + 171,772.5 =
 * 25,525,002.5, menu 25,525,002.46. This way one can also tell which of several pets with the same name (three Ammonites, 13 Skeleton Horses)
 * is out, when neither the tab list (shows no item) nor a chat line without hover text reveals it.
 *
 * Remembered per pet: its key (name, skin, item - see PetIdentity), the experience at the last look into the menu and the rarity.
 * A pet only gains experience: the active one has meanwhile more than it showed in the menu, no pet has less. So the pet
 * of the same kind is sought whose remembered experience is most closely below the one read.
 *
 * The file (pet-book.json in the shokimod folder of the settings) is located in {@link Disk}, so that the calculation can be tested without the game.
 */
public final class PetBook {

    /** This much a pet may have gained since the last look into the menu and still count as the same one: at least 10 million, otherwise a fifth */
    private static final double MIN_GAIN = 10_000_000d;
    private static final double GAIN_SHARE = 0.20d;
    /** Rounding: the tab list states one decimal place, the calculation arrives at two */
    private static final double TOLERANCE = 2.0d;

    /** A pet as the menu last showed it */
    public record Entry(String uid, String key, double exp, String tier) {
    }

    /** A match and how much experience the pet has gained since the remembered state */
    public record Match(Entry entry, double gain) {
    }

    private static final Map<String, Entry> pets = new ConcurrentHashMap<>();
    private static volatile boolean loaded = false;
    private static volatile boolean dirty = false;
    private static volatile boolean persist = true;
    private static volatile long lastSave = 0L;

    private PetBook() {
    }

    /** For testing without the game: read nothing, write nothing */
    public static void setPersist(boolean on) {
        persist = on;
        if (!on) loaded = true;
    }

    public static void clearForTest() {
        pets.clear();
        dirty = false;
    }

    public static int size() {
        load();
        return pets.size();
    }

    /** All pets recorded from the menu */
    public static java.util.List<Entry> entries() {
        load();
        return java.util.List.copyOf(pets.values());
    }

    /**
     * Record a pet from the menu.
     *
     * @param uid  the ID from petInfo (uniqueId, otherwise uuid)
     * @param key  the key (name, skin, item)
     * @param exp  the exact experience
     * @param tier the rarity as in petInfo (LEGENDARY ...), or empty
     */
    public static void observe(String uid, String key, double exp, String tier) {
        if (uid == null || uid.isBlank() || key == null || key.isBlank() || exp < 0) return;
        load();
        Entry neu = new Entry(uid, PetIdentity.canon(key), exp, tier == null ? "" : tier.toUpperCase(Locale.ROOT));
        Entry vorher = pets.put(uid, neu);
        if (vorher == null || !vorher.key().equals(neu.key()) || !vorher.tier().equals(neu.tier())
                || Math.abs(vorher.exp() - neu.exp()) > 0.5d) {
            dirty = true;
            save(vorher == null || !vorher.key().equals(neu.key()));
        }
    }

    /**
     * Which pet of this kind has this total experience?
     *
     * @param rarity the rarity from the tab list (color of the name), or empty - then it does not count
     * @return the pet whose remembered experience is most closely below {@code totalExp}, or null
     */
    public static Match match(String name, boolean skin, String rarity, double totalExp) {
        if (name == null || name.isBlank() || totalExp <= 0) return null;
        load();
        String base = PetIdentity.baseKey(name, skin);
        double bound = Math.max(MIN_GAIN, totalExp * GAIN_SHARE);
        Entry best = null;
        double bestGain = Double.MAX_VALUE;
        for (Entry e : pets.values()) {
            if (!PetIdentity.baseKey(PetIdentity.nameOf(e.key()), PetIdentity.skinOf(e.key())).equals(base)) continue;
            if (rarity != null && !rarity.isBlank() && !e.tier().isBlank() && !e.tier().equalsIgnoreCase(rarity)) continue;
            double gain = totalExp - e.exp();
            if (gain < -TOLERANCE || gain > bound) continue;
            if (gain < bestGain) {
                bestGain = gain;
                best = e;
            }
        }
        return best == null ? null : new Match(best, Math.max(0d, bestGain));
    }

    // ---- File ----

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        if (persist) Disk.load(pets);
    }

    /**
     * Writing: immediately for a new pet, otherwise at most every thirty seconds - the menu is read twice per second,
     * and the experience of the active pet changes with every look.
     */
    private static synchronized void save(boolean now) {
        if (!persist || !dirty) return;
        long time = System.currentTimeMillis();
        if (!now && time - lastSave < 30_000L) return;
        lastSave = time;
        dirty = false;
        Disk.save(pets);
    }

    /** The file - its own class, so that Gson and the Fabric loader are only loaded when something is really read or written */
    static final class Disk {
        private static final String FILE = "pet-book.json";

        private Disk() {
        }

        private static java.nio.file.Path path() {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("shokimod").resolve(FILE);
        }

        static void load(Map<String, Entry> into) {
            try {
                java.nio.file.Path file = path();
                if (!java.nio.file.Files.isRegularFile(file)) return;
                com.google.gson.JsonObject root = new com.google.gson.Gson().fromJson(
                        java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.UTF_8), com.google.gson.JsonObject.class);
                if (root == null) return;
                for (Map.Entry<String, com.google.gson.JsonElement> entry : root.entrySet()) {
                    if (!entry.getValue().isJsonObject()) continue;
                    com.google.gson.JsonObject o = entry.getValue().getAsJsonObject();
                    if (!o.has("key") || !o.has("exp")) continue;
                    into.put(entry.getKey(), new Entry(entry.getKey(), o.get("key").getAsString(), o.get("exp").getAsDouble(),
                            o.has("tier") ? o.get("tier").getAsString() : ""));
                }
            } catch (Exception | LinkageError e) {
                warn("Could not read remembered pets: " + e);
            }
        }

        static void save(Map<String, Entry> from) {
            try {
                com.google.gson.JsonObject root = new com.google.gson.JsonObject();
                for (Entry e : from.values()) {
                    com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                    o.addProperty("key", e.key());
                    o.addProperty("exp", e.exp());
                    if (!e.tier().isBlank()) o.addProperty("tier", e.tier());
                    root.add(e.uid(), o);
                }
                java.nio.file.Path file = path();
                java.nio.file.Files.createDirectories(file.getParent());
                java.nio.file.Files.writeString(file, new com.google.gson.Gson().toJson(root), java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception | LinkageError e) {
                warn("Could not save pets: " + e);
            }
        }

        private static void warn(String text) {
            try {
                com.shokiteufel.shokimod.ShokiMod.LOGGER.warn("[ShokiMod] {}", text);
            } catch (LinkageError ignored) {
                // without the game (test) the logger does not exist
            }
        }
    }
}
