package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ProfitCategory;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.util.CollectionData;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;
import com.shokiteufel.shokimod.util.PetLevels;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Der Profit-Tracker: was seit dem Reset dazugekommen ist, und was es bringt.
 *
 * Gezählt wird, was {@link ItemChanges} meldet - also alles, was tatsächlich ins
 * Inventar oder in einen Sack gewandert ist. Der Chat spielt keine Rolle mehr,
 * und damit auch nicht die Frage, ob Hypixel einen Fund für meldenswert hält.
 *
 * Zwei Dinge lassen sich für jedes Item einzeln einstellen:
 *
 * <ul>
 *   <li><b>Ob es im Kasten steht.</b> Entweder steht alles drin außer dem, was man
 *       ausblendet, oder nur das, was man angeklickt hat. Gezählt wird in beiden
 *       Fällen alles - wer die Auswahl später ändert, findet die Funde von vorhin
 *       noch vor. Ausblenden löscht nichts.</li>
 *   <li><b>Wie es zu Geld wird.</b> Sofortverkauf, Verkaufsorder oder Händler, je
 *       Item. Shards verkauft man sofort, einen Deep Sea Orb legt man in eine Order,
 *       und Enchanted Pumpkin nimmt ohnehin nur der NPC. Ohne eigene Wahl gilt die
 *       Voreinstellung des Kastens.</li>
 * </ul>
 *
 * Die Zeit läuft wie beim Sea creature tracker: Pause nach Untätigkeit, und die
 * Wartezeit seit dem letzten Fund wird dann wieder abgezogen.
 */
public final class ProfitTracker {

    private static final long SAVE_INTERVAL_MILLIS = 15_000L;

    /** Eine Zeile im Kasten: Item, Stückzahl, Wert des ganzen Stapels */
    /**
     * Eine Zeile des Kastens.
     *
     * Die Menge ist eine ganze Zahl, auch bei hochgerechneten Waren: Gecraftet wird in
     * ganzen Stücken, und was nicht für eines reicht, bleibt liegen. 400 Bones sind
     * zwei Enchanted Bones und achtzig Bones - keine zweieinhalb.
     */
    public record Row(String itemId, String name, long count, double value, boolean priced, SellMode mode) {
    }

    private static long lastTickMillis = 0L;
    private static long lastActivityMillis = 0L;
    /** Zeit seit dem letzten Fund, die noch nicht bestätigt ist - fällt bei Pause weg */
    private static long unconfirmedMillis = 0L;
    private static boolean paused = true;
    private static boolean dirty = false;
    private static long lastSaveMillis = 0L;
    /** Stand man im letzten Tick im Dungeon oder in Kuudra? Für den Augenblick, in dem man hinausgeht */
    private static boolean wasInstance = false;

    private ProfitTracker() {
    }

    public static ProfitCategory cfg() {
        return ModConfig.INSTANCE.profit;
    }

    public static boolean enabled() {
        return cfg().enabled;
    }

    public static void register() {
        ItemChanges.listen(ProfitTracker::onGains);
        // Vor dem Tick des Trackers, damit er die Antwort dieses Ticks schon hat
        InstanceClock.register();
        ClientTickEvents.END_CLIENT_TICK.register(ProfitTracker::tick);
        // Die Tage lesen, bevor das Fenster sie braucht
        ProfitLog.preload();
    }

    /** Ein Schwung Zugänge aus dem Inventar oder aus einem Sack */
    private static void onGains(Map<String, Integer> gains) {
        if (!enabled()) return;

        boolean counted = false;
        for (Map.Entry<String, Integer> entry : gains.entrySet()) {
            String itemId = entry.getKey();
            int amount = entry.getValue();
            if (itemId == null || amount <= 0) continue;
            // Nur der erste Fund einer Ware kommt ins Log. Beim Minen fällt jede
            // Sekunde etwas an - Zeile für Zeile wäre das Log nach einer Stunde
            // unlesbar, und mehr als "das hier wurde erkannt" sagt es nicht aus
            boolean first = !cfg().counts.containsKey(itemId);
            cfg().counts.merge(itemId, amount, Integer::sum);
            cfg().dayCounts.merge(itemId, amount, Integer::sum);
            cfg().totalCounts.merge(itemId, amount, Integer::sum);
            // Der Tag merkt sich, was der Fund zum Preis von jetzt wert ist - der bleibt im Log stehen. Ohne Preis kommt nichts dazu;
            // beim Abschluss des Tages gilt für so eine Ware der Preis von dann (frozenCoins)
            double unit = unitPrice(itemId, amount);
            if (unit > 0) cfg().dayCoins.merge(itemId, unit * amount, Double::sum);
            counted = true;
            // Die Namensfarbe wird nur im Augenblick des Fundes gesehen - festhalten,
            // solange sie da ist
            if (!cfg().colours.containsKey(itemId)) {
                int colour = ItemChanges.colourOf(itemId);
                if (colour != 0) cfg().colours.put(itemId, colour);
            }
            if (first) {
                ShokiMod.LOGGER.info("[Profit] first {} x{} via {}", itemId, amount, ItemChanges.lastSource());
            }
            playSound(itemId);
        }

        if (counted) {
            markActivity(ItemChanges.fensterMillis());
            dirty = true;
        }
    }

    /** So weit reicht die Gutschrift am Anfang einer Reihe höchstens zurück: Hypixel fasst die Säcke in Schüben von dreißig Sekunden zusammen */
    static final long GUTSCHRIFT_MAX_MILLIS = 30_000L;

    /**
     * Was die Uhr beim ersten Fund einer Reihe dazubekommt. Eine Sack-Meldung kommt erst, wenn die dreißig Sekunden um sind, und nennt
     * ihr Fenster ("Last 30s"): Wer anfängt zu angeln, hat da schon so lange gearbeitet, aber die Uhr stand noch. Mitten in einer Reihe
     * läuft sie ohnehin, dort gibt es nichts gutzuschreiben - sonst zählte die Zeit doppelt. Ohne laufende Uhr auch nicht.
     *
     * Aus Schiggys Aufnahme vom 09.11.: in zwölf Reihen fehlten der Uhr 18 bis 58 Sekunden am Anfang, zusammen fast ein Zehntel der Spielzeit.
     */
    static long startGutschrift(boolean pausiert, boolean uhrLaeuft, long fensterMillis, long seitLetztemFundMillis) {
        if (!pausiert || !uhrLaeuft || fensterMillis <= 0L) return 0L;
        // Nie weiter zurück als der letzte Fund: bis dahin hat die vorige Reihe die Zeit schon gezählt
        long gutschrift = Math.min(fensterMillis, GUTSCHRIFT_MAX_MILLIS);
        return seitLetztemFundMillis > 0L ? Math.min(gutschrift, seitLetztemFundMillis) : gutschrift;
    }

    /** Wann der letzte Fund kam (Epoche, 0 = noch keiner) - für die Grenze der Gutschrift */
    private static long lastFindMillis = 0L;

    /** So lange ohne Fund gilt der Tag noch als laufend. Fest, nicht einstellbar */
    private static final long DAY_PAUSE_MILLIS = 30_000L;
    private static boolean dayPaused = true;

    /**
     * Gebietswechsel: Die Uhr hält an und läuft erst beim nächsten Fund wieder an.
     * Die Wartezeit seit dem letzten Fund zählt nicht mit.
     */
    public static void pauseNow() {
        if (!paused) {
            cfg().uptimeMillis = Math.max(0L, cfg().uptimeMillis - unconfirmedMillis);
            cfg().totalUptimeMillis = Math.max(0L, cfg().totalUptimeMillis - unconfirmedMillis);
            paused = true;
            dirty = true;
        }
        unconfirmedMillis = 0L;
        lastActivityMillis = 0L;
    }

    /**
     * Läuft die Uhr dieses Laufs gerade? Im Dungeon oder in Kuudra immer: weder die Pause nach Untätigkeit noch ein Fenster im Hintergrund halten sie dort an. Sonst bis
     * {@code pauseAfter} nach dem letzten Fund, solange das Fenster vorn liegt; bei "Pause after" 0 ohne Ende. Ohne Uhr oder ohne Beginn nie.
     */
    static boolean clockActive(boolean clockRuns, long lastActivity, long now, long pauseAfter, boolean neverPause, boolean instance, boolean windowActive) {
        if (!clockRuns || lastActivity <= 0L) return false;
        return neverPause || instance || (now - lastActivity <= pauseAfter && windowActive);
    }

    /** Läuft die Uhr des Tages? Im Dungeon oder in Kuudra immer, sonst bis dreißig Sekunden nach dem letzten Fund, solange das Fenster vorn liegt */
    static boolean dayClockActive(boolean instance, long lastActivity, long now, boolean windowActive) {
        return instance || (lastActivity > 0L && now - lastActivity <= DAY_PAUSE_MILLIS && windowActive);
    }

    /** Der Lauf beginnt an der Tür von Dungeon oder Kuudra, nicht erst mit dem ersten Fund */
    private static void startInstanceRun(long now) {
        if (cfg().startedAt <= 0L) cfg().startedAt = now;
        if (cfg().totalStartedAt <= 0L) cfg().totalStartedAt = now;
        paused = false;
        dayPaused = false;
        dirty = true;
    }

    private static void markActivity(long fensterMillis) {
        long now = System.currentTimeMillis();
        if (cfg().startedAt <= 0L) cfg().startedAt = now;
        if (cfg().totalStartedAt <= 0L) cfg().totalStartedAt = now;
        // Beginn einer Reihe: die Zeit, die die Sack-Meldung zurückreicht, gehört der Uhr (siehe startGutschrift)
        long gutschrift = startGutschrift(paused, clockRuns(), fensterMillis, lastFindMillis > 0L ? now - lastFindMillis : 0L);
        if (gutschrift > 0L) {
            cfg().uptimeMillis += gutschrift;
            cfg().totalUptimeMillis += gutschrift;
        }
        lastFindMillis = now;
        lastActivityMillis = now;
        unconfirmedMillis = 0L;
        paused = false;
        dayPaused = false;
    }

    private static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        long delta = lastTickMillis == 0L ? 0L : now - lastTickMillis;
        lastTickMillis = now;

        if (!enabled()) {
            paused = true;
            wasInstance = false;
            return;
        }

        // Die Preise sollen dastehen, sobald der Kasten sichtbar ist
        if (client.player != null && com.shokiteufel.shokimod.data.GameState.Server.isSkyblock()) {
            ItemValue.BAZAAR.prefetch();
            ItemNames.prefetch();
        }

        rollDay(now);
        ProfitLog.tick(now);
        retryPendingPets(now);

        // Dungeon und Kuudra: die Uhr läuft von der Tür bis zur Truhe durch (siehe InstanceClock). Nach den Funden allein zählte sie erst ab dem ersten Stück Beute, und
        // die kommt im Dungeon am Ende: Profit/h mit den Truhen stünde auf wenigen Sekunden. Was hier läuft, ist bestätigt - nichts davon wird bei einer Pause zurückgerechnet
        boolean instance = InstanceClock.inside();
        if (instance) {
            lastActivityMillis = now;
            if (clockRuns()) {
                if (paused) startInstanceRun(now);
                unconfirmedMillis = 0L;
            }
            if (!wasInstance) ShokiMod.LOGGER.info("[Profit] in a dungeon or Kuudra - the clock runs until you leave");
        } else if (wasInstance) {
            // Hinaus: die Uhr hält an (der Gebietswechsel hat es meist schon getan); es steht nichts Unbestätigtes aus
            pauseNow();
            ShokiMod.LOGGER.info("[Profit] left the dungeon or Kuudra - the clock stops");
        }
        wasInstance = instance;

        // Bei 0 läuft die Uhr durch: kein Anhalten bei Stille, und auch nicht, wenn das
        // Fenster im Hintergrund liegt. Wer das einstellt, will eine durchlaufende Uhr
        boolean neverPause = cfg().pauseAfterSeconds <= 0;
        long pauseAfter = Math.max(5, cfg().pauseAfterSeconds) * 1000L;
        boolean active = clockActive(clockRuns(), lastActivityMillis, now, pauseAfter, neverPause, instance, client.isWindowActive());

        // Ohne Anhalten gibt es auch nichts zurückzurechnen - sonst zieht ein späteres
        // Umstellen auf "mit Pause" die ganze durchgelaufene Zeit wieder ab
        if (neverPause) unconfirmedMillis = 0L;

        if (active) {
            if (delta > 0 && delta < 5_000L) {
                cfg().uptimeMillis += delta;
                cfg().totalUptimeMillis += delta;
                unconfirmedMillis += delta;
            }
            paused = false;
        } else if (!paused) {
            // Die Wartezeit seit dem letzten Fund zählt nicht mit
            cfg().uptimeMillis = Math.max(0L, cfg().uptimeMillis - unconfirmedMillis);
            cfg().totalUptimeMillis = Math.max(0L, cfg().totalUptimeMillis - unconfirmedMillis);
            unconfirmedMillis = 0L;
            paused = true;
            dirty = true;
        }

        // Die Uhr des Tages läuft immer, auch wenn keine Zeit im Kasten steht: Sonst
        // stünde in /shoki dayprofit bei jedem Tag "0m", und die Frage "wie lange war
        // ich dran" ist genau die, für die das Fenster da ist.
        //
        // Und sie läuft anders als die des Laufs: Was nach einem Fund dazukommt, bleibt
        // stehen. Jeder Fund schenkt dem Tag bis zu dreißig Sekunden, und liegen zwei
        // Funde dichter beieinander, läuft die Uhr durch. Der Lauf rechnet die Wartezeit
        // zurück, damit Profit je Stunde nicht verwässert - der Tag will aber wissen,
        // wie lange man dran war, und ein einzelner Fund war eben keine Null.
        boolean dayActive = dayClockActive(instance, lastActivityMillis, now, client.isWindowActive());
        if (dayActive) {
            if (delta > 0 && delta < 5_000L) cfg().dayUptimeMillis += delta;
            dayPaused = false;
        } else if (!dayPaused) {
            dayPaused = true;
            dirty = true;
        }

        if (dirty && now - lastSaveMillis >= SAVE_INTERVAL_MILLIS) {
            dirty = false;
            lastSaveMillis = now;
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** Die Voreinstellung des Kastens */
    public static SellMode mode() {
        return cfg().priceMode == null ? SellMode.INSTANT_SELL : cfg().priceMode;
    }

    /** Die Verkaufsart dieses Items - eigene Wahl, sonst die Voreinstellung */
    public static SellMode modeOf(String itemId) {
        SellMode own = cfg().modes.get(itemId);
        return own == null ? mode() : own;
    }

    /** null setzt das Item auf die Voreinstellung zurück */
    public static void setMode(String itemId, SellMode mode) {
        if (mode == null) cfg().modes.remove(itemId);
        else cfg().modes.put(itemId, mode);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** Hat dieses Item eine eigene Wahl, oder folgt es dem Kasten? */
    public static boolean hasOwnMode(String itemId) {
        return cfg().modes.containsKey(itemId);
    }

    /**
     * Steht das Item im Kasten?
     *
     * Bei "Alles" zählt nur, was nicht ausgeblendet ist; bei "Nur Ausgewählte"
     * muss es angeklickt worden sein.
     */
    public static boolean shown(String itemId) {
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) return cfg().picked.contains(itemId);
        return !cfg().hidden.contains(itemId);
    }

    /**
     * Von Hand nachbessern.
     *
     * Der Kasten zeigt, was gezählt wurde - nicht, was gefallen ist. Meistens ist das
     * dasselbe, aber wenn nicht, soll man es geradeziehen können, ohne alles
     * zurückzusetzen. Unter null geht nichts; wer eine Ware auf null stellt, nimmt sie
     * aus der Liste.
     */
    /**
     * Ist das ein Köder?
     *
     * Alle enden auf _BAIT. Nur bei ihnen steht der Kasten im Minus: Verbrauchte Köder
     * sind eine Ausgabe, und sie gehört in die Rechnung - wer 600 verfischt und 200
     * gefangen hat, hat 400 Köder bezahlt.
     */
    public static boolean isBait(String itemId) {
        return itemId != null && itemId.endsWith("_BAIT");
    }

    /**
     * Darf diese Ware unter null stehen?
     *
     * Köder und Leichen-Schlüssel: beides ist Geld, das ausgegeben wurde. Der Kasten zeigt
     * dann das Minus, statt es zu verschweigen.
     */
    public static boolean mayBeNegative(String itemId) {
        return isBait(itemId) || "PORTABLE_CAMPFIRE".equals(itemId) || com.shokiteufel.shokimod.scanner.CorpseKeys.isKey(itemId)
                || CHEST_COINS.equals(itemId) || SPAWN_COINS.equals(itemId) || "DUNGEON_CHEST_KEY".equals(itemId);
    }

    /**
     * Die Coins, die eine Belohnungstruhe gekostet hat, als Posten im Kasten.
     *
     * Kein Gegenstand, sondern Geld: Ein Stück ist ein Coin, und die Menge steht im Minus.
     */
    public static final String CHEST_COINS = "SHOKI_CHEST_COINS";
    /**
     * Die Coins, die der Start eines Slayer-Bosses gekostet hat: ein Stück ist ein Coin.
     *
     * Steht im Kasten als eigene Zeile "Spawn cost", nicht unter "Negative", und fehlt, solange
     * im gezeigten Zeitraum nichts bezahlt wurde.
     */
    public static final String SPAWN_COINS = "SHOKI_SPAWN_COINS";

    /**
     * Eine geöffnete Belohnungstruhe: Beute dazu, Kosten und Schlüssel weg.
     *
     * @param loot  Kennung -> Menge, wie sie in der Truhe lag
     * @param coins was die Truhe in Coins kostet, 0 wenn nichts
     * @param keyId der Schlüssel, den sie braucht, oder null
     */
    public static void chestOpened(Map<String, Integer> loot, long coins, String keyId) {
        if (!enabled()) return;
        if (cfg().countChestLoot) {
            for (Map.Entry<String, Integer> entry : loot.entrySet()) {
                adjust(entry.getKey(), entry.getValue());
            }
        }
        if (cfg().countChestCost && coins > 0) {
            adjust(CHEST_COINS, (int) Math.min(Integer.MAX_VALUE, coins) * -1);
        }
        // Nur ein Schlüssel mit Preis: Ohne Preisliste stünde er als Posten ohne Wert da
        if (cfg().countChestKey && keyId != null && ItemValue.trackedUnitPrice(keyId, SellMode.INSTANT_SELL) > 0) {
            adjust(keyId, -1);
        }
    }

    /**
     * Ein verbrauchter Leichen-Schlüssel: als Ausgabe in den Kasten.
     *
     * Gezählt wird, was beim Öffnen einer Leiche aus dem Inventar verschwindet. Der
     * Schlüssel steht danach mit negativer Menge da und kostet seinen Preis - wie bei
     * SkyHanni, wo jede geplünderte Leiche den Schlüssel ihrer Sorte abzieht.
     */
    /** Rechnet der Tracker die Schlüssel als Kosten? */
    public static boolean keysCounted() {
        return cfg().countCorpseKeys;
    }

    /** Ein Portable Campfire im Schacht aufgestellt: einmal als Ausgabe in den Kasten */
    public static void campfirePlaced() {
        if (!enabled()) return;
        adjust("PORTABLE_CAMPFIRE", -1);
        ShokiMod.LOGGER.info("[Profit] portable campfire placed -1");
    }

    /** "Resourceful" hat den Schlüssel gerettet: die Ausgabe wieder streichen */
    public static void keyRefunded(String keyId, int amount) {
        if (!enabled() || !cfg().countCorpseKeys || amount <= 0) return;
        adjust(keyId, amount);
        ShokiMod.LOGGER.info("[Profit] corpse key saved by Resourceful: {} +{}", keyId, amount);
    }

    public static void keySpent(String keyId, int amount) {
        if (!enabled() || !cfg().countCorpseKeys || amount <= 0) return;
        adjust(keyId, -amount);
        ShokiMod.LOGGER.info("[Profit] corpse key used: {} -{}", keyId, amount);
    }

    /**
     * Der Wert des Tages folgt einer Änderung von Hand.
     *
     * Was weniger wird, schrumpft anteilig: Wer 30 von 100 abzieht, weil falsch gezählt, nimmt dem Tag 30 Prozent seines
     * Werts - zum Preis von damals, nicht zu dem von jetzt. Was dazukommt, kommt zum Preis von jetzt dazu, wie ein Fund.
     */
    private static void bookDayCoins(String itemId, int before, int after) {
        if (after == 0) {
            cfg().dayCoins.remove(itemId);
            return;
        }
        boolean shrinks = before != 0 && Integer.signum(before) == Integer.signum(after) && Math.abs(after) < Math.abs(before);
        if (shrinks) {
            Double old = cfg().dayCoins.get(itemId);
            if (old != null) cfg().dayCoins.put(itemId, old * after / before);
            return;
        }
        double unit = unitPrice(itemId, after - before);
        if (unit > 0) cfg().dayCoins.merge(itemId, unit * (after - before), Double::sum);
    }

    /**
     * Was der Tag zu den Preisen seiner Funde wert ist, in ganzen Coins je Ware.
     *
     * Eine Ware, zu der beim Fund kein Preis bekannt war, bekommt den von jetzt - ist auch der unbekannt, bleibt sie ohne Eintrag
     * und wird später wie bisher mit dem Preis des Tages bewertet, an dem man hinsieht.
     */
    public static Map<String, Long> frozenCoins(Map<String, Integer> counts, Map<String, Double> dayCoins) {
        Map<String, Long> out = new java.util.HashMap<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (count == 0) continue;
            Double known = dayCoins.get(entry.getKey());
            if (known != null) {
                out.put(entry.getKey(), Math.round(known));
                continue;
            }
            double unit = unitPrice(entry.getKey(), count);
            if (unit > 0) out.put(entry.getKey(), Math.round(unit * count));
        }
        return out;
    }

    /** Dasselbe für alte Tage ohne eigene Preise: alles zum Preis von jetzt */
    public static Map<String, Long> frozenFromNow(Map<String, Integer> counts) {
        return frozenCoins(counts, Map.of());
    }

    public static void adjust(String itemId, int delta) {
        if (itemId == null || delta == 0) return;

        int updated = adjustQuiet(itemId, delta);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} {} by hand -> {}", delta > 0 ? "+" + delta : delta,
                itemId, Math.max(0, updated));
    }

    /**
     * Die Zähler aller drei Zeiträume um {@code delta} ändern - ohne zu speichern, zu protokollieren oder die Zeilen zu verwerfen.
     *
     * In allen drei Zeiträumen: Was hier falsch gezählt wurde, war auch im Tag und im Gesamtstand falsch. Nur der angezeigte zu korrigieren
     * hiesse, den Fehler in den anderen beiden stehen zu lassen.
     *
     * @return der neue Stand des gerade angezeigten Zeitraums (kann unter null liegen, wo die Ware nicht negativ sein darf)
     */
    private static int adjustQuiet(String itemId, int delta) {
        int updated = 0;
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            Integer vorher = zaehler.get(itemId);
            int neu = (vorher == null ? 0 : vorher) + delta;
            if (zaehler == activeCounts()) updated = neu;
            // Ein Köder darf unter null: Er ist Geld, das ausgegeben wurde, und der
            // Kasten zeigt dann das Minus, statt es zu verschweigen. Alles andere gibt
            // es nicht in negativer Menge - da wäre es ein Zählfehler
            boolean bleibt = neu > 0 || (neu < 0 && mayBeNegative(itemId));
            if (bleibt) zaehler.put(itemId, neu);
            else zaehler.remove(itemId);
            if (zaehler == cfg().dayCounts) bookDayCoins(itemId, vorher == null ? 0 : vorher, bleibt ? neu : 0);
        }
        return updated;
    }

    /**
     * Rohware abziehen, die der Compactor in den Säcken zu Enchanted verdichtet hat (siehe {@code Verdichtung}): Das Enchanted-Stück
     * steht als Fund im Kasten, die Rohware, aus der es wurde, hört auf, dort zu stehen. Ohne diesen Abzug stünde dieselbe Kohle zweimal da
     * (User 19.11.: Coal x835k neben Enchanted Coal x4.441) - und ohne das Enchanted-Stück zeigte der Kasten Ware, die gar nicht mehr im Sack
     * liegt (User 19.11. abends: "jetzt steht nicht mal mehr Enchanted Coal im Tracker, dabei wird das normale immer in Enchanted umgewandelt").
     *
     * Wie jede Korrektur ({@link #adjust}) in allen drei Zeiträumen, aber ohne bei jeder Sack-Meldung die Config zu schreiben: Die Zählung
     * speichert im Takt. Unter null geht keine Ware - die Rohware kann aus der Zeit vor dem letzten Reset stammen.
     *
     * @param abzug Kennung und Menge, die abgeht (positive Zahlen)
     */
    public static void deduct(Map<String, Integer> abzug) {
        if (abzug == null || abzug.isEmpty() || !enabled()) return;
        for (Map.Entry<String, Integer> e : abzug.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            adjustQuiet(e.getKey(), -e.getValue());
        }
        invalidateRows();
        dirty = true;
        ShokiMod.LOGGER.info("[Profit] raw items the Compactor used up, taken off: {}", abzug);
    }

    /**
     * Ein Stapel aus dem Inventar, von Hand in den Tracker genommen ("Add" im Kasten, siehe InventoryPick).
     *
     * Gebucht wie jede Nachbesserung ({@link #adjust}: in allen drei Zeiträumen) - und sichtbar gemacht: Bei "Only picked" muss die
     * Ware angeklickt sein, bei "Everything but hidden" darf sie nicht ausgeblendet sein. Wer sie eben ausdrücklich aufnimmt, will sie
     * im Kasten sehen.
     */
    public static void takeIn(String itemId, int amount) {
        if (itemId == null || amount <= 0) return;
        adjust(itemId, amount);
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
            if (!cfg().picked.contains(itemId)) cfg().picked.add(itemId);
        } else {
            cfg().hidden.remove(itemId);
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** Der Klick in der Liste: aus wird an, an wird aus - in beiden Betriebsarten */
    public static void toggle(String itemId) {
        if (itemId == null) return;
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
            if (!cfg().picked.remove(itemId)) cfg().picked.add(itemId);
        } else {
            if (!cfg().hidden.remove(itemId)) cfg().hidden.add(itemId);
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** Alle Kennungen, die seit dem Reset dazugekommen sind - auch die ausgeblendeten */
    public static List<String> seen() {
        return new ArrayList<>(activeCounts().keySet());
    }

    public static int countOf(String itemId) {
        Integer count = activeCounts().get(itemId);
        return count == null ? 0 : count;
    }

    /** Der Name, wie ihn das Spiel schreibt - sonst aus der Kennung gebildet */
    public static String nameOf(String itemId) {
        if (ItemChanges.UNGEKLAERT.equals(itemId)) return "Unresolved sack items";
        if (CHEST_COINS.equals(itemId)) return "Chest cost (coins)";
        if (SPAWN_COINS.equals(itemId)) return "Spawn cost (coins)";
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            // Ohne die Seltenheit im Namen: Die steht in der Farbe der Zeile, so wie im
            // Spiel auch - "[Lvl 100] Ender Dragon" in Gold sagt beides auf einmal
            String pet = ItemNames.shortName(maxed.group("pet"));
            int klammer = pet.lastIndexOf(" (");
            if (klammer > 0 && pet.endsWith(")")) pet = pet.substring(0, klammer);
            return "[Lvl " + maxed.group("level") + "] " + pet;
        }
        return ItemNames.shortName(itemId);
    }

    /**
     * Ein Pet auf Höchststufe: "ENDER_DRAGON;4+100".
     *
     * Das Plus ist keine Erfindung für diesen Kasten - so schreibt es Feesh auch, und
     * zwei Mods, die dieselbe Ware gleich benennen, ersparen dem nächsten Leser eine
     * Übersetzung. Vor dem Plus steht die gewöhnliche Pet-Kennung, dahinter die Stufe.
     */
    private static final Pattern MAXED_PET = Pattern.compile(
            "^(?<pet>[A-Z_]+;(?<tier>[0-5]))\\+(?<level>100|200)$");

    /**
     * "Your Ender Dragon leveled up to level 100!"
     *
     * Ein Pet, das die Höchststufe erreicht, ist der Ertrag vieler Stunden - und im
     * Kasten stand davon bisher nichts, weil nie etwas ins Inventar fiel. Gezählt wird
     * es mit dem Preis, den ein fertiges Exemplar gerade kostet; die Stufen darunter
     * zählen nicht, sonst stünde dasselbe Pet hundertmal da.
     *
     * Die Seltenheit steht in der Farbe des Namens - anders ist sie aus der Zeile nicht
     * zu holen, und ohne sie wäre ein legendärer Drache so viel wert wie ein epischer.
     */
    private static final Pattern LEVEL_UP = Pattern.compile(
            "^Your (?<pet>.+?) leveled up to level (?<level>\\d+)!$");

    public static void onChatMessage(String formatted, String plain) {
        // Kein Blick auf den Schalter des Kastens: Die Einblendung bei einem fertigen
        // Pet hängt nicht am Tracker - wer ihn aus hat, will sie trotzdem sehen
        if (plain == null) return;

        Matcher matcher = LEVEL_UP.matcher(plain.trim());
        if (!matcher.matches()) return;

        int level;
        try {
            level = Integer.parseInt(matcher.group("level"));
        } catch (NumberFormatException e) {
            return;
        }
        // Unter hundert ist kein Pet fertig, und darüber gibt es nur die drei Drachen
        if (level != 100 && level != 200) return;

        String name = matcher.group("pet").trim();
        String petId = name.toUpperCase(Locale.ROOT).replace(' ', '_').replaceAll("[^A-Z_]", "");
        notePetLevel(petId, rarityOf(String.valueOf(tierFromColour(formatted, name))), level);
    }

    /**
     * Ein Pet hat eine Stufe erreicht - zählt es?
     *
     * Nur auf seiner eigenen Höchststufe. Die liegt bei hundert, außer bei Golden,
     * Jade und Rose Dragon: Die gehen bis zweihundert, und ein Golden Dragon auf hundert
     * ist nicht fertig, sondern halb fertig. Welche Stufe die letzte ist, steht in
     * denselben Zahlen, aus denen auch der Pet-Gewinn rechnet - eine Liste der drei
     * Drachen im Code wäre beim vierten falsch.
     *
     * Sind die Zahlen noch nicht da, wird die Meldung vorgemerkt und beim nächsten Takt
     * erneut geprüft: Ein Pet erreicht seine Höchststufe einmal, das darf nicht an
     * einer Datei hängenbleiben, die gerade geholt wird.
     */
    private static void notePetLevel(String petId, String rarity, int level) {
        PetLevels.Table table = PetLevels.tableFor(petId, rarity);
        if (table == null) {
            pendingPets.add(new PendingPet(petId, rarity, level, System.currentTimeMillis()));
            ShokiMod.LOGGER.info("[Profit] {} reached {} - waiting for the pet levels", petId, level);
            return;
        }
        if (level != table.maxLevel()) return;
        petMaxed(petId, rarity, level);
    }

    /**
     * Ein Pet ist auf seiner Höchststufe angekommen.
     *
     * Zwei Dinge, die nicht zusammengehören: Die Einblendung gilt immer, der Eintrag
     * im Kasten nur, wenn der Kasten läuft.
     */
    private static void petMaxed(String petId, String rarity, int level) {
        PetMaxAlert.show(petId, rarity, level);
        if (!enabled()) return;

        String itemId = petId + ";" + tierOf(rarity) + "+" + level;
        adjust(itemId, 1);
        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" counts in the tracker.").withStyle(ChatFormatting.YELLOW)));
    }

    /** Eine Meldung, die auf die Stufen-Zahlen wartet */
    private record PendingPet(String petId, String rarity, int level, long at) {
    }

    private static final List<PendingPet> pendingPets = new ArrayList<>();
    /** So lange wird auf die Zahlen gewartet, danach ist die Meldung verfallen */
    private static final long PENDING_MILLIS = 60_000L;

    /** Vorgemerkte Meldungen erneut prüfen, sobald die Zahlen da sind */
    private static void retryPendingPets(long now) {
        if (pendingPets.isEmpty()) return;

        for (PendingPet warte : new ArrayList<>(pendingPets)) {
            PetLevels.Table table = PetLevels.tableFor(warte.petId(), warte.rarity());
            if (table == null) {
                if (now - warte.at() > PENDING_MILLIS) {
                    pendingPets.remove(warte);
                    ShokiMod.LOGGER.info("[Profit] gave up on {} - no pet levels", warte.petId());
                }
                continue;
            }
            pendingPets.remove(warte);
            if (warte.level() != table.maxLevel()) continue;
            petMaxed(warte.petId(), warte.rarity(), warte.level());
        }
    }

    /** Die Ziffer einer Seltenheit, wie sie in der Pet-Kennung steht */
    private static int tierOf(String rarity) {
        return switch (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> 1;
            case "RARE" -> 2;
            case "EPIC" -> 3;
            case "LEGENDARY" -> 4;
            case "MYTHIC" -> 5;
            default -> 0;
        };
    }

    /** Die Seltenheit hinter der Ziffer einer Pet-Kennung */
    private static String rarityOf(String tier) {
        return switch (tier) {
            case "1" -> "UNCOMMON";
            case "2" -> "RARE";
            case "3" -> "EPIC";
            case "4" -> "LEGENDARY";
            case "5" -> "MYTHIC";
            default -> "COMMON";
        };
    }

    /**
     * Die Seltenheit aus der Farbe vor dem Pet-Namen.
     *
     * Hypixel färbt den Namen nach Seltenheit - grün, blau, lila, gold, hellviolett.
     * Steht dort nichts (weil die Zeile schon entfärbt ankam), gilt legendär: Das ist
     * die häufigste Stufe eines Pets, das jemand bis hundert spielt.
     */
    private static int tierFromColour(String formatted, String name) {
        if (formatted != null) {
            int at = formatted.indexOf(name);
            if (at > 1) {
                char code = formatted.charAt(at - 1);
                int tier = switch (code) {
                    case 'f' -> 0;
                    case 'a' -> 1;
                    case '9' -> 2;
                    case '5' -> 3;
                    case '6' -> 4;
                    case 'd' -> 5;
                    default -> -1;
                };
                if (tier >= 0) return tier;
            }
        }
        return 4;
    }

    /**
     * Die Farbe, in der der Name steht - die Seltenheit des Items.
     *
     * Was Hypixels Item-Liste kennt, bekommt die Farbe seiner Seltenheit - und ohne Seltenheit in der Liste ist es gewöhnlich, also weiß.
     * Nur was die Liste gar nicht kennt (Shards, Bücher, Runen ...), nimmt die Farbe, die beim Fund am Gegenstand selbst zu sehen war, oder die
     * dieser Sitzung; wer in keiner steht, bleibt weiß.
     *
     * Bis 2.4.1 stand die gemerkte Farbe vorn: Der Tracker merkte die erste Farbe, die er an einem Gegenstand sah, und das konnte ein Menü sein, das
     * Namen nach eigenem Geschmack färbt - Gold Ingot stand in Cyan (Divine), Enchanted Gold Ingot in Rot, Enchanted Coal und Enchanted Iron ebenso
     * (User 20.11.), obwohl die Liste sie als gewöhnlich und ungewöhnlich führt.
     */
    public static int colourOf(String itemId) {
        // Ein fertiges Pet trägt seine Seltenheit in der Kennung - die Item-Liste kennt
        // die Kennung nicht, die Farbe der Zeile soll sie trotzdem zeigen
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            int farbe = SkyBlockItems.rarityColour(rarityOf(maxed.group("tier")));
            if (farbe != 0) return farbe;
        }

        // Farben sind Divine, und das steht in keiner Liste: Hypixels Item-Liste kennt
        // keinen einzigen Divine-Eintrag, und im Inventar sieht die Mod eine Farbe nie -
        // sie kommt über die Chatzeile. Ohne diese Zeile stünde ein 200-Millionen-Fund
        // in Weiß zwischen den Knochen
        if (itemId != null && itemId.startsWith("DYE_")) return SkyBlockItems.rarityColour("DIVINE");

        return farbeAus(ItemNames.displayName(itemId) != null, ItemNames.tier(itemId), cfg().colours.get(itemId), ItemChanges.colourOf(itemId));
    }

    /**
     * Die Entscheidung, nach den vier Auskünften - ohne Spiel nachrechenbar.
     *
     * @param inListe     kennt Hypixels Item-Liste diese Kennung?
     * @param tier        ihre Seltenheit aus der Liste, oder null
     * @param gespeichert die beim Fund gemerkte Farbe, oder null
     * @param beobachtet  die in dieser Sitzung am Gegenstand gesehene Farbe, oder 0
     */
    static int farbeAus(boolean inListe, String tier, Integer gespeichert, int beobachtet) {
        // Die Liste zuerst: Hypixels eigene Seltenheit. Eine, die kein Farbwort ist (UNOBTAINABLE), sagt der Zeile nichts
        int ausListe = SkyBlockItems.rarityColour(tier);
        if (ausListe != 0) return ausListe;
        // In der Liste ohne Seltenheit: gewöhnliches Zeug, weiß - egal, in welcher Farbe ein Menü den Namen gerade schreibt
        if (inListe && tier == null) return 0xFFFFFFFF;
        // Was die Liste nicht kennt: die gemerkte Farbe, dann die gesehene
        if (gespeichert != null && gespeichert != 0) return gespeichert;
        if (beobachtet != 0) return beobachtet;
        return 0xFFFFFFFF;
    }

    /** Der Klang zu einer Ware, oder "" */
    public static String soundOf(String itemId) {
        String name = cfg().sounds.get(itemId);
        return name == null ? "" : name;
    }

    /** Einen Klang festlegen. Leer nimmt ihn wieder weg */
    public static void setSound(String itemId, String fileName) {
        if (itemId == null) return;
        if (fileName == null || fileName.isBlank()) cfg().sounds.remove(itemId);
        else cfg().sounds.put(itemId, fileName);
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Den Klang einer Ware spielen, höchstens einmal je Sekunde.
     *
     * Wer in einem Sack-Schwung dreihundert Stück bekommt, hört sonst dreihundertmal
     * denselben Ton übereinander. Die Sperre gilt je Ware: Zwei verschiedene Funde im
     * selben Augenblick dürfen beide klingen.
     */
    private static void playSound(String itemId) {
        String datei = soundOf(itemId);
        if (datei.isEmpty()) return;

        long now = System.currentTimeMillis();
        Long zuletzt = lastSound.get(itemId);
        if (zuletzt != null && now - zuletzt < SOUND_GAP_MILLIS) return;

        lastSound.put(itemId, now);
        com.shokiteufel.shokimod.util.CustomSoundPlayer.play(datei,
                com.shokiteufel.shokimod.util.AlertVolume.factor(), itemId);
    }

    /** Wann eine Ware zuletzt geklungen hat */
    private static final Map<String, Long> lastSound = new java.util.HashMap<>();
    private static final long SOUND_GAP_MILLIS = 1_000L;

    /** Der selbst eingetragene Preis je Stück, oder 0 */
    public static double customPrice(String itemId) {
        Double own = cfg().customPrices.get(itemId);
        return own == null || own <= 0 ? 0 : own;
    }

    /**
     * 0 oder weniger löscht den Eintrag wieder.
     *
     * Geschrieben wird hier nicht: Das Feld meldet jeden Tastendruck, und die Config
     * bei jedem Buchstaben auf die Platte zu legen wäre ein Dutzend Schreibvorgänge
     * je Zahl. Der Wert gilt sofort, gespeichert wird beim Schließen des Fensters.
     */
    public static void setCustomPrice(String itemId, double coins) {
        if (itemId == null) return;
        if (coins > 0) cfg().customPrices.put(itemId, coins);
        else cfg().customPrices.remove(itemId);
        invalidateRows();
    }

    /**
     * Was ein Stück bringt, oder -1 wenn es dazu keine Zahl gibt.
     *
     * Der eigene Preis geht vor - aber nur, wenn einer eingetragen ist. Wer Custom
     * wählt und das Feld leer lässt, sieht weiter den Marktpreis statt einer Null.
     */
    public static double unitPrice(String itemId) {
        return unitPrice(itemId, 1);
    }

    /**
     * Wie {@link #unitPrice(String)}, je Stück im Mittel für {@code amount} Stück: Beim Sofortverkauf reicht der höchste Auftrag nur für seine Menge, der Rest geht an billigere.
     * Eine Menge unter null (Verbrauch) zählt mit ihrem Betrag.
     */
    public static double unitPrice(String itemId, long amount) {
        if (CHEST_COINS.equals(itemId) || SPAWN_COINS.equals(itemId)) return 1.0;
        // Die abgeschnittene Menge einer Sack-Meldung, die keine Zeile belegt: unbekannte Ware, kein Preis (steht ohne Wert im Kasten)
        if (ItemChanges.UNGEKLAERT.equals(itemId)) return -1;
        if (modeOf(itemId) == SellMode.CUSTOM) {
            double own = customPrice(itemId);
            if (own > 0) return own;
        }

        // Ein verbrauchter Köder kostet, was ein neuer im Sofortkauf kostet (User 10.12.: "Köder als Insta-Buy-Preis rechnen"): Der Sofortverkauf ist bei ihnen fast nichts
        // (Rare Bait 0,9 Coins gegen rund 3.000 im Sofortkauf), und verbraucht wird, was man ersetzen muss. Ohne Preis im Basar gilt der übliche Weg
        if (valueAtBuyPrice(itemId, amount, hasOwnMode(itemId))) {
            double buy = ItemValue.instantBuyPrice(itemId);
            if (buy > 0) return buy;
        }

        // Ein fertiges Pet steht in keiner Preisliste unter dieser Kennung - sein Preis
        // kommt aus derselben Auswertung, die auch /shoki petprofit füllt
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            String rarity = rarityOf(maxed.group("tier"));
            String pet = maxed.group("pet");
            String art = pet.substring(0, pet.indexOf(';'));
            long preis = com.shokiteufel.shokimod.util.PetProfitData.maxedPrice(
                    art, rarity, Integer.parseInt(maxed.group("level")));
            // Die Liste kennt nur eine Auswahl an fertigen Pets. Fehlt das hier, steht es trotzdem
            // in den Auktionspreisen: LVL_100_MYTHIC_ENDERMITE
            if (preis <= 0) {
                preis = Math.round(auctionPet(art, rarity, maxed.group("level")));
                if (preis <= 0) return -1;
            }

            // Abgezogen wird, was ein frisch geschlüpftes Tier derselben Art kostet.
            //
            // Das Einser war schon da, bevor es hochgezogen wurde - oft steht es sogar
            // selbst im Kasten, weil es als Fund hereinkam. Stünde hier der volle Preis
            // des fertigen Tiers, wäre derselbe Wert zweimal gezählt. Angewachsen ist
            // allein der Unterschied, und das ist die Zahl, auf die es ankommt.
            //
            // Kennt die Liste keinen Einstiegspreis, bleibt es beim vollen - lieber eine
            // zu hohe Zahl als gar keine
            long einser = com.shokiteufel.shokimod.util.PetProfitData.freshPrice(art, rarity);
            if (einser <= 0) einser = Math.round(auctionPet(art, rarity, "1"));
            return einser > 0 && einser < preis ? preis - einser : preis;
        }
        return ItemValue.trackedUnitPrice(itemId, modeOf(itemId), Math.abs(amount));
    }

    /**
     * Rein: Zählt diese Menge zum Preis des Sofortkaufs? Ja bei Verbrauch (Menge unter null) eines Köders ({@link #isBait}) - nur, wenn der User dem Item keine eigene Verkaufsart
     * gegeben hat: Sell Order, NPC Sell und Custom aus der Items-Liste bleiben, wie eingestellt. Ein gefundener Köder (Menge über null) zählt zum Verkaufspreis.
     */
    static boolean valueAtBuyPrice(String itemId, long amount, boolean ownMode) {
        return amount < 0 && isBait(itemId) && !ownMode;
    }

    /** Der niedrigste Auktionspreis eines Pets: LVL_<Stufe>_<SELTENHEIT>_<ART>, oder -1 */
    private static double auctionPet(String art, String rarity, String level) {
        if (art == null || rarity == null) return -1;
        String key = "LVL_" + level + "_" + rarity.toUpperCase(Locale.ROOT) + "_" + art.toUpperCase(Locale.ROOT);
        return ItemValue.unitPrice(List.of(key), SellMode.INSTANT_SELL);
    }

    /**
     * Der Zählstand des Zeitraums, der gerade im Kasten steht.
     *
     * Gezählt wird immer in allen dreien; die Ansicht sucht nur aus, welcher davon
     * angezeigt, nachgebessert und zurückgesetzt wird.
     */
    public static Map<String, Integer> activeCounts() {
        return switch (view()) {
            case DAY -> cfg().dayCounts;
            case TOTAL -> cfg().totalCounts;
            case SESSION -> cfg().counts;
        };
    }

    public static ModConfig.ProfitView view() {
        return cfg().view == null ? ModConfig.ProfitView.SESSION : cfg().view;
    }

    /**
     * Die abgeschlossenen Tage, neuester zuerst.
     *
     * Der laufende Tag steht nicht darin - der steht im Kasten. Wer ihn hier auch sehen
     * will, bekommt ihn vom Fenster vorangestellt.
     */
    public static List<ModConfig.DayRecord> history() {
        return ProfitLog.days();
    }

    /**
     * Was ein abgeschlossener Tag wert war: zu den Preisen von damals, wo das Log sie führt.
     *
     * Eine Ware ohne festgehaltenen Preis (kein Preis bekannt, als der Tag endete) zählt mit dem von heute, so wie vor dem Log
     * alle Tage.
     */
    public static double worthOf(ModConfig.DayRecord tag) {
        if (tag == null) return 0;

        double sum = 0;
        for (Map.Entry<String, Integer> entry : tag.counts.entrySet()) {
            sum += worthOf(tag, entry.getKey(), entry.getValue() == null ? 0 : entry.getValue());
        }
        return sum;
    }

    /** Der Wert einer Ware an diesem Tag: der festgehaltene, sonst der von heute (0, wenn auch der fehlt) */
    public static double worthOf(ModConfig.DayRecord tag, String itemId, int count) {
        if (tag == null || count == 0) return 0;
        Long frozen = tag.coins.get(itemId);
        if (frozen != null) return frozen;
        double unit = unitPrice(itemId, count);
        return unit > 0 ? unit * count : 0;
    }

    /** Der Klick auf die Überschrift: Lauf, Tag, alles, wieder Lauf */
    public static void cycleView() {
        ModConfig.ProfitView[] alle = ModConfig.ProfitView.values();
        cfg().view = alle[(view().ordinal() + 1) % alle.length];
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Die zuletzt berechneten Zeilen, kurz gemerkt.
     *
     * Der Kasten wird viermal je Sekunde neu gebaut und fragt dafür mehrfach nach den Zeilen - und jede Frage
     * ging durch alle gezählten Waren, mit Preis, Name und Sortierung je Ware. Im Gesamtstand sind das nicht
     * zwanzig, sondern oft Tausende: alles, was je ins Inventar kam. Das kostete bei jedem Bau Millisekunden auf
     * dem Zeichenfaden und zeigte sich als Ruckeln, sobald der Kasten auf "Total" stand.
     *
     * Eine Sekunde ist genug: Neue Funde und Preise kommen von selbst nicht schneller an, und jede Änderung von
     * Hand (Auswahl, Verkaufsart, eigener Preis, Hochrechnen, Nachbessern, Reset) leert den Merker sofort.
     */
    private static volatile List<Row> rowsMemo = null;
    private static volatile long rowsMemoAt = 0L;
    private static volatile ModConfig.ProfitView rowsMemoView = null;
    private static final long ROWS_MEMO_MILLIS = 1_000L;

    /** Nach einer Änderung von Hand stimmen die gemerkten Zeilen nicht mehr */
    public static void invalidateRows() {
        rowsMemo = null;
    }

    /** Alle sichtbaren Zeilen, wertvollste zuerst. Eine Kopie: Wer sie kürzt oder sortiert, ändert den Merker nicht */
    public static List<Row> rows() {
        long now = System.currentTimeMillis();
        ModConfig.ProfitView view = view();
        List<Row> memo = rowsMemo;
        if (memo != null && rowsMemoView == view && now - rowsMemoAt < ROWS_MEMO_MILLIS) {
            return new ArrayList<>(memo);
        }
        List<Row> fresh = computeRows();
        rowsMemoView = view;
        rowsMemoAt = now;
        rowsMemo = fresh;
        return new ArrayList<>(fresh);
    }

    private static List<Row> computeRows() {
        // Die Auswahl einmal als Menge: shown() sucht in einer Liste, und das bei jeder Ware - bei Tausenden
        // Waren und Hunderten ausgeblendeten wären das Hunderttausende Vergleiche je Berechnung
        boolean pickedOnly = cfg().selection == ModConfig.ProfitSelection.PICKED;
        java.util.Set<String> listed = new java.util.HashSet<>(pickedOnly ? cfg().picked : cfg().hidden);
        Map<String, Long> mengen = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : activeCounts().entrySet()) {
            String itemId = entry.getKey();
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (itemId != null && (count > 0 || (count < 0 && mayBeNegative(itemId)))) {
                mengen.merge(itemId, (long) count, Long::sum);
            }
        }
        craftUp(mengen);

        List<Row> out = new ArrayList<>();
        for (Map.Entry<String, Long> entry : mengen.entrySet()) {
            String itemId = entry.getKey();
            long count = entry.getValue();
            if (count == 0 || (count < 0 && !mayBeNegative(itemId))) continue;
            if (pickedOnly != listed.contains(itemId)) continue;

            double unit = unitPrice(itemId, count);
            out.add(new Row(itemId, nameOf(itemId), count, unit > 0 ? unit * count : 0,
                    unit > 0, modeOf(itemId)));
        }
        out.sort(Comparator.comparingDouble(Row::value).reversed().thenComparing(Row::name));
        return out;
    }

    /**
     * Zusammenlegen, was hochgerechnet werden soll - in ganzen Stücken.
     *
     * Gecraftet wird nicht in Bruchteilen: Aus 400 Bones werden zwei Enchanted Bones,
     * und die achtzig, die übrig bleiben, stehen weiter als Bones da. Erst wenn wieder
     * 160 zusammen sind, wandern sie eine Stufe höher.
     *
     * Mehrere Durchgänge, weil Stufen aufeinander folgen können: Magmafish werden zu
     * Silbernen, und die Silbernen - eigene und gerade entstandene - zu Goldenen. Fünf
     * Durchgänge sind mehr als jede Kette im Spiel lang ist und enden trotzdem.
     */
    private static void craftUp(Map<String, Long> mengen) {
        for (int runde = 0; runde < 5; runde++) {
            boolean etwasGetan = false;
            for (String itemId : new ArrayList<>(mengen.keySet())) {
                String ziel = effectiveTarget(itemId);
                if (ziel == null) continue;

                // Stufe für Stufe bis zum eingestellten Ziel, nicht in einem Sprung:
                // Wer bis zum Block rechnet, sieht die übrigen Enchanted Bones auch als
                // Enchanted Bones - und nicht wieder als 320 lose Bones
                String unten = itemId;
                for (CollectionData.Step stufe : CollectionData.chain(itemId, ziel)) {
                    long vorrat = mengen.getOrDefault(unten, 0L);
                    long ganze = vorrat / Math.max(1, stufe.perStep());
                    if (ganze > 0) {
                        mengen.put(unten, vorrat - ganze * stufe.perStep());
                        mengen.merge(stufe.itemId(), ganze, Long::sum);
                        etwasGetan = true;
                    }
                    unten = stufe.itemId();
                }
            }
            if (!etwasGetan) return;
        }
    }

    private record Inherited(String target, long at) {
    }

    private static final Map<String, Inherited> inheritedMemo = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long INHERIT_MEMO_MILLIS = 3_000L;

    /**
     * Das Ziel, das eine Ware von einer Stufe über sich erbt.
     *
     * Wer Enchanted Sunflower auf Compacted stellt, meint die ganze Familie: Auch die
     * Sunflower darunter soll in Compacted aufgehen - sonst blieben 159 von 160 lose
     * Sunflowers im Kasten stehen, die ohne den Zwischenschritt nie dorthin kämen. Die
     * eigene Einstellung einer Ware geht immer vor; vererbt wird nur, wo keine steht.
     *
     * Kurz gemerkt, weil das Bild das mehrmals je Sekunde fragt und die Stufenliste
     * nicht billig ist.
     */
    public static String inheritedTarget(String itemId) {
        if (itemId == null || cfg().countAs.isEmpty() || countAsOf(itemId) != null) return null;
        long now = System.currentTimeMillis();
        Inherited memo = inheritedMemo.get(itemId);
        if (memo != null && now - memo.at() < INHERIT_MEMO_MILLIS) return memo.target();

        String found = null;
        for (String stufe : upgradeTiers(itemId)) {
            String ziel = countAsOf(stufe);
            if (ziel != null) {
                found = ziel;
                break;
            }
        }
        inheritedMemo.put(itemId, new Inherited(found, now));
        return found;
    }

    /** Das eigene Ziel einer Ware, sonst das geerbte */
    public static String effectiveTarget(String itemId) {
        String own = countAsOf(itemId);
        return own != null ? own : inheritedTarget(itemId);
    }

    /**
     * Als welche Ware eine gefundene gezählt wird, oder null.
     *
     * Solange die Umrechnung noch nicht da ist - der Bauplan wird im Hintergrund geholt -
     * bleibt die Ware, was sie ist. Lieber eine Zeile zu viel als eine falsche Zahl.
     */
    public static String countAsOf(String itemId) {
        String ziel = cfg().countAs.get(itemId);
        return ziel == null || ziel.isBlank() || ziel.equals(itemId) ? null : ziel;
    }

    /**
     * Festlegen, als was eine Ware zählt. Null oder dieselbe Ware hebt es wieder auf.
     *
     * @return die Umrechnung, oder -1 wenn die beiden nichts miteinander zu tun haben
     */
    public static long setCountAs(String itemId, String targetId) {
        if (itemId == null) return -1;
        if (targetId == null || targetId.isBlank() || targetId.equals(itemId)) {
            cfg().countAs.remove(itemId);
            inheritedMemo.clear();
            invalidateRows();
            ModConfig.INSTANCE.saveNow();
            return 1;
        }

        long teiler = CollectionData.ratio(itemId, targetId);
        if (teiler <= 0) return -1;

        cfg().countAs.put(itemId, targetId);
        inheritedMemo.clear();
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} counts as {} ({} to one)", itemId, targetId, teiler);
        return teiler;
    }

    /** Was alles Sichtbare zusammen wert ist */
    public static double total() {
        double sum = 0;
        for (Row row : rows()) sum += row.value();
        return sum;
    }

    /**
     * Was bisher abgezogen wurde, nach Herkunft: Truhe (Coins und Schlüssel), Leichen-Schlüssel,
     * Lagerfeuer, Köder. Die Werte sind negativ; wer nichts gekostet hat, fehlt.
     */
    public static Map<String, Double> negatives() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Row row : rows()) {
            if (row.count() >= 0 || row.value() >= 0 || SPAWN_COINS.equals(row.itemId())) continue;
            out.merge(negativeLabel(row), row.value(), Double::sum);
        }
        return out;
    }

    /** Was der Start von Slayer-Bossen im gezeigten Zeitraum gekostet hat (negativ), oder 0 */
    public static double spawnCost() {
        Integer coins = activeCounts().get(SPAWN_COINS);
        return coins == null || coins >= 0 || !shown(SPAWN_COINS) ? 0 : coins;
    }

    /**
     * Wie viele Stück hinter jedem Posten von {@link #negatives()} stehen: verbrauchte
     * Köder, Schlüssel, Lagerfeuer. Was zurückkam, ist schon abgezogen, es ist die Netto-Menge.
     * Bei den Truhen-Coins ist es die Zahl der Coins, deshalb fehlt sie dort.
     */
    public static Map<String, Long> negativeCounts() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Row row : rows()) {
            if (row.count() >= 0 || row.value() >= 0 || CHEST_COINS.equals(row.itemId())
                    || SPAWN_COINS.equals(row.itemId())) continue;
            out.merge(negativeLabel(row), -row.count(), Long::sum);
        }
        return out;
    }

    private static String negativeLabel(Row row) {
        {
            String label = CHEST_COINS.equals(row.itemId()) || "DUNGEON_CHEST_KEY".equals(row.itemId())
                    ? "Dungeon chest"
                    : "PORTABLE_CAMPFIRE".equals(row.itemId()) ? "Campfire"
                    : com.shokiteufel.shokimod.scanner.CorpseKeys.isKey(row.itemId())
                            ? row.itemId().substring(0, row.itemId().indexOf('_')).charAt(0)
                                    + row.itemId().substring(1, row.itemId().indexOf('_')).toLowerCase(Locale.ROOT)
                                    + " key"
                    : row.name();
            return label;
        }
    }

    public static double negativeTotal() {
        double sum = 0;
        for (double v : negatives().values()) sum += v;
        return sum;
    }

    public static double perHour() {
        return perHour(total());
    }

    /** Dasselbe mit einer schon berechneten Summe - der Kasten hat sie ohnehin in der Hand */
    public static double perHour(double total) {
        long uptime = uptimeMillis();
        if (uptime < 1_000L) return 0;
        return total / (uptime / 3_600_000d);
    }

    /**
     * Läuft überhaupt eine Uhr?
     *
     * Wer weder die Zeit noch Profit/h anzeigt, zählt nur die Gegenstände - dann gibt
     * es keine Uhr, die stehen bleiben könnte. Sie läuft dann auch nicht mit: Eine
     * Zeit, die im Hintergrund weiterzählt, wäre beim nächsten Einschalten um alle
     * Pausen zu lang.
     */
    public static boolean clockRuns() {
        return cfg().timerEnabled && (cfg().showTime || cfg().showPerHour);
    }

    /**
     * Steht die Uhr wegen einer Pause?
     *
     * Ohne Uhr ist die Antwort nein und nicht ja: Es pausiert nichts, es gibt nur nichts
     * zu zählen. Sonst stünde "(paused)" über einem Kasten, in dem keine Zeit steht.
     */
    public static boolean isPaused() {
        return clockRuns() && paused;
    }

    public static long uptimeMillis() {
        return switch (view()) {
            case DAY -> cfg().dayUptimeMillis;
            case TOTAL -> cfg().totalUptimeMillis;
            case SESSION -> cfg().uptimeMillis;
        };
    }

    /**
     * Ist ein neuer Tag angebrochen? Dann fängt der Tages-Zähler wieder bei null an.
     *
     * Der Tag wechselt nicht um Mitternacht, sondern zur eingestellten Stunde - wer bis
     * drei Uhr nachts spielt, will das noch auf dem gestrigen Tag sehen. Lauf und
     * Gesamtstand bleiben davon unberührt.
     */
    private static void rollDay(long now) {
        long start = dayStart(now, cfg().dayResetHour);

        // Ein neues SkyBlock-Jahr bricht den Tag ebenfalls um.
        //
        // Sonst gehört der ganze Tag dem Jahr, in dem er angefangen hat - und der
        // Jahreswechsel liegt fast nie zur Reset-Stunde, sondern irgendwann mitten
        // darin. Am 03.10. saß deshalb bei einem Spieler alles vom ganzen Tag noch
        // im Jahr 517, obwohl 518 lief, und im Jahres-Reiter tauchte das neue Jahr
        // überhaupt nicht auf. Das ist kein Schönheitsfehler: Ein Jahr dauert 124
        // Stunden, also fünf Tage - ein falsch zugeordneter Tag ist ein Fünftel.
        int jahrJetzt = com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(now);
        boolean neuesJahr = cfg().dayStartedAt > 0L && jahrJetzt > 0
                && jahrJetzt != com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(cfg().dayStartedAt);
        if (neuesJahr) {
            // Fällt beides zusammen, zählt der spätere der beiden Zeitpunkte
            start = Math.max(start, com.shokiteufel.shokimod.util.SkyBlockYear.startOf(jahrJetzt));
        }
        if (cfg().dayStartedAt >= start) return;

        boolean stand = !cfg().dayCounts.isEmpty() || cfg().dayUptimeMillis > 0L;
        // Der abgelaufene Tag wandert ins Log (config/shokimod/profit-days.log), statt ersatzlos zu verschwinden -
        // mit dem, was er zu den Preisen seiner Funde wert war
        if (stand && cfg().dayStartedAt > 0L) {
            ProfitLog.archive(new ModConfig.DayRecord(
                    cfg().dayStartedAt, cfg().dayUptimeMillis, cfg().dayCounts,
                    com.shokiteufel.shokimod.util.SkyBlockYear.mayor(),
                    frozenCoins(cfg().dayCounts, cfg().dayCoins)));
        }
        cfg().dayCounts.clear();
        cfg().dayCoins.clear();
        cfg().dayUptimeMillis = 0L;
        cfg().dayStartedAt = start;
        dirty = true;
        if (stand) {
            ShokiMod.LOGGER.info(neuesJahr
                    ? "[Profit] SkyBlock year {} started, the day count is back to zero"
                    : "[Profit] a new day started, the day count is back to zero", jahrJetzt);
        }
        if (neuesJahr) sayYearSummary(jahrJetzt - 1);
    }

    /**
     * Der Anfang des laufenden Tages, in der Zeit dieses Rechners.
     *
     * Liegt die Stunde heute noch vor einem, gehört man noch zum gestrigen Tag.
     * Getrennt gehalten, damit die Rechnung ohne laufendes Spiel nachvollziehbar ist.
     */
    static long dayStart(long now, int hour) {
        int stunde = Math.clamp(hour, 0, 23);
        java.time.ZonedDateTime jetzt = java.time.Instant.ofEpochMilli(now)
                .atZone(java.time.ZoneId.systemDefault());
        java.time.ZonedDateTime grenze = jetzt.toLocalDate().atTime(stunde, 0).atZone(jetzt.getZone());
        if (grenze.isAfter(jetzt)) grenze = grenze.minusDays(1);
        return grenze.toInstant().toEpochMilli();
    }

    /**
     * Alle Waren, die der Kasten kennt - für die Vorschlagsliste des Befehls.
     *
     * Aus allen drei Zeiträumen, denn wer eine Zahl geradezieht, meint die Ware und
     * nicht die Ansicht, in der sie gerade steht.
     */
    public static List<String> trackedNames() {
        java.util.LinkedHashSet<String> namen = new java.util.LinkedHashSet<>();
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String id : zaehler.keySet()) namen.add(nameOf(id));
        }
        return new ArrayList<>(namen);
    }

    /**
     * Tragen mehrere Waren denselben Namen, gilt die, die der Basar führt.
     *
     * "Enchanted Hay Bale" heißt die gehandelte ENCHANTED_HAY_BALE und auch die alte ENCHANTED_HAY_BLOCK, die niemand mehr
     * handelt und die in der Liste zuerst steht. Wer den Namen tippt, meint die, mit der sich rechnen lässt. Führt der
     * Basar keine davon (oder sind seine Preise noch nicht da), bleibt es bei der ersten.
     */
    private static String handelbare(List<String> ids) {
        if (ids.size() > 1) {
            for (String id : ids) {
                if (com.shokiteufel.shokimod.util.ItemValue.bazaarPrice(id) != null) return id;
            }
        }
        return ids.get(0);
    }

    /**
     * Die Kennung zu einem eingetippten Namen, oder null.
     *
     * Drei Wege, in dieser Reihenfolge: die Item-Liste von Hypixel, ein Name aus dem
     * Kasten selbst - dort stehen auch Waren, die die Liste nicht führt -, und zuletzt
     * die Kennung selbst, falls jemand ENCHANTED_RAW_FISH tippt.
     */
    static String idForName(String name) {
        if (name == null || name.isBlank()) return null;
        String gesucht = name.trim();

        List<String> ids = ItemNames.idsFor(gesucht);
        if (!ids.isEmpty()) return handelbare(ids);

        // "Enchanted_Bone" ist gemeint wie "Enchanted Bone": Wer die Kennung im Kopf hat,
        // tippt Unterstriche, und daran soll der Befehl nicht scheitern
        if (gesucht.indexOf('_') >= 0) {
            ids = ItemNames.idsFor(gesucht.replace('_', ' '));
            if (!ids.isEmpty()) return handelbare(ids);
        }

        // Und umgekehrt: Die Kennung selbst, ob groß geschrieben oder nicht. Gültig ist
        // sie, wenn die Item-Liste einen Namen dazu kennt - dann gibt es die Ware auch,
        // ganz gleich ob im Kasten schon etwas von ihr steht
        String kennung = gesucht.replace(' ', '_').toUpperCase(Locale.ROOT);
        if (ItemNames.displayName(kennung) != null) return kennung;

        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String id : zaehler.keySet()) {
                if (nameOf(id).equalsIgnoreCase(gesucht) || id.equalsIgnoreCase(gesucht)) return id;
            }
        }

        // Und zuletzt die Zeilen, wie sie im Kasten stehen. Eine hochgerechnete Zeile
        // steht unter keiner dieser Kennungen: Wer alles in Fine zählen lässt, hat in
        // den Zählern Rough und Flawed, sieht aber "Fine Peridot x25" - und tippt genau
        // das. Vorher hiess es dann "No item called fine Peridot", obwohl es dastand
        for (Row row : rows()) {
            if (row.name().equalsIgnoreCase(gesucht)) return row.itemId();
        }
        return null;
    }

    /**
     * Was in die angezeigte Zeile dieser Ware hineingerechnet wird - ohne sie selbst.
     *
     * Wer alles in Fine zählen lässt, hat in den Zählern Rough und Flawed stehen;
     * die Zeile "Fine Peridot x25" entsteht erst beim Anzeigen. Eine Änderung an
     * dieser Zeile muss deshalb auch die Waren treffen, aus denen sie kommt - sonst
     * setzt man sie auf null und sie steht beim nächsten Bild unverändert da.
     */
    static List<String> feeding(String itemId) {
        if (itemId == null) return List.of();
        List<String> out = new ArrayList<>();
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String quelle : zaehler.keySet()) {
                if (quelle.equals(itemId) || out.contains(quelle)) continue;
                if (itemId.equals(countAsOf(quelle))) out.add(quelle);
            }
        }
        return out;
    }

    /** Die Menge, wie sie im Kasten steht - mit allem, was hochgerechnet dazukommt */
    static int shownCount(String itemId) {
        for (Row row : rows()) {
            if (row.itemId().equals(itemId)) return (int) Math.min(Integer.MAX_VALUE, row.count());
        }
        return countOf(itemId);
    }

    /**
     * Die nächsten zwei Stufen über einer Ware - was der Knopf im Fenster anbietet.
     *
     * Erste Stelle ist "x1" (Bone zu Enchanted Bone), zweite "x2" (weiter zum Block).
     * Gesucht wird nicht im ganzen Katalog, sondern unter den wenigen Waren, die nach
     * dieser benannt sind und auf dem Basar gehandelt werden - so bleiben es drei, vier
     * Baupläne statt vierzig, und Bone Necklace steht nicht darunter.
     *
     * Solange die Baupläne geholt werden, ist die Liste kürzer oder leer. Sie wird
     * deshalb erst gemerkt, wenn etwas darin steht.
     */
    /**
     * Stufen, deren Name sich nicht aus dem der Ware ergibt.
     *
     * Nur Farming - dort heißt die dritte Stufe oft anders als die zweite, und kein
     * Zusammensetzen des Namens kommt dahin. Eingetragen ist, wohin zu suchen ist; ob es
     * das Rezept gibt und mit welcher Zahl, steht im Bauplan, nicht hier.
     *
     * Weizen und Samen: Wheat -> Enchanted Wheat -> Enchanted Hay Bale und Seeds -> Enchanted
     * Seeds -> Box of Seeds, je 160 Stück je Stufe. Der Weizen stand hier einmal nicht, mit
     * der Begründung, das NEU-Verzeichnis führe für Enchanted Hay Bale kein Rezept. Das galt
     * für ENCHANTED_HAY_BLOCK, die alte Ware mit demselben Namen, die niemand mehr handelt. Die
     * gehandelte heißt ENCHANTED_HAY_BALE und hat ein Rezept (fünfmal 32 Enchanted Wheat).
     */
    private static final Map<String, List<String>> IRREGULAR_NEXT = Map.ofEntries(
            Map.entry("WHEAT", List.of("ENCHANTED_WHEAT", "ENCHANTED_HAY_BALE")),
            Map.entry("SEEDS", List.of("ENCHANTED_SEEDS", "BOX_OF_SEEDS")),
            Map.entry("PUMPKIN", List.of("POLISHED_PUMPKIN")),
            Map.entry("POTATO_ITEM", List.of("ENCHANTED_BAKED_POTATO")),
            Map.entry("NETHER_STALK", List.of("MUTANT_NETHER_STALK")),
            Map.entry("RED_MUSHROOM", List.of("ENCHANTED_RED_MUSHROOM", "ENCHANTED_HUGE_MUSHROOM_2")),
            Map.entry("BROWN_MUSHROOM", List.of("ENCHANTED_BROWN_MUSHROOM", "ENCHANTED_HUGE_MUSHROOM_1")),
            // Die ersten Stufen, die nicht "Enchanted " + Name heißen: Zuckerrohr wird zu
            // Enchanted Sugar, der Kaktus zu Enchanted Cactus Green, Kakao zu Enchanted Cocoa
            Map.entry("SUGAR_CANE", List.of("ENCHANTED_SUGAR", "ENCHANTED_SUGAR_CANE")),
            Map.entry("CACTUS", List.of("ENCHANTED_CACTUS_GREEN", "ENCHANTED_CACTUS")),
            Map.entry("INK_SACK:3", List.of("ENCHANTED_COCOA", "ENCHANTED_COOKIE")),
            Map.entry("CARROT_ITEM", List.of("ENCHANTED_GOLDEN_CARROT")),
            // Und die Stufen darüber, damit auch eine verzauberte Ware weiter hoch kann -
            // wer nur Enchanted Carrots im Kasten hat, soll sie als Golden zählen lassen können
            Map.entry("ENCHANTED_CARROT", List.of("ENCHANTED_GOLDEN_CARROT")),
            Map.entry("ENCHANTED_PUMPKIN", List.of("POLISHED_PUMPKIN")),
            Map.entry("ENCHANTED_POTATO", List.of("ENCHANTED_BAKED_POTATO")),
            Map.entry("ENCHANTED_MELON", List.of("ENCHANTED_MELON_BLOCK")),
            Map.entry("ENCHANTED_WHEAT", List.of("ENCHANTED_HAY_BALE")),
            Map.entry("ENCHANTED_SEEDS", List.of("BOX_OF_SEEDS")),
            Map.entry("ENCHANTED_SUGAR", List.of("ENCHANTED_SUGAR_CANE")),
            Map.entry("ENCHANTED_CACTUS_GREEN", List.of("ENCHANTED_CACTUS")),
            Map.entry("ENCHANTED_COCOA", List.of("ENCHANTED_COOKIE")),
            Map.entry("ENCHANTED_NETHER_STALK", List.of("MUTANT_NETHER_STALK")),
            Map.entry("ENCHANTED_RED_MUSHROOM", List.of("ENCHANTED_HUGE_MUSHROOM_2")),
            Map.entry("ENCHANTED_BROWN_MUSHROOM", List.of("ENCHANTED_HUGE_MUSHROOM_1")));

    /**
     * Was nach einer Ware benannt ist, aber nie ihre nächste Stufe.
     *
     * Cropie-Stiefel, Feder-Ring, Fermento-Artefakt: Sie tragen den Namen der Ware, weil
     * sie aus ihr gebaut werden - aber aus vier, zwanzig oder hundertacht Stück, und das
     * liest sich für den Vergleich wie eine kleinere Stufe als Enchanted. Der Knopf bot
     * dann Stiefel an. Gesperrt wird nur auf dem namensverwandten Weg; was Hypixel wirklich
     * als Stufe führt (Enchanted, Compacted, Block), geht den anderen.
     */
    private static final java.util.regex.Pattern EQUIPMENT = java.util.regex.Pattern.compile(
            "_(BOOTS|LEGGINGS|CHESTPLATE|HELMET|TALISMAN|RING|ARTIFACT|RELIC|CHARM|SWORD|PICKAXE|AXE|"
                    + "HOE|SHOVEL|ROD|NECKLACE|CLOAK|BELT|GLOVES|GAUNTLET|BRACELET|HAT|CAP|TUNIC|TROUSERS)$");

    /** Aus einer Kandidatenliste die erste und zweite Stufe wählen */
    private static List<String> tiersFrom(String itemId, Iterable<String> kandidaten) {
        String x1 = null;
        String x2 = null;
        long kleinsteStufe = Long.MAX_VALUE;
        long kleinsterWeg = Long.MAX_VALUE;
        List<CollectionData.Step> wegNachOben = List.of();
        for (String kandidat : kandidaten) {
            if (kandidat.equals(itemId) || MINION.matcher(kandidat).matches()) continue;

            List<CollectionData.Step> weg = CollectionData.chain(itemId, kandidat);
            if (weg.size() == 1 && weg.get(0).perStep() < kleinsteStufe) {
                kleinsteStufe = weg.get(0).perStep();
                x1 = kandidat;
            } else if (weg.size() == 2) {
                long gesamt = Math.max(1, weg.get(0).perStep()) * Math.max(1, weg.get(1).perStep());
                if (gesamt < kleinsterWeg) {
                    kleinsterWeg = gesamt;
                    x2 = kandidat;
                    wegNachOben = weg;
                }
            }
        }

        // Steht die zweite Stufe fest, sagt ihr eigener Weg, was die erste ist. Das ist
        // verlässlicher als "die Ware mit der kleinsten Zahl": In einen Magmafish Hat
        // gehen weniger Magmafish als in einen silbernen, ein Hut ist aber keine Stufe
        if (x2 != null && !wegNachOben.isEmpty()) x1 = wegNachOben.get(0).itemId();

        List<String> stufen = new ArrayList<>();
        if (x1 != null) stufen.add(x1);
        if (x2 != null) stufen.add(x2);
        return stufen;
    }

    private static final java.util.Set<String> tierLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Ein Zwischenstand: eine Ware, bei der noch nicht beide Stufen dastehen. Die meisten Waren haben nie zwei - ein Shard, ein
     * Farbstoff, ein Pet - und für sie kam die Antwort bei jedem Aufruf neu: ein Gang durch alle Kennungen des Spiels. Mit einem
     * Hochrechnen im Kasten fragt jede Ware im Gesamtstand alle drei Sekunden danach, bei siebenhundert Waren waren das 150 bis
     * 570 Millisekunden auf dem Zeichenfaden - ein Standbild, das genau im Gesamtstand auffiel.
     */
    private record Partial(List<String> tiers, long at) {
    }

    private static final Map<String, Partial> partialTiers = new java.util.concurrent.ConcurrentHashMap<>();
    /** So lange gilt ein Zwischenstand; danach wird neu gefragt, falls ein Bauplan inzwischen angekommen ist */
    private static final long PARTIAL_MILLIS = 10_000L;

    public static List<String> upgradeTiers(String itemId) {
        if (itemId == null) return List.of();
        List<String> gemerkt = tierCache.get(itemId);
        if (gemerkt != null) return gemerkt;

        // Die Frist je Ware um bis zu acht Sekunden versetzt: Läuft sie für alle zugleich ab, rechnen alle zugleich neu
        long jetzt = System.currentTimeMillis();
        Partial zwischen = partialTiers.get(itemId);
        if (zwischen != null && jetzt - zwischen.at() < PARTIAL_MILLIS + (itemId.hashCode() & 0x1FFF)) {
            return zwischen.tiers();
        }

        java.util.LinkedHashSet<String> kandidaten = new java.util.LinkedHashSet<>();
        kandidaten.add("ENCHANTED_" + itemId);
        kandidaten.add("ENCHANTED_" + itemId + "_BLOCK");
        kandidaten.add(itemId + "_BLOCK");
        // Edelsteine heißen nicht nacheinander, sondern jede Stufe anders
        int gem = itemId.indexOf("_GEM");
        int strich = itemId.indexOf('_');
        if (gem > 0 && strich > 0 && strich < gem) {
            String sorte = itemId.substring(strich + 1, gem);
            for (String stufe : List.of("FLAWED", "FINE")) kandidaten.add(stufe + "_" + sorte + "_GEM");
        }
        // Über den Anzeigenamen, nicht über die Kennung: Die Kennungen sind
        // historisch gewachsen und halten sich bei 36 der 165 verzauberten Waren
        // nicht an das Schema. End Stone heißt ENDER_STONE, die Stufe darüber aber
        // ENCHANTED_ENDSTONE - kein Zusammensetzen der Kennung kommt da hin, und
        // deshalb stand im Fenster ein Strich statt eines Knopfes. Betroffen ist
        // gerade das, was man oft farmt: Karotten, Kakao, Lapis, Eisen, Gold, jede
        // Holzart. Die Namen dagegen sind einheitlich - "Enchanted " davor genügt,
        // und alle 36 Fälle lösen sich darüber auf
        String anzeige = ItemNames.displayName(itemId);
        if (anzeige != null && !anzeige.isBlank()) {
            kandidaten.addAll(ItemNames.idsFor("Enchanted " + anzeige));
            kandidaten.addAll(ItemNames.idsFor("Enchanted " + anzeige + " Block"));
            kandidaten.addAll(ItemNames.idsFor(anzeige + " Block"));
            // Die dritte Stufe der Garden-Blumen heißt Compacted: Sunflower, Moonflower
            // und Wild Rose haben Enchanted und dann Compacted, nichts dazwischen
            kandidaten.addAll(ItemNames.idsFor("Compacted " + anzeige));
        }
        kandidaten.add("COMPACTED_" + itemId);
        // Fermento wird zu Condensed Fermento: dieselbe Idee mit anderem Vorsatz
        kandidaten.add("CONDENSED_" + itemId);
        // Eine verzauberte Ware sucht ihre nächste Stufe unter dem Namen der Familie:
        // ENCHANTED_SUNFLOWER -> COMPACTED_SUNFLOWER. Sonst gäbe es für sie keinen Knopf,
        // obwohl die Stufe darüber existiert
        if (itemId.startsWith("ENCHANTED_") && itemId.length() > "ENCHANTED_".length()) {
            String familie = itemId.substring("ENCHANTED_".length());
            kandidaten.add("COMPACTED_" + familie);
            kandidaten.add("CONDENSED_" + familie);
            kandidaten.add("ENCHANTED_" + familie + "_BLOCK");
        }
        // Was sich nicht aus dem Namen ableiten lässt: Hypixel nennt manche Stufen anders
        // als die davor - Polished Pumpkin, Enchanted Baked Potato, Mutant Nether Wart,
        // dazu die Pilz-Blöcke unter ihrer Huge-Mushroom-Kennung. Die Liste sagt nur, wohin
        // zu suchen ist; ob es das Rezept wirklich gibt, entscheidet der Bauplan
        kandidaten.addAll(IRREGULAR_NEXT.getOrDefault(itemId, List.of()));

        // Und was sonst nach der Ware benannt ist - Silver und Gold Magmafish zum
        // Beispiel. Höchstens acht, damit aus einem Namen wie BONE keine Handvoll
        // Bauplan-Abfragen für Halsketten und Bumerangs wird.
        //
        // Getrennt gehalten, weil es der unsicherere Weg ist: "LEATHER_" findet auch
        // LEATHER_BOOTS, und vier Leder in einem Stiefel sahen aus wie eine kleinere Stufe
        // als die 160 für Enchanted Leather - also bot der Knopf Stiefel an
        java.util.LinkedHashSet<String> sekundaer = new java.util.LinkedHashSet<>();
        int weitere = 0;
        // Aus dem Index statt aus allen Kennungen: Der Gang durch alle war der Teil, der pro Ware Millisekunden kostete
        for (String id : namePrefixes().getOrDefault(itemId, List.of())) {
            if (weitere >= 8) break;
            if (!kandidaten.contains(id) && !EQUIPMENT.matcher(id).find() && sekundaer.add(id)) weitere++;
        }

        // Erst die sicheren Wege. Nur wenn die gar nichts hergeben, kommen die
        // namensverwandten dazu - sonst gewinnt eine Stiefel-Stufe gegen Enchanted Leather
        List<String> fertig = List.copyOf(tiersFrom(itemId, kandidaten));
        if (fertig.isEmpty() && !sekundaer.isEmpty()) {
            java.util.LinkedHashSet<String> alle = new java.util.LinkedHashSet<>(kandidaten);
            alle.addAll(sekundaer);
            fertig = List.copyOf(tiersFrom(itemId, alle));
        }
        // Gemerkt wird erst, wenn beide Stufen dastehen: Wer zu früh merkt, merkt sich
        // die halbe Antwort - und die blieb dann stehen, obwohl die zweite Stufe kurz
        // darauf ankam
        if (fertig.size() == 2) {
            tierCache.put(itemId, fertig);
            partialTiers.remove(itemId);
        } else {
            // Kurz gemerkt, nicht für immer - siehe Partial
            partialTiers.put(itemId, new Partial(fertig, jetzt));
        }
        // Einmal je Ware ins Log, was gefunden wurde: fehlt eine Stufe, steht hier warum
        if (tierLogged.add(itemId + "|" + fertig.size())) {
            ShokiMod.LOGGER.info("[Profit] crafted-up forms of {}: {} (from {} candidates)",
                    itemId, fertig, kandidaten.size());
        }
        return fertig;
    }

    /**
     * Ein Minion ist keine Stufe.
     *
     * In einen Hard Stone Minion III gehen Enchanted Hard Stones, also sieht er für den
     * Bauplan aus wie die nächste Stufe über Hard Stone. Er ist aber ein Gerät und
     * keine Ware, die man verkauft - und stand damit als "x2" im Knopf.
     */
    private static final java.util.regex.Pattern MINION =
            java.util.regex.Pattern.compile(".*_GENERATOR_\\d+$");

    /** Einmal gefundene Stufen bleiben - die Baupläne ändern sich nicht im Spiel */
    private static final Map<String, List<String>> tierCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Welche Kennungen mit "<Vorsatz>_" anfangen, je Vorsatz: "BONE" -> BONE_BLOCK, BONE_MEAL ...; "ENCHANTED_BONE" -> ENCHANTED_BONE_BLOCK.
     *
     * Einmal aus der Item-Liste gebaut und neu gebaut, wenn sich ihre Größe ändert (sie kommt erst nach dem Start und wird täglich
     * neu geholt). Die Reihenfolge in jeder Liste ist die der Item-Liste - dieselbe, in der der Gang durch alle Kennungen sie fand.
     */
    private static volatile Map<String, List<String>> prefixIndex = Map.of();
    private static volatile int prefixIndexSize = -1;

    private static Map<String, List<String>> namePrefixes() {
        java.util.Set<String> alle = ItemNames.allIds();
        int groesse = alle.size();
        if (groesse == prefixIndexSize) return prefixIndex;

        Map<String, List<String>> index = new java.util.HashMap<>();
        for (String id : alle) {
            for (int i = id.indexOf('_'); i > 0; i = id.indexOf('_', i + 1)) {
                index.computeIfAbsent(id.substring(0, i), k -> new ArrayList<>()).add(id);
            }
        }
        prefixIndex = index;
        prefixIndexSize = groesse;
        return index;
    }

    /**
     * Vorschläge, als was sich eine Ware zählen lässt.
     *
     * Vorgeschlagen wird, was nach ihr benannt ist - Enchanted Bone und Enchanted Bone
     * Block heißen nach dem Bone - und bei Edelsteinen die höheren Stufen derselben
     * Sorte, die anders heißen. Ob es wirklich passt, entscheidet später der Bauplan.
     */
    public static List<String> countAsCandidates(String itemName) {
        String itemId = idForName(itemName);
        if (itemId == null) return List.of();

        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (String id : ItemNames.allIds()) {
            // Ganzes Wort, nicht irgendwo enthalten: Sonst stünde der Bonemerang unter
            // den Vorschlägen für Bone, und Flexbone gleich daneben
            if (id.equals(itemId)) continue;
            if (id.startsWith(itemId + "_") || id.endsWith("_" + itemId)
                    || id.contains("_" + itemId + "_")) {
                ids.add(id);
            }
        }
        // Edelsteine: Rough, Flawed, Fine und Flawless heißen nicht nacheinander
        int gem = itemId.indexOf("_GEM");
        int strich = itemId.indexOf('_');
        if (gem > 0 && strich > 0 && strich < gem) {
            String sorte = itemId.substring(strich + 1, gem);
            for (String stufe : List.of("FLAWED", "FINE", "FLAWLESS")) {
                String id = stufe + "_" + sorte + "_GEM";
                if (!id.equals(itemId) && ItemNames.displayName(id) != null) ids.add(id);
            }
        }

        // Die Stufen, die sich nicht aus dem Namen ergeben (Enchanted Hay Bale zu Wheat, Box of Seeds zu Seeds), gehören
        // in dieselbe Liste wie die Knöpfe im Fenster: Sonst kennt der Befehl weniger als das Fenster
        for (String id : IRREGULAR_NEXT.getOrDefault(itemId, List.of())) {
            if (!id.equals(itemId) && ItemNames.displayName(id) != null) ids.add(id);
        }

        // Nach Namen, und jeden nur einmal: Zwei Kennungen können denselben tragen
        java.util.TreeSet<String> namen = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String id : ids) namen.add(nameOf(id));
        return new ArrayList<>(namen);
    }

    /**
     * Der Befehl /shoki profittracker <Ware> countas <Ziel>.
     *
     * "none" hebt es auf. Passt das Ziel nicht zur Ware - kein Bauplan führt von der
     * einen zur anderen -, bleibt alles, wie es war, und der Chat sagt warum.
     */
    public static void applyCountAs(String itemName, String targetName) {
        String itemId = idForName(itemName);
        if (itemId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(itemName).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        String ziel = targetName == null ? "" : targetName.trim();
        if (ziel.isEmpty() || ziel.equalsIgnoreCase("none") || ziel.equalsIgnoreCase("off")) {
            setCountAs(itemId, null);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(" counts as itself again.").withStyle(ChatFormatting.YELLOW)));
            return;
        }

        String targetId = idForName(ziel);
        if (targetId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(ziel).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        long teiler = setCountAs(itemId, targetId);
        if (teiler <= 0) {
            say(Component.literal("No recipe leads from ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" to ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(nameOf(targetId)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" - or it is still being looked up. Try again in a moment.")
                            .withStyle(ChatFormatting.RED)));
            return;
        }

        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" now counts as ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(nameOf(targetId)).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" - " + teiler + " to one.").withStyle(ChatFormatting.YELLOW)));
    }

    /** Was der Befehl mit der Zahl machen soll */
    public enum Change {
        SET, ADD, REMOVE
    }

    /**
     * Der Befehl /shoki profittracker.
     *
     * Gerechnet wird als Unterschied, nicht als neuer Stand: "set" holt den Abstand zum
     * gezeigten Zeitraum und legt ihn auf alle drei um. Sonst stünde nach einem
     * "set 500" im Gesamtstand ebenfalls 500, obwohl dort Tausende gezählt waren.
     */
    public static void applyChange(String name, Change change, int amount) {
        // Kein Blick auf den Spieler: Die Antwortzeile kümmert sich selbst darum, und
        // die Rechnung soll auch ohne laufendes Spiel nachvollziehbar bleiben
        String itemId = idForName(name);
        if (itemId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(name).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        // Die Zahl, die im Kasten steht - sonst meldet die Antwort "25 -> 0" als "0 -> 0",
        // wenn die Zeile hochgerechnet war
        int vorher = shownCount(itemId);
        if (change == Change.SET) {
            // Alle drei auf dieselbe Zahl. Wer eine Zahl geradezieht, meint die Ware -
            // und drei verschiedene Stände derselben Ware sind genau das, was er
            // loswerden wollte
            setAll(itemId, amount);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(": " + vorher + " -> " + amount
                            + " in Session, Day and Total.").withStyle(ChatFormatting.YELLOW)));
            return;
        }

        if (change == Change.REMOVE) {
            int weg = removeShown(itemId, amount);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(": " + vorher + " -> " + Math.max(0, vorher - weg)
                            + " in " + view() + ", and the same step in the other two.")
                            .withStyle(ChatFormatting.YELLOW)));
            return;
        }

        int delta = change == Change.ADD ? amount : -amount;
        if (delta == 0) {
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(" already stands at " + vorher + ".")
                            .withStyle(ChatFormatting.YELLOW)));
            return;
        }

        adjust(itemId, delta);
        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(": " + vorher + " -> " + Math.max(0, vorher + delta)
                        + " in " + view() + ", and the same step in the other two.")
                        .withStyle(ChatFormatting.YELLOW)));
    }

    /**
     * Dieselbe Zahl in allen drei Zeiträumen. Null heißt: raus aus der Liste.
     *
     * Mitsamt dem, was hochgerechnet in diese Zeile fließt: Stünden die Rough weiter
     * in den Zählern, wäre die Zeile beim nächsten Bild wieder da - und wer eine
     * Zahl geradezieht, meint die Zeile, die er sieht.
     */
    private static void setAll(String itemId, int amount) {
        for (String quelle : feeding(itemId)) {
            for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
                zaehler.remove(quelle);
            }
            cfg().dayCoins.remove(quelle);
        }
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            Integer vorher = zaehler.get(itemId);
            if (amount > 0) zaehler.put(itemId, amount);
            else zaehler.remove(itemId);
            if (zaehler == cfg().dayCounts) bookDayCoins(itemId, vorher == null ? 0 : vorher, Math.max(0, amount));
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} set to {} in all three", itemId, amount);
    }

    /**
     * Abziehen, was im Kasten steht - notfalls aus den Waren, aus denen es gerechnet ist.
     *
     * Erst die Ware selbst, dann die Quellen. Eine Quelle wird in ihrer eigenen Einheit
     * abgezogen: Ein Fine Peridot entsteht aus achtzig Flawed, also kostet ein Stück
     * weniger in der Zeile achtzig Stück weniger im Zähler. Gerechnet wird in ganzen
     * Stücken - was nicht aufgeht, bleibt als Rest stehen, so wie es auch beim
     * Hochrechnen stehen bleibt.
     *
     * @return wie viel tatsächlich wegging, in der Einheit der Zeile
     */
    private static int removeShown(String itemId, int amount) {
        int offen = amount;
        int direkt = Math.min(offen, countOf(itemId));
        if (direkt > 0) {
            adjust(itemId, -direkt);
            offen -= direkt;
        }
        for (String quelle : feeding(itemId)) {
            if (offen <= 0) break;
            long jeStueck = CollectionData.ratio(quelle, itemId);
            if (jeStueck <= 0) continue;
            long gebraucht = Math.min(countOf(quelle), (long) offen * jeStueck);
            long ganze = gebraucht / jeStueck;
            if (ganze <= 0) continue;
            adjust(quelle, (int) -(ganze * jeStueck));
            offen -= (int) ganze;
        }
        return amount - offen;
    }

    /**
     * Was das abgelaufene SkyBlock-Jahr eingebracht hat, als Zeile im Chat.
     *
     * Ein Jahr dauert 124 Stunden; was darin zusammenkam, verschwindet sonst still in
     * einem Reiter, in den niemand schaut. Die Zeile ist anklickbar und führt nicht in
     * die Jahresliste, sondern gleich in die Waren dieses Jahres - die Frage dahinter
     * ist ja nicht "wie viel", sondern "womit".
     *
     * Bewertet wird zu den Preisen von jetzt, so wie überall im Kasten. Stand nichts
     * darin, bleibt es still: Eine Null zu melden ist keine Nachricht.
     */
    private static void sayYearSummary(int jahr) {
        if (jahr <= 0) return;
        ModConfig.DayRecord satz = com.shokiteufel.shokimod.gui.DayProfitScreen.yearRecord(jahr);
        if (satz == null || satz.counts.isEmpty()) return;

        double wert = worthOf(satz);
        if (wert <= 0) return;

        String befehl = "/shoki dayprofit " + jahr;
        // Chat (Teil 2) > Hide Clickable Hints: Mit dem Schalter fehlt der Knopf, Klick und Hover liegen auf der ganzen Zeile
        Component hinweis = Component.literal("[Click here]")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(befehl))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
                                Component.literal(satz.counts.size()
                                        + " kinds of item - click for the list"))));
        say(com.shokiteufel.shokimod.chat.ClickableHints.attach(Component.literal("You earned ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(ItemValue.format(Math.round(wert)))
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" coins in SkyBlock Year " + jahr + ". ")
                        .withStyle(ChatFormatting.YELLOW)), hinweis));
    }

    /** Eine Zeile der Mod im Chat */
    static void say(Component text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                .withStyle(ChatFormatting.DARK_AQUA).append(text));
    }

    /**
     * Das [X] an einer Ware: erst fragen.
     *
     * Das rote Kreuz nimmt die Ware mit einem einzigen Klick aus dem Kasten; die Frage rettet eine Ware, die sonst mit einem
     * Danebengreifen weg wäre. Sie steht in einem Fenster wie beim Reset (siehe {@link com.shokiteufel.shokimod.gui.ResetConfirm}) und
     * nicht im Chat: Der Klick geschieht im eigenen Inventar, und dort liegt der Chat hinter dem Fenster.
     */
    public static void askRemove(String itemId) {
        if (itemId == null || countOf(itemId) == 0) return;

        String name = nameOf(itemId);
        com.shokiteufel.shokimod.gui.ResetConfirm.confirm("Remove " + name + " x" + countOf(itemId) + "?",
                "Takes " + name + " out of the session, day and total count of the Profit tracker.",
                () -> {
                    remove(itemId);
                    say(Component.literal(name).withStyle(ChatFormatting.WHITE)
                            .append(Component.literal(" is out of the tracker.").withStyle(ChatFormatting.YELLOW)));
                });
    }

    /** Der Reset-Knopf, im Kasten wie in den Einstellungen: erst fragen (Schalter "Ask before reset" im Reiter HUD) */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Profit tracker",
                "Clears the " + view() + " count and its timer. Your item choices stay.",
                () -> {
                    String was = view().toString();
                    reset();
                    say(Component.literal(was + " is back to zero.").withStyle(ChatFormatting.YELLOW));
                });
    }

    /**
     * Eine Ware ganz aus dem Kasten nehmen.
     *
     * Aus allen drei Zeiträumen, genau wie das Nachbessern: Was hier nichts zu suchen
     * hat, hat es im Tag und im Gesamtstand auch nicht.
     */
    public static void remove(String itemId) {
        if (itemId == null) return;
        cfg().counts.remove(itemId);
        cfg().dayCounts.remove(itemId);
        cfg().dayCoins.remove(itemId);
        cfg().totalCounts.remove(itemId);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} removed by hand", itemId);
    }

    /**
     * Der Reset-Knopf: Zählstand und Zeit auf null.
     *
     * Die Auswahl bleibt stehen. Wer sich seine Liste eingerichtet hat, will sie
     * nach dem nächsten Lauf wiederhaben und nicht neu anklicken.
     */
    public static void reset() {
        // Geleert wird, was man gerade ansieht - alles andere wäre eine Überraschung
        switch (view()) {
            case DAY -> clearDay();
            case TOTAL -> clearTotal();
            case SESSION -> clearSession();
        }
        lastActivityMillis = 0L;
        unconfirmedMillis = 0L;
        paused = true;
        dirty = false;
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} reset", view());
    }

    private static void clearDay() {
        cfg().dayCounts.clear();
        cfg().dayCoins.clear();
        cfg().dayUptimeMillis = 0L;
    }

    private static void clearTotal() {
        cfg().totalCounts.clear();
        cfg().totalUptimeMillis = 0L;
        cfg().totalStartedAt = 0L;
    }

    private static void clearSession() {
        cfg().counts.clear();
        cfg().uptimeMillis = 0L;
        cfg().startedAt = 0L;
    }

    /**
     * Alle drei Zeiträume leeren - die Sitzung, den Tag UND den Gesamtstand (Total) -, ohne zu speichern. Die Auswahl der Waren bleibt wie bei {@link #reset}. Der Teil von
     * {@link #resetEverything}, der sich ohne Platte prüfen lässt.
     */
    static void clearAll() {
        clearSession();
        clearDay();
        clearTotal();
        lastActivityMillis = 0L;
        unconfirmedMillis = 0L;
        paused = true;
        dirty = false;
        invalidateRows();
    }

    /**
     * Der Reset aller Tracker ({@code /shoki resettrackers}, {@link TrackerResetAll}): alle drei Zeiträume auf einmal, nicht nur die Ansicht, die gerade offen ist. Die Frage steht
     * dort, nicht hier.
     */
    public static void resetEverything() {
        clearAll();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] session, day and total reset (all trackers)");
    }
}
