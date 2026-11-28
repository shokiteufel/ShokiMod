package com.shokiteufel.shokimod.scanner;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Die Handgriffe hinter dem Lesen der Tab-Liste liefern dasselbe wie der Weg davor: die Schleife ueber alle ChatFormatting, das Muster
 * fuer die Farbcodes und das Sortieren mit Nachschlagen in jedem Vergleich.
 */
class TabZeilenTest {

    /** Der alte Weg: je Farbe alle ChatFormatting durchgehen, der erste Treffer gilt. */
    private static String farbcodeAlt(int rgb) {
        for (ChatFormatting f : ChatFormatting.values()) {
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null && legacy.getValue() == rgb) return f.toString();
        }
        return null;
    }

    @Test
    void dieTabelleKenntJedeFarbeDesSpielsWieDieSchleife() {
        int farben = 0;
        for (ChatFormatting f : ChatFormatting.values()) {
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy == null) continue;
            farben++;
            assertEquals(farbcodeAlt(legacy.getValue()), TabZeilen.farbcode(legacy.getValue()), f.name());
        }
        assertEquals(16, farben, "sechzehn Farben");
        assertEquals("§c", TabZeilen.farbcode(0xFF5555));
        assertEquals("§6", TabZeilen.farbcode(0xFFAA00));
        assertEquals("§0", TabZeilen.farbcode(0x000000));
    }

    @Test
    void eineFarbeAusserhalbDerSechzehnHatKeinenCode() {
        for (int rgb : new int[] {0x123456, 0xFF5554, 0x010101, -1, 0xFFFFFFFE}) {
            assertNull(farbcodeAlt(rgb));
            assertNull(TabZeilen.farbcode(rgb));
        }
    }

    private static final Pattern ALT = Pattern.compile("(?i)§[0-9A-FK-OR]");

    @Test
    void farbcodesGehenHerausWieMitDemMuster() {
        String[] zeilen = {
                "", "Area: Hub", "§", "§a", "a§", "§aArea: §bHub", "§lBold§r plain", "§x kein Code", "§§a", "§a§", "§A§K§O§R§F gross",
                "§g§h§i§j§p§q§s bleiben", "§§§a§", "§9§", "Pet: §6Golden Dragon§r", "§kK", "§K Kelvin", "§ a", "x§ax§bx§",
        };
        for (String zeile : zeilen) {
            assertEquals(ALT.matcher(zeile).replaceAll(""), TabZeilen.ohneFarbcodes(zeile), "\"" + zeile + "\"");
        }
        assertEquals("Area: Hub", TabZeilen.ohneFarbcodes("§aArea: §bHub"));
        assertEquals("§", TabZeilen.ohneFarbcodes("§§a"));
    }

    @Test
    void zufaelligeZeilenGehenHerausWieMitDemMuster() {
        char[] zeichen = {'§', '§', 'a', 'F', 'k', 'O', 'r', 'g', 'x', '0', '9', ' ', 'Z', 'p', 'R'};
        Random zufall = new Random(274);
        for (int n = 0; n < 5000; n++) {
            StringBuilder sb = new StringBuilder();
            int laenge = zufall.nextInt(12);
            for (int i = 0; i < laenge; i++) sb.append(zeichen[zufall.nextInt(zeichen.length)]);
            String zeile = sb.toString();
            assertEquals(ALT.matcher(zeile).replaceAll(""), TabZeilen.ohneFarbcodes(zeile), "\"" + zeile + "\"");
        }
    }

    @Test
    void eineZeileOhneCodeKommtUnveraendertZurueck() {
        String zeile = "Server: mini12A";
        assertSame(zeile, TabZeilen.ohneFarbcodes(zeile));
        String nurZeichen = "5 § 3";
        assertSame(nurZeichen, TabZeilen.ohneFarbcodes(nurZeichen));
    }

    /** Ein Eintrag der Probe: Team und Name, dazu die Stelle, an der er in der Sammlung stand. */
    private record Probe(String team, String name, int stelle) {
    }

    @Test
    void geordnetWirdNachTeamUndDannNachNameOhneGrossUndKlein() {
        List<Probe> proben = List.of(
                new Probe("!B-b", "zeta", 0), new Probe("!A-a", "Bob", 1), new Probe("", "anna", 2), new Probe("!A-a", "alice", 3),
                new Probe("!B-a", "x", 4), new Probe("", "Anna", 5), new Probe("a", "x", 6), new Probe("B", "x", 7));
        assertEquals(List.of(2, 5, 3, 1, 4, 0, 7, 6), stellen(ordnen(proben)));
    }

    @Test
    void geordnetWirdWieMitDemVergleichDerInJedemSchrittNachschlaegt() {
        String[] teams = {"", "!A-a", "!A-b", "!B-a", "a", "A", "team"};
        String[] namen = {"anna", "Anna", "ANNA", "bob", "Bob", "!x", "mmo7fa864z", "Zed", "zed"};
        Random zufall = new Random(80);
        for (int n = 0; n < 300; n++) {
            List<Probe> proben = new ArrayList<>();
            int anzahl = zufall.nextInt(90);
            for (int i = 0; i < anzahl; i++) {
                proben.add(new Probe(teams[zufall.nextInt(teams.length)], namen[zufall.nextInt(namen.length)], i));
            }
            // Der alte Weg: die Liste kopieren und mit dem Vergleich aus TabListScanner sortieren
            List<Probe> alt = new ArrayList<>(proben);
            alt.sort(Comparator.comparing((Probe p) -> p.team()).thenComparing(p -> p.name(), String.CASE_INSENSITIVE_ORDER));
            assertEquals(alt, ordnen(proben));
        }
    }

    private static List<Probe> ordnen(List<Probe> proben) {
        @SuppressWarnings("unchecked")
        TabZeilen.Platz<Probe>[] plaetze = new TabZeilen.Platz[proben.size()];
        for (int i = 0; i < plaetze.length; i++) {
            Probe p = proben.get(i);
            plaetze[i] = new TabZeilen.Platz<>(p.team(), p.name(), p);
        }
        TabZeilen.ordnen(plaetze);
        List<Probe> out = new ArrayList<>();
        for (TabZeilen.Platz<Probe> platz : plaetze) out.add(platz.eintrag());
        return out;
    }

    private static List<Integer> stellen(List<Probe> proben) {
        List<Integer> out = new ArrayList<>();
        for (Probe p : proben) out.add(p.stelle());
        return out;
    }
}
