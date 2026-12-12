package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shokiteufel.shokimod.ShokiMod;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Fetch the newest version and put it in place at the next launch.
 *
 * The approach is chosen so that two jars of the same mod never sit next to each other -
 * Fabric would then abort on startup. So the command downloads the new file
 * under an extension that Fabric does not touch, and the swap only happens when the
 * game exits: the old file is renamed to ".jar.old", the new one gets
 * its name. If the renaming fails - Windows holds on to the running jar -,
 * the old version stays and the message says what to do.
 *
 * None of this happens by itself: it only runs on "/shoki update".
 */
public final class ModUpdater {

    /** This many releases fit on one page of the list, GitHub will not give more */
    static final int PAGE_SIZE = 100;
    /**
     * At most this many pages are read (1000 releases). This is a limit against
     * endless loops, not what is needed: the search ends at the first page
     * that has a file for the own branch.
     */
    static final int MAX_PAGES = 10;
    private static final String RELEASES = "https://api.github.com/repos/shokiteufel/ShokiMod/releases?per_page="
            + PAGE_SIZE + "&page=";
    /** The downloaded file, until it is put in place on exit */
    private static final String PENDING = "shokimod-update.jar.part";
    /** The name of the helper script, without extension */
    private static final String HELPER = "shokimod-update-helper";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    /** Anything smaller than this is not a mod but an error page */
    private static final long MIN_SIZE = 100_000;

    private static volatile boolean running = false;

    private ModUpdater() {
    }

    /** The running version, for instance "1.8.12+26.1.x" */
    public static String current() {
        return FabricLoader.getInstance().getModContainer("shokimod")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("0.0.0");
    }

    /** How to recognize the matching file: "+26.1.x" or "+26.2" */
    static String branch(String version) {
        int plus = version.indexOf('+');
        return plus < 0 ? "" : version.substring(plus);
    }

    /** Only the numbers before the plus sign, for comparing */
    static int[] numbers(String version) {
        String head = version.split("\\+")[0];
        String[] teile = head.split("\\.");
        int[] out = new int[Math.max(3, teile.length)];
        for (int i = 0; i < teile.length; i++) {
            try {
                out[i] = Integer.parseInt(teile[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }

    /** Is a newer than b? */
    static boolean newer(String a, String b) {
        int[] links = numbers(a);
        int[] rechts = numbers(b);
        for (int i = 0; i < Math.max(links.length, rechts.length); i++) {
            int l = i < links.length ? links[i] : 0;
            int r = i < rechts.length ? rechts[i] : 0;
            if (l != r) return l > r;
        }
        return false;
    }

    /** A found version: what it is called, what the file is called and where it is */
    public record Release(String version, String fileName, String url) {
    }

    /**
     * The newest version for this branch from the releases.
     *
     * What is searched for is not "the newest release" but the newest file with the
     * matching extension: there are several branches (26.1.x, 26.2, 26.3), and the topmost
     * release may be that of another one.
     */
    static Release pick(JsonArray releases, String branch) {
        Release best = null;
        for (JsonElement element : releases) {
            if (!element.isJsonObject()) continue;
            JsonObject release = element.getAsJsonObject();
            if (release.has("draft") && release.get("draft").getAsBoolean()) continue;

            JsonElement assets = release.get("assets");
            if (assets == null || !assets.isJsonArray()) continue;
            for (JsonElement assetElement : assets.getAsJsonArray()) {
                JsonObject asset = assetElement.getAsJsonObject();
                String name = asset.get("name").getAsString();
                if (!name.endsWith(".jar") || name.contains("-sources")) continue;
                if (!branch.isEmpty() && !name.contains(branch + ".jar")) continue;

                String version = name.replace("shokimod-", "").replace(".jar", "");
                if (best == null || newer(version, best.version())) {
                    best = new Release(version, name, asset.get("browser_download_url").getAsString());
                }
            }
        }
        return best;
    }

    /** Where the pages of the release list come from - GitHub in the game, a list in the test */
    @FunctionalInterface
    interface Pages {
        /** Page {@code number} (from 1); empty or null if there are no more */
        JsonArray page(int number) throws IOException, InterruptedException;
    }

    /**
     * What the search found: the newest file for the own branch and the newest
     * one overall, regardless of Minecraft version (usually the one for 26.3).
     */
    record Found(Release mine, Release overall) {

        /** Is there something newer, but only for other Minecraft versions? */
        boolean newerOnlyElsewhere(String current) {
            return overall != null && newer(overall.version(), current)
                    && (mine == null || !newer(mine.version(), current));
        }
    }

    /**
     * Read the pages of the list until a file for the branch shows up.
     *
     * Up to 2.6.4 only the first page with 30 entries was read here. Since 2.4.10, however, there are
     * only files for 26.3 - the last ones for 26.2 and 26.1.x (2.4.9) slid out of
     * these 30, and whoever typed "/shoki update" there got "No file found" instead of the
     * newest version for their Minecraft version. The list is sorted by publication,
     * newest first; so the first page with a match also has the newest
     * file of the branch, older pages no longer need to be read.
     */
    static Found scan(Pages pages, String branch) throws IOException, InterruptedException {
        Release overall = null;
        for (int number = 1; number <= MAX_PAGES; number++) {
            JsonArray page = pages.page(number);
            if (page == null || page.isEmpty()) break;

            // The first page has the newest one overall; later pages are older
            if (number == 1) overall = pick(page, "");
            Release mine = pick(page, branch);
            if (mine != null) return new Found(mine, overall);
            if (page.size() < PAGE_SIZE) break;
        }
        return new Found(null, overall);
    }

    /** GitHub did not respond the way it should; the text is meant for the player */
    private static final class GitHubException extends IOException {
        GitHubException(String message) {
            super(message);
        }
    }

    /** Fetch one page of the release list */
    private static JsonArray fetchPage(HttpClient client, String current, int number)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(RELEASES + number))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ShokiMod/" + current)
                .timeout(TIMEOUT)
                .build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) {
                throw new GitHubException("GitHub answered " + response.statusCode() + " - try again later.");
            }
            JsonElement json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (!json.isJsonArray()) {
                throw new GitHubException("GitHub sent something unexpected.");
            }
            return json.getAsJsonArray();
        }
    }

    /** The command: check, fetch, report */
    public static void run() {
        if (running) {
            say("An update is already running.", ChatFormatting.GRAY);
            return;
        }
        running = true;
        say("Looking for a newer version...", ChatFormatting.GRAY);

        Thread worker = new Thread(ModUpdater::work, "shokimod-update");
        worker.setDaemon(true);
        worker.start();
    }

    private static void work() {
        try {
            String current = current();
            String branch = branch(current);
            // Redirects have to be followed: the address from the release list answers with
            // 302 and sends you on to a storage server. Without this word the
            // client does not follow the redirect itself and reports 302 as a failure
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(TIMEOUT)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            Found found = scan(number -> fetchPage(client, current, number), branch);
            Release newest = found.mine();
            if (newest == null) {
                say("No file found for this Minecraft version (" + branch + ").", ChatFormatting.RED);
                return;
            }
            if (!newer(newest.version(), current)) {
                say("You are on the newest version for this Minecraft version (" + current + ").",
                        ChatFormatting.GREEN);
                // Otherwise it just says "newest", and whoever plays on 26.2 wonders
                // why things are already further along elsewhere
                if (found.newerOnlyElsewhere(current)) {
                    say("Newer versions exist only for other Minecraft versions (newest: "
                            + found.overall().version() + ").", ChatFormatting.GRAY);
                }
                return;
            }

            say("Downloading " + newest.version() + "...", ChatFormatting.GRAY);
            Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
            Path pending = mods.resolve(PENDING);
            Files.createDirectories(mods);

            HttpRequest file = HttpRequest.newBuilder(URI.create(newest.url()))
                    .header("User-Agent", "ShokiMod/" + current)
                    .timeout(Duration.ofMinutes(2))
                    .build();
            HttpResponse<Path> download = client.send(file,
                    HttpResponse.BodyHandlers.ofFile(pending, java.nio.file.StandardOpenOption.CREATE,
                            java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                            java.nio.file.StandardOpenOption.WRITE));
            long groesse = Files.isRegularFile(pending) ? Files.size(pending) : 0;
            if (download.statusCode() != 200 || groesse < MIN_SIZE) {
                // The numbers belong in the message: "didn't work" tells nobody why
                ShokiMod.LOGGER.warn("[Update] download failed: status {}, {} bytes from {}",
                        download.statusCode(), groesse, newest.url());
                say("Download failed (status " + download.statusCode() + ", " + groesse
                        + " bytes) - nothing was changed.", ChatFormatting.RED);
                Files.deleteIfExists(pending);
                return;
            }

            // The name of the new file is stored next to it, so that putting it in place on
            // exit gets by without a second request
            Files.writeString(mods.resolve(PENDING + ".name"), newest.fileName(), StandardCharsets.UTF_8);
            ShokiMod.LOGGER.info("[Update] {} downloaded to {}", newest.fileName(), pending);
            say("Version " + newest.version() + " is ready. It replaces the old one when you close the game.",
                    ChatFormatting.GREEN);
        } catch (GitHubException e) {
            say(e.getMessage(), ChatFormatting.RED);
        } catch (IOException | InterruptedException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[Update] failed: {}", e.toString());
            say("Update failed: " + e.getClass().getSimpleName() + " - nothing was changed.", ChatFormatting.RED);
        } finally {
            running = false;
        }
    }

    /**
     * On exit: the old file aside, the new one into its place.
     *
     * First the running jar is renamed - as long as it is in the folder, Fabric would
     * find two versions of the same mod at the next launch and abort. If the
     * renaming does not work, the new file stays under its interim extension; then
     * nothing is broken, just nothing happened.
     */
    public static void swapOnExit() {
        Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
        Path pending = mods.resolve(PENDING);
        Path nameFile = mods.resolve(PENDING + ".name");
        if (!Files.isRegularFile(pending) || !Files.isRegularFile(nameFile)) return;

        String name;
        try {
            name = Files.readString(nameFile, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[Update] name file not readable: {}", e.toString());
            return;
        }
        if (name.isEmpty() || !name.endsWith(".jar")) return;

        // A leftover file must not overwrite anything newer: whoever has put the new
        // version in place by hand in the meantime would otherwise get the
        // old one back on exit
        String wartet = name.replace("shokimod-", "").replace(".jar", "");
        if (!newer(wartet, current())) {
            ShokiMod.LOGGER.info("[Update] {} is not newer than {} - the waiting file is dropped",
                    wartet, current());
            try {
                Files.deleteIfExists(pending);
                Files.deleteIfExists(nameFile);
            } catch (IOException e) {
                ShokiMod.LOGGER.warn("[Update] could not clean up: {}", e.toString());
            }
            return;
        }

        Path running = ownJar(mods);
        Path ziel = mods.resolve(name);

        // First attempt within the game itself. On Linux and macOS that is enough
        try {
            if (running != null) {
                Path beiseite = mods.resolve(running.getFileName() + ".old");
                Files.deleteIfExists(beiseite);
                Files.move(running, beiseite, StandardCopyOption.ATOMIC_MOVE);
                ShokiMod.LOGGER.info("[Update] old file moved to {}", beiseite.getFileName());
            }
            Files.move(pending, ziel, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(nameFile);
            ShokiMod.LOGGER.info("[Update] {} is in place", name);
            return;
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.info("[Update] cannot swap while running ({}), handing it to a helper",
                    e.getClass().getSimpleName());
        }

        // Windows holds on to the running jar as long as the Java machine is alive: deleting
        // and renaming both fail. So a small script takes over, which
        // waits until the game is really closed, and then cleans itself up afterwards
        if (running == null) {
            ShokiMod.LOGGER.warn("[Update] own jar not found in {} - nothing was changed", mods);
            return;
        }
        try {
            handOver(mods, running, pending, ziel, nameFile);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[Update] helper could not be started: {}", e.toString());
        }
    }

    /** Write the script and let it go - it keeps running when the game is already closed */
    private static void handOver(Path mods, Path running, Path pending, Path ziel, Path nameFile)
            throws IOException {
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path script = mods.resolve(windows ? HELPER + ".cmd" : HELPER + ".sh");
        Files.writeString(script, windows
                        ? windowsScript(running, pending, ziel, nameFile)
                        : shellScript(running, pending, ziel, nameFile),
                StandardCharsets.UTF_8);

        ProcessBuilder builder = windows
                ? new ProcessBuilder("cmd", "/c", "start", "/min", "", script.toString())
                : new ProcessBuilder("sh", script.toString());
        builder.directory(mods.toFile());
        builder.start();
        ShokiMod.LOGGER.info("[Update] helper started: {}", script.getFileName());
    }

    /**
     * Wait until the old file goes away, then the new one into its place.
     *
     * It waits because the game is still running when the script starts; sixty attempts
     * at one-second intervals are more than enough and still come to an end instead of looping forever.
     *
     * At the end there is "exit" and no self-deletion: the usual trick for that does leave
     * the file, but leaves the command prompt standing open - a black
     * window that someone has to click away. This way the window closes by itself, and
     * the mod clears the script away at the next launch.
     */
    private static String windowsScript(Path running, Path pending, Path ziel, Path nameFile) {
        String zeilenende = "\r\n";
        return "@echo off" + zeilenende
                + "for /L %%i in (1,1,60) do (" + zeilenende
                + "  if exist \"" + running + "\" (" + zeilenende
                + "    del /f /q \"" + running + "\" >nul 2>&1" + zeilenende
                + "    ping -n 2 127.0.0.1 >nul" + zeilenende
                + "  ) else ( goto weiter )" + zeilenende
                + ")" + zeilenende
                + ":weiter" + zeilenende
                + "if exist \"" + running + "\" exit /b 1" + zeilenende
                + "move /y \"" + pending + "\" \"" + ziel + "\" >nul" + zeilenende
                + "del /f /q \"" + nameFile + "\" >nul 2>&1" + zeilenende
                + "exit" + zeilenende;
    }

    private static String shellScript(Path running, Path pending, Path ziel, Path nameFile) {
        String n = "\n";
        return "#!/bin/sh" + n
                + "for i in $(seq 1 60); do" + n
                + "  rm -f '" + running + "' 2>/dev/null" + n
                + "  [ -f '" + running + "' ] || break" + n
                + "  sleep 1" + n
                + "done" + n
                + "[ -f '" + running + "' ] && exit 1" + n
                + "mv -f '" + pending + "' '" + ziel + "'" + n
                + "rm -f '" + nameFile + "'" + n;
    }

    /** The jar this mod is running from - or null if it is not in the mods folder */
    static Path ownJar(Path mods) {
        try (var files = Files.list(mods)) {
            List<Path> jars = files.filter(p -> {
                String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                return name.startsWith("shokimod-") && name.endsWith(".jar");
            }).toList();
            return jars.size() == 1 ? jars.get(0) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Clear away a leftover helper script.
     *
     * It does not delete itself - the usual trick for that leaves the
     * command prompt standing open. So it ends cleanly, and the mod cleans up at
     * the next launch; until then a .cmd in the mods folder bothers nobody.
     */
    public static void cleanupHelper() {
        Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
        for (String endung : new String[]{".cmd", ".sh"}) {
            Path script = mods.resolve(HELPER + endung);
            try {
                if (Files.deleteIfExists(script)) {
                    ShokiMod.LOGGER.info("[Update] helper script {} cleaned up", script.getFileName());
                }
            } catch (IOException e) {
                ShokiMod.LOGGER.warn("[Update] helper script {} could not be removed: {}",
                        script.getFileName(), e.toString());
            }
        }
    }

    private static void say(String text, ChatFormatting colour) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (client.player == null) return;
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                    .withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(text).withStyle(colour)));
        });
    }
}
