package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shokiteufel.shokimod.ShokiMod;

import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Walked routes: a series of points that are visited one after the other.
 *
 * Meant for the round in the Glacite Tunnels with which you spawn mineshafts - the
 * path is always the same, and anyone who knows it walks it instead of searching. The
 * points do not come from this mod: they are walked in the game and written
 * down, and anyone who has a better round puts their file next to it.
 *
 * Two forms are read, because the waypoint tools write different ones:
 * a bare list of points, or an object with a name and a list inside.
 * A point needs x, y and z; it may carry a colour and a name, but does not have to.
 */
public final class SpawnRoutes {

    /** The rounds shipped in the jar */
    private static final String[][] BUNDLED = {
            {"/assets/shokimod/routes/glacite-spawn.json", "Glacite spawn"},
            {"/assets/shokimod/routes/coal-hollows.json", "Coal Hollows"},
    };
    /** Where your own rounds may be placed - one file per round */
    private static final String FOLDER = "routes";

    /**
     * A round: name, areas, colour and its points in order.
     *
     * The areas are written the way the sidebar names them - "Glacite Tunnels",
     * "Dwarven Base Camp". Several, because a round can run across a zone
     * border: the spawn round starts in the base camp and goes into the tunnels.
     *
     * Deliberately the zone and not the island: "Dwarven Mines" is in both lines
     * and would show the round across the whole island.
     *
     * Empty means "everywhere, as long as I am nearby" - the stopgap for files
     * that were written without an area.
     */
    public record Route(String name, List<String> areas, int argb, List<BlockPos> points,
                        String setting, String world) {
    }

    private static List<Route> routes = null;

    private SpawnRoutes() {
    }

    /** All known rounds - the shipped one and everything that is in the folder */
    public static List<Route> all() {
        if (routes == null) routes = load();
        return routes;
    }

    /** Read in again, for instance after somebody has added a file */
    public static void reload() {
        routes = null;
    }

    private static List<Route> load() {
        List<Route> found = new ArrayList<>();

        for (String[] bundled : BUNDLED) {
            try (InputStream in = SpawnRoutes.class.getResourceAsStream(bundled[0])) {
                if (in != null) {
                    Route route = parse(bundled[1], JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8)));
                    if (route != null) found.add(route);
                }
            } catch (IOException | RuntimeException e) {
                ShokiMod.LOGGER.warn("[Route] bundled route {} not readable: {}", bundled[1], e.toString());
            }
        }

        Path folder = ModPaths.resolve(FOLDER);
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                    try {
                        String name = file.getFileName().toString().replace(".json", "");
                        Route route = parse(name, JsonParser.parseString(Files.readString(file)));
                        if (route != null) found.add(route);
                    } catch (IOException | RuntimeException e) {
                        ShokiMod.LOGGER.warn("[Route] {} not readable: {}", file.getFileName(), e.toString());
                    }
                }
            } catch (IOException e) {
                ShokiMod.LOGGER.warn("[Route] folder {} not readable: {}", folder, e.toString());
            }
        }

        for (Route route : found) {
            ShokiMod.LOGGER.info("[Route] {} with {} points", route.name(), route.points().size());
        }
        return List.copyOf(found);
    }

    /** Both forms: a bare list, or an object with "points" inside */
    static Route parse(String fallbackName, JsonElement json) {
        JsonArray list;
        String name = fallbackName;
        List<String> areas = new ArrayList<>();
        int argb = 0xFF55FF55;
        // Which switch turns the round on and in which world it applies (Area line of the tab list)
        String setting = "spawn";
        String world = "";

        if (json.isJsonArray()) {
            list = json.getAsJsonArray();
        } else if (json.isJsonObject()) {
            JsonObject object = json.getAsJsonObject();
            JsonElement points = object.has("points") ? object.get("points") : object.get("waypoints");
            if (points == null || !points.isJsonArray()) return null;
            list = points.getAsJsonArray();
            if (object.has("name")) name = object.get("name").getAsString();
            if (object.has("setting")) setting = object.get("setting").getAsString();
            if (object.has("world")) world = object.get("world").getAsString();
            // Both spellings: one area as a text, or several as a list
            if (object.has("area")) areas.add(object.get("area").getAsString());
            if (object.has("areas") && object.get("areas").isJsonArray()) {
                for (JsonElement gebiet : object.getAsJsonArray("areas")) {
                    areas.add(gebiet.getAsString());
                }
            }
        } else {
            return null;
        }

        List<BlockPos> points = new ArrayList<>(list.size());
        boolean farbeGelesen = false;
        for (JsonElement element : list) {
            if (!element.isJsonObject()) continue;
            JsonObject point = element.getAsJsonObject();
            if (!point.has("x") || !point.has("y") || !point.has("z")) continue;
            // A point with null coordinates (some exporters write one at the end) does not count
            if (point.get("x").isJsonNull() || point.get("y").isJsonNull() || point.get("z").isJsonNull()) continue;

            points.add(new BlockPos(point.get("x").getAsInt(), point.get("y").getAsInt(),
                    point.get("z").getAsInt()));
            // The colour of the first point applies to the round: one round, one colour
            if (!farbeGelesen && point.has("r") && point.has("g") && point.has("b")) {
                argb = 0xFF000000
                        | (Math.round(point.get("r").getAsFloat() * 255) << 16)
                        | (Math.round(point.get("g").getAsFloat() * 255) << 8)
                        | Math.round(point.get("b").getAsFloat() * 255);
                farbeGelesen = true;
            }
        }
        return points.isEmpty() ? null : new Route(name, List.copyOf(areas), argb, List.copyOf(points), setting, world);
    }
}
