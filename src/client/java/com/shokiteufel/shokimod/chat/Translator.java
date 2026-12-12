package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Chat (part 4) > Translator: the way into the game - a click on a chat line or the command {@code /shoki translate <language code> <text>} sends EXACTLY THIS TEXT to
 * Google's translation service ({@code translate.googleapis.com}) and writes the answer to chat as its own line.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code GoogleTranslator}, {@code TranslatorCommand}). The ways come from there: a click translates the line into your own language
 * (the line "Found translation" copies on click), the command translates from any language into another and copies the result to the clipboard ({@code
 * /shcopytranslation}). The implementation is original work: Java, {@code java.net.http} in its own thread with a ten second timeout; address and response are in
 * {@link GoogleTranslate} (tested without network), the sending here is small and not tested.
 *
 * <p>What goes out and when: one request per click or command, with the text of the one line and the language codes, without a key and without an identifier. Without a click or
 * command nothing ever goes out; the switch "Translate On Click" is off by default. Only one request runs at a time. Errors (no network, no answer within ten
 * seconds, a response in an unknown form) appear as a short line in chat and in the log, never as a crash.
 */
public final class Translator {

    /** Google's list of language codes (the button "List of Language Codes") */
    static final String LANGUAGE_LIST_URL = "https://cloud.google.com/translate/docs/languages#try-it-for-yourself";

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    private Translator() {
    }

    // ---- the entry points ----

    /** The click on a chat line ({@code /shoki translateline <number>}): into your own language */
    public static void clickLine(int id) {
        String text = TranslateLines.get(id);
        if (text == null) {
            say(note("That line is too old to translate - the mod remembers the last " + TranslateLines.CAPACITY + " lines."));
            return;
        }
        ModConfig.TranslatorCategory c = ModConfig.INSTANCE.chatTab.translator;
        start(text, c == null ? "en" : c.targetCode(), false);
    }

    /** The command {@code /shoki translate <language code> <text>}: into the named language, and the result to the clipboard */
    public static void command(String language, String text) {
        start(text, language, true);
    }

    /** {@code /shoki translate} without text: how to use the command */
    public static void usage() {
        say(note("Usage: /shoki translate <language code> <text> - for example /shoki translate de Good luck! The text goes to Google's translation service; the result is copied."));
    }

    /** The button "List of Language Codes": Google's page in the browser, after the game's confirmation prompt ("Do you want to open this link?") */
    public static void openLanguageList() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        ConfirmLinkScreen.confirmLinkNow(client.gui.screen(), URI.create(LANGUAGE_LIST_URL));
    }

    // ---- the sending ----

    private static void start(String text, String target, boolean copy) {
        String original = text == null ? "" : text.strip();
        String url = GoogleTranslate.buildUrl(original, target, "auto");
        if (url == null) {
            say(note(original.isEmpty() ? "There is nothing to translate."
                    : "'" + target + "' is not a language code. Use two or three letters like de, es or zh-CN (see the list in the settings)."));
            return;
        }
        if (!BUSY.compareAndSet(false, true)) {
            say(note("A translation is still running."));
            return;
        }
        Thread worker = new Thread(() -> run(original, target, url, copy), "ShokiMod-Translator");
        worker.setDaemon(true);
        worker.start();
    }

    /** In its own thread: ask, read, and write the result to chat on the main thread */
    private static void run(String original, String target, String url, boolean copy) {
        Component line;
        String toCopy = null;
        try {
            GoogleTranslate.Result result = GoogleTranslate.parse(fetch(url));
            if (result == null) {
                line = note("Google's answer had no translation in it.");
            } else if (result.translation().strip().equalsIgnoreCase(original)) {
                line = note("The translation is the same as the original message.");
            } else {
                line = resultLine(original, result, target, copy);
                if (copy) toCopy = result.translation();
            }
        } catch (IOException e) {
            ShokiMod.LOGGER.info("[Translator] request failed: {}", e.toString());
            line = note("The translation failed (" + (e instanceof java.net.http.HttpTimeoutException ? "no answer within 10 seconds" : "no connection to Google") + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            line = note("The translation was interrupted.");
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[Translator] unexpected error", e);
            line = note("The translation failed.");
        } finally {
            BUSY.set(false);
        }
        Component shown = line;
        String clipboard = toCopy;
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (clipboard != null) client.keyboardHandler.setClipboard(clipboard);
            say(shown);
        });
    }

    /** The one request: GET, ten seconds for establishing the connection and ten for the response */
    private static String fetch(String url) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "ShokiMod").timeout(TIMEOUT).GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        return response.body();
    }

    // ---- the lines in chat ----

    private static MutableComponent prefix() {
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA);
    }

    /** A short message from the mod */
    static Component note(String text) {
        return prefix().append(Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    /**
     * The line with the translation. On click it copies the translation; the hover text names the original and the detected language.
     *
     * @param copied whether the result is already in the clipboard (the command)
     */
    static Component resultLine(String original, GoogleTranslate.Result result, String target, boolean copied) {
        String language = result.detectedLanguage().isEmpty() ? "unknown" : result.detectedLanguage();
        String hover = "Click to copy!\nOriginal message: " + original + " (Language: " + language + ")";
        MutableComponent text = Component.literal(result.translation()).withStyle(ChatFormatting.WHITE);
        MutableComponent line = prefix()
                .append(Component.literal(copied ? "Copied " + target + " translation to clipboard: " : "Found translation: ").withStyle(ChatFormatting.AQUA))
                .append(text);
        return line.withStyle(style -> style.withClickEvent(new ClickEvent.CopyToClipboard(result.translation()))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private static void say(Component line) {
        ChatFilters.say(line);
    }
}
