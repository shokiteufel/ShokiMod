package com.shokiteufel.shokimod.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Chat (part 4) > Translator: the request to Google's public translation address and the reading of its answer - the pure part, without network. The sending is in
 * {@link Translator}.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code GoogleTranslator}). From there come the address ({@code translate.googleapis.com/translate_a/single} with {@code
 * client=gtx&dt=t&sl=...&tl=...&q=...&dj=1}, without a key), the language "auto" for the source and the shape of the answer: an object with {@code src} (the detected
 * language) and {@code sentences}, each sentence with {@code trans} (the translation); the translation is all {@code trans} one after another. The implementation is our own work:
 * Java; SkyHanni appends the values as Gson elements (with quotation marks), here they are read as text, and an unexpected answer is a result (null), not a
 * crash.
 *
 * <p>What Google receives: the text of the one clicked line (or of the command) and the two language codes - nothing else, no identifier of the player.
 */
public final class GoogleTranslate {

    private static final String BASE = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t";

    /** The translation and the language Google detected in the original (empty if it did not name it) */
    public record Result(String translation, String detectedLanguage) {
    }

    private GoogleTranslate() {
    }

    /**
     * The address of the request.
     *
     * @param text   the text as it is to be translated
     * @param target the code of the target language
     * @param source the code of the source language, or "auto"
     * @return the address, or null if a code is not a language code (it would alter the request) or the text is empty
     */
    public static String buildUrl(String text, String target, String source) {
        if (text == null || text.isBlank()) return null;
        if (!TranslatableLanguage.isValidCode(target)) return null;
        if (!"auto".equals(source) && !TranslatableLanguage.isValidCode(source)) return null;
        return BASE + "&sl=" + source + "&tl=" + target + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8) + "&dj=1";
    }

    /**
     * Reads the answer.
     *
     * @return the translation together with the detected language; null if the answer does not have the expected shape or nothing was translated
     */
    public static Result parse(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return null;
            JsonObject object = root.getAsJsonObject();
            JsonElement sentences = object.get("sentences");
            if (sentences == null || !sentences.isJsonArray()) return null;
            StringBuilder out = new StringBuilder();
            JsonArray array = sentences.getAsJsonArray();
            for (JsonElement sentence : array) {
                // Entries without "trans" also occur (the transliteration into Latin script): they carry no translation
                if (!sentence.isJsonObject()) continue;
                JsonElement trans = sentence.getAsJsonObject().get("trans");
                if (trans != null && trans.isJsonPrimitive()) out.append(trans.getAsString());
            }
            if (out.length() == 0) return null;
            JsonElement src = object.get("src");
            String detected = src != null && src.isJsonPrimitive() ? src.getAsString() : "";
            return new Result(out.toString(), detected);
        } catch (RuntimeException e) {
            // No JSON, or a value does not have the type it should have
            return null;
        }
    }
}
