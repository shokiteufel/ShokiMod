package com.shokiteufel.shokimod.paket;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.shokiteufel.shokimod.verkehr.Beziehung;
import com.shokiteufel.shokimod.verkehr.Einordnung;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.slf4j.Logger;

/**
 * Test bench of the packet layer, only with {@code -Dshokimod.pakete=...} or the file
 * {@code logs/shokimod-pakete/diagnose.txt} in the game folder (without one of the two switches nothing happens and nothing
 * costs anything). Values, also combinable ({@code zaehlen,reihenfolge}):
 * <ul>
 *   <li>{@code zaehlen}: every 10 s a log line with the number of packets, the largest tick and the most frequent types.
 *       Additionally reports if no packets arrive at all (interception not hooked in).</li>
 *   <li>{@code reihenfolge}: checks on chat messages that the phases fit the game's order: {@code VOR}, then
 *       Fabric's chat event, then {@code NACH}. Reports the numbers every 10 s and the first deviations.</li>
 *   <li>{@code alle} (with {@code zaehlen}): the whole type table instead of the six most frequent. {@code zaehlen} counts
 *       incoming play packets separately from everything else (outgoing, handshake, login, configuration) and on
 *       disconnect outputs the totals of the connection per direction, phase and type ({@code ein|aus/PHASE:Klasse xN}).</li>
 *   <li>{@code ablauf}: writes every packet in the order of the bus to {@code logs/shokimod-pakete/bus-ablauf.txt}
 *       (for comparison with the order of the recorder).</li>
 *   <li>{@code zustand}: sidebar and tab list as the bus reconstructs them from the packets.</li>
 * </ul>
 */
public final class PaketDiagnose {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String MODUS = modusLesen();
    private static final long FENSTER_NANOS = 10_000_000_000L;

    private static final Map<Class<?>, int[]> ZAEHLER = new HashMap<>();
    /** Outgoing packets and incoming ones outside the play phase, key {@code ein|aus/PHASE:Klasse}. */
    private static final Map<String, int[]> ZAEHLER_ANDERE = new HashMap<>();
    /** All packets of the current connection by {@code ein|aus/PHASE:Klasse}; output and cleared on disconnect. */
    private static final Map<String, int[]> GESAMT = new HashMap<>();
    private static long fensterStart = System.nanoTime();
    private static long pakete;
    /** Incoming play packets per relation (index = ordinal of Beziehung) and index 4 = without classification, in the current window. */
    private static final long[] beziehungen = new long[5];
    private static long andere;
    private static long ausgehendImFenster;
    private static long direktImFenster;
    private static long groessterTick;
    private static long aktuellerTick = -1;
    private static long imAktuellenTick;

    // Order probe: 0 = nothing open, 1 = VOR seen, 2 = VOR and chat event seen
    private static int stufe;
    private static long probeNummer;
    private static long reihenfolgeOk;
    private static long ohneChatereignis;
    private static long reihenfolgeFalsch;
    private static long chatereignisOhneVor;
    private static int beispiele;

    private PaketDiagnose() {
    }

    /**
     * The switches of the diagnostics: first {@code -Dshokimod.pakete=...}; if that is not set, the first non-empty line
     * (excluding comment lines with {@code #}) of the file {@code <Spielordner>/logs/shokimod-pakete/diagnose.txt}. The file is the
     * convenient way in a launcher where you do not want to set startup options; deleting or emptying it switches the
     * diagnostics off again. Without either: off, and the diagnostics cost nothing.
     */
    private static String modusLesen() {
        String eigenschaft = System.getProperty("shokimod.pakete", "");
        if (!eigenschaft.isBlank()) {
            return eigenschaft.toLowerCase(java.util.Locale.ROOT);
        }
        try {
            java.nio.file.Path datei = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
                    .resolve("logs").resolve("shokimod-pakete").resolve("diagnose.txt");
            if (java.nio.file.Files.isRegularFile(datei)) {
                return modusAusZeilen(java.nio.file.Files.readAllLines(datei, java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Throwable t) {
            // no game folder (for example in a test) or file not readable: diagnostics stay off
        }
        return "";
    }

    /**
     * The first line with content that is not a comment ({@code #}), lowercased; otherwise empty. A byte order mark at the
     * start of the file (which Windows editors such as Notepad and some script calls insert) is skipped: it is not whitespace
     * and would otherwise make a comment line look like a switch.
     */
    static String modusAusZeilen(java.util.List<String> zeilen) {
        for (String zeile : zeilen) {
            String z = zeile.replace("﻿", "").strip();
            if (!z.isEmpty() && !z.startsWith("#")) {
                return z.toLowerCase(java.util.Locale.ROOT);
            }
        }
        return "";
    }

    public static void init() {
        if (MODUS.isBlank()) {
            return;
        }
        PaketBus.init();
        if (MODUS.contains("zaehlen")) {
            PaketBus.abonnierenAlle(PaketPhase.NACH, "Diagnose zaehlen", PaketDiagnose::gezaehlt);
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> summeAusgeben());
        }
        if (MODUS.contains("reihenfolge")) {
            reihenfolgeAnmelden();
        }
        if (MODUS.contains("ablauf")) {
            ablaufOeffnen();
            PaketBus.abonnierenAlle(PaketPhase.NACH, "Diagnose ablauf", PaketDiagnose::ablaufPaket);
        }
        if (MODUS.contains("zustand")) {
            zustandAnmelden();
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> ausgeben());
        LOG.info("ShokiMod packets: diagnostics on ({})", MODUS);
    }

    /** Class name without package, subclasses with {@code $} (for example {@code ServerboundMovePlayerPacket$Pos}), the way the recorder writes it. */
    private static String kurzname(Class<?> klasse) {
        String name = klasse.getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    /** Key {@code ein|aus/PHASE:Klasse} (for example {@code aus/PLAY:ServerboundMovePlayerPacket$Pos}). */
    private static String schluessel(net.minecraft.network.protocol.Packet<?> paket, PaketKopf kopf) {
        return (kopf.richtung() == PaketRichtung.EINGEHEND ? "ein/" : "aus/")
                + (kopf.protokoll() == null ? "?" : kopf.protokoll().name()) + ":" + kurzname(paket.getClass());
    }

    /** On disconnect: all packets of this connection per direction, phase and type, for comparison with the recorder. */
    private static void summeAusgeben() {
        if (GESAMT.isEmpty()) {
            return;
        }
        long ein = 0;
        long aus = 0;
        List<Map.Entry<String, int[]>> alle = new ArrayList<>(GESAMT.entrySet());
        alle.sort(Map.Entry.comparingByKey());
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, int[]> e : alle) {
            if (e.getKey().startsWith("ein/")) {
                ein += e.getValue()[0];
            } else {
                aus += e.getValue()[0];
            }
            text.append(text.length() == 0 ? "" : ", ").append(e.getKey()).append(" x").append(e.getValue()[0]);
        }
        LOG.info("ShokiMod packets: totals of the connection: {} incoming, {} outgoing; {}", ein, aus, text);
        GESAMT.clear();
    }

    /** Mode {@code ablauf}: every packet in the order of the bus into the file {@code logs/shokimod-pakete/bus-ablauf.txt}. */
    private static java.io.BufferedWriter ablauf;

    private static void ablaufOeffnen() {
        try {
            java.nio.file.Path ordner = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("logs").resolve("shokimod-pakete");
            java.nio.file.Files.createDirectories(ordner);
            ablauf = java.nio.file.Files.newBufferedWriter(ordner.resolve("bus-ablauf.txt"), java.nio.charset.StandardCharsets.UTF_8);
            ClientTickEvents.END_CLIENT_TICK.register(client -> ablaufLeeren());
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
                ablaufSchreiben("---ENDE---");
                ablaufLeeren();
            });
        } catch (java.io.IOException e) {
            LOG.warn("ShokiMod packets: flow file not opened", e);
        }
    }

    private static void ablaufPaket(net.minecraft.network.protocol.Packet<?> paket, PaketKopf kopf) {
        Einordnung e = kopf.einordnung();
        ablaufSchreiben(schluessel(paket, kopf) + " " + kopf.laufendeNummer()
                + " " + (e == null ? "-" : e.beziehung().kurz() + "/" + e.basis().kurz()));
    }

    private static void ablaufSchreiben(String zeile) {
        try {
            if (ablauf != null) {
                ablauf.write(zeile);
                ablauf.newLine();
            }
        } catch (java.io.IOException e) {
            ablauf = null;
        }
    }

    private static void ablaufLeeren() {
        try {
            if (ablauf != null) {
                ablauf.flush();
            }
        } catch (java.io.IOException e) {
            ablauf = null;
        }
    }

    private static void gezaehlt(net.minecraft.network.protocol.Packet<?> paket, PaketKopf kopf) {
        GESAMT.computeIfAbsent(schluessel(paket, kopf), k -> new int[1])[0]++;
        if (kopf.direkt()) {
            direktImFenster++;
        }
        if (kopf.richtung() == PaketRichtung.EINGEHEND && kopf.protokoll() == ConnectionProtocol.PLAY) {
            ZAEHLER.computeIfAbsent(paket.getClass(), k -> new int[1])[0]++;
            pakete++;
            beziehungen[kopf.einordnung() == null ? 4 : kopf.einordnung().beziehung().ordinal()]++;
            if (kopf.tick() != aktuellerTick) {
                aktuellerTick = kopf.tick();
                imAktuellenTick = 0;
            }
            groessterTick = Math.max(groessterTick, ++imAktuellenTick);
        } else {
            // everything else: outgoing packets and incoming ones of the handshake, login, configuration and status phases
            String schluessel = (kopf.richtung() == PaketRichtung.EINGEHEND ? "ein/" : "aus/")
                    + (kopf.protokoll() == null ? "?" : kopf.protokoll().name()) + ":" + kurzname(paket.getClass());
            ZAEHLER_ANDERE.computeIfAbsent(schluessel, k -> new int[1])[0]++;
            andere++;
            if (kopf.richtung() == PaketRichtung.AUSGEHEND) {
                ausgehendImFenster++;
            }
        }
    }

    private static void reihenfolgeAnmelden() {
        PaketBus.abonnieren(ClientboundSystemChatPacket.class, PaketPhase.VOR, "Diagnose Reihenfolge", (paket, kopf) -> {
            if (stufe != 0) {
                reihenfolgeFalsch++;
                beispiel("Chat packet " + kopf.laufendeNummer() + ": VOR although the previous one was still open (stage " + stufe + ")");
            }
            stufe = 1;
            probeNummer = kopf.laufendeNummer();
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((nachricht, overlay) -> {
            if (stufe == 1) {
                stufe = 2;
            } else if (stufe == 0) {
                chatereignisOhneVor++;
            }
            return true;
        });
        PaketBus.abonnieren(ClientboundSystemChatPacket.class, PaketPhase.NACH, "Diagnose Reihenfolge", (paket, kopf) -> {
            if (stufe == 2 && kopf.laufendeNummer() == probeNummer) {
                reihenfolgeOk++;
            } else if (stufe == 1 && kopf.laufendeNummer() == probeNummer) {
                ohneChatereignis++;   // Fabric's event did not come (for example because another subscriber hides the line)
            } else {
                reihenfolgeFalsch++;
                beispiel("Chat packet " + kopf.laufendeNummer() + ": NACH in stage " + stufe + ", expected number " + probeNummer);
            }
            stufe = 0;
        });
    }

    // State: the sidebar and tab list reconstructed from packets
    private static long seitenleisteAenderungen;
    private static long tabAenderungen;
    private static int zustandBeispiele;

    private static void zustandAnmelden() {
        com.shokiteufel.shokimod.paket.zustand.PaketZustaende.init();
        com.shokiteufel.shokimod.paket.zustand.PaketZustaende.seitenleiste().hoeren(a -> {
            seitenleisteAenderungen++;
            if (zustandBeispiele++ < 30) {
                StringBuilder zeilen = new StringBuilder();
                for (int i = 0; i < Math.min(3, a.geaenderteZeilen().size()); i++) {
                    int index = a.geaenderteZeilen().get(i);
                    zeilen.append(i == 0 ? "" : " | ").append(index).append(": '")
                            .append(index < a.neu().size() ? a.neu().get(index) : "(weg)").append("'");
                }
                LOG.info("ShokiMod packets: sidebar '{}' {} lines, changed: {}", a.titelNeu(), a.neu().size(), zeilen);
            }
        });
        com.shokiteufel.shokimod.paket.zustand.PaketZustaende.tabListe().hoeren((id, name, alt, neu) -> {
            tabAenderungen++;
            if (neu != null && zustandBeispiele++ < 30) {
                LOG.info("ShokiMod packets: tab display name '{}'", neu);
            }
        });
        com.shokiteufel.shokimod.paket.zustand.PaketZustaende.weltHoeren((art, zwischenwelt, neueWelt, kopf) ->
                LOG.info("ShokiMod packets: world change {} (intermediate world {}, new world {}), packet {}", art, zwischenwelt, neueWelt, kopf.laufendeNummer()));
    }

    private static void beispiel(String text) {
        if (beispiele++ < 5) {
            LOG.warn("ShokiMod packets: order differs: {}", text);
        }
    }

    private static void ausgeben() {
        long jetzt = System.nanoTime();
        if (jetzt - fensterStart < FENSTER_NANOS) {
            return;
        }
        double sekunden = (jetzt - fensterStart) / 1e9;
        if (MODUS.contains("zaehlen")) {
            if (pakete == 0 && net.minecraft.client.Minecraft.getInstance().level != null) {
                LOG.warn("ShokiMod packets: no packet arrived in {} s although a world is loaded: the interception is probably not hooked in",
                        String.format("%.1f", sekunden));
            }
            List<Map.Entry<Class<?>, int[]>> sortiert = new ArrayList<>(ZAEHLER.entrySet());
            sortiert.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
            StringBuilder top = new StringBuilder();
            // With the switch "alle" (for example zählen,alle) the whole type table instead of the six most frequent
            int grenze = MODUS.contains("alle") ? sortiert.size() : 6;
            for (int i = 0; i < Math.min(grenze, sortiert.size()); i++) {
                top.append(i == 0 ? "" : ", ").append(kurzname(sortiert.get(i).getKey())).append(" x").append(sortiert.get(i).getValue()[0]);
            }
            LOG.info("ShokiMod packets: {} packets in {} s, largest tick {}, sequence number {}, tick {}, errors {}; most frequent: {}",
                    pakete, String.format("%.1f", sekunden), groessterTick, PaketBus.laufendeNummer(), PaketBus.tick(),
                    PaketBus.fehlerGesamt(), top);
            LOG.info("ShokiMod packets: classification of the incoming play packets: own {}, foreign {}, mixed {}, world {}, without classification {}",
                    beziehungen[Beziehung.EIGEN.ordinal()], beziehungen[Beziehung.FREMD.ordinal()],
                    beziehungen[Beziehung.GEMISCHT.ordinal()], beziehungen[Beziehung.WELT.ordinal()], beziehungen[4]);
            java.util.Arrays.fill(beziehungen, 0);
            // Everything outside the incoming play phase: outgoing as well as handshake, login, configuration, status
            List<Map.Entry<String, int[]>> weitere = new ArrayList<>(ZAEHLER_ANDERE.entrySet());
            weitere.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
            StringBuilder weitereText = new StringBuilder();
            int grenzeWeitere = MODUS.contains("alle") ? weitere.size() : 6; // own limit: that of the play packets is wrong here
            for (int i = 0; i < Math.min(grenzeWeitere, weitere.size()); i++) {
                weitereText.append(i == 0 ? "" : ", ").append(weitere.get(i).getKey()).append(" x").append(weitere.get(i).getValue()[0]);
            }
            LOG.info("ShokiMod packets: another {} packets in {} s (outgoing {}), delivered directly {} (all phases); most frequent: {}",
                    andere, String.format("%.1f", sekunden), ausgehendImFenster, direktImFenster, weitereText);
            if (pakete > 0 && ausgehendImFenster == 0 && net.minecraft.client.Minecraft.getInstance().level != null) {
                LOG.warn("ShokiMod packets: in {} s a packet arrived but none went out: the hook for outgoing packets (Connection.sendPacket) is probably not hooked in",
                        String.format("%.1f", sekunden));
            }
            ZAEHLER.clear();
            ZAEHLER_ANDERE.clear();
            pakete = 0;
            andere = 0;
            ausgehendImFenster = 0;
            direktImFenster = 0;
            groessterTick = 0;
        }
        if (MODUS.contains("reihenfolge")) {
            LOG.info("ShokiMod packets: chat order: correct (VOR, chat event, NACH) {}, without chat event {}, wrong {}, chat event without VOR {}",
                    reihenfolgeOk, ohneChatereignis, reihenfolgeFalsch, chatereignisOhneVor);
        }
        if (MODUS.contains("zustand")) {
            var seite = com.shokiteufel.shokimod.paket.zustand.PaketZustaende.seitenleiste();
            var tab = com.shokiteufel.shokimod.paket.zustand.PaketZustaende.tabListe();
            LOG.info("ShokiMod packets: state: sidebar '{}' {} lines ({} changes), tab list {} entries, {} lines ({} display name changes), {} teams",
                    seite.titel(), seite.zeilen().size(), seitenleisteAenderungen, tab.anzahl(), tab.zeilen().size(), tabAenderungen,
                    com.shokiteufel.shokimod.paket.zustand.PaketZustaende.teams().anzahl());
            // The whole state, for comparison with what a server has sent (lines separated by " | ")
            if (!seite.zeilen().isEmpty()) {
                LOG.info("ShokiMod packets: state sidebar: {}", String.join(" | ", seite.zeilen()));
            }
            if (tab.anzahl() > 0) {
                LOG.info("ShokiMod packets: state tab: {}", String.join(" | ", tab.zeilen()));
            }
        }
        fensterStart = jetzt;
    }
}
