package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Misc > Shorten /warp and Replace /warp is: commands you type are replaced by the correct ones before sending.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Shorten /warp" and "Replace /warp is"). The rule comes from there: if a command with nothing after it is
 * in the list of warps ("/wizard"), "/warp wizard" is sent to the server instead; "/warp is" becomes "/is". Both only in SkyBlock, and on the
 * private island "/jerry" stays what it is there. The implementation is own work: Java, a hook into the Fabric API's sending of commands
 * ({@code ALLOW_COMMAND}) that discards the typed command and sends the correct one.
 *
 * <p>The list of warps is the one SkyHanni maintains (96 names, from "arachne" to "workshop"), and "golem" (since 2.9.9, user's request: "/warp golem" to the golem forge,
 * "Spawn" - it is missing in SkyHanni); it is fixed here, nothing is downloaded.
 * Whatever Hypixel adds is missing until it is entered here. SkyHanni's exception for "/barn" in the Garden is dropped: there are no own
 * warp commands there here. The completion with the Tab key that SkyHanni offers for this is Chat > Tab Complete > Warps (see {@link #warps()}).
 */
public final class WarpCommands {

    static final Set<String> WARPS = Set.of(
            "arachne", "atoll", "backwater", "barn", "base", "basecamp", "bayou", "camp", "canyon", "carnival", "castle", "ch", "ci", "cn",
            "crimson", "crypt", "crypts", "crystals", "da", "deep", "deeper", "desert", "dh", "dhub", "dmines", "drag", "dragon", "dragons",
            "dungeon_hub", "dungeons", "dwarves", "elizabeth", "end", "farming", "foraging", "forge", "galatea", "garden", "glacite", "glowing",
            "gold", "golem", "gt", "hollows", "home", "howl", "howling_cave", "hub", "island", "isle", "jerry", "jungle", "kuudra", "loch", "lotus",
            "mines", "moby", "moonglade", "mound", "murk", "murkwater", "museum", "nest", "nether", "nuc", "nucleus", "park", "restless", "rift", "safari",
            "sepulture", "skull", "smold", "smoldering", "smoldering_tomb", "spider", "spiders", "spring", "springs", "stonks", "taylor",
            "the_rift", "top", "torrhus", "torrhus_canyon", "tower", "trap", "trapper", "trees", "tunnel", "tunnels", "village", "void",
            "winter", "wiz", "wizard", "wizard_tower", "workshop");

    /** Own short forms that are not a warp name themselves: "/rest" goes as "/warp restless" (user's request, 08 Dec) */
    private static final Map<String, String> SHORT_FORMS = Map.of("rest", "restless");

    private WarpCommands() {
    }

    public static void register() {
        ClientSendMessageEvents.ALLOW_COMMAND.register(WarpCommands::allow);
    }

    /**
     * What should take the place of the typed command, without the slash - or null if the command stays as it is.
     *
     * @param command       the typed command without the slash ("wizard", "warp is")
     * @param privateIsland whether you are on the private island (there "jerry" stays a command of its own)
     */
    static String replacement(String command, boolean shorten, boolean replaceIs, boolean privateIsland) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT);
        if (replaceIs && c.equals("warp is")) return "is";
        String warp = SHORT_FORMS.getOrDefault(c, c);
        if (shorten && WARPS.contains(warp)) {
            if (warp.equals("jerry") && privateIsland) return null;
            return "warp " + warp;
        }
        return null;
    }

    /**
     * What should be sent for the typed command, according to the switches and the location - or null if the command stays as it is. The path of
     * Chat > Tab Complete also asks here, so that {@code /warp is} does not get past "Replace /warp is" there.
     *
     * @param command the command without the slash
     */
    public static String rewrite(String command) {
        if (!FeatureGate.warpCommands() || !GameState.Server.isSkyblock()) return null;
        ModConfig.MiscCategory c = ModConfig.INSTANCE.misc;
        return replacement(command, c.shortenWarp, c.replaceWarpIs, "Private Island".equals(GameState.Server.map));
    }

    /** The names of the warps, alphabetically - the suggestions after {@code /warp} (Chat > Tab Complete > Warps) */
    public static List<String> warps() {
        return WARPS.stream().sorted().toList();
    }

    /** Everything that on its own as a command becomes a warp, alphabetically: the warps and the own short forms - the suggestions for the command word with "Shorten /warp" */
    public static List<String> shortNames() {
        return Stream.concat(WARPS.stream(), SHORT_FORMS.keySet().stream()).sorted().toList();
    }

    private static boolean allow(String command) {
        String ersatz = rewrite(command);
        if (ersatz == null) return true;
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return true;
        // The replacement goes through the same door as every command; it no longer matches either of the two rules, so the loop does not close
        connection.sendCommand(ersatz);
        return false;
    }
}
