package com.shokiteufel.shokimod.paket.kern;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The core: builds an inventory mirror from the packet stream and assigns a cause to every change.
 *
 * <p>Replaces polling the client inventory (comparison every tick with waiting times) with a state that is created from packets only:
 * container 0, an open menu (the last 36 slots are the player inventory), own clicks with their predictions
 * ({@code changedSlots}). Duplicate reports (the container 0 update after closing) do not arise in the first place, because updates are
 * compared against the mirror. No Minecraft types, no threads: use only on the bus's main thread.
 *
 * <p>Cause per gain (nothing is guessed; whatever is not proven stays {@code UNBEKANNT} or {@code MEHRDEUTIG}):
 * <ul>
 *   <li>{@code UMZUG}: own click, or the same goods (uuid) were already owned and are still located elsewhere,</li>
 *   <li>{@code RUECKKEHR}: a uuid that was already owned, or a stack thrown away by yourself is picked up again,</li>
 *   <li>{@code KAUF}: chat "You bought ..." after the last click, name matches,</li>
 *   <li>{@code KLICK_ANTWORT}: the server answers an own click (the item corresponds to the clicked slot),</li>
 *   <li>{@code AUFGESAMMELT}: own {@code TakeItemEntity} directly before,</li>
 *   <li>{@code MOB_DROP}: exactly one mob death in the window before, no click, no purchase,</li>
 *   <li>{@code RESYNC}: difference between a full inventory snapshot and the mirror,</li>
 *   <li>{@code WURF}: own throw (only for losses),</li>
 *   <li>{@code MEHRDEUTIG}, {@code UNBEKANNT}.</li>
 * </ul>
 *
 * <p>Measured on the recording {@code verkehr-20261107-222043-927}: a mob drop arrives 3 to 19 packets after the mob death, a purchase goes
 * click, chat, slot update (click to slot update 32 to 78 packets), pickup comes 2 packets before the slot update, the server does not
 * answer shift clicks.
 */
public final class Kern {

    public enum Ursache {
        MOB_DROP, MEHRERE_TODE, KAUF, KLICK_ANTWORT, AUFGESAMMELT, UMZUG, RUECKKEHR, WURF, RESYNC, MEHRDEUTIG, UNBEKANNT
    }

    /** Goods have entered the inventory. {@code beleg} states in plain text what the cause follows from. */
    public record Zugang(long nr, Ursache ursache, String id, int menge, String uuid, String name, int container, int platz, String beleg) {
    }

    /** Goods have left the inventory. */
    public record Abgang(long nr, Ursache ursache, String id, int menge, String uuid, int container, int platz, String beleg) {
    }

    public interface Hoerer {
        void zugang(Zugang z);

        default void abgang(Abgang a) {
        }
    }

    /** Measured: largest gap from mob death to gain (53 cases without menu, 8 in the Ender Chest test). */
    public static final int TOD_FENSTER_STANDARD = 19;
    /** Measured: largest gap from click to slot update across three purchases. Grows with every proven purchase. */
    public static final int KLICK_FENSTER_STANDARD = 78;
    /**
     * How long a click (or command) counts as evidence, in time instead of packets. In dense areas very many packets arrive per second (Glacite
     * Mineshaft: 700): recording of 12.11., 17:37:47 - click in the Bazaar menu, 0.48 s and 344 packets later 10 Plasma from the sack were in the inventory,
     * at 78 packets the click was already too old and the Plasma showed up in the tracker as a find. Whichever reaches further applies: packets or this time.
     * Without a clock (tests) only the packet window applies.
     */
    public static final long KLICK_FENSTER_NANOS = 1_000_000_000L;
    /**
     * Measured: largest gap from chat drop line ("RARE DROP! ...") to slot update in the inventory, across nine pairings (recording Schiggy
     * 08.11.): 9, 10, 20, 24, 29, 30, 36, 59, 84 packets. Start window of the drop lines ({@code FundBuch}); it keeps growing with every
     * late pairing.
     */
    public static final int DROP_FENSTER_STANDARD = 84;
    /** Measured on one case (island, potato): pickup comes 2 packets before the slot update. */
    public static final int AUFSAMMEL_FENSTER_STANDARD = 19;
    /** Slots of the player inventory at the end of a menu (27 main, 9 hotbar). */
    public static final int INVENTAR_PLAETZE = 36;
    /** Container 0: 0 crafting, 1 to 4 grid, 5 to 8 armor, 9 to 35 main, 36 to 44 hotbar, 45 off hand. */
    public static final int PLAETZE = 46;
    /** Hotbar slot 8 (container 0 number 44) never counts: SkyBlock's display/menu item sits there. */
    public static final Set<Integer> ANZEIGE_PLAETZE = Set.of(44);
    /**
     * Worn armor (container 0, numbers 5 to 8). Loot never ends up there, so a gain on these slots is never a find
     * ({@link FundRegel#istFund}), no matter which cause the core assigns to it. The server resends the pieces almost every second,
     * alternating between full (with uuid) and shortened (without uuid); that looked like a loss plus a new gain and counted as a find, once per
     * alternation (recording Schiggy 08.11.: 643 "finds" in two sessions, no connection with the fishing cast), and a set swap
     * came on top as "source unknown". The core keeps tracking the armor (a move between inventory and slot remains a move).
     */
    public static final Set<Integer> AUSRUESTUNGS_PLAETZE = Set.of(5, 6, 7, 8);

    private static final Pattern KAUF = Pattern.compile("^You bought (.+?)!?\\s*$");
    /**
     * "You removed a Chocolate Century Cake. (19/20)": decoration taken back from your own island. The goods then enter the inventory without pickup,
     * without a click and without a mob death (recording Schiggy 09.11., island: five times "removed", five times a gain with
     * source unknown, as a find in the profit tracker). It is your own goods that you previously placed yourself.
     */
    private static final Pattern ENTFERNT = Pattern.compile("^You removed an? (.+?)\\.\\s*\\(\\d+/\\d+\\)\\s*$");
    /** Measured: chat "removed" to slot update 5, 7, 10 and 15 packets (island, recording Schiggy 09.11.); with some headroom */
    public static final int ENTFERNEN_FENSTER_STANDARD = 40;
    /**
     * Pet item swapped: the new one leaves the inventory (right click on the pet), the old one comes back - without a chat line, without a click, without
     * a mob death. How far apart the two may be has not been measured (the confirmation when replacing may lie in between); the
     * window is wide because it only applies if a pet item previously left the inventory and the arriving one is itself a pet item.
     */
    public static final int PET_TAUSCH_FENSTER_STANDARD = 200;
    private static final int BESITZ_MAX = 8192;

    private enum Anlass { SERVER, SNAPSHOT, KLICK, WURF }

    private static final class Menue {
        final int id;
        final String titel;
        int groesse = -1;
        Stapel[] teil = new Stapel[0];

        Menue(int id, String titel) {
            this.id = id;
            this.titel = titel;
        }

        boolean bereit() {
            return groesse >= 0;
        }
    }

    private record KlickInfo(long nr, int container, int platz, String art, Stapel angeklickt, long nanos) {
    }

    private record Pickup(long nr, int entity, Stapel wurf) {
    }

    private record Wurf(long nr, Stapel stapel) {
    }

    private record Entleert(Stapel alt, int rest) {
    }

    private final int todFenster;
    private int klickFenster;
    private final int aufsammelFenster;
    private final Set<Integer> anzeigePlaetze;
    private final List<Hoerer> hoerer = new ArrayList<>();

    private final Stapel[] inv = new Stapel[PLAETZE];
    private boolean baseline0;
    private Menue menue;
    private Stapel cursor;
    private final LinkedHashSet<String> besitz = new LinkedHashSet<>();

    private final ArrayDeque<long[]> tode = new ArrayDeque<>();
    private KlickInfo klick;
    private long kaufNr = -1;
    private String kaufName;
    private long entferntNr = -1;
    private String entferntName;
    /** When a pet item last left the inventory (see {@link #PET_TAUSCH_FENSTER_STANDARD}), otherwise -1 */
    private long petAbgangNr = -1;
    /** The last click or command, also across menu changes (those reset {@code klick}); only its time counts (see belegKlick) */
    private KlickInfo letzterKlick;
    private Wurf wurfOffen;
    private final Map<Integer, Stapel> wurfEntitaeten = new HashMap<>();
    private final ArrayDeque<Pickup> pickups = new ArrayDeque<>();

    /** The hookup's clock ({@code System.nanoTime()} at interception); the core itself does not measure time. */
    private long jetzt;
    private static final class Posten {
        final String id;
        int menge;
        final long nanos;

        Posten(String id, int menge, long nanos) {
            this.id = id;
            this.menge = menge;
            this.nanos = nanos;
        }
    }

    /** What last left the inventory: counterpart to messages that report something as "moved into the sack". */
    private final ArrayList<Posten> abgaenge = new ArrayList<>();
    /** What last entered the inventory as an explained gain (click, command, purchase, move): counterpart for "disappeared from the sack". */
    private final ArrayList<Posten> zugaenge = new ArrayList<>();
    /**
     * What the player themself put from the inventory into an open menu (click with the window open): the same entries as in
     * {@link #abgaenge}, but with its own, longer window. Storing something by hand is never a find, even if the message about it arrives late or
     * with a tight window (Schiggy 09.11., 18:39: 24 Snoozling shards).
     */
    private final ArrayList<Posten> eigeneAbgaenge = new ArrayList<>();
    private static final int EIGENE_MAX = 128;
    private static final int KONTO_MAX = 512;
    private static final long KONTO_LEBEN_NANOS = 300_000_000_000L;

    public Kern() {
        this(TOD_FENSTER_STANDARD, KLICK_FENSTER_STANDARD, AUFSAMMEL_FENSTER_STANDARD, ANZEIGE_PLAETZE);
    }

    public Kern(int todFenster, int klickFenster, int aufsammelFenster, Set<Integer> anzeigePlaetze) {
        this.todFenster = todFenster;
        this.klickFenster = klickFenster;
        this.aufsammelFenster = aufsammelFenster;
        this.anzeigePlaetze = anzeigePlaetze;
        Arrays.fill(inv, Stapel.LEER);
    }

    public void hoeren(Hoerer h) {
        hoerer.add(h);
    }

    // ------------------------------------------------------------------ Queries (hookup, tests, diagnostics)

    /** Is a menu other than the player inventory open? */
    public boolean offen() {
        return menue != null;
    }

    public boolean offen(int container) {
        return menue != null && menue.id == container;
    }

    public int klickFenster() {
        return klickFenster;
    }

    public int todFenster() {
        return todFenster;
    }

    /** The stack at a slot of the player inventory (container 0 number). */
    public Stapel inventar(int platz) {
        return platz >= 0 && platz < PLAETZE ? inv[platz] : Stapel.LEER;
    }

    public boolean imBesitz(String uuid) {
        return uuid != null && besitz.contains(uuid);
    }

    /** Sets the clock; the hookup calls this before every event. */
    public void uhr(long nanos) {
        this.jetzt = nanos;
    }

    /**
     * Offsets a message "{@code menge} of these goods have moved into a sack" against the losses from the inventory: what left the
     * inventory is not new there. Only counts losses of the last {@code fensterNanos} (the message states its window itself,
     * for example "Last 5s"), oldest first.
     *
     * @return what remains, that is, what went into the sack without the detour through the inventory
     */
    public int abgangAbziehen(String id, int menge, long fensterNanos) {
        int rest = menge;
        for (int i = 0; i < abgaenge.size() && rest > 0; i++) {
            Posten p = abgaenge.get(i);
            if (!p.id.equals(id) || jetzt - p.nanos > fensterNanos) {
                continue;
            }
            int genommen = Math.min(p.menge, rest);
            p.menge -= genommen;
            rest -= genommen;
        }
        abgaenge.removeIf(p -> p.menge <= 0);
        return rest;
    }

    private Posten abgangMerken(String id, int menge) {
        return merken(abgaenge, id, menge);
    }

    /**
     * Like {@link #abgangAbziehen}, but only against what the player themself took out of the inventory with a menu open, and with the
     * window that the caller provides (not the message's). Entries that have already been offset do not count again.
     *
     * @return what remains
     */
    public int eigeneAbgangAbziehen(String id, int menge, long fensterNanos) {
        int rest = menge;
        for (int i = 0; i < eigeneAbgaenge.size() && rest > 0; i++) {
            Posten p = eigeneAbgaenge.get(i);
            if (!p.id.equals(id) || jetzt - p.nanos > fensterNanos) {
                continue;
            }
            int genommen = Math.min(p.menge, rest);
            p.menge -= genommen;
            rest -= genommen;
        }
        eigeneAbgaenge.removeIf(p -> p.menge <= 0);
        return rest;
    }

    /** For the log: what the account of own losses currently holds for these goods ("24 vor 3 s", ...) - empty if nothing */
    public String eigeneAbgaengeText(String id) {
        StringBuilder sb = new StringBuilder();
        for (Posten p : eigeneAbgaenge) {
            if (p.id.equals(id) && p.menge > 0) {
                sb.append(sb.length() == 0 ? "" : ", ").append(p.menge).append(" before ").append((jetzt - p.nanos) / 1_000_000_000L).append(" s");
            }
        }
        return sb.toString();
    }

    /**
     * Counterpart to {@link #abgangAbziehen}: offsets a message "{@code menge} of these goods have disappeared from a sack" against the
     * gains into the inventory that an own step has explained (click in the sack, command, purchase). What was fetched into the inventory has not
     * been used up. Only counts gains of the last {@code fensterNanos} (the message states its window itself), oldest first.
     *
     * @return what remains, that is, what disappeared from the sack without arriving in the inventory
     */
    public int zugangAbziehen(String id, int menge, long fensterNanos) {
        int rest = menge;
        for (int i = 0; i < zugaenge.size() && rest > 0; i++) {
            Posten p = zugaenge.get(i);
            if (!p.id.equals(id) || jetzt - p.nanos > fensterNanos) {
                continue;
            }
            int genommen = Math.min(p.menge, rest);
            p.menge -= genommen;
            rest -= genommen;
        }
        zugaenge.removeIf(p -> p.menge <= 0);
        return rest;
    }

    private Posten merken(ArrayList<Posten> konto, String id, int menge) {
        konto.removeIf(p -> jetzt - p.nanos > KONTO_LEBEN_NANOS);
        if (konto.size() >= KONTO_MAX) {
            konto.remove(0);
        }
        Posten p = new Posten(id, menge, jetzt);
        konto.add(p);
        return p;
    }

    // ------------------------------------------------------------------ Input

    public void bei(Ereignis e) {
        switch (e) {
            case Ereignis.Welt w -> welt();
            case Ereignis.MenueAuf m -> {
                menue = new Menue(m.container(), m.titel());
                klick = null;
                kaufNr = -1;
                cursor = null;
                wurfOffen = null;
            }
            case Ereignis.MenueZu m -> {
                if (menue != null && menue.id == m.container()) {
                    menue = null;
                    klick = null;
                    kaufNr = -1;
                    cursor = null;
                }
            }
            case Ereignis.Platz p -> platz(p);
            case Ereignis.Inhalt i -> inhalt(i);
            case Ereignis.Klick k -> klick(k);
            case Ereignis.Befehl b -> {
                klick = new KlickInfo(b.nr(), -1, -1, "BEFEHL", null, jetzt);
                letzterKlick = klick;
            }
            case Ereignis.MobTod t -> mobTod(t);
            case Ereignis.ItemEntity ie -> itemEntity(ie);
            case Ereignis.Aufsammeln a -> aufsammeln(a);
            case Ereignis.Chat c -> chat(c);
        }
    }

    private void welt() {
        Arrays.fill(inv, Stapel.LEER);
        baseline0 = false;
        menue = null;
        cursor = null;
        tode.clear();
        klick = null;
        kaufNr = -1;
        entferntNr = -1;
        petAbgangNr = -1;
        letzterKlick = null;
        wurfOffen = null;
        wurfEntitaeten.clear();
        pickups.clear();
        abgaenge.clear();
        zugaenge.clear();
        eigeneAbgaenge.clear();
    }

    private void mobTod(Ereignis.MobTod t) {
        while (!tode.isEmpty() && t.nr() - tode.peekFirst()[0] > todFenster) {
            tode.pollFirst();
        }
        tode.addLast(new long[] {t.nr(), t.entity()});
    }

    private void chat(Ereignis.Chat c) {
        Matcher m = KAUF.matcher(c.klartext().trim());
        if (m.matches()) {
            kaufNr = c.nr();
            kaufName = m.group(1).trim();
            return;
        }
        Matcher e = ENTFERNT.matcher(c.klartext().trim());
        if (e.matches()) {
            entferntNr = c.nr();
            entferntName = e.group(1).trim();
        }
    }

    private void itemEntity(Ereignis.ItemEntity ie) {
        if (wurfOffen != null && ie.nr() - wurfOffen.nr() <= klickFenster) {
            if (wurfEntitaeten.size() > 64) {
                wurfEntitaeten.clear();
            }
            wurfEntitaeten.put(ie.entity(), wurfOffen.stapel());
            wurfOffen = null;
        }
    }

    private void aufsammeln(Ereignis.Aufsammeln a) {
        while (!pickups.isEmpty() && a.nr() - pickups.peekFirst().nr() > aufsammelFenster) {
            pickups.pollFirst();
        }
        pickups.addLast(new Pickup(a.nr(), a.itemEntity(), wurfEntitaeten.remove(a.itemEntity())));
    }

    // ------------------------------------------------------------------ Slot and contents

    private void platz(Ereignis.Platz p) {
        if (p.container() == 0) {
            if (p.platz() < 0 || p.platz() >= PLAETZE) {
                return;
            }
            Stapel neu = norm(p.platz(), p.stapel());
            if (!baseline0) {
                setzeStill(p.platz(), neu);
            } else {
                // With a menu open the gain carries its number: "menu open" means container not equal to 0
                aendere(p.nr(), p.platz(), neu, Anlass.SERVER, menue != null ? menue.id : 0);
            }
            return;
        }
        if (menue == null || menue.id != p.container() || !menue.bereit()) {
            return; // on opening, each slot arrives individually, the full snapshot afterwards sets everything
        }
        int basis = menue.groesse - INVENTAR_PLAETZE;
        int s = p.platz();
        if (s < 0 || s >= menue.groesse) {
            return;
        }
        if (s < basis) {
            menue.teil[s] = p.stapel();
            merkeBesitz(p.stapel());
            return;
        }
        int platz = invPlatz(s - basis);
        aendere(p.nr(), platz, norm(platz, p.stapel()), Anlass.SERVER, menue.id);
    }

    private void inhalt(Ereignis.Inhalt i) {
        int n = i.stapel().size();
        if (i.container() == 0) {
            boolean erster = !baseline0;
            for (int s = 0; s < Math.min(n, PLAETZE); s++) {
                Stapel neu = norm(s, i.stapel().get(s));
                if (erster) {
                    setzeStill(s, neu);
                } else {
                    aendere(i.nr(), s, neu, Anlass.SNAPSHOT, 0);
                }
            }
            baseline0 = true;
            return;
        }
        if (menue == null || menue.id != i.container() || n < INVENTAR_PLAETZE) {
            return;
        }
        boolean erster = !menue.bereit();
        int basis = n - INVENTAR_PLAETZE;
        menue.groesse = n;
        menue.teil = new Stapel[basis];
        for (int s = 0; s < basis; s++) {
            menue.teil[s] = i.stapel().get(s);
            merkeBesitz(menue.teil[s]);
        }
        for (int idx = 0; idx < INVENTAR_PLAETZE; idx++) {
            int platz = invPlatz(idx);
            Stapel neu = norm(platz, i.stapel().get(basis + idx));
            if (!baseline0) {
                setzeStill(platz, neu);
            } else {
                aendere(i.nr(), platz, neu, erster ? Anlass.SNAPSHOT : Anlass.SERVER, menue.id);
            }
        }
    }

    /** Menu slot (0 to 35 among the last 36) into the number of container 0. */
    static int invPlatz(int idx) {
        return idx < 27 ? 9 + idx : 36 + (idx - 27);
    }

    private Stapel norm(int platz, Stapel s) {
        return anzeigePlaetze.contains(platz) ? s.ohneKennung() : s;
    }

    private void setzeStill(int platz, Stapel neu) {
        inv[platz] = neu;
        merkeBesitz(neu);
    }

    private void merkeBesitz(Stapel s) {
        if (s != null && s.uuid() != null) {
            if (besitz.size() >= BESITZ_MAX) {
                besitz.remove(besitz.iterator().next());
            }
            besitz.add(s.uuid());
        }
    }

    private boolean uuidAnderswo(String uuid, int ausser) {
        for (int s = 0; s < PLAETZE; s++) {
            if (s != ausser && uuid.equals(inv[s].uuid())) {
                return true;
            }
        }
        if (menue != null) {
            for (Stapel s : menue.teil) {
                if (s != null && uuid.equals(s.uuid())) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ Change of a slot

    private void aendere(long nr, int platz, Stapel neu, Anlass anlass, int container) {
        Stapel alt = inv[platz];
        // Goods that were only predicted (unclear identity) are replaced by the full stack without anything being added
        if (alt.unklar() && !neu.unklar() && !alt.leer() && Objects.equals(alt.vanilla(), neu.vanilla()) && alt.menge() == neu.menge()) {
            inv[platz] = neu;
            merkeBesitz(neu);
            return;
        }
        if (alt.gleicheWare(neu) && alt.menge() == neu.menge()) {
            inv[platz] = neu; // only name or description have changed
            return;
        }

        int zu = 0;
        Stapel zuStapel = null;
        int ab = 0;
        Stapel abStapel = null;
        if (neu.zaehlt()) {
            if (alt.zaehlt() && alt.gleicheWare(neu)) {
                int d = neu.menge() - alt.menge();
                if (d > 0) {
                    zu = d;
                    zuStapel = neu;
                } else if (d < 0) {
                    ab = -d;
                    abStapel = alt;
                }
            } else {
                zu = neu.menge();
                zuStapel = neu;
                if (alt.zaehlt()) {
                    ab = alt.menge();
                    abStapel = alt;
                }
            }
        } else if (alt.zaehlt()) {
            ab = alt.menge();
            abStapel = alt;
        }
        boolean bekannt = zuStapel != null && zuStapel.uuid() != null && besitz.contains(zuStapel.uuid());
        inv[platz] = neu;
        merkeBesitz(neu);

        if (ab > 0) {
            abgang(nr, platz, container, abStapel, ab, anlass);
        }
        if (zu > 0) {
            zugang(nr, platz, container, zuStapel, zu, anlass, bekannt);
        }
    }

    private void abgang(long nr, int platz, int container, Stapel s, int menge, Anlass anlass) {
        Ursache u;
        String beleg;
        KlickInfo bk = belegKlick(nr);
        if (anlass == Anlass.KLICK) {
            u = Ursache.UMZUG;
            beleg = "eigener Klick (Vorhersage)";
        } else if (anlass == Anlass.WURF) {
            u = Ursache.WURF;
            beleg = "eigener Wurf (Vorhersage)";
            wurfOffen = new Wurf(nr, s.mitMenge(menge));
        } else if (anlass == Anlass.SNAPSHOT) {
            u = Ursache.RESYNC;
            beleg = "Komplettbestand weicht vom Spiegel ab";
        } else if (klick != null && "THROW".equals(klick.art()) && invDesKlicks(klick) == platz && nr - klick.nr() <= klickFenster) {
            u = Ursache.WURF;
            beleg = "answer to own throw";
            wurfOffen = new Wurf(nr, s.mitMenge(menge));
        } else if (s.uuid() != null && uuidAnderswo(s.uuid(), platz)) {
            u = Ursache.UMZUG;
            beleg = "the same uuid is still located elsewhere";
        } else if (bk != null) {
            u = Ursache.KLICK_ANTWORT;
            beleg = "eigener Klick " + klickAbstand(bk, nr);
        } else {
            u = Ursache.UNBEKANNT;
            beleg = "no evidence";
        }
        if (u != Ursache.WURF && u != Ursache.RESYNC && PetItems.ist(s.id())) {
            petAbgangNr = nr;
        }
        if (u != Ursache.WURF && u != Ursache.RESYNC && s.id() != null) {
            Posten posten = abgangMerken(s.id(), menge);
            // A click with a menu open that takes something out of the inventory: storing by hand (sack, Hunting Box ...)
            if (container != 0 && (u == Ursache.KLICK_ANTWORT || u == Ursache.UMZUG)) {
                eigeneAbgaenge.removeIf(p -> jetzt - p.nanos > KONTO_LEBEN_NANOS || p.menge <= 0);
                if (eigeneAbgaenge.size() >= EIGENE_MAX) {
                    eigeneAbgaenge.remove(0);
                }
                eigeneAbgaenge.add(posten);
            }
        }
        Abgang a = new Abgang(nr, u, s.id(), menge, s.uuid(), container, platz, beleg);
        for (Hoerer h : hoerer) {
            h.abgang(a);
        }
    }

    private void zugang(long nr, int platz, int container, Stapel s, int menge, Anlass anlass, boolean bekannt) {
        Ursache u;
        String beleg;
        if (anlass == Anlass.KLICK || anlass == Anlass.WURF) {
            u = Ursache.UMZUG;
            beleg = "eigener Klick (Vorhersage)";
        } else if (anlass == Anlass.SNAPSHOT) {
            u = Ursache.RESYNC;
            beleg = "Komplettbestand weicht vom Spiegel ab";
        } else if (bekannt) {
            if (uuidAnderswo(s.uuid(), platz)) {
                u = Ursache.UMZUG;
                beleg = "the same uuid is still located elsewhere";
            } else {
                u = Ursache.RUECKKEHR;
                beleg = "uuid was already owned";
            }
        } else {
            liefere(herkunft(nr, platz, container, s, menge));
            return;
        }
        liefere(new Zugang(nr, u, s.id(), menge, s.uuid(), s.name(), container, platz, beleg));
    }

    /**
     * Reports the gain to the listeners. What an own step explains (click, command, purchase, move) also goes into the gain account:
     * if the chat then reports that the same goods disappeared from a sack, they were not used up there but arrived here.
     */
    private void liefere(Zugang z) {
        switch (z.ursache()) {
            case UMZUG, KLICK_ANTWORT, KAUF, MEHRDEUTIG -> {
                if (z.id() != null) {
                    merken(zugaenge, z.id(), z.menge());
                }
            }
            default -> {
            }
        }
        for (Hoerer h : hoerer) {
            h.zugang(z);
        }
    }

    // ------------------------------------------------------------------ Origin of a gain from the server

    private Zugang herkunft(long nr, int platz, int container, Stapel s, int menge) {
        // 0. Pet item swapped: shortly before, a pet item left the inventory (the new one, consumed by right click on the pet), and what now
        //    arrives is itself one - the old one, returned. Hypixel writes nothing about it in chat. Your own goods, not a find.
        if (PetItems.ist(s.id()) && petAbgangNr >= 0 && nr - petAbgangNr >= 0 && nr - petAbgangNr <= PET_TAUSCH_FENSTER_STANDARD) {
            int abstand = (int) (nr - petAbgangNr);
            petAbgangNr = -1;
            return z(nr, Ursache.UMZUG, s, menge, container, platz, "pet item swap: a pet item left the inventory " + abstand + " Pakete davor");
        }

        // 1. Own pickup immediately before
        Pickup p = pickups.pollLast();
        if (p != null && nr - p.nr() > aufsammelFenster) {
            p = null; // too old, and whatever comes before it is older
        }
        if (p != null) {
            if (p.wurf() != null && Objects.equals(p.wurf().id(), s.id())) {
                return z(nr, Ursache.RUECKKEHR, s, menge, container, platz, "eigener Wurf wieder aufgehoben (Item-Entity " + p.entity() + ")");
            }
            return z(nr, Ursache.AUFGESAMMELT, s, menge, container, platz, "eigenes Aufsammeln " + (nr - p.nr()) + " Pakete davor (Item-Entity " + p.entity() + ")");
        }

        // 1b. Decoration taken back: chat "You removed a X. (n/m)" shortly before, name matches - your own goods, not a find
        if (entferntNr >= 0 && nr - entferntNr >= 0 && nr - entferntNr <= ENTFERNEN_FENSTER_STANDARD && namenPassen(entferntName, s.name())) {
            int abstand = (int) (nr - entferntNr);
            entferntNr = -1;
            return z(nr, Ursache.RUECKKEHR, s, menge, container, platz, "Chat 'You removed ...' " + abstand + " packets before (self-placed item taken back)");
        }

        // 2. Purchase: chat after the last click, name matches
        KlickInfo k = klick;
        if (k != null && kaufNr >= k.nr() && nr - kaufNr <= klickFenster && namenPassen(kaufName, s.name())) {
            int abstand = (int) (nr - k.nr());
            if (abstand > klickFenster) {
                klickFenster = abstand;
            }
            kaufNr = -1;
            return z(nr, Ursache.KAUF, s, menge, container, platz, "purchase chat after own click (gap " + abstand + ")");
        }

        // 3. Own click in the window before
        int anzahlTode = zaehleTode(nr);
        KlickInfo bk = belegKlick(nr);
        if (bk != null) {
            boolean passt = bk.angeklickt() != null && !bk.angeklickt().leer()
                    && Objects.equals(bk.angeklickt().vanilla(), s.vanilla()) && namenPassen(bk.angeklickt().name(), s.name());
            if (passt) {
                return z(nr, Ursache.KLICK_ANTWORT, s, menge, container, platz, "item corresponds to the clicked slot (click " + klickAbstand(bk, nr) + ")");
            }
            if (anzahlTode == 0) {
                return z(nr, Ursache.KLICK_ANTWORT, s, menge, container, platz, "eigener Klick " + klickAbstand(bk, nr));
            }
            return z(nr, Ursache.MEHRDEUTIG, s, menge, container, platz,
                    "eigener Klick " + klickAbstand(bk, nr) + " and " + anzahlTode + " mob death in the window");
        }

        // 4. Mob death
        if (anzahlTode == 1) {
            return z(nr, Ursache.MOB_DROP, s, menge, container, platz, "one mob death in the window of " + todFenster + " packets, no own click");
        }
        if (anzahlTode > 1) {
            // No own evidence in the way: the server gave it, only which mob it was remains open
            return z(nr, Ursache.MEHRERE_TODE, s, menge, container, platz, anzahlTode + " mob deaths in the window of " + todFenster + " packets, no own click");
        }
        return z(nr, Ursache.UNBEKANNT, s, menge, container, platz, "no mob death, no click, no pickup before");
    }

    private static Zugang z(long nr, Ursache u, Stapel s, int menge, int container, int platz, String beleg) {
        return new Zugang(nr, u, s.id(), menge, s.uuid(), s.name(), container, platz, beleg);
    }

    /** Is the click still within the window? In packets (quiet areas) or in time (dense areas) - whichever reaches further */
    private boolean klickNah(KlickInfo k, long nr) {
        return nr - k.nr() <= klickFenster || zeitNah(k);
    }

    /** Is the click within the window in terms of time? Never without a clock (now = 0, tests) */
    private boolean zeitNah(KlickInfo k) {
        long vergangen = jetzt - k.nanos();
        return k.nanos() > 0L && jetzt > 0L && vergangen >= 0L && vergangen <= KLICK_FENSTER_NANOS;
    }

    /**
     * The click that explains an arrival: the current one in the menu (packets or time), otherwise the very last one if it is still close
     * in time. The second case is the menu change: after a click Hypixel often opens a new window (sack, Bazaar) and closes it again, and
     * both reset {@code klick} - the goods still arrive as an answer to the first click.
     */
    private KlickInfo belegKlick(long nr) {
        KlickInfo k = klick;
        if (k != null && klickNah(k, nr)) {
            return k;
        }
        KlickInfo l = letzterKlick;
        return l != null && zeitNah(l) ? l : null;
    }

    /** For the log: how long ago the click was ("12 Pakete davor", outside the packet window with the time added) */
    private String klickAbstand(KlickInfo k, long nr) {
        String s = (nr - k.nr()) + " Pakete davor";
        if (nr - k.nr() > klickFenster) {
            s += " (" + ((jetzt - k.nanos()) / 1_000_000L) + " ms)";
        }
        return s;
    }

    private int zaehleTode(long nr) {
        Set<Long> verschieden = new HashSet<>();
        for (long[] t : tode) {
            long abstand = nr - t[0];
            if (abstand >= 0 && abstand <= todFenster) {
                verschieden.add(t[1]);
            }
        }
        return verschieden.size();
    }

    /** Do two names match? If one is missing, it counts as compatible (no counter-evidence). */
    private static boolean namenPassen(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return true;
        }
        String x = a.toLowerCase(java.util.Locale.ROOT);
        String y = b.toLowerCase(java.util.Locale.ROOT);
        return x.contains(y) || y.contains(x);
    }

    // ------------------------------------------------------------------ Own clicks

    private void klick(Ereignis.Klick k) {
        boolean imMenue = menue != null && menue.id == k.container() && menue.bereit();
        boolean inv0 = k.container() == 0;
        if (!imMenue && !inv0) {
            return;
        }
        klick = new KlickInfo(k.nr(), k.container(), k.platz(), k.art(), stapelAm(k.container(), k.platz()), jetzt);
        letzterKlick = klick;
        boolean wurf = "THROW".equals(k.art());

        // Whatever the click empties or reduces supplies the identity for what it fills
        List<Entleert> entleert = new ArrayList<>();
        for (Map.Entry<Integer, Ereignis.Kurz> e : k.geaendert().entrySet()) {
            Stapel alt = stapelAm(k.container(), e.getKey());
            if (alt == null || alt.leer()) {
                continue;
            }
            Ereignis.Kurz kz = e.getValue();
            if (kz.leer() || !Objects.equals(kz.vanilla(), alt.vanilla())) {
                entleert.add(new Entleert(alt, alt.menge()));
            } else if (kz.menge() < alt.menge()) {
                entleert.add(new Entleert(alt, alt.menge() - kz.menge()));
            }
        }
        List<Entleert> verfuegbar = new ArrayList<>(entleert);
        for (Map.Entry<Integer, Ereignis.Kurz> e : k.geaendert().entrySet()) {
            int slot = e.getKey();
            Stapel alt = stapelAm(k.container(), slot);
            if (alt == null) {
                continue;
            }
            Ereignis.Kurz kz = e.getValue();
            Stapel neu;
            if (kz.leer()) {
                neu = Stapel.LEER;
            } else if (!alt.leer() && Objects.equals(alt.vanilla(), kz.vanilla())) {
                neu = alt.mitMenge(kz.menge());
            } else {
                neu = identitaet(kz, verfuegbar);
            }
            setzeAm(k.nr(), k.container(), slot, neu, wurf ? Anlass.WURF : Anlass.KLICK);
        }

        // Cursor: take the same identity along
        Ereignis.Kurz c = k.cursor();
        if (c == null || c.leer()) {
            cursor = null;
        } else {
            Stapel quelle = null;
            for (Entleert en : entleert) {
                if (Objects.equals(en.alt().vanilla(), c.vanilla())) {
                    quelle = en.alt();
                    break;
                }
            }
            if (quelle == null && cursor != null && Objects.equals(cursor.vanilla(), c.vanilla())) {
                quelle = cursor;
            }
            cursor = quelle != null ? quelle.mitMenge(c.menge()) : new Stapel(null, c.vanilla(), null, c.menge(), null, true);
        }
    }

    private Stapel identitaet(Ereignis.Kurz kz, List<Entleert> verfuegbar) {
        for (int i = 0; i < verfuegbar.size(); i++) {
            Entleert en = verfuegbar.get(i);
            if (en.rest() > 0 && Objects.equals(en.alt().vanilla(), kz.vanilla())) {
                verfuegbar.set(i, new Entleert(en.alt(), Math.max(0, en.rest() - kz.menge())));
                return en.alt().mitMenge(kz.menge());
            }
        }
        if (cursor != null && Objects.equals(cursor.vanilla(), kz.vanilla())) {
            return cursor.mitMenge(kz.menge());
        }
        return new Stapel(null, kz.vanilla(), null, kz.menge(), null, true);
    }

    /** The stack at a slot of a container (0 = player inventory, otherwise the open menu); {@code null} if the slot cannot be assigned. */
    private Stapel stapelAm(int container, int platz) {
        if (container == 0) {
            return platz >= 0 && platz < PLAETZE ? inv[platz] : null;
        }
        if (menue == null || !menue.bereit() || platz < 0 || platz >= menue.groesse) {
            return null;
        }
        int basis = menue.groesse - INVENTAR_PLAETZE;
        if (platz < basis) {
            Stapel s = menue.teil[platz];
            return s == null ? Stapel.LEER : s;
        }
        return inv[invPlatz(platz - basis)];
    }

    private void setzeAm(long nr, int container, int platz, Stapel neu, Anlass anlass) {
        if (container == 0) {
            if (platz >= 0 && platz < PLAETZE) {
                aendere(nr, platz, norm(platz, neu), anlass, 0);
            }
            return;
        }
        int basis = menue.groesse - INVENTAR_PLAETZE;
        if (platz < basis) {
            menue.teil[platz] = neu;
        } else {
            int p = invPlatz(platz - basis);
            aendere(nr, p, norm(p, neu), anlass, container);
        }
    }

    /** Which inventory slot (container 0 number) does a click point to? -1 if none. */
    private int invDesKlicks(KlickInfo k) {
        if (k.container() == 0) {
            return k.platz();
        }
        if (menue == null || !menue.bereit()) {
            return -1;
        }
        int basis = menue.groesse - INVENTAR_PLAETZE;
        return k.platz() >= basis && k.platz() < menue.groesse ? invPlatz(k.platz() - basis) : -1;
    }
}
