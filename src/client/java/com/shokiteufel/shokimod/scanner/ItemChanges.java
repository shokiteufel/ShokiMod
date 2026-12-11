package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.paket.kern.FundRegel;
import com.shokiteufel.shokimod.paket.kern.Kern;
import com.shokiteufel.shokimod.paket.kern.KernProtokoll;
import com.shokiteufel.shokimod.paket.kern.PetItems;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SafariSpecials;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * Was ins Inventar kommt, für den Profit-Tracker: gespeist vom Paket-Kern, nicht vom Abtasten des Inventars.
 *
 * <p>Der {@link Kern} baut den Inventarstand aus den Paketen des Servers und ordnet jeden Zugang einer Ursache zu. {@link FundRegel} sagt,
 * welche Zugänge Funde sind; sie gehen sofort an die Hörer ({@link #listen}). Es gibt hier keine Wartezeiten, keinen Vergleich je Tick
 * und keine Zeitfenster-Verrechnung.
 *
 * <p>Drei Quellen stehen nur im Chat, weil der Server dazu kein Platz-Update schickt (gemessen): was direkt in einen Sack fällt
 * ({@code [Sacks]}-Meldung mit der Aufstellung am Mauszeiger), die Beute einer Leiche (Zeile für Zeile) und gefangene Shards.
 * Die Sack-Meldung rechnet sich gegen das Inventar auf: Was kurz zuvor aus dem Inventar ging, ist dort nicht neu
 * ({@link Kern#abgangAbziehen}, das Fenster nennt die Meldung selbst), und was die Leichen-Beute schon gebucht hat, zählt nicht doppelt.
 */
public final class ItemChanges {
    /** Das Menü-Item von SkyBlock: Bedienelement, nie Beute. */
    private static final String MENU_ID = "SKYBLOCK_MENU";
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern CORPSE_START = Pattern.compile("^[A-Z]{3,12} CORPSE LOOT!?$");
    private static final long CORPSE_NANOS = 5_000_000_000L;
    private static final int CORPSE_MAX_LINES = 40;
    /** Die Beute einer Leiche steht in der Sack-Meldung bis zu dreißig Sekunden später noch einmal. */
    private static final long VORGEBUCHT_NANOS = 60_000_000_000L;
    private static final String SHARD_PREFIX = "SHARD_";
    /** Zeilen aus fremden Kanälen erzählen von fremden Funden. */
    private static final String[] FOREIGN_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};
    private static final String CORPSE_LOOT = "corpse loot";
    private static final String DROP_ZEILE = "drop line";
    /** "You have successfully transferred your items from this stash to your sacks!": der Stash schüttet seinen Inhalt in die Säcke. */
    private static final Pattern STASH_ZU_SAECKEN = Pattern.compile("^You have successfully transferred your items from .+ stash to your sacks!?$");
    /** Alle Köder enden auf _BAIT (BLESSED, WHALE, CARROT, GLOWY_CHUM ...); Bait Ring und die Ködersäcke gehören nicht dazu. */
    private static final String KOEDER_ENDUNG = "_BAIT";
    /**
     * Ein Leichen-Schlüssel (aus der Forge, gekauft, aus dem Sack geholt) ist kein Fund; er zählt nur, wenn die Leiche ihn selbst in ihrer
     * Beute hat. Der Skeleton Key gehört seit 2.3.8 dazu: Er stand vorher nicht im Filter, und ein Zugang im Schacht hob dann den Abzug
     * an der Vanguard-Leiche in der Bilanz des Schachts wieder auf (User 16.11.: Skeleton schien nicht abgezogen, Umber und Tungsten schon).
     */
    private static final java.util.Set<String> GESCHMIEDETE_SCHLUESSEL = java.util.Set.of("UMBER_KEY", "TUNGSTEN_KEY", "SKELETON_KEY");

    /**
     * Gebiete, in denen ein Zugang ins Inventar nie ein Fund ist. In der Dark Auction wird ersteigert: Das Stück ("You claimed ...!") liegt danach im
     * Inventar und stand mit seinem Preis von hundert Millionen und mehr als Fund im Tracker (User 18.11.). Dort fällt nichts - kein Mob, kein Abbau,
     * kein Angeln -, was ein Fund sein könnte. Der Name ist der der Area-Zeile der Tab-Liste (im Log: "Gebiet 'Dark Auction'").
     */
    private static final java.util.Set<String> KEIN_FUND_GEBIET = java.util.Set.of("Dark Auction");

    /** Ist das ein Gebiet, in dem nichts als Fund zählt? */
    static boolean keinFundGebiet(String area) {
        return area != null && KEIN_FUND_GEBIET.contains(area.trim());
    }

    /** Zählt dieser Zugang nicht, weil ein Leichen-Schlüssel nur aus der Beute einer Leiche ein Fund ist? */
    static boolean schluesselKeinFund(String id, String source) {
        return id != null && !CORPSE_LOOT.equals(source) && GESCHMIEDETE_SCHLUESSEL.contains(id);
    }

    private static final List<Consumer<Map<String, Integer>>> listeners = new ArrayList<>(2);
    /**
     * Drop-Zeilen und Funde zusammenführen. Startwerte: die größten gemessenen Server-Abstände (Tod bis Platz-Update und Klick bis
     * Platz-Update); der Abstand der Chatzeile selbst ist noch ungemessen, das Protokoll liefert ihn.
     */
    private static final FundBuch BUCH = new FundBuch(Kern.DROP_FENSTER_STANDARD, Kern.KLICK_FENSTER_STANDARD);
    private static final Map<String, Integer> colours = new HashMap<>();
    private static String lastSource = "inventory";

    private static boolean corpseAktiv;
    private static long corpseStart;
    private static int corpseZeilen;

    /** Was ein anderer Weg schon gebucht hat (Leichen-Zeile, Craft, Nachtrag): Sack-Meldung und Zugang ins Inventar zählen es nicht noch einmal */
    private static final List<Vormerkung> vorgebucht = new ArrayList<>();
    /** Funde des Kerns, die noch keine Leichen-Zeile gedeckt hat (Inventar vor Chat, siehe {@link Vormerkung#gedeckt}) */
    private static final List<Vormerkung> inventarFunde = new ArrayList<>();
    /**
     * So weit dürfen Chatzeile der Leichen-Beute und Platz-Update ihrer Ware auseinanderliegen, damit sie für dieselbe Beute gelten. Kurz,
     * damit eine fremde Ware gleicher Sorte (abgebaut, gekauft) nicht auf eine Vormerkung trifft.
     */
    private static final long LEICHE_INVENTAR_NANOS = 10_000_000_000L;
    private static Kern kern;
    /** Die letzte Craft-Zeile: Die Sack-Meldung kurz danach (Ergebnis plus Zutaten) gehört zum Craften */
    private static final long CRAFT_NANOS = 20_000_000_000L;
    private static boolean craftGesehen;
    private static long craftNanos;

    /** Eine Chatzeile, die eine Ware mit Menge nennt ("You received 22x ... for killing ..."), und wann sie kam (siehe {@link SackErgaenzung}) */
    private record Zeitanspruch(ZeilenFunde.Anspruch anspruch, long nanos) {
    }

    /** Was andere Wege kurz zuvor gebucht haben (Inventar, Drop-Zeile, Leichen-Beute ...): ohne die Sack-Meldungen selbst */
    private record JungerFund(String id, int menge, long nanos) {
    }

    /**
     * Die Stücke, die die Verzauberung Compact kürzlich gemeldet hat ("COMPACT! You found an Enchanted Coal!", eine Zeile ein Stück, siehe
     * {@link Verdichtung}): ein echter Fund. Im Plus einer Sack-Meldung heben sie sich von dem ab, was der Personal Compactor verdichtet hat
     */
    private static final List<Verdichtung.Eintrag> compactLinien = new ArrayList<>();

    /** Was der Sack kürzlich als herausgenommen gemeldet hat, und der Abgleich einer Rückgabe dagegen (siehe {@link SackRueckgabe}) */
    private static final SackRueckgabe RUECKGABE = new SackRueckgabe();
    private static final List<Zeitanspruch> ansprueche = new ArrayList<>();
    private static final List<JungerFund> jungeFunde = new ArrayList<>();
    /** Die aus dem Chat nachgetragenen Drop-Zeilen, die noch auf das Urteil einer Sack-Meldung warten (siehe {@link DropWiderruf}) */
    private static final List<DropWiderruf.Offen> offeneZeilen = new ArrayList<>();
    /** Jeder Zugang, den der Kern sah (jede Ursache): Ein Drop, der im Inventar ankam, steht hier, auch wenn er kein Fund war */
    private static final List<JungerFund> zugangGesehen = new ArrayList<>();
    /** Kam in dieser Welt schon eine Sack-Meldung? Nur dann ist ein Sack-Ziel auszuschließen, das keine nannte */
    private static boolean sackMeldungGesehen;
    /** So lange bleibt eine Zeile für eine spätere Sack-Meldung vorgemerkt; die Meldung kommt bis zu dreißig Sekunden danach */
    private static final long ANSPRUCH_NANOS = 120_000_000_000L;
    /** Das Fenster einer Sack-Meldung ("Last 30s") ist auf ein paar Sekunden genau */
    private static final long FENSTER_SPIELRAUM_NANOS = 3_000_000_000L;
    /**
     * Mehr Spielraum, wenn die Meldung gegen Zugänge ins Inventar rechnet: Die Spanne einer "Last 30s"-Meldung beginnt bei der ersten Änderung
     * und endet erst mit dem Senden, und das lag im Log vom 12.11. gut 31 s auseinander (vier Entnahmen aus dem Sack, die erste fiel heraus).
     * Zu weit gefasst schadet das kaum: Was eine frühere Meldung schon verrechnet hat, steht nicht mehr im Konto.
     */
    private static final long ZUGANG_SPIELRAUM_NANOS = 8_000_000_000L;
    /** Der abgeschnittene Rest einer Sack-Meldung, den keine Zeile belegt: kein Gegenstand, nur eine ehrliche Zahl im Kasten */
    public static final String UNGEKLAERT = "SHOKI_UNRESOLVED_SACK";
    private static final String SACK_REST = "sack remainder";

    private ItemChanges() {
    }

    /** Wer mitzählen will, meldet sich hier an. Die Karte enthält nur Zugänge. */
    public static void listen(Consumer<Map<String, Integer>> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /** Der Anschluss übergibt seinen Kern (für die Aufrechnung der Sack-Meldungen). */
    public static void verbinden(Kern k) {
        kern = k;
    }

    /**
     * Die Kennung, unter der ein Stapel gezählt wird, oder {@code null} (leer, Bedienelement, Gegenstand eines Geistes).
     * Alle Wege nehmen dieselbe Regel, damit sie dieselbe Ware meinen.
     */
    public static String countedId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String id = SkyBlockItems.idOf(stack);
        if (id == null || MENU_ID.equals(id) || GhostPhase.isGhostItem(id)) {
            return null;
        }
        return id;
    }

    /** Merkt sich den Farbton des Namens einer Ware (Seltenheit), einmal je Kennung. */
    public static void beobachte(String id, ItemStack stack) {
        if (id != null && !colours.containsKey(id)) {
            int colour = SkyBlockItems.nameColour(stack);
            if (colour != 0) {
                colours.put(id, colour);
            }
        }
    }

    /** Die beobachtete Namensfarbe einer Ware, oder 0. */
    public static int colourOf(String itemId) {
        Integer colour = colours.get(itemId);
        return colour == null ? 0 : colour;
    }

    /** Woher der letzte Fund kam; steht im Log neben dem ersten Fund einer Ware. */
    public static String lastSource() {
        return lastSource;
    }

    /** Ein Fund, der nicht über das Inventar kommt (zum Beispiel Essence aus der Tab-Liste oder der Aktionsleiste). */
    public static void report(Map<String, Integer> gains, String source) {
        if (gains == null || gains.isEmpty() || !aktiv()) {
            return;
        }
        dispatch(new LinkedHashMap<>(gains), source, -1L);
    }

    /**
     * Beim Verlassen von SkyBlock: der Stand des Kerns geht mit der Welt, die Zählung bleibt. Eine Drop-Zeile, auf deren Platz-Update
     * noch gewartet wurde, kann in der neuen Welt keins mehr bekommen: sie wird nachgetragen.
     */
    public static void reset() {
        for (FundBuch.Rettung r : BUCH.alleSchliessen(0L)) {
            rette(r, 0L, false);
        }
        verwerfen();
    }

    /**
     * Wirft alles Zwischengemerkte weg, ohne etwas zu buchen: Der Kern wird abgeschaltet (niemand braucht die Funde mehr) oder neu gestartet.
     * Eine Drop-Zeile, die auf ihr Platz-Update wartete, würde sonst beim nächsten Start nachgetragen, lange nachdem sie fiel.
     */
    public static void verwerfen() {
        BUCH.leeren();
        corpseAktiv = false;
        corpseZeilen = 0;
        vorgebucht.clear();
        inventarFunde.clear();
        craftGesehen = false;
        compactLinien.clear();
        ansprueche.clear();
        jungeFunde.clear();
        offeneZeilen.clear();
        zugangGesehen.clear();
        sackMeldungGesehen = false;
        koederGutschrift.clear();
        RUECKGABE.leeren();
    }

    /**
     * Schließt Drop-Zeilen, auf deren Platz-Update lange genug vergeblich gewartet wurde, und trägt sie aus dem Chat nach. Der Anschluss
     * ruft das mit jedem Ereignis des Kerns, also im Takt der Pakete, nicht der Uhr.
     */
    public static void takt(long nr, long nanos) {
        if (!offeneZeilen.isEmpty()) {
            veraltetPruefen(nr, nanos);
        }
        if (BUCH.wartend() == 0) {
            return;
        }
        for (FundBuch.Rettung r : BUCH.takt(nr, nanos)) {
            rette(r, nanos, true);
        }
    }

    /** Hat eine nachgetragene Zeile ihre Frist überschritten, ohne dass eine Sack-Meldung urteilte? Dann gilt der Zugang des Kerns, sonst ist sie weg */
    private static void veraltetPruefen(long nr, long nanos) {
        DropWiderruf.Urteil urteil = DropWiderruf.veraltet(offeneZeilen, nanos, sackMeldungGesehen,
                o -> DropWiderruf.nieImSack(o.ids()), ItemChanges::zugangSeit);
        if (urteil.bestaetigt().isEmpty() && urteil.widerrufen().isEmpty()) {
            return;
        }
        offeneZeilen.removeAll(urteil.bestaetigt());
        offeneZeilen.removeAll(urteil.widerrufen());
        for (DropWiderruf.Offen w : urteil.widerrufen()) {
            widerrufen(w, nr);
        }
    }

    private static boolean aktiv() {
        return FeatureGate.itemChanges() && GameState.Server.isSkyblock();
    }

    private static boolean debug() {
        return ModConfig.INSTANCE.logs.profitDiagnostics;
    }

    // ------------------------------------------------------------------ Inventar (Paket-Kern)

    /** Ein Zugang des Kerns. Ob er ein Fund ist, sagt {@link FundRegel}. */
    public static void zugang(Kern.Zugang z) {
        if (!aktiv()) {
            return;
        }
        // Gemerkt wird jeder Zugang, nicht nur die Funde: Er belegt, dass eine Ware beim Spieler ankam (siehe DropWiderruf)
        long jetzt = System.nanoTime();
        zugangGesehen.removeIf(g -> jetzt - g.nanos > ANSPRUCH_NANOS);
        zugangGesehen.add(new JungerFund(z.id(), z.menge(), jetzt));
        String gebiet = GameState.Server.map;
        if (FundRegel.eigeneWare(z, gebiet) && FundRegel.istFund(z)) {
            // Auf der eigenen Insel zählt nur ein Mob-Drop: ein abgebauter Beacon V stand mit 74 Mio. als RARE DROP im Tracker und in der Gilde
            ShokiMod.LOGGER.info("[Profit] {} x{} picked up on the {} ({}) - your own item, not counted", z.id(), z.menge(), gebiet,
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT));
        } else if (FundRegel.istFund(z, gebiet)) {
            // Beute einer Leiche, die der Chat schon gebucht hat und die direkt ins Inventar fiel (Chat vor Platz-Update): nur einmal zählen
            int menge = Vormerkung.vomInventarAbziehen(vorgebucht, z.id(), z.menge(), jetzt, LEICHE_INVENTAR_NANOS);
            if (menge < z.menge()) {
                ShokiMod.LOGGER.info("[Profit] {} x{} came into the inventory, but the corpse loot line counted {} of it already - counted once",
                        z.id(), z.menge(), z.menge() - menge);
            }
            if (menge > 0) {
                // Für die andere Reihenfolge: eine Leichen-Zeile, die erst jetzt kommt, findet diesen Fund und bucht ihn nicht noch einmal
                inventarFunde.removeIf(f -> jetzt - f.nanos > LEICHE_INVENTAR_NANOS);
                inventarFunde.add(new Vormerkung(z.id(), menge, jetzt, null));
                Map<String, Integer> fund = new LinkedHashMap<>();
                fund.put(z.id(), menge);
                dispatch(fund, FundRegel.quelle(z.ursache()), z.nr());
            }
        } else if (PetItems.ist(z.id())) {
            // Ein Pet Item ohne Beute: das alte aus einem Tausch (Rechtsklick mit dem neuen auf das Pet); Hypixel schreibt dazu nichts in den Chat
            ShokiMod.LOGGER.info("[Profit] pet item {} x{} not counted ({}: {})", z.id(), z.menge(),
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT), z.beleg());
        } else if (z.container() != 0 && (z.ursache() == Kern.Ursache.UNBEKANNT || z.ursache() == Kern.Ursache.MEHRDEUTIG)) {
            ShokiMod.LOGGER.info("[Profit] {} x{} came into the open window ({}: {}) - not counted", z.id(), z.menge(),
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT), z.beleg());
        }
    }

    // ------------------------------------------------------------------ Chat (nur, was kein Paket sonst trägt)

    /** Eine Chatzeile aus dem Paketstrom. {@code nanos} ist die Uhr des Abgriffs, {@code nr} die Paketnummer. */
    public static void chat(Component message, String plain, long nanos, long nr) {
        if (message == null || plain == null || !aktiv()) {
            return;
        }
        String clean = plain.trim();
        // Ein geleerter Stash schüttet seinen ganzen Inhalt in die Säcke: die Sack-Meldung dazu ist kein Fund
        if (STASH_ZU_SAECKEN.matcher(clean).matches()) {
            BUCH.stashZeile(nanos);
            KernProtokoll.beleg("stash", nr, clean);
            return;
        }
        // "COMPACT! You found an Enchanted Coal!" ist die Verzauberung Compact der Spitzhacke: ein echter Fund, ein Stück je Zeile (nicht der
        // Personal Compactor, der in den Säcken verdichtet und im Chat nichts sagt). Die Zeile geht weiter wie jede "You found"-Zeile; hier wird
        // sie nur mitgezählt, damit die Sack-Meldung kurz danach ihre Stücke von dem trennen kann, was der Compactor verdichtet hat
        String compactFund = Verdichtung.lesen(clean);
        if (compactFund != null) {
            merkeCompactFund(compactFund, nanos);
        }
        // Selbst Gecraftetes ist nie Beute: Das Ergebnis kommt meist in den Sack, und die Sack-Meldung kurz danach nennt es als Zugang.
        // Hier wird es vorgemerkt, die Sack-Meldung zieht es ab (wie bei der Beute einer Leiche)
        CraftZeile.Gecraftet gecraftet = CraftZeile.lesen(clean);
        if (gecraftet != null) {
            gecraftet(gecraftet, nanos, nr);
            return;
        }
        // Ein abgeholter Basar-Kaufauftrag ist gekaufte Ware, nie Beute: Sie fällt bei Sack-Aufnahme direkt in den Sack, und die Sack-Meldung
        // danach nannte sie als Zugang (Cobnick 09.12.: 29.760 Ink Sac im Tracker und als RARE DROP in der Gilde)
        BazaarZeile.Geholt geholt = BazaarZeile.lesen(clean);
        if (geholt != null) {
            bazaarGeholt(geholt, nanos, nr);
            return;
        }
        // Ein gemeldeter Drop ist sicher gefallen; das Inventar belegt ihn, oder die Zeile wird nachgetragen
        dropZeile(clean, nanos, nr);
        if (corpseLoot(clean, nanos, nr)) {
            return;
        }
        if (SackZeilen.istSackMeldung(clean)) {
            sacks(message, clean, nanos, nr);
            return;
        }
        merkeAnspruch(clean, nanos);
        shards(message, clean, nr);
    }

    /**
     * "RARE DROP! ..." und die anderen Drop-Zeilen: der Server meldet einen Fund, auch wenn kein Platz-Update dazu kommt (Loadout-Wechsel
     * in derselben Sekunde, volles Inventar im Umbau). Hier wird die Zeile nur vorgemerkt; ob sie ein Fund wird, entscheidet {@link FundBuch}.
     */
    private static void dropZeile(String clean, long nanos, long nr) {
        if (com.shokiteufel.shokimod.handler.RareLootHandler.isChatLine(clean)) {
            return;
        }
        Drop drop = RareLootParser.parse(clean);
        // Pet-Zeilen immer festhalten: ihre genaue Form ist die Unbekannte, und ohne die Zeile im Log lässt sich nicht sagen, warum ein Pet fehlte
        if (clean.toUpperCase(java.util.Locale.ROOT).contains("PET DROP")) {
            ShokiMod.LOGGER.info("[Profit] pet drop line: \"{}\" -> {}", clean, drop == null ? "not understood" : drop.itemIdCandidates());
        }
        if (drop == null || drop.amount() <= 0) {
            return;
        }
        List<String> ids = com.shokiteufel.shokimod.handler.RareLootHandler.candidatesFor(drop);
        if (ids.isEmpty()) {
            return;
        }
        // Essence ist eine Währung (ein einzelner Fund ist keiner), Shards haben ihre eigene Quelle
        for (String id : ids) {
            if (id.startsWith("ESSENCE_") || id.startsWith(SHARD_PREFIX)) {
                return;
            }
        }
        // Die Preise werden gleich gebraucht, um die richtige Kennung zu wählen
        ItemValue.prefetch();
        int belegt = BUCH.dropZeile(ids, drop.amount(), nr, nanos);
        KernProtokoll.beleg(belegt >= drop.amount() ? "drop-zeile belegt (Fund war zuerst)" : "drop-zeile wartet", nr,
                ids.get(0) + " x" + drop.amount());
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] chat says {} x{} dropped - {}", ids.get(0), drop.amount(),
                    belegt >= drop.amount() ? "the inventory already counted it" : "waiting for the inventory");
        }
    }

    /** Eine Drop-Zeile, die das Inventar nicht belegt hat: aus dem Chat zählen. */
    private static void rette(FundBuch.Rettung r, long nanos, boolean vormerken) {
        String echt = waehle(r.ids());
        KernProtokoll.beleg("drop-zeile nachgetragen", r.zeilenNr(), echt + " x" + r.menge());
        ShokiMod.LOGGER.info("[Profit] the inventory never confirmed {} x{} - taking it from the chat line", echt, r.menge());
        if (vormerken) {
            // Kommt die Ware doch noch in einen Sack, steht sie dort in der Sack-Meldung und zählt nicht noch einmal
            for (String id : r.ids()) {
                vorgebucht.add(new Vormerkung(id, r.menge(), nanos, null));
            }
            // Die erste Sack-Meldung, die dieses Fenster deckt, urteilt, ob die Ware ihr Ziel erreicht hat (Personal Deletor)
            offeneZeilen.add(new DropWiderruf.Offen(echt, new ArrayList<>(r.ids()), r.menge(), nanos));
        }
        Map<String, Integer> nachtrag = new LinkedHashMap<>();
        nachtrag.put(echt, r.menge());
        dispatch(nachtrag, DROP_ZEILE, r.zeilenNr());
    }

    /**
     * Die Beute einer Leiche: "UMBER CORPSE LOOT!", darunter "REWARDS" und je Ware eine Zeile, zum Schluss der Strich. Das meiste fällt in
     * die Säcke, deren Meldung erst bis zu dreißig Sekunden später kommt (oder nie, wenn man den Schacht vorher verlässt). Deshalb zählt
     * jede Zeile sofort, und die Menge ist vorgebucht, damit die Sack-Meldung sie nicht noch einmal zählt.
     *
     * @return ob die Zeile zur Beute der Leiche gehörte
     */
    private static boolean corpseLoot(String clean, long nanos, long nr) {
        if (CORPSE_START.matcher(clean).matches()) {
            corpseAktiv = true;
            corpseStart = nanos;
            corpseZeilen = 0;
            return true;
        }
        if (!corpseAktiv) {
            return false;
        }
        if (nanos - corpseStart > CORPSE_NANOS || RareLootParser.isBundleEnd(clean) || ++corpseZeilen > CORPSE_MAX_LINES) {
            corpseAktiv = false;
            return false;
        }
        for (String prefix : FOREIGN_PREFIXES) {
            if (clean.startsWith(prefix)) {
                return false;
            }
        }
        Drop drop = RareLootParser.parseBundleLine(clean);
        if (drop == null) {
            return true; // Überschrift oder Leerzeile: die Beute läuft weiter
        }
        bucheLeiche(drop, nanos, nr);
        return true;
    }

    private static void bucheLeiche(Drop drop, long nanos, long nr) {
        int menge = drop.amount();
        String name = drop.displayName();
        // Powder ist eine Währung: kein Preis, kein Sack, nie im Kasten
        if (menge <= 0 || name == null || name.isBlank() || name.endsWith(" Powder")) {
            return;
        }
        List<String> ids = com.shokiteufel.shokimod.handler.RareLootHandler.candidatesFor(drop);
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] corpse loot: no id for \"{}\" x{} - not counted", name, menge);
            return;
        }
        ItemValue.prefetch();
        String echt = waehle(ids);
        if (ItemNames.displayName(echt) == null && ItemValue.BAZAAR.get(echt) == null) {
            ShokiMod.LOGGER.info("[Profit] corpse loot: \"{}\" x{} is no known item ({}) - not counted", name, menge, echt);
            return;
        }
        // Kam die Ware schon als Zugang ins Inventar an (Platz-Update vor der Chatzeile), hat der Kern sie gezählt: nur den Rest buchen
        int gedeckt = Vormerkung.gedeckt(inventarFunde, ids, menge, nanos, LEICHE_INVENTAR_NANOS);
        int zuBuchen = menge - gedeckt;
        if (gedeckt > 0) {
            ShokiMod.LOGGER.info("[Profit] corpse loot {} x{}: {} of it already came in through the inventory - counted once", echt, menge, gedeckt);
        }
        if (zuBuchen <= 0) {
            return;
        }
        // Eine Zeile, eine Menge: alle Kennungen teilen sich die Vormerkung, die Sack-Meldung und der Zugang ins Inventar abziehen
        Object linie = new Object();
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, zuBuchen, nanos, linie));
        }
        Map<String, Integer> fund = new LinkedHashMap<>();
        fund.put(echt, zuBuchen);
        dispatch(fund, CORPSE_LOOT, nr);
    }

    /** Eine Craft-Zeile: die Menge wird vorgemerkt und von der nächsten Sack-Meldung abgezogen (gilt bis {@link #VORGEBUCHT_NANOS}) */
    private static void gecraftet(CraftZeile.Gecraftet g, long nanos, long nr) {
        List<String> ids = ItemNames.idsFor(g.name());
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] crafted \"{}\" x{}: no id known, nothing set aside", g.name(), g.menge());
            return;
        }
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, g.menge(), nanos, null));
        }
        craftGesehen = true;
        craftNanos = nanos;
        KernProtokoll.beleg("craft", nr, "gecraftet: " + g.name() + " x" + g.menge());
        ShokiMod.LOGGER.info("[Profit] crafted {} x{} - set aside so the sack message does not count it as a find", ids.get(0), g.menge());
    }

    /**
     * Eine Abhol-Zeile des Basars: die Menge wird vorgemerkt und von der nächsten Sack-Meldung abgezogen (gilt bis {@link #VORGEBUCHT_NANOS}).
     * Kam die Ware ins Inventar statt in den Sack, ist das ein Klick im offenen Fenster und für den Kern kein Fund; die Vormerkung verfällt dann
     * unbenutzt.
     */
    private static void bazaarGeholt(BazaarZeile.Geholt g, long nanos, long nr) {
        List<String> ids = ItemNames.idsFor(g.name());
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] bazaar claim \"{}\" x{}: no id known, nothing set aside", g.name(), g.menge());
            return;
        }
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, g.menge(), nanos, null));
        }
        KernProtokoll.beleg("bazaar-abholung", nr, g.name() + " x" + g.menge());
        ShokiMod.LOGGER.info("[Profit] bazaar claim {} x{} - set aside so the sack message does not count it as a find", ids.get(0), g.menge());
    }

    /** Merkt ein Stück der Verzauberung Compact: der Name als Kennungen, und wann es kam. Alte fallen heraus - die Sack-Meldung kommt bis zu dreißig Sekunden später */
    private static void merkeCompactFund(String name, long nanos) {
        List<String> ids = ItemNames.idsFor(name);
        if (ids.isEmpty()) {
            return;
        }
        compactLinien.removeIf(e -> nanos - e.nanos() > ANSPRUCH_NANOS);
        compactLinien.add(new Verdichtung.Eintrag(new ArrayList<>(ids), nanos));
    }

    /** Welche der möglichen Kennungen ist die echte? Die, für die es einen Preis gibt. */
    private static String waehle(List<String> ids) {
        for (String id : ids) {
            if (ItemValue.BAZAAR.get(id) != null) {
                return id;
            }
        }
        for (String id : ids) {
            Double bin = ItemValue.LOWEST_BIN.get(id);
            if (bin != null && bin > 0) {
                return id;
            }
        }
        return ids.get(0);
    }

    /** Was die Leichen-Beute schon gebucht hat, von einer Sack-Menge abziehen. */
    private static int vorgebuchtAbziehen(List<String> ids, int menge, long nanos) {
        return Vormerkung.fuerSack(vorgebucht, ids, menge, nanos, VORGEBUCHT_NANOS);
    }

    /**
     * Die Sammelmeldung der Säcke. Was direkt in einen Sack fällt, kommt nie im Inventar an. Gegengerechnet wird, was kurz zuvor aus dem
     * Inventar ging (ein Fisch, der erst ins Inventar kam und von dort weiterwanderte, oder eine Hand-Einlagerung) und was die
     * Leichen-Beute schon gebucht hat.
     */
    private static void sacks(Component message, String clean, long nanos, long nr) {
        // Wer Sack-Meldungen sieht, bei dem fällt alles, was in einen Sack geht, in einer von ihnen auf (siehe DropWiderruf.veraltet)
        sackMeldungGesehen = true;
        LinkedHashSet<String> bloecke = new LinkedHashSet<>();
        sammleMauszeiger(message, bloecke);
        if (bloecke.isEmpty()) {
            return;
        }
        SackZeilen.Meldung m = SackZeilen.lesen(clean, new ArrayList<>(bloecke));
        long fenster = m.fensterSekunden() * 1_000_000_000L;
        // Fürs Protokoll (Profit diagnostics): was die Meldung selbst sagt, vor jeder Gegenrechnung - damit sich nachrechnen lässt, was der Tracker
        // daraus gemacht hat (User 19.11.: "geht es erst als Chatzeile in den Tracker und dann noch einmal als Sack-Meldung?")
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] sack message lists +[{}] -[{}]{} (last {} s)", sackListe(m.hinzu()), sackListe(m.entfernt()),
                    m.versteckt() > 0 ? ", " + m.versteckt() + " more items cut off" : "", m.fensterSekunden());
        }
        // Was beim Craften aus dem Sack ging, sind Zutaten, kein verbrauchter Köder (Whale Bait entsteht aus Ködern)
        boolean nachCraft = craftGesehen && nanos - craftNanos <= CRAFT_NANOS;
        if (!nachCraft) {
            koeder(m.entfernt(), fenster, nr);
        }
        // Der Schwung aus dem Stash läuft über genau diese Meldung: die Stash-Zeile liegt in dem Zeitraum, den sie zusammenfasst
        if (BUCH.stashGehoert(nanos, fenster)) {
            KernProtokoll.beleg("stash-sacks", nr, "Sack-Meldung gehört zum Stash, nicht gezählt");
            ShokiMod.LOGGER.info("[Profit] sack message skipped, it belongs to the stash");
            return;
        }
        Map<String, Integer> netto = new LinkedHashMap<>();
        // Das Minus der Meldung, für den Personal Compactor: was dort an Rohware abging, ist in den Enchanted-Stücken im Plus aufgegangen
        List<Verdichtung.Entnommen> entnommenWaren = new ArrayList<>();
        for (SackZeilen.Zeile aus : m.entfernt()) {
            entnommenWaren.add(new Verdichtung.Entnommen(aus.name(), aus.menge()));
        }
        int[] entnommenUebrig = new int[entnommenWaren.size()];
        for (int i = 0; i < entnommenUebrig.length; i++) {
            entnommenUebrig[i] = Math.max(0, entnommenWaren.get(i).menge());
        }
        // Die Rohware, die der Compactor in diesem Fenster aufgebraucht hat: Sie geht vom Tracker ab, das Enchanted-Stück bleibt als Fund
        Map<String, Integer> rohwareAbzug = new LinkedHashMap<>();
        for (SackZeilen.Zeile zeile : m.hinzu()) {
            List<String> ids = ItemNames.idsFor(zeile.name());
            if (ids.isEmpty()) {
                continue;
            }
            // Eine Shard der Hunting Box ist nie ein Fund, auch wenn die Sack-Meldung sie nennt: Gefangene Shards zählen über ihre Fang-Zeile
            // ("CHARM! ...", "You caught a ... Shard!"), alles andere ist Einlagern oder Herausnehmen (Schiggy 09.11., 18:39: 36 Snoozling-Shards
            // vom Basar, 12 verbraucht, 24 eingelagert, und der Tracker zeigte sie)
            if (huntingShard(zeile.name(), ids)) {
                KernProtokoll.beleg("sack-shard ignoriert", nr, zeile.name() + " x" + zeile.menge() + " (" + ids.get(0) + ")");
                ShokiMod.LOGGER.info("[Profit] sack message names {} x{}: a Hunting Box shard, not a find - not counted", zeile.name(), zeile.menge());
                continue;
            }
            // Vom Personal Compactor verdichtet: Steht die Rohware dazu im Minus der Meldung, ist das Enchanted-Stück daraus entstanden - ohne die
            // Stücke, die die Verzauberung Compact in diesem Fenster als echte Funde gemeldet hat. Die Rohware zählte schon, als sie anfiel
            int compactFunde = Verdichtung.nimmFunde(compactLinien, ids, nanos - fenster - ZUGANG_SPIELRAUM_NANOS, nanos + FENSTER_SPIELRAUM_NANOS,
                    zeile.menge());
            int verdichtet = Verdichtung.aus(zeile.name(), zeile.menge(), compactFunde, entnommenWaren);
            // Das Enchanted-Stück zählt als Fund (es liegt jetzt im Sack, das zeigt der Kasten); die Rohware, aus der es wurde, geht ab
            int menge = zeile.menge();
            if (verdichtet > 0) {
                java.util.List<Verdichtung.Entnommen> roh = Verdichtung.rohwareFuer(zeile.name(), verdichtet, entnommenUebrig, entnommenWaren);
                for (Verdichtung.Entnommen r : roh) {
                    List<String> rohIds = ItemNames.idsFor(r.name());
                    if (!rohIds.isEmpty()) {
                        rohwareAbzug.merge(rohIds.get(0), r.menge(), Integer::sum);
                    }
                }
                KernProtokoll.beleg("compactor", nr, ids.get(0) + " x" + verdichtet + " von " + zeile.menge() + " verdichtet, Rohware " + roh
                        + " (" + compactFunde + " echte Funde der Verzauberung)");
                ShokiMod.LOGGER.info("[Profit] {} x{} of {} were compacted in the sack ({} real Compact finds): counted, and the raw items {} taken off",
                        ids.get(0), verdichtet, zeile.menge(), compactFunde, roh);
            }
            int rest = vorgebuchtAbziehen(ids, menge, nanos);
            if (debug() && rest < menge) {
                ShokiMod.LOGGER.info("[Profit] {} x{} of the {} in the sack message were counted before (chat line, craft or corpse loot): {} left",
                        ids.get(0), menge - rest, menge, rest);
            }
            if (rest > 0 && kern != null) {
                // Das Fenster der Meldung ist auf Sekunden genau, ihr Zeitpunkt streut: ein Abgang vom Anfang der Spanne ist bei ihr
                // schon so alt wie das Fenster oder knapp älter (Zurücklegen nach der Entnahme-Meldung, Schiggy 09.11., 19:37)
                rest = kern.abgangAbziehen(ids.get(0), rest, fenster + SackRueckgabe.ABGANG_SPIELRAUM_NANOS);
            }
            // Was der Spieler selbst bei offenem Menü aus dem Inventar genommen hat, ist eingelagert, auch wenn die Meldung später kam als ihr Fenster
            if (rest > 0 && kern != null) {
                int vorher = rest;
                rest = kern.eigeneAbgangAbziehen(ids.get(0), rest, EIGENE_EINLAGERUNG_NANOS);
                if (rest < vorher) {
                    KernProtokoll.beleg("sack-einlagerung von hand", nr, ids.get(0) + " x" + (vorher - rest) + " (eigener Klick im Menue, Fenster der Meldung zu knapp)");
                }
            }
            // Was kürzlich aus dem Sack genommen wurde und jetzt wieder aus dem Inventar verschwunden ist, ist zurückgelegt, kein Fund
            if (rest > 0 && kern != null) {
                int vorRueckgabe = rest;
                rest = RUECKGABE.verrechnen(kern, ids.get(0), rest, nanos);
                if (rest < vorRueckgabe) {
                    KernProtokoll.beleg("sack-rueckgabe", nr, ids.get(0) + " x" + (vorRueckgabe - rest) + " (kuerzlich aus dem Sack genommen, Abgang aus dem Inventar)");
                    ShokiMod.LOGGER.info("[Profit] {} x{} went back into the sack after it was taken out - not counted", ids.get(0), vorRueckgabe - rest);
                }
            }
            if (rest > 0 && kern != null) {
                // Zur Prüfung, falls doch etwas durchrutscht: was das Konto der eigenen Abgänge zu dieser Ware führte
                String konto = kern.eigeneAbgaengeText(ids.get(0));
                KernProtokoll.beleg("sack-rest", nr, ids.get(0) + " x" + rest + " Fenster " + (fenster / 1_000_000_000L) + " s, eigene Abgänge: "
                        + (konto.isEmpty() ? "keine" : konto));
            }
            // Köder, der in den Sack zurückkommt, ist kein Fund: Er wurde nicht verbraucht (die Chance dazu, Schiggy 09.11.: "4 Whale Baits als
            // Refund im Tracker"). Er gleicht den verbrauchten aus - statt als Gewinn zu stehen
            if (rest > 0 && ids.get(0).endsWith(KOEDER_ENDUNG)) {
                if (koederZaehlen()) {
                    koederZurueck(ids.get(0), rest);
                }
                rest = 0;
            }
            if (rest > 0) {
                netto.merge(ids.get(0), rest, Integer::sum);
            }
        }
        // Was diese Meldung als herausgenommen nennt, ist Grundlage für eine spätere Rückgabe (nicht für diese Meldung selbst)
        for (SackZeilen.Zeile zeile : m.entfernt()) {
            List<String> entnommenIds = ItemNames.idsFor(zeile.name());
            if (!entnommenIds.isEmpty()) {
                RUECKGABE.entnommen(entnommenIds.get(0), zeile.menge(), nanos);
            }
        }
        // Nachgetragene Drop-Zeilen dieses Fensters: Hat die Ware ihr Ziel erreicht? Sonst war sie weg (Personal Deletor) und wird zurückgenommen
        if (!offeneZeilen.isEmpty()) {
            java.util.Set<String> gelisteteIds = new java.util.HashSet<>();
            for (SackZeilen.Zeile zeile : m.hinzu()) {
                gelisteteIds.addAll(ItemNames.idsFor(zeile.name()));
            }
            DropWiderruf.Urteil urteil = DropWiderruf.urteilen(offeneZeilen, nanos - fenster - FENSTER_SPIELRAUM_NANOS, nanos, gelisteteIds,
                    ItemChanges::zugangSeit, m.versteckt() > 0);
            offeneZeilen.removeAll(urteil.bestaetigt());
            offeneZeilen.removeAll(urteil.widerrufen());
            for (DropWiderruf.Offen w : urteil.widerrufen()) {
                widerrufen(w, nr);
            }
        }
        // Was der Server abschneidet ("+36 other items."), ergänzen die Chatzeilen dieses Fensters - soweit kein anderer Weg es schon gebucht hat
        List<ZeilenFunde.Anspruch> imFenster = anspruecheImFenster(nanos, fenster);
        int ungeklaert = 0;
        if (m.versteckt() > 0) {
            List<String> gelistet = new ArrayList<>();
            for (SackZeilen.Zeile zeile : m.hinzu()) {
                gelistet.add(zeile.name());
            }
            SackErgaenzung.Ergebnis erg = SackErgaenzung.ergaenzen(m.versteckt(), gelistet, imFenster, ItemNames::idsFor,
                    jungeFundeImFenster(nanos, fenster));
            for (Map.Entry<String, Integer> e : erg.dazu().entrySet()) {
                netto.merge(e.getKey(), e.getValue(), Integer::sum);
            }
            ungeklaert = erg.ungeklaert();
            ShokiMod.LOGGER.info("[Profit] sack message cut {} items off: {} filled in from chat lines {}, {} unresolved",
                    m.versteckt(), m.versteckt() - ungeklaert, erg.dazu(), ungeklaert);
        }
        if (!netto.isEmpty() || ungeklaert > 0) {
            // Die Sack-Meldung fasst die letzten Sekunden zusammen ("Last 30s"): Wer mit dem Angeln oder Minen anfängt, bekommt die erste
            // Meldung erst bis zu dreißig Sekunden später. Die Uhr des Profit Trackers schenkt diese Zeit dem Anfang ihrer Reihe
            fensterMillis = m.fensterSekunden() * 1000L;
            try {
                if (!netto.isEmpty()) {
                    dispatch(netto, "sacks", nr);
                }
                if (ungeklaert > 0) {
                    Map<String, Integer> offen = new LinkedHashMap<>();
                    offen.put(UNGEKLAERT, ungeklaert);
                    dispatch(offen, SACK_REST, -1L);
                }
            } finally {
                fensterMillis = 0L;
            }
        }
        // Die Rohware, die der Compactor aufgebraucht hat, geht ab - nach den Funden dieser Meldung: Was in derselben halben Minute anfiel und
        // gleich verdichtet wurde, wird erst gezählt und dann abgezogen
        if (!rohwareAbzug.isEmpty() && !keinFundGebiet(GameState.Server.map)) {
            com.shokiteufel.shokimod.handler.ProfitTracker.deduct(rohwareAbzug);
        }
    }

    /** "Fine Amethyst Gemstone x1, Coal x40" - die Posten einer Sack-Meldung fürs Protokoll */
    private static String sackListe(List<SackZeilen.Zeile> zeilen) {
        StringBuilder sb = new StringBuilder();
        for (SackZeilen.Zeile z : zeilen) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(z.name()).append(" x").append(z.menge());
        }
        return sb.toString();
    }

    /** So lange gilt eine Einlagerung von Hand für die Sack-Meldung, die ihr folgt */
    private static final long EIGENE_EINLAGERUNG_NANOS = 60_000_000_000L;

    /**
     * Nennt die Sack-Meldung hier eine Shard der Hunting Box? Das ist so, wenn die Fusionsliste den Namen als Shard kennt, oder wenn der Name auf
     * " Shard" endet und es für die Kennung keinen Preis gibt (Prismarine Shard und Earth Shard sind Waren mit Preis und bleiben).
     */
    private static boolean huntingShard(String name, List<String> ids) {
        if (name == null || ids == null || ids.isEmpty()) {
            return false;
        }
        String n = name.trim();
        boolean mitEndung = n.endsWith(" Shard");
        String stamm = mitEndung ? n.substring(0, n.length() - " Shard".length()) : n;
        boolean hatPreis = false;
        for (String id : ids) {
            if (ItemValue.BAZAAR.get(id) != null || ItemValue.LOWEST_BIN.get(id) != null) {
                hatPreis = true;
                break;
            }
        }
        if (hatPreis) {
            return false;
        }
        // Ohne geladene Preisliste weiß man nicht, ob "Prismarine Shard" eine Ware ist: dann nur die Fusionsliste entscheidet
        if (mitEndung && ItemValue.BAZAAR.ready()) {
            return true;
        }
        return com.shokiteufel.shokimod.util.ShardProfitData.ready() && com.shokiteufel.shokimod.util.ShardProfitData.isShard(stamm);
    }

    /** Zählt Köder im Tracker (Verbrauch als Minus, Rückgabe dagegen)? Von Haus aus nicht */
    private static boolean koederZaehlen() {
        return com.shokiteufel.shokimod.data.ModConfig.INSTANCE.profit.countBait;
    }

    /** Köder, der zurück in den Sack kam: erst den schon verbuchten Verbrauch ausgleichen, der Rest mindert den nächsten Verbrauch */
    private static final java.util.Map<String, Integer> koederGutschrift = new java.util.HashMap<>();

    private static void koederZurueck(String id, int menge) {
        if (!com.shokiteufel.shokimod.handler.ProfitTracker.enabled()) {
            return;
        }
        int schuld = Math.max(0, -com.shokiteufel.shokimod.handler.ProfitTracker.countOf(id));
        int ausgeglichen = Math.min(menge, schuld);
        if (ausgeglichen > 0) {
            com.shokiteufel.shokimod.handler.ProfitTracker.adjust(id, ausgeglichen);
        }
        if (menge - ausgeglichen > 0) {
            koederGutschrift.merge(id, menge - ausgeglichen, Integer::sum);
        }
        ShokiMod.LOGGER.info("[Profit] {} x{} came back into the sack (bait not used): {} off the bait used, {} kept for the next use", id, menge,
                ausgeglichen, menge - ausgeglichen);
    }

    /** Sah der Kern kurz vor oder nach der Zeile einen Zugang einer der Waren (jede Ursache)? Er kommt dann beim Spieler an */
    private static boolean zugangSeit(DropWiderruf.Offen o) {
        long von = o.nanos() - 10_000_000_000L;
        for (JungerFund f : zugangGesehen) {
            if (f.nanos >= von && o.ids().contains(f.id)) {
                return true;
            }
        }
        return false;
    }

    /** Eine nachgetragene Drop-Zeile, deren Ware nirgends ankam: aus dem Tracker nehmen */
    private static void widerrufen(DropWiderruf.Offen w, long nr) {
        vorgebucht.removeIf(g -> g.nanos == w.nanos() && w.ids().contains(g.id));
        if (com.shokiteufel.shokimod.handler.ProfitTracker.enabled()) {
            com.shokiteufel.shokimod.handler.ProfitTracker.adjust(w.gebuchtAls(), -w.menge());
        }
        KernProtokoll.beleg("drop-zeile widerrufen", nr, w.gebuchtAls() + " x" + w.menge() + ": nie im Inventar, in keinem Sack");
        ShokiMod.LOGGER.info("[Profit] {} x{} was in a drop line but never reached the inventory or a sack (a deletor, or lost) - taken back",
                w.gebuchtAls(), w.menge());
    }

    /** Eine Chatzeile, die eine Ware mit Menge nennt, für die nächste Sack-Meldung vormerken */
    private static void merkeAnspruch(String clean, long nanos) {
        ansprueche.removeIf(a -> nanos - a.nanos > ANSPRUCH_NANOS);
        for (ZeilenFunde.Anspruch a : ZeilenFunde.lesen(clean, name -> !ItemNames.idsFor(name).isEmpty())) {
            ansprueche.add(new Zeitanspruch(a, nanos));
        }
    }

    /** Die vorgemerkten Zeilen, die in das Fenster einer Sack-Meldung fallen; sie sind damit verbraucht (ältere verfallen) */
    private static List<ZeilenFunde.Anspruch> anspruecheImFenster(long nanos, long fensterNanos) {
        List<ZeilenFunde.Anspruch> out = new ArrayList<>();
        long von = nanos - fensterNanos - FENSTER_SPIELRAUM_NANOS;
        java.util.Iterator<Zeitanspruch> it = ansprueche.iterator();
        while (it.hasNext()) {
            Zeitanspruch a = it.next();
            if (a.nanos >= von && a.nanos <= nanos) {
                out.add(a.anspruch);
                it.remove();
            } else if (a.nanos < von) {
                it.remove();
            }
        }
        return out;
    }

    /** Was andere Wege im Fenster einer Sack-Meldung gebucht haben, je Kennung */
    private static Map<String, Integer> jungeFundeImFenster(long nanos, long fensterNanos) {
        Map<String, Integer> out = new LinkedHashMap<>();
        long von = nanos - fensterNanos - FENSTER_SPIELRAUM_NANOS;
        jungeFunde.removeIf(f -> f.nanos < nanos - ANSPRUCH_NANOS);
        for (JungerFund f : jungeFunde) {
            if (f.nanos >= von && f.nanos <= nanos) {
                out.merge(f.id, f.menge, Integer::sum);
            }
        }
        return out;
    }

    private static void merkeJungenFund(Map<String, Integer> gains, String source) {
        // Die Sack-Meldungen selbst nicht: Jede Meldung hat ihr eigenes Fenster, ihre Posten gehören nicht in das der nächsten
        if ("sacks".equals(source) || SACK_REST.equals(source)) {
            return;
        }
        long jetzt = System.nanoTime();
        jungeFunde.removeIf(f -> jetzt - f.nanos > ANSPRUCH_NANOS);
        for (Map.Entry<String, Integer> e : gains.entrySet()) {
            jungeFunde.add(new JungerFund(e.getKey(), e.getValue(), jetzt));
        }
    }

    /** Die Spanne in Millisekunden, die die Sack-Meldung zurückreicht, deren Funde gerade verteilt werden - sonst 0. Nur während des Verteilens gesetzt */
    private static long fensterMillis;

    public static long fensterMillis() {
        return fensterMillis;
    }

    /**
     * Der verbrauchte Köder aus "Removed items". Was aus einem Sack verschwindet, ist meistens kein Verlust: Es wandert ins Inventar, wird
     * gebaut oder verkauft, und dafür gibt es einen eigenen Schritt, der es erklärt. Beim Köder nicht: Er wird beim Angeln direkt aus dem
     * Sack verbraucht, und die Sack-Meldung ist das einzige Zeichen davon. Gezählt wurde er beim Hereinfallen, abgezogen wird er hier,
     * abzüglich dessen, was der Kern als Zugang ins Inventar (Klick im Sack, Befehl) erklärt hat.
     */
    private static void koeder(List<SackZeilen.Zeile> entfernt, long fensterNanos, long nr) {
        if (entfernt.isEmpty() || !com.shokiteufel.shokimod.handler.ProfitTracker.enabled() || !koederZaehlen()) {
            return;
        }
        for (SackZeilen.Zeile zeile : entfernt) {
            List<String> ids = ItemNames.idsFor(zeile.name());
            if (ids.isEmpty() || !ids.get(0).endsWith(KOEDER_ENDUNG)) {
                continue;
            }
            String id = ids.get(0);
            int verbraucht = kern != null ? kern.zugangAbziehen(id, zeile.menge(), zugangsFenster(fensterNanos)) : zeile.menge();
            int geholt = zeile.menge() - verbraucht;
            if (geholt > 0) {
                ShokiMod.LOGGER.info("[Profit] {} left the sack, {} of it came into the inventory - not consumed", id, geholt);
            }
            // Ein zurückgekommener Köder, der noch keinen verbrauchten ausglich, mindert den nächsten Verbrauch
            Integer gutschrift = koederGutschrift.get(id);
            if (gutschrift != null && gutschrift > 0 && verbraucht > 0) {
                int abzug = Math.min(gutschrift, verbraucht);
                verbraucht -= abzug;
                koederGutschrift.put(id, gutschrift - abzug);
            }
            if (verbraucht > 0) {
                com.shokiteufel.shokimod.handler.ProfitTracker.adjust(id, -verbraucht);
                KernProtokoll.beleg("koeder verbraucht", nr, id + " -" + verbraucht + (geholt > 0 ? " (geholt " + geholt + ")" : ""));
                ShokiMod.LOGGER.info("[Profit] bait used from the sack: {} -{}", id, verbraucht);
            }
        }
    }

    /** Das Fenster, gegen das eine Sack-Meldung die Zugänge ins Inventar rechnet: das genannte plus Spielraum */
    static long zugangsFenster(long fensterNanos) {
        return fensterNanos + ZUGANG_SPIELRAUM_NANOS;
    }

    /** Jede Aufstellung einmal, ohne Farbcodes. */
    private static void sammleMauszeiger(Component component, LinkedHashSet<String> out) {
        HoverEvent hover = component.getStyle().getHoverEvent();
        if (hover instanceof HoverEvent.ShowText showText) {
            String block = showText.value().getString();
            if (!block.isBlank()) {
                out.add(COLOUR_CODE.matcher(block).replaceAll(""));
            }
        }
        for (Component sibling : component.getSiblings()) {
            sammleMauszeiger(sibling, out);
        }
    }

    /**
     * Ein gefangener Shard zählt immer: die Zeile ist die einzige Meldung zu dem Fang (der Shard kommt in die Box, nicht ins Inventar).
     */
    private static void shards(Component message, String clean, long nr) {
        for (String prefix : FOREIGN_PREFIXES) {
            if (clean.startsWith(prefix)) {
                return;
            }
        }
        Drop drop = RareLootParser.parse(clean);
        if (drop == null) {
            return;
        }
        String shard = null;
        for (String candidate : drop.itemIdCandidates()) {
            if (candidate != null && candidate.startsWith(SHARD_PREFIX)) {
                // "Wither Spectre" heißt im Basar SHARD_WITHER_SPECTER
                shard = ItemValue.canonicalShard(candidate);
                break;
            }
        }
        if (shard == null) {
            return;
        }
        // Die Seltenheit steht in der Farbe des Namens: für Shards die einzige Gelegenheit, sie überhaupt zu erfahren
        if (!colours.containsKey(shard)) {
            String name = drop.displayName();
            if (name.endsWith(" Shard")) {
                name = name.substring(0, name.length() - " Shard".length());
            }
            int colour = SkyBlockItems.colourInLine(ScoreboardUtils.toLegacyString(message), name);
            if (colour != 0) {
                colours.put(shard, colour);
            }
        }
        Map<String, Integer> fund = new LinkedHashMap<>();
        fund.put(shard, Math.max(1, drop.amount()));
        dispatch(fund, "shard catch", nr);
    }

    /** Welche Safari-Spezialitems schon im Log standen - je Kennung eine Zeile, nicht je Fund */
    private static final java.util.Set<String> safariGemeldet = new java.util.HashSet<>();

    /** Ob diese Ware ein Safari-Spezialitem ist (siehe {@link SafariSpecials}) und darum nicht in den Tracker kommt */
    private static boolean safariSpezial(String id) {
        // Die abgeschnittene Menge einer Sack-Meldung hat absichtlich keinen Preis und steht ohne Wert im Kasten
        if (id == null || UNGEKLAERT.equals(id)) {
            return false;
        }
        boolean hatPreis = com.shokiteufel.shokimod.handler.ProfitTracker.unitPrice(id) > 0;
        if (hatPreis) {
            return false;
        }
        boolean preiseGeladen = ItemValue.BAZAAR.ready() && ItemValue.LOWEST_BIN.ready();
        boolean spezial = SafariSpecials.keinFund(id, com.shokiteufel.shokimod.handler.ProfitTracker.nameOf(id), GameState.Server.isSafari(),
                false, preiseGeladen);
        if (spezial && safariGemeldet.add(id)) {
            ShokiMod.LOGGER.info("[Profit] Safari special item {} has no price - not a find, not counted", id);
        }
        return spezial;
    }

    // ------------------------------------------------------------------ Ausgabe

    /**
     * Gibt Funde an die Hörer.
     *
     * @param nr Paketnummer des Anlasses, oder -1 (Essence aus Tab-Liste und Aktionsleiste: kein Paketbezug)
     */
    private static void dispatch(Map<String, Integer> gains, String source, long nr) {
        // In der Dark Auction fällt nichts, es wird gekauft: Was dort ins Inventar kommt (das ersteigerte Stück, ein Stash-Zugang), ist kein Fund.
        // Das gilt für alle Hörer - Tracker, Alarm und Teilen -, darum steht es hier und nicht im Tracker
        if (keinFundGebiet(GameState.Server.map)) {
            ShokiMod.LOGGER.info("[Profit] {} via {} in the {} - bought or picked up there, not a find, not counted", gains, source, GameState.Server.map);
            return;
        }
        // Köder steht nur im Tracker, wenn "Count bait as cost" an ist (Schiggy 09.11.: "sowas soll nicht im Tracker stehen"): Weder Rückgabe noch
        // Craft noch Fund. Die Karte gehört dem Aufrufer, und manche sind nicht änderbar: erst kopieren
        if (!koederZaehlen() && gains.keySet().stream().anyMatch(id -> id.endsWith(KOEDER_ENDUNG))) {
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(id -> id.endsWith(KOEDER_ENDUNG));
            if (gains.isEmpty()) {
                return;
            }
        }
        // Ein Schlüssel aus der Forge ist kein Fund: gebaut, geholt und in die Säcke gepackt, das alles sah wie Beute aus. Er kostet erst, wenn
        // er an einer Leiche verbraucht wird (CorpseKeyCost, im Minus), und kommt nur als Gewinn dazu, wenn die Leiche ihn selbst in ihrer Beute hat
        if (gains.keySet().stream().anyMatch(id -> schluesselKeinFund(id, source))) {
            // Die Karte gehört dem Aufrufer, und manche sind nicht änderbar: erst kopieren
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(id -> schluesselKeinFund(id, source));
            ShokiMod.LOGGER.info("[Profit] Umber/Tungsten/Skeleton key via {} - not a find, not counted (only a corpse's own loot counts it)", source);
            if (gains.isEmpty()) {
                return;
            }
        }
        // Spezialitems der Safari (Critter Capsule, Gems, Shining Coin ...) haben keinen Preis und standen als Zeilen mit "?" im Tracker (User 11.11.):
        // kein Fund. Hat eine Ware doch einen Preis (auch einen selbst eingetragenen), bleibt sie
        if (gains.keySet().stream().anyMatch(ItemChanges::safariSpezial)) {
            // Die Karte gehört dem Aufrufer, und manche sind nicht änderbar: erst kopieren
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(ItemChanges::safariSpezial);
            if (gains.isEmpty()) {
                return;
            }
        }
        // Was eine Drop-Zeile schon gebucht hat, zählt nicht noch einmal; was eine wartende Zeile belegt, zählt mit seiner genauen Kennung
        if (nr >= 0 && !DROP_ZEILE.equals(source)) {
            Map<String, Integer> zaehlt = new LinkedHashMap<>();
            // Die Uhr gibt dem Fund das Zeitfenster des FundBuchs (Slayer: bis 900 Pakete je Sekunde, das Paketfenster allein ist dort schon nach
            // 0,1 s zu). Ein Sack-Fund bekommt sie nicht: Er stammt aus einer Sammelmeldung ("Last 21s") und soll keine unabhängige, spätere
            // Drop-Zeile derselben Ware belegen (Enchanted String aus dem Compactor gegen einen echten RARE DROP davon)
            long fundNanos = ("sacks".equals(source) || SACK_REST.equals(source)) ? 0L : System.nanoTime();
            for (Map.Entry<String, Integer> e : gains.entrySet()) {
                int n = BUCH.fund(e.getKey(), e.getValue(), nr, fundNanos);
                if (n < e.getValue()) {
                    KernProtokoll.beleg("fund nach nachtrag", nr, e.getKey() + " x" + e.getValue() + ", davon schon gebucht "
                            + (e.getValue() - n) + ", Fenster jetzt " + BUCH.fenster());
                }
                if (n > 0) {
                    zaehlt.put(e.getKey(), n);
                }
            }
            if (zaehlt.isEmpty()) {
                return;
            }
            gains = zaehlt;
        }
        lastSource = source;
        merkeJungenFund(gains, source);
        KernProtokoll.fund(gains, source);
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] +{} via {}", gains, source);
        }
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).accept(gains);
        }
    }
}
