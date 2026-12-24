package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The code of {@code /shoki dyecheck} that is pasted into Discord: {@code SHOKIDYE1.<payload>.<check>}.
 *
 * <p>The payload is compact JSON in Base64url, the check the first 8 hex digits of the SHA-256 of the payload text. It catches
 * a code that was copied incompletely; it is no protection against forging.
 */
public final class DyeCode {

    private static final String PREFIX = "SHOKIDYE1";
    /** "You've dropped: 1" below every dye that can drop */
    private static final Pattern DROPPED = Pattern.compile("You['\u2019]ve dropped:\\s*([0-9][0-9,]*)");

    private DyeCode() {
    }

    /** How often the description says the dye was dropped, -1 if it says nothing */
    static int droppedIn(Iterable<String> lore) {
        for (String line : lore) {
            Matcher m = DROPPED.matcher(line.replaceAll("\u00a7.", ""));
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1).replace(",", ""));
                } catch (NumberFormatException e) {
                    return -1;
                }
            }
        }
        return -1;
    }

    static String encode(String name, String uuid, long seconds, Map<String, Integer> drops) {
        JsonObject dyes = new JsonObject();
        drops.forEach(dyes::addProperty);
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("n", name);
        root.addProperty("u", uuid.replace("-", ""));
        root.addProperty("t", seconds);
        root.add("d", dyes);
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(root.toString().getBytes(StandardCharsets.UTF_8));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.US_ASCII));
            return PREFIX + "." + payload + "." + HexFormat.of().formatHex(hash, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is part of every Java", e);
        }
    }
}
