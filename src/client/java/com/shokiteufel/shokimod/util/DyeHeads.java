package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.ShokiMod;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** The heads of the dyes. Hypixel's item list does not name a single dye, so their pictures come with the mod (from the NEU repo): one line per dye, its ID and the texture */
final class DyeHeads {

    private static final String FILE = "/assets/shokimod/dye-heads.txt";
    private static Map<String, String> textures;

    private DyeHeads() {
    }

    /** The texture the way a head wants it, or null if this is no known dye */
    static synchronized String texture(String itemId) {
        if (!itemId.startsWith("DYE_")) return null;
        if (textures == null) textures = load();
        String id = textures.get(itemId);
        if (id == null) return null;
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + id + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> load() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = DyeHeads.class.getResourceAsStream(FILE)) {
            if (in == null) return out;
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] parts = line.trim().split(" ");
                if (parts.length == 2) out.put(parts[0], parts[1]);
            }
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read the heads of the dyes: {}", e.toString());
        }
        return out;
    }
}
