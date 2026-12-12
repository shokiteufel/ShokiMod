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
     * Die zuletzt gelesene Tab-Liste, ohne Farbcodes.
     *
     * Für die Fehlersuche: was Hypixel dort tatsächlich schreibt, lässt sich sonst
     * nur raten - und die Zeilen ändern sich mit jedem Update.
     */
    public static List<String> lastLines() {
        return previousUnformattedLines == null ? List.of() : previousUnformattedLines;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            scanTabList(client);
            // Der Bereit-Alarm hängt an der lokalen Uhr, nicht an der Tab-Liste - er muss
            // also auch dann laufen, wenn sich dort gerade nichts rührt
            if (client.level != null && client.player != null) MiningState.tick();
        });
    }

    private static void scanTabList(Minecraft client) {
        if (client.level == null || client.player == null) return;
        // Ohne Abnehmer wird die Liste gar nicht erst gelesen: jede Zeile in Text zu
        // verwandeln ist der teuerste Handgriff dieser Mod, und er fällt jeden Tick an
        if (!FeatureGate.location()) return;
        ClientPacketListener networkHandler = client.getConnection();
        if (networkHandler == null) return;

        // Fix 1 for 26.1.2:
        // changed getListedPlayers() -> getListedPlayerInfos()
        Collection<PlayerInfo> unsorted = networkHandler.getListedOnlinePlayers();
        if (unsorted == null || unsorted.isEmpty()) return;

        Scoreboard scoreboard = client.level.getScoreboard();

        // Die Sammlung kommt in beliebiger Reihenfolge; erst beim Zeichnen sortiert
        // Minecraft sie. Wer die Zeilen in Abschnitten liest - "Commissions:" und dann
        // die Aufträge darunter - braucht aber genau die Reihenfolge vom Bildschirm.
        // Hypixel steuert sie über die Team-Namen der unsichtbaren Einträge.
        // Das Team steht je Eintrag einmal fest, bevor sortiert wird: im Vergleich nachgeschlagen waren das bei achtzig
        // Einträgen rund tausend Griffe ins Scoreboard je Tick, und die Schleife darunter schlug es noch einmal nach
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
        // Wie unformattedLines, nur dass Einträge ohne Anzeigenamen (sie zeigen ihren rohen Profilnamen) leer sind: für die Namen der Besucher (2.6.14)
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
            // Gleich geblieben heißt für die Forge: das Widget steht noch da (die Zeit dort wechselt in Ruhe nur jede Minute)
            if (FeatureGate.forge()) com.shokiteufel.shokimod.handler.ForgeTracker.lebenszeichen();
            return;
        }

        previousUnformattedLines = new ArrayList<>(unformattedLines);
        previousFormattedLines = new ArrayList<>(formattedLines);

        // Gebiet und Server-ID stehen in der Tab-Liste. Kommen sie schon aus den Paketen (LocationScanner), ist hier nichts zu tun;
        // die Abtastung ist nur der Rückfall, solange die Paket-Schicht noch nichts geliefert hat oder aus ist
        if (!LocationScanner.tabAusPaketen()) LocationScanner.processTabList(unformattedLines);
        // Welches Pet draussen ist, samt Überschuss - die verlässlichste Quelle
        PetState.processTabList(unformattedLines, formattedLines);
        // Aufträge und Spitzhacken-Fähigkeit stehen dort ebenfalls - aber nur in den Minen
        // (auch für die Schlüssel-Zeile im Schacht: die liest die Leichen von hier, ohne dass der Kasten an sein muss)
        if (ModConfig.INSTANCE.mining.hud.showHud || FeatureGate.mineshaftKeys()) MiningState.processTabList(unformattedLines);
        // Der Stand der Pest-Fallen steht ebenfalls dort, sobald das Widget an ist
        if (FeatureGate.pestTraps()) PestTraps.processTabList(unformattedLines);
        // Der Pest-Cooldown steht im Widget "Pests" - für den Kasten und die Warnung von Pest Timer
        if (FeatureGate.pestTimer()) PestCooldownTab.processTabList(unformattedLines);
        // Und die Besucher des Gartens - dasselbe Spiel, andere Zeilen
        if (FeatureGate.gardenVisitors()) GardenVisitors.processTabList(unformattedLines);
        // Die Namen der Besucher für die Einkaufsliste und die Belohnungswarnung, die befallenen Plots für die Karte der Plots (beides nur im Garden)
        if (FeatureGate.visitorBook()) com.shokiteufel.shokimod.handler.VisitorWindow.onTabList(visitorLines);
        if (FeatureGate.gardenPlots() && com.shokiteufel.shokimod.garden.ShoppingListText.isGarden(com.shokiteufel.shokimod.data.GameState.Server.map)) {
            com.shokiteufel.shokimod.garden.PlotsState.onTabList(unformattedLines);
        }
        // Die Plätze der Forge samt Zeit: nur wo das Widget in der Liste steht (in den Dwarven Mines), gemerkt wird es für jede Map
        if (FeatureGate.forge()) com.shokiteufel.shokimod.handler.ForgeTracker.processTabList(unformattedLines);
        // Essence ist kein Gegenstand: Ihr Zuwachs steht nur hier, und von hier geht er
        // denselben Weg wie ein Fund aus dem Inventar
        if (FeatureGate.itemChanges()) {
            ItemChanges.report(EssenceState.processTabList(unformattedLines), "essence");
        }
        // Die Contest-Zeilen nur auswerten, solange sie jemand anzeigt
        if (FeatureGate.contest()) {
            TabContest.processTabList(unformattedLines);
            ContestState.observe();
        }
    }

    /** Ein Eintrag der Liste mit seinem Team (null, wenn er in keinem ist) - einmal nachgeschlagen, zum Ordnen und zum Schreiben der Zeile */
    private record Seat(PlayerInfo info, PlayerTeam team) {
    }

    private static String toLegacyString(Component text) {
        StringBuilder sb = new StringBuilder();
        text.visit((style, part) -> {
            TextColor color = style.getColor();
            if (color != null) {
                // 26.2: ChatFormatting kennt seine Farbe nicht mehr selbst - isColor(),
                // getColor() und getChar() sind weg. Die Zuordnung Farbe -> Code liefert
                // jetzt TextColor.fromLegacyFormat(); sie steht einmal in einer Tabelle
                // (TabZeilen), statt je farbigem Stück alle ChatFormatting durchzugehen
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