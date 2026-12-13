package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class TabListScanner {

    private static List<String> previousUnformattedLines = null;
    private static List<String> previousFormattedLines = null;

    /**
     * The list is read on every fifth tick (four times a second), not on every one: reading means turning about eighty entries into text,
     * sorting them and comparing them with the last reading, and in a profile that alone was half a percent of the frame time (spark, 13.12.).
     * Nothing that hangs on the list needs it faster - area, pet, commissions and timers change by the second at most.
     */
    static final int SCAN_EVERY_TICKS = 5;
    private static int ticksSinceScan = SCAN_EVERY_TICKS;

    /**
     * The tab list read last, without color codes.
     *
     * For troubleshooting: what Hypixel actually writes there can otherwise only
     * be guessed - and the lines change with every update.
     */
    public static List<String> lastLines() {
        return previousUnformattedLines == null ? List.of() : previousUnformattedLines;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            scanTabList(client);
            // The ready alarm hangs on the local clock, not on the tab list - so it
            // has to run even when nothing is moving there right now
            if (client.level != null && client.player != null) MiningState.tick();
        });
    }

    private static void scanTabList(Minecraft client) {
        if (client.level == null || client.player == null) {
            // The first tick in a world reads at once
            ticksSinceScan = SCAN_EVERY_TICKS;
            return;
        }
        if (++ticksSinceScan < SCAN_EVERY_TICKS) return;
        ticksSinceScan = 0;
        // Without a consumer the list is not read at all: turning every line into
        // text is the most expensive operation of this mod, and it occurs every tick
        if (!FeatureGate.location()) return;
        ClientPacketListener networkHandler = client.getConnection();
        if (networkHandler == null) return;

        // Fix 1 for 26.1.2:
        // changed getListedPlayers() -> getListedPlayerInfos()
        Collection<PlayerInfo> unsorted = networkHandler.getListedOnlinePlayers();
        if (unsorted == null || unsorted.isEmpty()) return;

        Scoreboard scoreboard = client.level.getScoreboard();

        // The collection comes in arbitrary order; only when drawing does Minecraft
        // sort it. Whoever reads the lines in sections - "Commissions:" and then
        // the commissions below - needs exactly the order from the screen.
        // Hypixel controls it via the team names of the invisible entries.
        // The team is determined once per entry before sorting: looked up in the comparison, that was about a thousand
        // accesses into the scoreboard per tick with eighty entries, and the loop below looked it up once more
        @SuppressWarnings("unchecked")
        TabZeilen.Platz<Seat>[] entries = new TabZeilen.Platz[unsorted.size()];
        int count = 0;
        for (PlayerInfo info : unsorted) {
            if (count == entries.length) break;
            // Fix 2 for 26.1.2:
            // getName() -> name() (record-style accessor)
            String profileName = info.getProfile().name();
            PlayerTeam team = scoreboard.getPlayersTeam(profileName);
            entries[count++] = new TabZeilen.Platz<>(team == null ? "" : team.getName(), profileName, new Seat(info, team));
        }
        if (count < entries.length) entries = java.util.Arrays.copyOf(entries, count);
        TabZeilen.ordnen(entries);
        List<String> unformattedLines = new ArrayList<>(count);
        List<String> formattedLines = new ArrayList<>(count);
        // Like unformattedLines, only that entries without a display name (they show their raw profile name) are empty: for the names of the visitors (2.6.14)
        List<String> visitorLines = new ArrayList<>(count);

        for (TabZeilen.Platz<Seat> seat : entries) {
            String profileName = seat.name();
            Component displayName = seat.eintrag().info().getTabListDisplayName();
            Component nameText = displayName != null ? displayName : Component.literal(profileName);

            PlayerTeam team = seat.eintrag().team();
            Component decoratedText = team != null ? PlayerTeam.formatNameForTeam(team, nameText) : nameText;

            String legacyStr = toLegacyString(decoratedText);
            formattedLines.add(legacyStr);
            String plain = TabZeilen.ohneFarbcodes(legacyStr).trim();
            unformattedLines.add(plain);
            visitorLines.add(TabText.isBareProfileName(displayName != null, plain, profileName) ? "" : plain);
        }

        if (previousUnformattedLines != null && previousFormattedLines != null &&
                previousUnformattedLines.equals(unformattedLines) && previousFormattedLines.equals(formattedLines)) {
            // Staying the same means for the forge: the widget is still there (the time there changes, when idle, only every minute)
            if (FeatureGate.forge()) com.shokiteufel.shokimod.handler.ForgeTracker.lebenszeichen();
            return;
        }

        previousUnformattedLines = new ArrayList<>(unformattedLines);
        previousFormattedLines = new ArrayList<>(formattedLines);

        // Area and server ID are in the tab list. If they already come from the packets (LocationScanner), there is nothing to do here;
        // the polling is only the fallback as long as the packet layer has not delivered anything yet or is off
        if (!LocationScanner.tabAusPaketen()) LocationScanner.processTabList(unformattedLines);
        // Which pet is out, including overflow - the most reliable source
        PetState.processTabList(unformattedLines, formattedLines);
        // Commissions and pickaxe ability are there too - but only in the mines
        // (also for the key line in the shaft: it reads the corpses from here, without the box having to be on)
        if (ModConfig.INSTANCE.mining.hud.showHud || FeatureGate.mineshaftKeys()) MiningState.processTabList(unformattedLines);
        // The state of the pest traps is there too, as soon as the widget is on
        if (FeatureGate.pestTraps()) PestTraps.processTabList(unformattedLines);
        // The pest cooldown is in the "Pests" widget - for the box and the warning of Pest Timer
        if (FeatureGate.pestTimer()) PestCooldownTab.processTabList(unformattedLines);
        // And the visitors of the garden - the same game, different lines
        if (FeatureGate.gardenVisitors()) GardenVisitors.processTabList(unformattedLines);
        // The names of the visitors for the shopping list and the reward warning, the infested plots for the plot map (both only in the Garden)
        if (FeatureGate.visitorBook()) com.shokiteufel.shokimod.handler.VisitorWindow.onTabList(visitorLines);
        if (FeatureGate.gardenPlots() && com.shokiteufel.shokimod.garden.ShoppingListText.isGarden(com.shokiteufel.shokimod.data.GameState.Server.map)) {
            com.shokiteufel.shokimod.garden.PlotsState.onTabList(unformattedLines);
        }
        // The forge slots including time: only where the widget is in the list (in the Dwarven Mines), it is remembered for every map
        if (FeatureGate.forge()) com.shokiteufel.shokimod.handler.ForgeTracker.processTabList(unformattedLines);
        // Essence is not an item: its gain is only here, and from here it goes
        // the same way as a find from the inventory
        if (FeatureGate.itemChanges()) {
            ItemChanges.report(EssenceState.processTabList(unformattedLines), "essence");
        }
        // Only evaluate the contest lines as long as someone displays them
        if (FeatureGate.contest()) {
            TabContest.processTabList(unformattedLines);
            ContestState.observe();
        }
    }

    /** An entry of the list with its team (null if it is in none) - looked up once, for ordering and for writing the line */
    private record Seat(PlayerInfo info, PlayerTeam team) {
    }

    private static String toLegacyString(Component text) {
        StringBuilder sb = new StringBuilder();
        text.visit((style, part) -> {
            TextColor color = style.getColor();
            if (color != null) {
                // 26.2: ChatFormatting no longer knows its color itself - isColor(),
                // getColor() and getChar() are gone. The mapping color -> code is now provided by
                // TextColor.fromLegacyFormat(); it sits once in a table
                // (TabZeilen) instead of going through all ChatFormatting for each colored piece
                String code = TabZeilen.farbcode(color.getValue());
                if (code != null) sb.append(code);
            }

            if (style.isObfuscated()) sb.append("§k");
            if (style.isBold()) sb.append("§l");
            if (style.isStrikethrough()) sb.append("§m");
            if (style.isUnderlined()) sb.append("§n");
            if (style.isItalic()) sb.append("§o");

            sb.append(part);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return sb.toString();
    }
}