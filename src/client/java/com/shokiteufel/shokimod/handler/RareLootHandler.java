package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.DoubleOrNothing;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.RareLootCategory;
import com.shokiteufel.shokimod.data.ModConfig.RareLootCategory.Tier;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.ShokiModToast;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.CollectionData;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.Value;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Seltene Funde aus dem Chat: Stufen-Alarm und Teilen in Party oder Gilde.
 *
 * Hypixel meldet jeden seltenen Fund als "RARE DROP!"-Zeile, gefangene Shards als
 * "CHARM!". Daraus wird der Fund gelesen, sein Wert im Basar oder Auktionshaus
 * nachgeschlagen, und dann greift die höchste Stufe, deren Schwelle er erreicht -
 * mit ihrer eigenen Reaktion. Wer 50M findet, bekommt den 50M-Alarm und nicht
 * zusätzlich die beiden darunter.
 *
 * Das Teilen schickt eine Meldung nach eigener Vorlage in die Party und auf Wunsch
 * in die Gilde, ab einer eigenen Schwelle. Kommt sie als "Party > ..." zurück,
 * wird sie nicht noch einmal gelesen - sonst teilte die Mod ihre eigene Meldung.
 *
 * Jede Entscheidung wird festgehalten - im Log und in einem kurzen Gedächtnis,
 * das der Diagnoseknopf in eine Datei schreibt. Der Tester sieht das Spiel, nicht
 * den Code; die Datei sagt ihm, was die Mod gesehen und warum sie geschwiegen hat.
 *
 * Nachbau von Skysofts Rare Drop Titles und Rare Loot Sharing (LGPL-3.0,
 * Akinsoft), mit drei Stufen statt einer.
 */
public final class RareLootHandler {

    private static final long TOAST_MILLIS = 5000L;
    /** So lange nach "LOOT SHARE You received ..." gilt der nächste Fund als geteilt */
    private static final long LOOTSHARE_WINDOW_MILLIS = 2000L;
    /** So viele Entscheidungen bleiben für den Bericht im Gedächtnis */
    private static final int REMEMBERED_EVENTS = 40;
    private static final String DIAGNOSTICS_FILE = "shokimod-diagnostics.txt";

    /** Die Vorlage, wenn das Feld leer ist - Skysofts Wortlaut */
    public static final String DEFAULT_SHARE_TEMPLATE = "{prefix} {item} {mf} {value}";

    /** Je Stufe eine Farbe, damit man schon am Banner sieht, welche es war */
    private static final int[] TIER_COLOURS = {0x55FF55, 0xFFD700, 0xFF55FF, 0x55FFFF};
    /** Hypixel schreibt Farbnamen im Chat hellviolett - der Alarm bleibt dabei */
    private static final int DYE_COLOUR = 0xFF55FF;

    private static final Pattern LOOTSHARE_RECEIPT = Pattern.compile(
            "^LOOT SHARE You received(?: .+?)? for assisting (?<player>[A-Za-z0-9_]{1,16})!(?: \\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s{2,}");

    /** Zeilen anderer Spieler und eigene geteilte Meldungen */
    private static final String[] SKIPPED_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};

    /**
     * Solange läuft ein angefangenes Beutebündel aus dem Nucleus. Alle Zeilen fallen in
     * derselben Sekunde; die Frist ist nur das Netz für den Fall, dass die Schlusszeile
     * ausbleibt - sonst würde die nächste Chatzeile Stunden später noch als Fund gelten.
     */
    private static final long BUNDLE_WINDOW_MILLIS = 10_000L;
    /** Und so viele Zeilen höchstens, falls Hypixel die Schlusszeile einmal ändert */
    private static final int BUNDLE_MAX_LINES = 40;
    private static long bundleUntil = 0L;
    private static int bundleLines = 0;

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Deque<String> events = new ArrayDeque<>();
    private static long lastLootShareAt = 0L;
    /**
     * Was gerade schon gemeldet wurde, samt Zeitpunkt.
     *
     * Ein Fund aus dem Chat landet kurz darauf auch im Inventar. Ohne dieses
     * Gedächtnis käme derselbe Hyperion zweimal: einmal von der Zeile, einmal vom
     * Nachzählen.
     */
    private static final Map<String, Long> announced = new HashMap<>();
    private static final long DOUBLE_WINDOW_MILLIS = 20_000L;
    /**
     * Der umgekehrte Fall: Mob-Beute kommt zuerst ins Inventar, die Chatzeile folgt ein bis zwei Sekunden später. So lange nach dem Alarm des Inventarwegs alarmiert die Chatzeile
     * desselben Funds nicht noch einmal (siehe {@link InventoryAlerts}; Meldung des Users 5.12.: "2x Loot nachricht und danach dann Doubled").
     */
    private static final long INVENTORY_FIRST_WINDOW_MILLIS = 10_000L;
    private static final InventoryAlerts<BannerRef> inventoryAlerts = new InventoryAlerts<>(INVENTORY_FIRST_WINDOW_MILLIS);

    /**
     * Was schon in einen Chat gegangen ist, getrennt nach dem Weg, auf dem der Fund kam.
     *
     * Ein Fund kommt oft zweimal: als Chatzeile und kurz darauf als Zugang im Inventar. Geteilt wird auf beiden Wegen - damit er nicht zweimal
     * in der Party steht, merkt sich jeder Weg seine Meldungen, und der andere übergeht, was dort schon steht.
     */
    private static final Map<String, Long> sharedFromChat = new HashMap<>();
    private static final Map<String, Long> sharedFromInventory = new HashMap<>();
    /** Farben, die der Inventarweg schon als gewöhnlichen Fund gemeldet hat - damit die Farbzeile danach nicht noch einmal meldet */
    private static final Map<String, Long> dyeFromInventory = new HashMap<>();
    /** Farben, die die Ankündigung ("WOW!"/"SUPER WOW!") schon behandelt hat - die Beleg-Zeile "LOOT SHARE! <Farbe>" meldet sie nicht noch einmal */
    private static final Map<String, Long> dyeFromLine = new HashMap<>();

    /**
     * Zwischen zwei Zeilen an den Chat liegt mindestens diese Pause.
     *
     * Ein Beutebündel oder ein Sack bringt mehrere wertvolle Funde im selben Tick. Als /pc hintereinander abgeschickt, bremst Hypixel die
     * Zeilen (oder schluckt sie). Die erste geht sofort, die weiteren warten im Ausgang.
     */
    private static final long SEND_GAP_MILLIS = 1500L;
    /** Mehr als so viele Zeilen warten nicht; was darüber hinausgeht, wird nicht mehr geteilt */
    private static final int OUTBOX_MAX = 10;
    private static final Deque<String> outbox = new ArrayDeque<>();
    private static long lastSentAt = 0L;

    /** Der Banner, den ein Fund ausgelöst hat - damit er sich später ändern kann, wenn "JACKPOT!" oder "WOMP WOMP!" folgt (handle: der Griff auf genau diesen Banner, aus {@link DropBanner#lastShown}) */
    private record BannerRef(String name, int amount, double coins, String iconId, Object handle) {
    }

    /** Ein Fund aus dem Chat, der auf sein Ergebnis von "Double or Nothing" wartet: was zum Teilen gebraucht wird, ob das Teilen wartet, und sein Banner (null: keiner) */
    private record Held(Drop drop, String clean, boolean dye, boolean shareHeld, BannerRef banner) {
    }

    /** Erst der Fund, dann das Ergebnis: So lange steht der Banner unverändert da, gezählt ab SEINEM Beginn (er kann hinter anderen anstehen), bevor er zerbröckelt (die RNG-Animation, Wunsch des Users, 5.12.) */
    private static final long CRUMBLE_AFTER_MILLIS = 1_100L;
    /** So lange zerbröckelt der Banner; der große Titel beginnt, wenn die Kacheln fast weg sind */
    private static final long CRUMBLE_MILLIS = 900L;
    private static final long TITLE_DELAY_MILLIS = 600L;
    /** So lange steht der Titel "DELETED!!" oder "DOUBLED!!!" */
    private static final long TITLE_MILLIS = 2_000L;

    /** Wie lange ein Fund auf die Zeile "JACKPOT!" oder "WOMP WOMP!" wartet: Sie folgt ihm unmittelbar, ein paar Ticks genügen */
    private static final long OUTCOME_HOLD_MILLIS = 500L;
    /** Wie lange ein Ergebnis auf seinen Fund wartet, falls seine Zeile vor der des Fundes kam */
    private static final long OUTCOME_MEMORY_MILLIS = 2_000L;
    /** So lange nach einem Ergebnis rechnet die Mod weiter mit weiteren (auch ohne den Helm an der Rüstung zu erkennen) */
    private static final long OUTCOME_SESSION_MILLIS = 10 * 60_000L;
    private static final DoubleOrNothing.Queue<Held> outcomes = new DoubleOrNothing.Queue<>(OUTCOME_HOLD_MILLIS, OUTCOME_MEMORY_MILLIS);
    private static long lastOutcomeAt = 0L;

    private RareLootHandler() {
    }

    public static void register() {
        // Die Listen sollen dastehen, bevor der erste Fund fällt. Ist alles aus,
        // wird hier nichts angestoßen und nichts geholt
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !GameState.Server.isSkyblock()) return;
            if (!active()) return;
            ItemValue.prefetch();
        });
        // Der zweite Weg zum Fund: was ohne Chatzeile im Inventar landet
        com.shokiteufel.shokimod.scanner.ItemChanges.listen(RareLootHandler::onInventoryGains);
        // Der Ausgang der geteilten Zeilen: eine je Pause
        ClientTickEvents.END_CLIENT_TICK.register(RareLootHandler::drainOutbox);
        // Funde, die vergeblich auf das Ergebnis von "Double or Nothing" gewartet haben, gehen unverändert weiter
        ClientTickEvents.END_CLIENT_TICK.register(client -> tickOutcomes());
        // Die Töne, die nacheinander laufen sollen (Einstellung "Several sounds")
        ClientTickEvents.END_CLIENT_TICK.register(client -> RareLootSounds.tick());
    }

    private static RareLootCategory cfg() {
        return ModConfig.INSTANCE.chat.rareLoot;
    }

    /** Alarm oder Teilen eingeschaltet? */
    public static boolean active() {
        RareLootCategory cfg = cfg();
        return cfg.enabled || cfg.shareEnabled;
    }

    /** Nach einem Weltwechsel gilt kein Lootshare-Beleg mehr */
    public static void reset() {
        lastLootShareAt = 0L;
        bundleUntil = 0L;
        bundleLines = 0;
        announced.clear();
        inventoryAlerts.clear();
        sharedFromChat.clear();
        sharedFromInventory.clear();
        dyeFromInventory.clear();
        dyeFromLine.clear();
        // Eine Zeile, die auf einen anderen Server wartet, gehört dort nicht mehr hin
        outbox.clear();
        outcomes.clear();
        lastOutcomeAt = 0L;
        RareLootSounds.clear();
    }

    /**
     * Zugänge aus dem Inventar - Funde, zu denen Hypixel nichts gesagt hat.
     *
     * Bewertet wird genau wie eine Chatzeile: dieselben Stufen, dieselben Schwellen.
     * Was unter der niedrigsten Stufe liegt, löst nichts aus - und das ist der
     * Normalfall, denn hier kommt auch jeder Kieselstein vorbei.
     *
     * Geteilt wird von hier aus seit 2.0.16 auch - wenn "Share inventory finds" an ist, mit
     * denselben Kanälen, Schwellen und Vorlagen wie ein Fund aus dem Chat. Bis 2.0.15 blieb
     * es beim Banner: Hypixel sagt zu manchen Funden gar nichts im Stil von "RARE DROP!"
     * (eine "VERY RARE CROP!"-Zeile etwa liest der Parser nicht), und gerade die gingen
     * mit ihrem Wert an der Party vorbei, obwohl Kasten und Alarm sie zählten.
     */
    public static void onInventoryGains(Map<String, Integer> gains) {
        RareLootCategory cfg = cfg();
        // Alarm und Teilen sind zwei Gründe, hinzusehen; es genügt einer
        boolean sharing = cfg.shareEnabled && cfg.shareInventory;
        if (!cfg.watchInventory || (!cfg.enabled && !sharing)) return;
        if (!GameState.Server.isSkyblock()) return;

        long now = System.currentTimeMillis();
        for (Map.Entry<String, Integer> entry : gains.entrySet()) {
            String itemId = entry.getKey();
            int amount = entry.getValue() == null ? 0 : entry.getValue();
            if (itemId == null || amount <= 0) continue;
            // Essence ist eine Währung, kein Fund: Sie wächst beim Minen stetig weiter,
            // und ein Ruf "seltener Fund" wäre beim nächsten Knochenblock schon wieder
            // fällig. Kasten und Schacht-Bilanz zählen sie trotzdem
            if (itemId.startsWith("ESSENCE_")) continue;
            if (recentlyAnnounced(itemId, now)) continue;

            List<String> candidates = SkyBlockItems.priceCandidates(itemId);
            // Wartet derselbe Fund im Chat mit dem Teilen noch auf sein Ergebnis von "Double or Nothing", überlässt ihm der Inventarweg das Teilen (sonst ginge es doppelt oder für einen gelöschten Fund)
            if (outcomes.holds(h -> h.shareHeld() && overlaps(candidatesFor(h.drop()), candidates))) {
                note("inventory " + itemId + " x" + amount + ": the chat line holds the share for Double or Nothing, left to it");
                continue;
            }
            // Eine Farbe meldet ihre Chatzeile ("WOW! ... found a ... Dye!"). Hat die Farbe Alarm und Teilen schon
            // ganz übernommen, bleibt dem Inventarweg nichts zu tun: sonst käme dieselbe Farbe, wenn der Zugang
            // vor der Zeile eintrifft, ein zweites Mal als gewöhnlicher Fund
            if (isDyeItem(candidates)) {
                DyeRoute route = dyeRoute(cfg, true);
                if (!route.tierAlert() && !route.ordinaryShare()) {
                    note("dye " + itemId + " from the inventory: left to the dye line");
                    continue;
                }
            }
            Drop drop = new Drop(readableName(itemId), amount, "", candidates);
            evaluate(drop, "inventory " + itemId + " x" + amount, now, false, true);
        }
    }

    /** Der eigene Preis einer Ware, wenn einer eingetragen ist */
    private static Value ownPrice(List<String> candidates, int amount) {
        for (int i = 0; i < candidates.size(); i++) {
            String itemId = candidates.get(i);
            if (itemId == null) continue;

            double own = com.shokiteufel.shokimod.handler.ProfitTracker.customPrice(itemId);
            if (own > 0) return new Value(own * Math.max(1, amount), itemId, ItemValue.Source.CUSTOM);
        }
        return null;
    }

    /** Der Name, wie ihn Hypixels Liste schreibt - sonst aus der Kennung gebildet */
    private static String readableName(String itemId) {
        String name = ItemNames.displayName(itemId);
        return name == null || name.isBlank() ? SkyBlockItems.readableName(itemId) : name;
    }

    private static boolean recentlyAnnounced(String itemId, long now) {
        Long at = announced.get(itemId);
        return at != null && now - at <= DOUBLE_WINDOW_MILLIS;
    }

    /** Merkt sich einen gemeldeten Fund unter allen Schreibweisen, die zu ihm gehören */
    private static void rememberAnnounced(List<String> candidates, long now) {
        if (announced.size() > 200) announced.clear();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i) != null) announced.put(candidates.get(i), now);
        }
    }

    /**
     * @param plain die Chatzeile ohne Farbcodes
     */
    public static void onChatMessage(String plain) {
        if (plain == null || !active()) return;
        if (!GameState.Server.isSkyblock()) return;

        String clean = plain.trim();
        long now = System.currentTimeMillis();

        // Fremde Zeilen fliegen zuerst raus, noch vor der Bündel-Erkennung.
        //
        // Vorher stand diese Prüfung weiter unten - eine Zeile im Gildenchat mit dem
        // Wortlaut einer Bündel-Überschrift hätte also ein Bündel eröffnet, und
        // was danach im Chat stand, wäre als eigener Fund gewertet worden. Solange es
        // nur um das Nucleus ging, war die Überschrift zu lang zum Nachtippen; die
        // Leichen melden sich kürzer, und damit ist es zu einfach geworden
        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return;
        }

        // Double or Nothing: "JACKPOT! You just DOUBLED a X!" / "WOMP WOMP! You just DELETED a X!". Die Zeile ist kein Fund; sie entscheidet über den Fund, der gerade gemeldet wurde
        DoubleOrNothing.Outcome outcome = DoubleOrNothing.parse(clean);
        if (outcome != null) {
            onOutcome(outcome, now);
            return;
        }

        // Farben kommen vor dem Bündel dran.
        //
        // Sonst verschwände eine Farbmeldung, die während eines offenen Bündels
        // eintrifft, in dessen Zeilenzähler - und dort würde sie als Beutezeile
        // gelesen, was sie nicht ist
        RareLootParser.DyeFind farbe = RareLootParser.parseDye(clean);
        if (farbe != null) {
            if (!cfg().dyeDrops) {
                note("dye \"" + clean + "\": dye drops are off");
            } else if (!eigeneFarbe(farbe.player()) && !cfg().dyeDropsFromOthers) {
                note("dye by " + farbe.player() + ": not me, and other players' dyes are off");
            } else if (farbe.shared() && anyRecent(dyeFromLine, candidatesFor(farbe.drop()), now)) {
                // Kam die Beleg-Zeile vor der Ankündigung, hat sie die Farbe schon gemeldet
                note("dye \"" + clean + "\": the lootshare line already dealt with it");
            } else {
                // Gemerkt, damit die Beleg-Zeile "LOOT SHARE! <Farbe>" gleich danach nicht noch einmal meldet
                remember(dyeFromLine, candidatesFor(farbe.drop()), now);
                dispatch(farbe.drop(), clean, now, true);
            }
            return;
        }

        // "LOOT SHARE! Iceberg Dye": Dem Finder war die Farbe nicht genug, er hat sie geteilt - und diese Zeile bekommt nur, wer sie
        // wirklich erhalten hat. Die Ankündigung davor ("SUPER WOW! ... lootshared an Iceberg Dye!") geht an den ganzen Server und
        // wird bei fremden Findern gern übergangen (Schalter "Dyes from other players" aus) - die eigene Farbe darf deshalb nicht
        // verloren gehen
        Drop erhalten = RareLootParser.parseDyeShare(clean);
        if (erhalten != null) {
            lastLootShareAt = now;
            if (!cfg().dyeDrops) {
                note("shared dye \"" + clean + "\": dye drops are off");
            } else if (anyRecent(dyeFromLine, candidatesFor(erhalten), now)) {
                note("shared dye \"" + clean + "\": the announcement line above already dealt with it");
            } else {
                note("shared dye \"" + clean + "\": received as a lootshare, counts as my own");
                remember(dyeFromLine, candidatesFor(erhalten), now);
                evaluate(erhalten, clean, now, true);
            }
            return;
        }

        // Eine WOW-Zeile, die nicht passt, wird vermerkt.
        //
        // Ohne diesen Vermerk ginge ein Farbfund, den das Muster nicht kennt, völlig
        // spurlos vorbei - in der Diagnose stünde nichts, und man könnte nur raten.
        // So steht die Zeile da, und beim nächsten Mal ist klar, woran es lag
        if (clean.regionMatches(true, 0, "WOW!", 0, 4) || clean.regionMatches(true, 0, "SUPER WOW!", 0, 10)) {
            note("unmatched WOW line: \"" + clean + "\"");
        }

        // Das Beutebündel aus dem Crystal Nucleus meldet seine Funde nicht einzeln,
        // sondern als Liste unter einer Überschrift. Diese Zeilen tragen keines der
        // Kennzeichen ("RARE DROP!", "You dug out"), auf die der Parser sonst hört.
        if (RareLootParser.isBundleStart(clean)) {
            bundleUntil = now + BUNDLE_WINDOW_MILLIS;
            bundleLines = 0;
            note("nucleus bundle: start");
            return;
        }
        if (bundleUntil > 0L) {
            if (now > bundleUntil || RareLootParser.isBundleEnd(clean) || ++bundleLines > BUNDLE_MAX_LINES) {
                note("nucleus bundle: end after " + bundleLines + " line(s)");
                bundleUntil = 0L;
                bundleLines = 0;
            } else {
                Drop bundled = RareLootParser.parseBundleLine(clean);
                if (bundled != null) {
                    evaluate(bundled, clean, now);
                    return;
                }
                // Überschrift oder Leerzeile: das Bündel läuft weiter, die Zeile ist
                // aber auch für die übrigen Regeln keine - hier ist Schluss
                return;
            }
        }

        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return;
        }
        if (LOOTSHARE_RECEIPT.matcher(clean).matches()) {
            lastLootShareAt = now;
            // Sonst nur ein Vermerk für den folgenden Fund. Bei Shards aber ist diese Zeile
            // die einzige Meldung - dann zählt sie selbst als Fund und läuft weiter
            if (RareLootParser.parse(clean) == null) return;
        }

        Drop drop = RareLootParser.parse(clean);
        if (drop == null) return;
        dispatch(withoutGuessing(clean, drop), clean, now, false);
    }

    /**
     * Ein Pet ohne Seltenheit in der Zeile: Die Kennungen aller Stufen stehen zur Wahl, und die erste mit Preis wäre geraten (ein Common Slug wurde als
     * Epic für 2,5m gemeldet). Dann gilt nur die niedrigste Stufe; das Pet im Inventar, aus dem auch der Profit Tracker liest, nennt die wahre.
     */
    static Drop withoutGuessing(String clean, Drop drop) {
        if (!clean.startsWith("PET DROP!") || drop.itemIdCandidates().size() <= 1) return drop;
        return new Drop(drop.displayName(), drop.amount(), drop.context(), List.of(drop.itemIdCandidates().get(0)));
    }

    // ------------------------------------------------------------------ Double or Nothing

    /**
     * Ein Fund aus dem Chat. Der Banner (Alarm) kommt sofort, wie immer. Folgt eine Zeile von "Double or Nothing" - "JACKPOT! You just DOUBLED ..." oder "WOMP WOMP! You just DELETED ..." -, wechselt
     * er kurz danach: Er zerbröckelt, und mitten auf dem Bildschirm steht groß "DELETED!!" in Rot oder "DOUBLED!!!" in Grün, ohne Kasten (Wunsch des Users, 5.12.: "wie eine RNG-Animation").
     * Zurückgehalten wird nur das Teilen in Party und Gilde, und nur wenn ein Ergebnis zu erwarten ist (Helm an, oder es kam eben eines): Eine gesendete Zeile lässt sich nicht zurückholen.
     */
    private static void dispatch(Drop drop, String clean, long now, boolean dye) {
        String reason = expecting(now);
        boolean holdShare = reason != null && cfg().shareEnabled;
        BannerRef banner = evaluate(drop, clean, now, dye, false, true, !holdShare);
        Held held = new Held(drop, clean, dye, holdShare, banner);
        DoubleOrNothing.Offered offered = outcomes.offer(held, drop.displayName(), now, true);
        if (offered.state() == DoubleOrNothing.State.RESOLVED) {
            resolve(held, offered.outcome(), now);
        } else {
            // Warum (nicht) gewartet wird, steht im Vermerk: Fehlt der Wechsel im Banner, sieht man hier, ob und was der Helm war
            note("drop \"" + clean + "\" waits for a Double or Nothing line (" + (holdShare ? "share held: " + reason : "share not held: " + headInfo()) + ")");
        }
    }

    /** Ein Ergebnis kommt: Wartet sein Fund, ist er jetzt entschieden; sonst wird es kurz gemerkt, bis der Fund kommt */
    private static void onOutcome(DoubleOrNothing.Outcome outcome, long now) {
        lastOutcomeAt = now;
        DoubleOrNothing.Resolved<Held> resolved = outcomes.outcome(outcome, now);
        if (resolved != null) {
            resolve(resolved.value(), resolved.outcome(), now);
        } else {
            note("Double or Nothing: " + outcome.kind() + " " + outcome.item() + " x" + outcome.amount() + " (its drop line has not come yet)");
        }
    }

    /** Ein Fund ist entschieden: Sein Banner bekommt das Ergebnis mit (er zerbröckelt, wenn seine Zeit da ist); das Teilen, das gewartet hat, geht nicht (DELETED) oder mit der doppelten Menge (DOUBLED) raus */
    private static void resolve(Held held, DoubleOrNothing.Outcome outcome, long now) {
        Drop drop = held.drop();
        boolean deleted = outcome.kind() == DoubleOrNothing.Kind.DELETED;
        int amount = deleted ? drop.amount() : DoubleOrNothing.doubledAmount(drop.amount(), outcome.amount());
        note("drop \"" + held.clean() + "\": " + (deleted ? "deleted" : "doubled -> x" + amount) + " by Double or Nothing"
                + (held.banner() == null ? " (no banner to change)" : ""));
        if (held.banner() != null) armBanner(held.banner(), outcome);
        if (!held.shareHeld()) return;
        if (deleted) {
            note("  not shared: the find was deleted");
            return;
        }
        evaluate(new Drop(drop.displayName(), amount, drop.context(), drop.itemIdCandidates()), held.clean(), now, held.dye(), false, false, true);
    }

    /** Jeden Tick: Funde, die vergeblich auf ihr Ergebnis gewartet haben, werden (falls das Teilen wartete) unverändert geteilt */
    private static void tickOutcomes() {
        // Was der Banner zu seinem Ablauf zu sagen hat (Zerbröckeln, Titel, Verdrängung) - ohne das sieht man im Vermerk nur, dass er "bereit" war
        for (String e = DropBanner.pollEvent(); e != null; e = DropBanner.pollEvent()) note("banner: " + e);
        if (outcomes.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Held held : outcomes.expire(now)) {
            if (!held.shareHeld()) continue;
            note("drop \"" + held.clean() + "\": no Double or Nothing line came, shared as it is");
            evaluate(held.drop(), held.clean(), now, held.dye(), false, false, true);
        }
    }

    /**
     * Das Ergebnis an den Banner hängen: Er zerbröckelt {@link #CRUMBLE_AFTER_MILLIS} nach SEINEM Beginn, danach steht groß "DELETED!!" in Rot oder "DOUBLED!!!" in Grün auf dem Bildschirm (mit
     * dem Fund klein darunter). Der Banner zählt selbst: Er kann hinter anderen anstehen, und der Titel soll nie vor ihm kommen.
     */
    private static void armBanner(BannerRef banner, DoubleOrNothing.Outcome outcome) {
        boolean deleted = outcome.kind() == DoubleOrNothing.Kind.DELETED;
        String subtitle;
        if (deleted) {
            subtitle = DoubleOrNothing.deletedSubtitle(banner.name(), banner.amount());
        } else {
            int amount = DoubleOrNothing.doubledAmount(banner.amount(), outcome.amount());
            String worth = banner.coins() < 0 ? "" : ItemValue.format(banner.coins() * amount / Math.max(1, banner.amount()));
            subtitle = DoubleOrNothing.doubledSubtitle(banner.name(), amount, worth);
        }
        String title = deleted ? DoubleOrNothing.DELETED_TITLE : DoubleOrNothing.DOUBLED_TITLE;
        int rgb = deleted ? DoubleOrNothing.DELETED_RGB : DoubleOrNothing.DOUBLED_RGB;
        boolean armed = DropBanner.armOutcome(banner.handle(), CRUMBLE_AFTER_MILLIS, CRUMBLE_MILLIS, title, subtitle, rgb, TITLE_DELAY_MILLIS, TITLE_MILLIS);
        // Ist der Banner schon weg, kommt der Titel gleich: Der Fund war einen Alarm wert, und das Ergebnis gehört dazu
        if (!armed) DropBanner.showTitle(title, subtitle, rgb, 0L, TITLE_MILLIS);
        note("banner for " + banner.name() + ": " + (armed ? "armed, crumbles " + CRUMBLE_AFTER_MILLIS + " ms after it starts" : "already gone or fading, title at once") + ", " + outcome.kind());
    }

    /** Ist ein Ergebnis von "Double or Nothing" zu erwarten? Der Helm ist an (Fähigkeit in der Beschreibung des Kopfstücks) oder es kam in den letzten Minuten eines */
    private static String expecting(long now) {
        if (lastOutcomeAt > 0L && now - lastOutcomeAt <= OUTCOME_SESSION_MILLIS) return "a result came in the last minutes";
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return null;
        ItemStack head = client.player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.isEmpty()) return null;
        if (DoubleOrNothing.hasAbility(SkyBlockItems.loreOf(head))) return "helmet ability";
        // Der Name genügt auch, falls die Beschreibung des Kopfstücks nicht (oder anders) ankommt
        if (DoubleOrNothing.isHelmetName(head.getHoverName().getString())) return "helmet name";
        return null;
    }

    /** Für den Vermerk: was auf dem Kopf liegt, damit man sieht, warum der Helm erkannt wurde oder nicht */
    private static String headInfo() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return "no player";
        ItemStack head = client.player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.isEmpty()) return "head: empty";
        List<String> lore = SkyBlockItems.loreOf(head);
        return "head: '" + head.getHoverName().getString() + "', " + lore.size() + " lore lines, first: '" + (lore.isEmpty() ? "" : lore.get(0)) + "'";
    }

    private static boolean overlaps(List<String> a, List<String> b) {
        for (String id : a) {
            if (id != null && b.contains(id)) return true;
        }
        return false;
    }

    /**
     * Hat die Farbe der eigene Spieler gefunden?
     *
     * Ohne bekannten Namen gilt sie als fremd: Lieber eine eigene Farbe verpassen als
     * bei jeder fremden losgehen - die Meldung geht an den ganzen Server.
     */
    private static boolean eigeneFarbe(String finder) {
        Minecraft client = Minecraft.getInstance();
        if (client.getUser() == null || finder == null) return false;
        return finder.equalsIgnoreCase(client.getUser().getName());
    }

    /**
     * Einen erkannten Fund bewerten und melden.
     *
     * Steht bewusst für sich: Ein Fund aus dem Nucleus-Bündel soll durch dieselben
     * Preise, Stufen und Meldungen laufen wie ein einzeln gemeldeter, damit beide nie
     * auseinanderlaufen können.
     */
    private static void evaluate(Drop drop, String clean, long now) {
        evaluate(drop, clean, now, false, false);
    }

    private static void evaluate(Drop drop, String clean, long now, boolean dye) {
        evaluate(drop, clean, now, dye, false);
    }

    /**
     * @param dye         ob der Fund eine Farbe ist - die hat ihren eigenen Alarm
     * @param fromInventory ob der Fund vom Nachzählen kommt statt aus dem Chat
     */
    private static void evaluate(Drop drop, String clean, long now, boolean dye, boolean fromInventory) {
        evaluate(drop, clean, now, dye, fromInventory, true, true);
    }

    /**
     * @param alerts ob Banner, Toast, Chatzeile und Ton kommen (false: nur Teilen - der Alarm kam schon, das Ergebnis von "Double or Nothing" ist jetzt da)
     * @param shares ob in Party und Gilde geteilt werden darf (false: das Teilen wartet auf das Ergebnis)
     * @return der Banner, der dabei eingeblendet wurde (damit er sich später ändern kann), oder null
     */
    private static BannerRef evaluate(Drop drop, String clean, long now, boolean dye, boolean fromInventory, boolean alerts, boolean shares) {
        RareLootCategory cfg = cfg();
        BannerRef banner = null;
        List<String> candidates = candidatesFor(drop);
        // Ein selbst eingetragener Preis geht vor. Er steht in der Liste unter
        // /shoki profit, und wer ihn dort setzt, sagt damit, was die Ware ihm wert ist -
        // dann soll der Alarm nicht den Markt fragen und zu einer anderen Zahl kommen
        Value value = ownPrice(candidates, drop.amount());
        if (value == null) {
            value = ItemValue.resolve(candidates, drop.amount(), cfg.shardPriceMode, cfg.bazaarPriceMode);
        }
        boolean lootshare = lastLootShareAt > 0L && now - lastLootShareAt <= LOOTSHARE_WINDOW_MILLIS;

        note("drop \"" + clean + "\" -> name=" + drop.displayName() + " x" + drop.amount()
                + " ids=" + candidates
                + (value == null ? " value=UNKNOWN" : " value=" + ItemValue.format(value.coins())
                + " via " + value.itemId() + "/" + value.source()));

        Minecraft client = Minecraft.getInstance();

        // Eine Farbe - aus ihrer Chatzeile oder als Zugang im Inventar - geht immer zuerst durch die Farben-Regeln.
        // Was sie übernehmen (Alarm, Teilen), läuft für diese Farbe nie noch einmal als gewöhnlicher Fund
        boolean dyeFind = dye || (fromInventory && cfg.dyeDrops && isDyeItem(candidates));
        DyeRoute route = dyeFind ? dyeRoute(cfg, fromInventory) : null;

        if (!alerts) {
            // Nur teilen: Der Alarm kam schon
        } else if (route != null && route.dyeAlert()) {
            // Farben laufen nicht über die Schwellen.
            //
            // Ihr Wert sagt wenig: Eine Tentacle Dye steht heute in keiner Auktion und
            // hat damit gar keinen Preis - durch die Stufen fällt sie lautlos hindurch,
            // obwohl gerade sie die ist, die man sehen will. Deshalb feuert der
            // Farb-Alarm immer, und der Preis ist nur noch eine Zeile im Banner
            note("  dye alert" + (value == null ? " (no price known - showing it anyway)" : ""));
            rememberAnnounced(candidates, now);
            announce(client, cfg.dyeBanner, cfg.dyeDesign, cfg.dyeToast, cfg.dyeChat, cfg.dyeSound, DYE_SOUND_RANK,
                    "Dye", DYE_COLOUR, headline(drop),
                    value == null ? -1 : value.coins(),
                    value == null ? firstId(candidates) : value.itemId());
            if (cfg.dyeBanner) banner = new BannerRef(drop.displayName(), drop.amount(), value == null ? -1 : value.coins(), value == null ? firstId(candidates) : value.itemId(), DropBanner.lastShown());
        } else if (cfg.enabled && (route == null || route.tierAlert())) {
            // Mob-Beute (Slayer-Boss, RNG-Meter) kommt zuerst ins Inventar, die Chatzeile ein bis zwei Sekunden danach. Hat der Inventarweg schon gemeldet, bestätigt die Zeile nur: kein
            // zweiter Alarm, aber der Banner des ersten bleibt in der Hand, damit "Double or Nothing" ihn noch ändern kann. Farben haben ihren eigenen Weg (dyeFromInventory)
            InventoryAlerts.Taken<BannerRef> earlier = route == null && !fromInventory ? inventoryAlerts.take(candidates, now) : null;
            if (earlier != null) {
                note("  no alert: the inventory already announced this find, the chat line only confirms it");
                banner = earlier.payload();
            } else if (route != null && !fromInventory && anyRecent(dyeFromInventory, candidates, now)) {
                // Der Zugang im Inventar war vor der Farbzeile da und hat schon gemeldet
                note("  no alert: the inventory already announced this dye");
            } else if (value == null) {
                note("  no alert: no price known for any id");
            } else {
                Tier tier = tierFor(value.coins());
                if (tier == null) {
                    note("  no alert: below every enabled tier");
                } else {
                    note("  alert tier " + tier.number());
                    rememberAnnounced(candidates, now);
                    if (route != null && fromInventory) remember(dyeFromInventory, candidates, now);
                    announce(client, tier, headline(drop), value.coins(), value.itemId());
                    if (tier.banner()) banner = new BannerRef(drop.displayName(), drop.amount(), value.coins(), value.itemId(), DropBanner.lastShown());
                    // Der Alarm des Inventarwegs: die Chatzeile desselben Funds holt ihn ab, statt noch einmal zu alarmieren
                    if (fromInventory && route == null) inventoryAlerts.remember(candidates, now, banner);
                }
            }
        }

        // Eine Farbe wird geteilt, wenn ihr eigener Schalter das sagt - auch wenn das Teilen sonst aus ist und auch
        // ohne den Farb-Alarm. Die Kanäle bleiben die eingestellten
        if (shares && route != null && route.dyeShare()) share(client, drop, value, lootshare, true);

        // Ein Fund aus dem Inventar wird nur geteilt, wenn "Share inventory finds" an ist - siehe
        // onInventoryGains. Teilt die Farbe schon selbst, ist der gewöhnliche Weg für sie gesperrt:
        // zweimal dieselbe Zeile ist Spam, und die Farbe hat Vorrang
        boolean farbeSchonGeteilt = route != null && !route.ordinaryShare();
        if (shares && cfg.shareEnabled && (!fromInventory || cfg.shareInventory) && !farbeSchonGeteilt) {
            // Derselbe Fund steht oft als Chatzeile und als Zugang im Inventar da. Was der andere Weg
            // schon geteilt hat, teilt dieser nicht noch einmal
            Map<String, Long> other = fromInventory ? sharedFromChat : sharedFromInventory;
            if (anyRecent(other, candidates, now)) {
                note("  not shared: the same find was already shared from the "
                        + (fromInventory ? "chat line" : "inventory"));
            } else if (share(client, drop, value, lootshare)) {
                remember(fromInventory ? sharedFromInventory : sharedFromChat, candidates, now);
            }
        }
        return banner;
    }

    /**
     * Was ein Fund, der eine Farbe ist, auf einem Weg auslösen darf.
     *
     * Die Farben-Regeln haben Vorrang: Übernimmt der Farb-Alarm, gibt es für diese Farbe keinen Stufen-Alarm, und übernimmt das
     * Farb-Teilen, keine gewöhnliche Teil-Meldung über die Schwelle. So steht eine Farbe nie zweimal im Chat - weder doppelt aus
     * Farbzeile und Inventar noch einmal als Farbe und einmal als Beute über der Schwelle.
     *
     * @param dyeAlert      der Farb-Alarm meldet
     * @param tierAlert     der Stufen-Alarm darf melden
     * @param dyeShare      die Farbe geht in die Farb-Kanäle
     * @param ordinaryShare die gewöhnliche Teil-Meldung (Schwellen, Vorlage der Stufe) darf senden
     */
    record DyeRoute(boolean dyeAlert, boolean tierAlert, boolean dyeShare, boolean ordinaryShare) {
    }

    /**
     * Der Weg einer Farbe.
     *
     * Aus der Chatzeile meldet und teilt die Farbe selbst, wenn ihre Schalter an sind; was aus ist, fällt auf die gewöhnlichen
     * Regeln zurück. Vom Inventar aus meldet sie nie als Farbe: Ihre Chatzeile ist ihre Meldung, und ein Zugang ohne sie (getauscht,
     * gekauft, aus der Truhe geholt) ist keine Neuigkeit. Sind Alarm und Teilen der Farbe an (und die Farbzeilen werden gelesen), bleibt
     * dem Inventarweg deshalb nichts; ist eines von beiden aus, gilt dort für dieses eine die gewöhnliche Regel, wie bisher.
     */
    static DyeRoute dyeRoute(RareLootCategory cfg, boolean fromInventory) {
        if (fromInventory) {
            boolean ownsAlert = cfg.dyeDrops && cfg.dyeAlert;
            boolean ownsShare = cfg.dyeDrops && cfg.dyeShare;
            return new DyeRoute(false, !ownsAlert, false, !ownsShare);
        }
        return new DyeRoute(cfg.dyeAlert, !cfg.dyeAlert, cfg.dyeShare, !cfg.dyeShare);
    }

    /** Ist eine dieser Kennungen eine Farbe? ("DYE_SANGRIA" ja; "COMPACTED_DYE_SANGRIA" und "DYE_SANGRIA_BLOCK" sind gecraftet und keine) */
    static boolean isDyeItem(List<String> candidates) {
        if (candidates == null) return false;
        for (int i = 0; i < candidates.size(); i++) {
            String id = candidates.get(i);
            if (id != null && id.startsWith("DYE_") && !id.endsWith("_BLOCK")) return true;
        }
        return false;
    }

    /** Steht eine dieser Schreibweisen in dieser Liste, und ist der Eintrag noch frisch? */
    private static boolean anyRecent(Map<String, Long> list, List<String> candidates, long now) {
        for (int i = 0; i < candidates.size(); i++) {
            String id = candidates.get(i);
            if (id == null) continue;
            Long at = list.get(id);
            if (at != null && now - at <= DOUBLE_WINDOW_MILLIS) return true;
        }
        return false;
    }

    private static void remember(Map<String, Long> list, List<String> candidates, long now) {
        if (list.size() > 200) list.clear();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i) != null) list.put(candidates.get(i), now);
        }
    }

    /**
     * Woher die Kennung kommt: erst Hypixels Item-Liste, dann das Raten aus dem Namen.
     *
     * "Ghostly Boots" heißt GHOST_BOOTS - das steht nur in der Liste. Was die Liste
     * nicht kennt, etwa Bücher und Shards, liefert der Parser aus dem Namen.
     */
    /**
     * Ist das eine Zeile aus einem Chat und damit nicht die eigene Meldung?
     *
     * Dieselbe Liste, die auch den Alarm schützt: Eine Zeile "Party > X: RARE DROP! ..."
     * ist ein fremder Fund, und der gehört nicht in den eigenen Kasten.
     */
    public static boolean isChatLine(String clean) {
        if (clean == null) return false;
        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return true;
        }
        return false;
    }

    public static List<String> candidatesFor(Drop drop) {
        LinkedHashSet<String> out = new LinkedHashSet<>(ItemNames.idsFor(drop.displayName()));
        for (String candidate : drop.itemIdCandidates()) {
            // "Wither Spectre" ist im Basar SHARD_WITHER_SPECTER: die Produktliste weiß es
            out.add(ItemValue.canonicalShard(candidate));
        }
        return new ArrayList<>(out);
    }

    private static String headline(Drop drop) {
        return DoubleOrNothing.baseHeadline(drop.displayName(), drop.amount());
    }

    /**
     * Die höchste Stufe, deren Schwelle der Betrag erreicht - oder null.
     *
     * Höchste heißt höchste Schwelle, nicht höchste Nummer: die Reihenfolge im
     * Menü ist nur eine Anzeige. Eine Stufe ohne gültige Schwelle oder mit
     * Schalter aus zählt nicht mit.
     */
    static Tier tierFor(double coins) {
        Tier best = null;
        double bestThreshold = 0;
        for (Tier tier : cfg().tiers()) {
            if (!tier.enabled()) continue;

            double threshold = ItemValue.parseAmount(tier.threshold());
            if (threshold <= 0 || coins < threshold) continue;
            if (best == null || threshold > bestThreshold) {
                best = tier;
                bestThreshold = threshold;
            }
        }
        return best;
    }

    /**
     * Der Testknopf: feuert eine Stufe einmal mit einem Beispiel.
     *
     * Ohne echten Fund, ohne Preisliste - genau die Reaktion, die eingestellt ist.
     * Der Betrag ist die Schwelle der Stufe selbst, damit man sieht, ab wann sie greift.
     */
    public static void test(int number) {
        Tier tier = cfg().tier(number);
        double threshold = ItemValue.parseAmount(tier.threshold());
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            announce(client, tier, "Test: 3x Ghost Shard", Math.max(threshold, 0), "SHARD_GHOST");
            // Beim Testen soll man sehen, welches Design wirklich gezogen wird - und ob es eine
            // eigene Farbe hat oder die der Stufe nimmt
            BannerDesign used = ModConfig.INSTANCE.chat.banner.designOrDefault(tier.design());
            String wanted = tier.design() == null ? "" : tier.design().trim();
            String colourNote = used.colour == null || used.colour.isBlank() ? "tier colour" : "colour " + used.colour;
            String match = used.name.equalsIgnoreCase(wanted) ? "" : " (no design named " + wanted + " - took the first one)";
            if (client.player != null) client.player.sendSystemMessage(Component.literal(
                    "[ShokiMod] Tier " + number + " banner: " + used.name + ", " + colourNote + match));
        });
    }

    /**
     * Der Testknopf für den Farb-Alarm.
     *
     * Mit einer Farbe ohne Preis - denn genau darauf kommt es an: Der Alarm soll auch
     * dann kommen, wenn gerade niemand eine anbietet.
     */
    public static void testDye() {
        RareLootCategory cfg = cfg();
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> announce(client, cfg.dyeBanner, cfg.dyeDesign, cfg.dyeToast,
                cfg.dyeChat, cfg.dyeSound, DYE_SOUND_RANK, "Dye", DYE_COLOUR,
                "Emerald Dye", 65_000_000d, "DYE_EMERALD"));
    }

    /** Davor kommt der Name der Stufe ("Tier 1", "Dye") - das ist der Kanal im CustomSoundPlayer */
    private static final String SOUND_CHANNEL_PREFIX = "rare-loot/";
    /**
     * Der Rang des Farb-Alarms, wenn Töne nacheinander laufen: vor jeder Stufe. Sein Preis sagt wenig (eine Tentacle Dye kann heute keinen haben) -
     * dafür gibt es den eigenen Alarm, und den will man als Erstes hören
     */
    private static final double DYE_SOUND_RANK = Double.POSITIVE_INFINITY;

    private static void announce(Minecraft client, Tier tier, String headline, double coins, String itemId) {
        announce(client, tier.banner(), tier.design(), tier.toast(), tier.chat(), tier.sound(),
                ItemValue.parseAmount(tier.threshold()), "Tier " + tier.number(),
                TIER_COLOURS[Math.min(Math.max(tier.number() - 1, 0), TIER_COLOURS.length - 1)],
                headline, coins, itemId);
    }

    /**
     * Die Meldung selbst - für jede Stufe und für den Farb-Alarm dieselbe.
     *
     * Früher stand hier eine Stufe; der Farb-Alarm ist aber keine. Ausgepackt sind
     * deshalb die vier Reaktionen und das, was im Banner steht - so gibt es weiter
     * genau einen Weg zur Einblendung, statt zweier, die auseinanderlaufen können.
     *
     * @param soundRank wonach die Töne gereiht werden, wenn sie nacheinander laufen: die Schwelle der Stufe;
     *                  der Farb-Alarm geht allen Stufen vor
     * @param coins ein Betrag unter null heißt: kein Preis bekannt. Dann bleibt die
     *              Wertzeile leer, statt eine Null zu behaupten
     */
    private static void announce(Minecraft client, boolean banner, String design, boolean toast,
                                 boolean chat, String sound, double soundRank, String label, int colour,
                                 String headline, double coins, String itemId) {
        String worth = coins < 0 ? "" : ItemValue.format(coins);

        if (banner) {
            // Der Wert geht mit: Fallen mehrere auf einmal, reiht die Einblendung danach
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(design), "",
                    // Ohne Klammern: Was links und rechts vom Wert steht, gehört
                    // zum Aussehen und damit ins Design, nicht hierher
                    headline, worth, label, colour,
                    ItemIcons.stackFor(itemId), Math.max(coins, 0), 0L, itemId);
        }

        if (toast && client.gui.toastManager() != null) {
            client.gui.toastManager().addToast(new ShokiModToast(
                    Component.literal(worth.isEmpty() ? headline : headline + " (" + worth + ")"),
                    TOAST_MILLIS, null));
        }

        if (chat && client.player != null) {
            client.player.sendSystemMessage(Component.literal(
                    "§6" + headline + (worth.isEmpty() ? " " : " §e(" + worth + ") ") + "§8" + label));
        }

        if (sound != null && !sound.isBlank()) {
            // Ein Kanal je Stufe (und für den Farb-Alarm): Zwei Funde fast zugleich - Tier 1 und Tier 2 - sollen beide zu hören sein. Mit einem
            // gemeinsamen Kanal ersetzt der spätere Sound den frühren sofort, und man hört nur einen von beiden. Dieselbe Stufe zweimal
            // startet weiter neu, statt sich auf sich selbst zu legen
            String channel = SOUND_CHANNEL_PREFIX + label;
            if (cfg().soundOrder == RareLootCategory.SoundOrder.RICH_FIRST) {
                // Nacheinander: die Schlange sammelt einen Augenblick und spielt dann die höchste Stufe zuerst
                RareLootSounds.add(sound, channel, soundRank, Math.max(coins, 0));
            } else {
                CustomSoundPlayer.play(sound, AlertVolume.factor(), channel);
            }
        }
    }

    /** Die erste Kennung, damit wenigstens das Bild stimmt, wenn der Preis fehlt */
    private static String firstId(List<String> candidates) {
        return candidates.isEmpty() ? "" : candidates.get(0);
    }

    /**
     * Schickt den Fund in die gewählten Kanäle, sobald er die Teil-Schwelle erreicht.
     *
     * Schwelle 0 heißt: jeden Fund teilen, auch ohne bekannten Wert. Sonst braucht
     * es einen Wert - ein Fund ohne Preis ist nicht "wertlos", nur unbekannt, und
     * wird deshalb nicht geteilt.
     */
    private static boolean share(Minecraft client, Drop drop, Value value, boolean lootshare) {
        return share(client, drop, value, lootshare, false);
    }

    /**
     * @param dye eine Farbe geht an der Schwelle vorbei
     * @return ob der Fund in mindestens einen Chat ging (oder im Ausgang darauf wartet)
     */
    private static boolean share(Minecraft client, Drop drop, Value value, boolean lootshare, boolean dye) {
        RareLootCategory cfg = cfg();
        // Die Vorlage der erreichten Stufe, damit ein 50M-Fund anders klingt als ein 1M-Fund
        Tier reached = value == null ? null : tierFor(value.coins());
        String template = reached == null ? cfg.shareTemplate : cfg.shareTemplateFor(reached.number());
        String message = shareText(drop, value, lootshare, template, cfg.shareMagicFind, cfg.shareValue);

        Channels channels = shareChannels(cfg, value, dye);
        String blocked = channels.reason();
        if (blocked == null && (message == null || message.isBlank())) {
            blocked = "template produced an empty line";
        }
        if (blocked != null) {
            note("  not shared: " + blocked);
            return false;
        }

        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            note("  not shared: no connection");
            return false;
        }

        boolean sent = false;
        if (channels.party()) {
            if (!PartyChat.allowed()) {
                note("  not shared to party: Hypixel says you are in no party");
            } else {
                note("  sharing to party: " + message);
                sent |= send(connection, "pc " + message);
            }
        }
        if (channels.guild()) {
            note("  sharing to guild: " + message);
            sent |= send(connection, "gc " + message);
        }
        return sent;
    }

    /**
     * Schickt eine Zeile an einen Chat - sofort, wenn die Pause seit der letzten um ist und nichts wartet, sonst in den Ausgang.
     *
     * @return false, wenn der Ausgang voll ist und die Zeile deshalb verworfen wurde
     */
    private static boolean send(ClientPacketListener connection, String command) {
        long now = System.currentTimeMillis();
        if (outbox.isEmpty() && now - lastSentAt >= SEND_GAP_MILLIS) {
            connection.sendCommand(command);
            lastSentAt = now;
            return true;
        }
        if (outbox.size() >= OUTBOX_MAX) {
            note("  not shared: " + outbox.size() + " lines are already waiting to be sent");
            return false;
        }
        outbox.add(command);
        note("  waiting to be sent (" + outbox.size() + " in line): " + command);
        return true;
    }

    /** Pro Tick höchstens eine wartende Zeile, und erst nach der Pause */
    private static void drainOutbox(Minecraft client) {
        if (outbox.isEmpty()) return;
        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            outbox.clear();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSentAt < SEND_GAP_MILLIS) return;
        connection.sendCommand(outbox.poll());
        lastSentAt = now;
    }

    /** In welchen Chat ein Fund geht - und, wenn in keinen, warum nicht */
    record Channels(boolean party, boolean guild, String reason) {
    }

    /**
     * Welche Chats diesen Fund bekommen.
     *
     * Jeder Chat entscheidet für sich. Bei Drops hat jeder seine eigene Schwelle: Party ab
     * zehn Millionen und Guild ab fünfunddreißig heißt, dass ein Fund von zwölf nur in
     * die Party geht und einer von vierzig in beide. Farben haben keine Schwelle - ihr Wert
     * sagt wenig, eine Tentacle Dye steht heute in keiner Auktion -, dafür zwei eigene
     * Schalter, die von denen der Drops unabhängig sind.
     */
    static Channels shareChannels(RareLootCategory cfg, Value value, boolean dye) {
        if (dye) {
            if (!cfg.dyeShareParty && !cfg.dyeShareGuild) return new Channels(false, false, "no dye channel chosen");
            return new Channels(cfg.dyeShareParty, cfg.dyeShareGuild, null);
        }
        if (!cfg.shareParty && !cfg.shareGuild) return new Channels(false, false, "no channel chosen");

        boolean party = cfg.shareParty && reaches(value, cfg.shareThreshold);
        boolean guild = cfg.shareGuild && reaches(value, guildThreshold(cfg));
        if (!party && !guild) {
            return new Channels(false, false, value == null && (parseThreshold(cfg.shareThreshold) > 0
                    || parseThreshold(guildThreshold(cfg)) > 0)
                    ? "no price known"
                    : "below the threshold of every chosen chat");
        }
        return new Channels(party, guild, null);
    }

    /** Die Schwelle der Guild: das eigene Feld, und nur wenn das leer ist, die allgemeine */
    static String guildThreshold(RareLootCategory cfg) {
        String own = cfg.shareGuildThreshold;
        return own == null || own.isBlank() ? cfg.shareThreshold : own;
    }

    private static double parseThreshold(String text) {
        return ItemValue.parseAmount(text);
    }

    /** Erreicht der Fund diese Schwelle? Null heißt: alles, auch ohne bekannten Preis */
    private static boolean reaches(Value value, String threshold) {
        double schwelle = parseThreshold(threshold);
        if (schwelle <= 0) return true;
        return value != null && value.coins() >= schwelle;
    }

    /**
     * Warum diese Meldung nicht in die Chats geht - oder null, wenn sie darf.
     *
     * Getrennt vom Senden, damit die Entscheidung ohne laufendes Spiel nachrechenbar ist.
     * Eine Farbe geht an der Schwelle vorbei: Sie hat oft gar keinen Preis, käme also
     * über keine Schwelle - und gerade sie ist der Fund, den man erzählt. Die Kanäle
     * gelten weiter, ohne Ziel wird nichts geschickt.
     */
    static String shareBlocked(RareLootCategory cfg, Value value, boolean dye, String message) {
        String reason = shareChannels(cfg, value, dye).reason();
        if (reason != null) return reason;
        if (message == null || message.isBlank()) return "template produced an empty line";
        return null;
    }

    /**
     * Die Meldung nach Vorlage.
     *
     * Platzhalter: {prefix} wird "RARE DROP!" oder "LOOTSHARE DROP!", {item} der Fund
     * mit Stückzahl, {name} nur der Name, {amount} nur die Zahl, {mf} der
     * Magic-Find-Zusatz in Klammern, {value} der Wert in Klammern, {coins} der
     * blanke Betrag. Was abgeschaltet oder unbekannt ist, wird leer - und die
     * Lücke geschlossen, damit keine doppelten Leerzeichen bleiben.
     */
    static String shareText(Drop drop, Value value, boolean lootshare, String template,
                            boolean withMagicFind, boolean withValue) {
        String pattern = template == null || template.isBlank() ? DEFAULT_SHARE_TEMPLATE : template;
        String mf = withMagicFind && drop.context() != null && !drop.context().isBlank()
                ? "(" + drop.context() + ")" : "";
        String coins = withValue && value != null ? ItemValue.format(value.coins()) : "";
        String worth = coins.isEmpty() ? "" : "(+" + coins + " coins)";

        String out = pattern
                .replace("{prefix}", lootshare ? "LOOTSHARE DROP!" : "RARE DROP!")
                .replace("{item}", headline(drop))
                .replace("{name}", drop.displayName())
                .replace("{amount}", String.valueOf(drop.amount()))
                .replace("{mf}", mf)
                .replace("{value}", worth)
                .replace("{coins}", coins);
        return MULTI_SPACE.matcher(out).replaceAll(" ").trim();
    }

    /** Ins Log und ins Gedächtnis - beides, damit der Bericht auch ohne Log etwas sagt */
    private static void note(String text) {
        ShokiMod.LOGGER.info("[RareLoot] {}", text);
        synchronized (events) {
            events.addLast(LocalDateTime.now().format(CLOCK) + " " + text);
            while (events.size() > REMEMBERED_EVENTS) events.removeFirst();
        }
    }

    /**
     * Der Diagnoseknopf: schreibt alles Wissenswerte neben latest.log und öffnet den Ordner.
     *
     * Version, Ort, Einstellungen, Zustand der drei Listen und die letzten
     * Entscheidungen. Eine Datei, die man einfach weiterschicken kann - der Tester
     * muss nichts suchen und nichts abtippen.
     */
    public static void writeDiagnostics() {
        Path logs = FabricLoader.getInstance().getGameDir().resolve("logs");
        Path file = logs.resolve(DIAGNOSTICS_FILE);
        String report = buildReport(logs);

        try {
            Files.createDirectories(logs);
            Files.writeString(file, report, StandardCharsets.UTF_8);
            ShokiMod.LOGGER.info("[RareLoot] diagnostics written to {}", file);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[RareLoot] could not write diagnostics: {}", e.toString());
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("§6[ShokiMod] §eDiagnostics written to §f" + file));
        }
        com.mojang.blaze3d.Blaze3D.openPath(logs);
    }

    private static String buildReport(Path logs) {
        RareLootCategory cfg = cfg();
        StringBuilder out = new StringBuilder();
        String version = FabricLoader.getInstance().getModContainer("shokimod")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");

        out.append("ShokiMod ").append(version).append(" - Rare Loot diagnostics\n");
        out.append("written ").append(LocalDateTime.now()).append('\n');
        out.append("send this file together with ").append(logs.resolve("latest.log")).append("\n\n");

        out.append("[location]\n");
        out.append("skyblock=").append(GameState.Server.isSkyblock())
                .append(" area=").append(GameState.Server.map)
                .append(" server=").append(GameState.Server.id).append("\n\n");

        out.append("[settings]\n");
        out.append("enabled=").append(cfg.enabled)
                .append(" shardPrice=").append(cfg.shardPriceMode)
                .append(" bazaarPrice=").append(cfg.bazaarPriceMode)
                .append(" alertVolume=").append(AlertVolume.factor()).append('\n');
        out.append("tier1Design=").append(cfg.tier1Design)
                .append(" tier2Design=").append(cfg.tier2Design)
                .append(" tier3Design=").append(cfg.tier3Design).append("\n\n");

        out.append("[guild]\n").append(GuildEvents.status()).append("\n\n");

        out.append("[collections]\n").append(CollectionData.status()).append("\n\n");

        out.append("[banners]\n");
        List<BannerDesign> designs = ModConfig.INSTANCE.chat.banner.designs;
        if (designs == null || designs.isEmpty()) out.append("(none)\n");
        else for (BannerDesign d : designs) {
            out.append(d.name).append(": colour=").append(d.colour == null || d.colour.isBlank() ? "tier" : d.colour)
                    .append(" anchor=").append(d.anchor).append(" bg=").append(d.background)
                    .append(" x=").append(d.x).append(" y=").append(d.y).append(" scale=").append(d.scale).append('\n');
        }
        for (Tier tier : cfg.tiers()) {
            out.append("tier").append(tier.number())
                    .append(": enabled=").append(tier.enabled())
                    .append(" threshold=").append(tier.threshold())
                    .append(" (=").append((long) ItemValue.parseAmount(tier.threshold())).append(")")
                    .append(" banner=").append(tier.banner())
                    .append(" banner=").append(tier.design())
                    .append(" toast=").append(tier.toast())
                    .append(" chat=").append(tier.chat())
                    .append(" sound=").append(tier.sound()).append('\n');
        }
        out.append("share: enabled=").append(cfg.shareEnabled)
                .append(" inventory=").append(cfg.shareInventory)
                .append(" party=").append(cfg.shareParty)
                .append(" guild=").append(cfg.shareGuild)
                .append(" party-from=").append(cfg.shareThreshold)
                .append(" (=").append((long) ItemValue.parseAmount(cfg.shareThreshold)).append(")")
                .append(" guild-from=").append(guildThreshold(cfg))
                .append(" (=").append((long) ItemValue.parseAmount(guildThreshold(cfg))).append(")")
                .append(" dyes=").append(cfg.dyeShare)
                .append(" dye-party=").append(cfg.dyeShareParty)
                .append(" dye-guild=").append(cfg.dyeShareGuild)
                .append(" mf=").append(cfg.shareMagicFind)
                .append(" value=").append(cfg.shareValue)
                .append(" template=\"").append(cfg.shareTemplate).append("\"")
                .append(" tier1=\"").append(cfg.shareTemplate1).append("\"")
                .append(" tier2=\"").append(cfg.shareTemplate2).append("\"")
                .append(" tier3=\"").append(cfg.shareTemplate3).append("\"\n\n");

        out.append("[performance]\n")
           .append(com.shokiteufel.shokimod.scanner.PerformanceState.status()).append("\n\n");

        out.append("[pets]\n")
           .append(com.shokiteufel.shokimod.scanner.PetState.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.PetProfitData.status()).append("\n\n");

        out.append("[shards]\n")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.status()).append("\n")
           .append("  in the box: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.amounts()).append("\n  ")
           .append("  one slot: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.sample()).append("\n  ")
           .append("  first entries: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.sample(8)).append("\n")
           .append(com.shokiteufel.shokimod.util.BazaarLive.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.CraftProfitData.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.ShardProfitData.status()).append("\n\n");

        out.append("[price lists]\n");
        for (String line : ItemValue.statusLines()) out.append(line).append('\n');
        out.append('\n');

        out.append("[recent decisions, oldest first]\n");
        synchronized (events) {
            if (events.isEmpty()) out.append("(none since start)\n");
            for (String event : events) out.append(event).append('\n');
        }
        return out.toString();
    }
}
