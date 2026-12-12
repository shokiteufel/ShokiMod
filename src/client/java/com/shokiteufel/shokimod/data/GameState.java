package com.shokiteufel.shokimod.data;

/** Where the player currently is. Basis for the location filter of the chat rules. */
public class GameState {

    public static class Server {
        // id/map come from the "Server: " / "Area: " lines of the tab list, gametype from the sidebar title.
        // These sources can be read every tick, so unlike locraw there is no risk of missing a one-time read on join
        public static String id = "Unknown";
        public static String gametype = "Unknown";
        public static String map = "Unknown";

        public static void reset() {
            id = "Unknown";
            gametype = "Unknown";
            map = "Unknown";
        }

        // Area checks are gathered here. The display name (value of the Area: line) is the only thing to go by,
        // so that a rename on Hypixel's side only requires fixing one constant in ModConstants
        public static boolean isSkyblock() {
            return ModConstants.GAME_TYPE_SKYBLOCK.equals(gametype);
        }

        public static boolean isSafari() {
            return ModConstants.MAP_SAFARI.equals(map);
        }

        public static boolean isMoongladeMarsh() {
            return ModConstants.MAP_MOONGLADE_MARSH.equals(map);
        }
    }

    public static void resetAll() {
        Server.reset();
    }
}
