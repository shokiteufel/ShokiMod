package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest einen Fund aus Hypixels Chatzeile.
 *
 * "RARE DROP! Enchanted Book (Flash I) (+289 Magic Find)" wird zu: Anzeigename
 * "Flash I", Stueckzahl 1, Kontext "+289 MF" und einer Liste moeglicher Kennungen,
 * unter denen der Basar oder das Auktionshaus den Fund fuehren koennte. Die
 * Kennung steht nicht in der Zeile; sie wird aus dem Namen gebildet und spaeter
 * gegen die Preislisten geprueft - die erste mit Preis gewinnt.
 *
 * Portiert aus Skysofts RareLootChatParser, RareLootItemIds und
 * RareLootDisplayNames (LGPL-3.0, Akinsoft), ohne die Pet-Aufloesung: die braucht
 * ein Item-Repo, das diese Mod nicht mitfuehrt.
 */
public final class RareLootParser {

    /** Ein erkannter Fund */
    public record Drop(String displayName, int amount, String context, List<String> itemIdCandidates) {
    }

    private static final Pattern DUG_OUT = Pattern.compile(
            "^(?:(?:(?:VERY|CRAZY)\\s+)?RARE DROP!\\s+|Wow!\\s+)?You dug out(?: an? )?(?<drop>.+?)!(?: .*)?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Ein Pet als Beute: "PET DROP! COMMON Baby Yeti".
     *
     * Pets fallen nicht als "RARE DROP!", sondern unter eigener Ueberschrift, und die
     * Seltenheit steht als Wort vor dem Namen. Die Form liest auch Feesh (Apache-2.0,
     * Sleepy-Panda) in seinem RareDropsPublisher; hier ist sie eigen umgesetzt. Die
     * Seltenheit ist dort wie hier freiwillig - fehlt sie, bleibt sie offen.
     */
    private static final Pattern PET_DROP = Pattern.compile(
            "^PET DROP!\\s+(?:(?<rarity>LEGENDARY|MYTHIC|EPIC|RARE|UNCOMMON|COMMON)\\s+)?(?<pet>.+?)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final List<String> PET_TIERS = List.of(
            "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
    private static final Pattern DIRECT = Pattern.compile(
            "^(?:(?:VERY|CRAZY)\\s+)?RARE DROP!\\s+(?<drop>.+)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTEXT = Pattern.compile(
            "^(?<drop>.+?)\\s+(?<context>\\([^)]*(?:Magic Find|MF)[^)]*\\))(?:\\s+.*)?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Ein Zuschlag in Klammern hinter dem Namen, der kein Magic Find nennt: "(+162.9)".
     *
     * Hypixel haengt an die Zeile, was den Fund beguenstigt hat. Im Garten steht dort eine Zahl ohne den Namen "Magic Find"
     * ("RARE DROP! Slow and Groovy Vinyl (+162.9)"), und ohne diese Stelle blieb die Klammer im Namen: Aus ihr wurde die
     * Kennung SLOW_AND_GROOVY_VINYL_162_9, die es nirgends gibt - kein Preis, kein Treffer im Inventar, dieselbe Beute stand
     * danach ein zweites Mal im Profit-Kasten. Gelesen wird die Form, nicht der Inhalt: eine Klammer, die mit einem Plus und
     * einer Zahl anfaengt. Eine Klammer, die zum Namen gehoert ("Enchanted Book (Flash I)"), hat kein Plus.
     */
    private static final Pattern BONUS = Pattern.compile(
            "^(?<drop>.+?)\\s*\\(\\s*\\+\\s*[0-9][^()]*\\)\\s*$");
    private static final Pattern AMOUNT = Pattern.compile(
            "^(?<amount>\\d+)\\s*x\\s+(?<drop>.+)$", Pattern.CASE_INSENSITIVE);
    /**
     * Die Menge hinter dem Namen: "Enchanted Golden Carrot x10", auch "x1,500".
     *
     * Das Leerzeichen davor und die Ziffer danach sind entscheidend: "Wishing Compass x" und jedes Wort, das auf x endet,
     * bleiben ein Name. Ohne diese Form wurde "x10" ein Teil der Kennung (ENCHANTED_GOLDEN_CARROT_X10).
     */
    private static final Pattern TRAILING_AMOUNT = Pattern.compile(
            "^(?<drop>.+?)\\s+x(?<amount>[0-9][0-9,]*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ENCHANTED_BOOK = Pattern.compile(
            "^Enchanted Book \\((?<enchant>.+?) (?<level>\\d+|[IVXLCDM]+)\\)$", Pattern.CASE_INSENSITIVE);
    /**
     * Ein gefangener Shard: "CHARM! You charmed the Ghost and received 3 Ghost Shards!"
     *
     * Hypixels Item-Liste fuehrt Shards nicht als Items, der Basar aber als Ware
     * SHARD_<NAME>. "Ghost Shard" wird also zu SHARD_GHOST, "Wiki Tiki Shard" zu
     * SHARD_WIKI_TIKI - gebildet aus dem Namen ohne das Wort Shard.
     */
    private static final Pattern CHARM = Pattern.compile(
            "^CHARM!\\s+You charmed the .+? and received (?<amount>\\d+|an?) (?<shard>.+?) Shards?!?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Was beim Angeln herauskommt.
     *
     * Hypixel meldet jeden Fang als "<GUT> JUNK CATCH! You caught an Old Leather Boot!"
     * oder mit TREASURE statt JUNK, dahinter manchmal ein Zaehler in Klammern. Das ist
     * keine "RARE DROP!"-Zeile, und damit sah der Alarm bisher keinen einzigen Fang -
     * gemeldet wurde es an einem Old Leather Boot, der still blieb.
     *
     * Das Wort vor CATCH wird nicht aufgezaehlt: Hypixel hat GOOD, GREAT, OUTSTANDING
     * und kann morgen ein weiteres haben. Gelesen wird deshalb "irgendein Wort, dann
     * CATCH!" - so traegt die Erkennung auch die Stufe, die es heute noch nicht gibt.
     */
    private static final Pattern FISH_CATCH = Pattern.compile(
            // Vor dem Wort darf ein Zeichen aus Hypixels eigener Schrift stehen (das Angel-Symbol der Zeile); ein Name oder eine Vorsilbe aus
            // Buchstaben davor macht die Zeile dagegen zur Zeile eines anderen Kanals ("Party > ...") - die faellt weiter durch
            "^(?:[^A-Za-z0-9_\\s]\\s*)*(?:\\w+\\s+)?(?:JUNK|TREASURE)?\\s*CATCH!\\s+You caught (?:an?|the)\\s+(?<drop>.+?)!"
                    + "(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Ein Shard im Angel-Fang: "GOOD CATCH! You caught a Stingray Shard x3!" (beim Treasure-Fischen; GOOD, GREAT und OUTSTANDING).
     *
     * Die Menge steht hinter dem Namen, nicht davor wie bei "You caught x3 Timil Shards!". Ohne diese Erkennung galt die Zeile als gewoehnlicher
     * Fang mit der Kennung STINGRAY_SHARD - die Shards des Treasure-Fischens kamen weder in den Profit Tracker noch in den Jagd-Zaehler
     * (User 19.11.). Gelesen wird der Teil, den FISH_CATCH als Fang herausgeloest hat.
     */
    private static final Pattern SHARD_CATCH = Pattern.compile(
            "^(?<shard>.+?) Shards?(?:\\s+x?(?<amount>[0-9][0-9,]*)x?)?$", Pattern.CASE_INSENSITIVE);

    /** Derselbe Shard, anders gemeldet: "You caught x3 Timil Shards! (2)" */
    private static final Pattern CAUGHT = Pattern.compile(
            "^You caught (?:x(?<amount>\\d+) |an? )?(?<shard>.+?) Shards?!(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Die Menge in einer Lootshare-Zeile.
     *
     * Hypixel schreibt sie nicht immer gleich: "2", "x2" (wie in "You caught x3 Timil Shards!"), "2x" (wie in der Safari-Zeile
     * "3x Rockmite Shard"), mit Tausenderkomma ("1,234") und bei einem einzelnen Shard als Artikel ("a", "an"). Wer nur die
     * Ziffer kennt, verliert jede Zeile in einer anderen Schreibweise - ohne Fehler, sie faellt still durch, und der Zaehler steht.
     */
    private static final String SHARE_AMOUNT = "(?<amount>x?[0-9][0-9,]*x?|an?)";

    /**
     * Geteilte Beute: "LOOT SHARE You received 3 Silkbreeze Shards for assisting Outyc!"
     *
     * Bei Shards ist diese Zeile die einzige Meldung - es folgt kein eigener Fund. Wer sie
     * uebergeht, verliert die Shards fuer Anzeige und Jagd-Zaehler.
     */
    private static final Pattern LOOT_SHARE = Pattern.compile(
            // Das Ausrufezeichen hinter "LOOT SHARE" ist neu und war der Grund, warum
            // diese Zeile zuletzt durchfiel
            "^LOOT SHARE!? +You received " + SHARE_AMOUNT + " (?<shard>.+?) Shards? "
                    + "for assisting [A-Za-z0-9_]{1,16}!?(?: *[(][0-9]+[)])?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Dieselbe Beute, anders gemeldet.
     *
     * "LOOT SHARE! You received a Doomspiral Shard from DatingPreposing catching a
     * Doomspiral!" - beim Fangen steht "from ... catching", beim Toeten "for
     * assisting". Wer nur die zweite Form kennt, verliert jede gefangene Beute aus
     * der Party.
     */
    private static final Pattern LOOT_SHARE_CATCH = Pattern.compile(
            "^LOOT SHARE!? +You received " + SHARE_AMOUNT + " (?<shard>.+?) Shards? "
                    + "from .+? catching .+?!?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * Der Fang in der Safari: "CAPTURE! You caught a Bloodbat and gained 2x Bloodbat Shard! (3)".
     *
     * Die Shards kommen dort nur ueber diese Zeile: Sie wandern still in die Hunting Box der normalen Welt, ohne eine weitere Meldung (User,
     * 11.11.) - wer die Zeile nicht liest, verliert jeden Safari-Fang im Profit Tracker. Das Tier steht vorn und gehoert nicht zum Shard; ein
     * Zusatz wie "SPARKLING" darf davor stehen. Die Zahl in Klammern am Ende ist nicht die Menge.
     */
    private static final Pattern SAFARI_CAPTURE = Pattern.compile(
            "^CAPTURE!\\s+.*?You caught\\s+.+?\\s+and gained " + SHARE_AMOUNT + " (?<shard>.+?) Shards?!?(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    private static final String SHARD_PREFIX = "SHARD_";

    /**
     * Die Farbmeldung: "WOW! Shokiteufel found a Necron Dye!"
     *
     * Farben fallen nicht als "RARE DROP!", sondern unter eigener Ueberschrift - und
     * sie geht an den ganzen Server, nicht nur an den Finder. Deshalb steht der Name
     * mit im Muster: Ohne ihn meldete die Mod jede Farbe, die irgendwo auf Hypixel
     * faellt, und das waren die meiste Zeit fremde.
     *
     * Hinter dem Namen kann eine laufende Nummer stehen ("#1,204") - die zaehlt, die
     * wievielte dieser Farbe es auf dem Server ist, und gehoert nicht zum Namen.
     *
     * Das Muster stammt aus Skyblocker (LGPL-3.0, hysky): dort war abzulesen, wie
     * Hypixel die Zeile baut. Die Beschreibung eines fremden Zeilenformats ist eine
     * Tatsache, kein Code - die Umsetzung hier ist eigene Arbeit.
     */
    private static final Pattern DYE_DROP = Pattern.compile(
            // Seit 22.11. gibt es eine zweite Form: "SUPER WOW! [MVP+] Name lootshared an Iceberg Dye!" - der Finder teilt die Farbe mit der
            // Party, und die Ueberschrift ist "SUPER WOW!" statt "WOW!". Beides gilt fuer beide Verben, damit auch "SUPER WOW! ... found"
            // und "WOW! ... lootshared" nicht durchfallen, falls Hypixel sie so mischt
            "^(?:SUPER\\s+)?WOW!\\s+(?:\\[[A-Za-z0-9+]{1,10}]\\s*)?"
                    // Zwischen Rang und Namen steht bei vielen Spielern ein Wappen -
                    // ein Zeichen aus Hypixels eigener Schrift, das kein Buchstabe ist.
                    // Ohne diese Stelle sprang das Muster bei genau denen nicht an, die
                    // eines tragen, und das sind die meisten. Aufgezaehlt wird es nicht:
                    // Welche Zeichen Hypixel dafuer nimmt, aendert sich, und ein Name
                    // besteht ohnehin nur aus Buchstaben, Ziffern und Unterstrich -
                    // alles davor kann also getrost weg
                    + "(?:[^A-Za-z0-9_\\s]\\s*)*"
                    + "(?<player>[A-Za-z0-9_]{1,16})"
                    + " (?<verb>found|lootshared) (?:an?\\s+)?(?<dye>.+? Dye)(?:\\s*#[0-9,.]+)?!$",
            Pattern.CASE_INSENSITIVE);

    /**
     * Die Zeile, die nur der bekommt, dem die Farbe geteilt wurde: "LOOT SHARE! Iceberg Dye".
     *
     * Die Meldung "SUPER WOW! ... lootshared an Iceberg Dye!" geht an den ganzen Server; diese Zeile folgt ihr nur bei denen, die die
     * Farbe wirklich bekommen haben. Sie ist also der Beleg, dass die Farbe im eigenen Inventar liegt - egal, wer sie gefunden hat. Die
     * Zeilen "LOOT SHARE You received ... for assisting ..." (Shards) enden nie auf "Dye" und sind hier nicht gemeint.
     */
    private static final Pattern DYE_SHARE_RECEIPT = Pattern.compile(
            "^LOOT SHARE!?\\s+(?!You )(?<dye>[A-Za-z][A-Za-z' -]*? Dye)\\s*$", Pattern.CASE_INSENSITIVE);

    /**
     * Prismarin ist kein Jagd-Shard, sondern gewoehnliches Material.
     *
     * Ohne diese Ausnahme wuerde "Enchanted Prismarine Shard" zu SHARD_ENCHANTED_PRISMARINE
     * und damit im Jagd-Zaehler landen. Mit ihr bekommt es seine normale Kennung: der Fund
     * wird weiterhin gemeldet und bewertet, nur eben nicht als Jagdbeute gezaehlt.
     */
    private static final java.util.Set<String> NOT_HUNTING = java.util.Set.of(
            "PRISMARINE", "ENCHANTED_PRISMARINE", "EARTH");

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern NOT_ID_CHARS = Pattern.compile("[^A-Z0-9]+");
    private static final Pattern NOT_ASCII = Pattern.compile("[^\\x20-\\x7E]");

    /** Hypixel nennt manche Items anders, als ihr Anzeigename vermuten laesst */
    private static final Map<String, String> ID_OVERRIDES = Map.of(
            "CARROT", "CARROT_ITEM",
            "CARROTS", "CARROT_ITEM",
            "POTATO", "POTATO_ITEM",
            "POTATOES", "POTATO_ITEM");

    private RareLootParser() {
    }

    /** Der Fund aus der Zeile, oder null wenn sie keiner ist */
    /**
     * Die Ueberschrift des Beutebuendels aus dem Crystal Nucleus.
     *
     * Der Fund faellt dort nicht als einzelne "RARE DROP!"-Zeile, sondern als Liste:
     * eine Ueberschrift, dann je eine Zeile pro Gegenstand. Ohne diese Erkennung sieht
     * die Mod dort nie einen Fund, wie wertvoll er auch sei.
     */
    private static final Pattern BUNDLE_START = Pattern.compile(
            "^(?:CRYSTAL NUCLEUS LOOT BUNDLE"
            // Die Leichen in den Gletscherschaechten melden nach demselben Muster,
            // nur mit eigener Ueberschrift: "LAPIS CORPSE LOOT!". Vor dem Wort steht
            // die Sorte - Lapis, Tungsten, Umber, Vanguard -, und welche es kuenftig
            // noch gibt, weiss heute niemand. Deshalb wird die Sorte nicht
            // aufgezaehlt, sondern offen gelassen
            + "|.{0,32} CORPSE LOOT!?"
            + ")$", Pattern.CASE_INSENSITIVE);
    /** Die Zwischenzeile ueber der Liste - kein Gegenstand */
    private static final Pattern BUNDLE_HEADING = Pattern.compile(
            // "+1 bonus drop!" steht bei den Leichen zwischen Ueberschrift und Liste
            // und ist kein Gegenstand. Ohne diese Zeile hier landete sie als Fund in
            // der Auswertung und suchte vergeblich nach einem Preis
            "^(?:REWARDS|\\+\\d+ bonus drops?!?)$", Pattern.CASE_INSENSITIVE);
    /**
     * Das Symbol der Edelsteinsorte vor dem Namen. Statt die zwoelf Sorten aufzuzaehlen,
     * faellt jedes Zeichen aus Hypixels eigenem Zeichenvorrat weg - dann traegt die
     * Erkennung auch eine Sorte, die es heute noch nicht gibt.
     */
    private static final Pattern BUNDLE_LEAD = Pattern.compile("^[\\uE000-\\uF8FF\\s]+");
    /**
     * Die Stueckzahl am Ende: "Flawed Ruby Gemstone x58", auch "Mithril Powder x6,387".
     *
     * Das Leerzeichen vor dem x ist entscheidend - ohne es wuerde die Zeile
     * "Fine Onyx Gemstone" mitten im Namen zerschnitten.
     */
    private static final Pattern BUNDLE_AMOUNT = Pattern.compile(
            "^(?<drop>.*?)\\s+x(?<amount>[0-9][0-9,.]*)$");
    /** Woran das Buendel endet: die Trennlinie oder der Hinweis darunter */
    private static final Pattern BUNDLE_END = Pattern.compile(
            "^(?:[\\u25AC\\u2500-\\u257F=-]{4,}"
            + "|Pick it up near the Nucleus Vault!.*"
            // Bei den Leichen folgt die Gewinnmeldung anderer Mods; sie gehoert nicht
            // mehr zum Buendel und beendet es sicher
            + "|\\[SkyHanni\\].*"
            + ")$",
            Pattern.CASE_INSENSITIVE);
    /** Ein Gegenstandsname faengt mit einem Buchstaben oder einer Ziffer an */
    private static final Pattern BUNDLE_NAME = Pattern.compile("^[A-Za-z0-9].*");

    /** Beginnt hier das Beutebuendel aus dem Nucleus? */
    public static boolean isBundleStart(String clean) {
        return BUNDLE_START.matcher(clean).matches();
    }

    /** Ist das die Zeile, hinter der das Buendel sicher zu Ende ist? */
    public static boolean isBundleEnd(String clean) {
        return BUNDLE_END.matcher(clean).matches();
    }

    /**
     * Eine Zeile aus dem Buendel als Fund - oder null, wenn sie keiner ist.
     *
     * Die Ueberschrift und die Leerzeile in der Mitte liefern null, ohne dass das
     * Buendel deshalb zu Ende waere; darueber entscheidet allein der Aufrufer.
     */
    public static Drop parseBundleLine(String clean) {
        if (clean == null) return null;
        String rest = BUNDLE_LEAD.matcher(clean).replaceFirst("").trim();
        if (rest.isEmpty() || BUNDLE_HEADING.matcher(rest).matches()) return null;

        int amount = 1;
        Matcher counted = BUNDLE_AMOUNT.matcher(rest);
        if (counted.matches()) {
            try {
                amount = Integer.parseInt(counted.group("amount").replace(",", "").replace(".", ""));
            } catch (NumberFormatException e) {
                return null;
            }
            if (amount < 1) return null;
            rest = counted.group("drop").trim();
        }
        if (rest.length() < 3 || !BUNDLE_NAME.matcher(rest).matches()) return null;

        // Denselben Weg gehen wie ein einzelner Fund: so gelten hier dieselben Kennungen,
        // Buecher und Shard-Namen, ohne dass die Regeln ein zweites Mal dastehen
        Drop base = build(rest, null);
        if (base == null) return null;
        return amount == 1 ? base
                : new Drop(base.displayName(), amount, base.context(), base.itemIdCandidates());
    }

    /**
     * Wer welche Farbe gefunden hat.
     *
     * @param shared ob der Finder sie mit der Party geteilt hat ("lootshared"): Dann haben sie auch andere im Inventar, und der
     *               Beleg dafuer ist die Zeile {@link #parseDyeShare}
     */
    public record DyeFind(String player, Drop drop, boolean shared) {
    }

    /**
     * Die Farbmeldung lesen - oder null, wenn die Zeile keine ist.
     *
     * Getrennt von {@link #parse}, weil der Finder mitkommen muss: Ob die Meldung
     * ueberhaupt eine ist, haengt daran, wer sie ausgeloest hat, und das entscheidet
     * nicht der Parser, sondern die Einstellung.
     */
    public static DyeFind parseDye(String plain) {
        if (plain == null) return null;
        Matcher m = DYE_DROP.matcher(plain.trim());
        if (!m.matches()) return null;
        String name = m.group("dye").trim();
        Drop drop = build(name, null);
        return drop == null ? null : new DyeFind(m.group("player"), drop, "lootshared".equalsIgnoreCase(m.group("verb")));
    }

    /**
     * Die Beleg-Zeile "LOOT SHARE! Iceberg Dye": die Farbe, die einem geteilt wurde - oder null, wenn die Zeile keine ist.
     */
    public static Drop parseDyeShare(String plain) {
        if (plain == null) return null;
        Matcher m = DYE_SHARE_RECEIPT.matcher(plain.trim());
        if (!m.matches()) return null;
        return build(m.group("dye").trim(), null);
    }

    public static Drop parse(String plain) {
        if (plain == null) return null;
        String clean = plain.trim();
        if (clean.isEmpty()) return null;

        Matcher charm = CHARM.matcher(clean);
        if (charm.matches()) return shardDrop(charm.group("amount"), charm.group("shard"));

        Matcher caught = CAUGHT.matcher(clean);
        if (caught.matches()) return shardDrop(caught.group("amount"), caught.group("shard"));

        Matcher safari = SAFARI_CAPTURE.matcher(clean);
        if (safari.matches()) return shardDrop(safari.group("amount"), safari.group("shard"));

        Matcher shared = LOOT_SHARE.matcher(clean);
        if (shared.matches()) return shardDrop(shared.group("amount"), shared.group("shard"));

        Matcher gefangen = LOOT_SHARE_CATCH.matcher(clean);
        if (gefangen.matches()) return shardDrop(gefangen.group("amount"), gefangen.group("shard"));

        Matcher dug = DUG_OUT.matcher(clean);
        if (dug.matches()) {
            String name = cleanDropName(dug.group("drop"));
            return name == null ? null : build(name, null);
        }

        // Der Fang beim Angeln. Steht hinter den Shard-Zeilen, weil "You caught x3 Timil
        // Shards!" seine eigene Form hat und dort schon behandelt ist
        Matcher fang = FISH_CATCH.matcher(clean);
        if (fang.matches()) {
            // Ein Shard (Treasure-Fischen) kommt in die Hunting Box und hat seine eigene Kennung: SHARD_STINGRAY, nicht STINGRAY_SHARD
            Matcher shardFang = SHARD_CATCH.matcher(fang.group("drop").trim());
            if (shardFang.matches()) return shardDrop(shardFang.group("amount"), shardFang.group("shard"));
            String name = cleanDropName(fang.group("drop"));
            return name == null ? null : build(name, null);
        }

        Matcher pet = PET_DROP.matcher(clean);
        if (pet.matches()) return petDrop(pet.group("rarity"), pet.group("pet"));

        Matcher direct = DIRECT.matcher(clean);
        if (!direct.matches()) return null;

        String body = direct.group("drop").trim();
        String context = null;
        Matcher withContext = CONTEXT.matcher(body);
        if (withContext.matches() && withContext.group("context") != null) {
            body = withContext.group("drop").trim();
            context = normalizeContext(withContext.group("context"));
        }
        // Was dann noch in Klammern mit einem Plus am Ende steht, ist ein Zuschlag ohne Magic Find und gehoert nicht zum Namen.
        // Als Zusatz wird er nicht uebernommen: {mf} der Teilen-Zeile heisst Magic Find, und eine Zahl ohne diesen Namen waere
        // dort falsch beschriftet
        body = withoutBonus(body);

        String name = cleanDropName(body);
        return name == null ? null : build(name, context);
    }

    /** "Slow and Groovy Vinyl (+162.9)" wird zu "Slow and Groovy Vinyl", auch wenn mehrere Klammern hintereinander stehen */
    private static String withoutBonus(String body) {
        String text = body;
        Matcher bonus = BONUS.matcher(text);
        while (bonus.matches()) {
            text = bonus.group("drop").trim();
            bonus = BONUS.matcher(text);
        }
        return text;
    }

    /**
     * "Baby Yeti" und "COMMON" werden zu BABY_YETI;0.
     *
     * So heisst das Pet im Inventar (SkyBlockItems.petId) und in den Preislisten - die
     * Stufe hinter dem Semikolon ist die Seltenheit. Ohne Seltenheit in der Zeile kommen
     * alle Stufen als Kandidaten, die gewoehnliche zuerst.
     */
    private static Drop petDrop(String rarity, String petName) {
        // Hinter dem Namen kann ein Anhang stehen - "(+250 Magic Find)" oder "(Lvl 1)" -, und
        // vor ihm "[Lvl 1]". Beides gehoert nicht zur Kennung: sonst hiesse das Pet
        // BABY_YETI_250_MAGIC_FIND und fande sich nirgends
        String stripped = petName.trim();
        String previous;
        do {
            previous = stripped;
            stripped = stripped.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]\\s*$", "").trim();
        } while (!stripped.equals(previous));
        stripped = stripped.replaceAll("^\\[Lvl\\s+\\d+\\]\\s*", "").trim();
        String name = cleanDropName(stripped);
        if (name == null) return null;
        String key = trimUnderscores(NOT_ID_CHARS.matcher(name.toUpperCase(Locale.US)).replaceAll("_"));
        if (key.isEmpty()) return null;

        List<String> candidates = new ArrayList<>(PET_TIERS.size());
        int tier = rarity == null ? -1 : PET_TIERS.indexOf(rarity.toUpperCase(Locale.US));
        if (tier >= 0) {
            candidates.add(key + ";" + tier);
        } else {
            for (int i = 0; i < PET_TIERS.size(); i++) candidates.add(key + ";" + i);
        }
        return new Drop(titleCase(name), 1, null, candidates);
    }

    private static Drop build(String name, String context) {
        int amount = 1;
        String displayName = name;
        Matcher counted = AMOUNT.matcher(name);
        if (counted.matches()) {
            try {
                amount = Math.max(1, Integer.parseInt(counted.group("amount")));
                displayName = counted.group("drop").trim();
            } catch (NumberFormatException ignored) {
                // dann ist es eben ein Name, der mit einer Zahl beginnt
            }
        } else {
            Matcher after = TRAILING_AMOUNT.matcher(name);
            if (after.matches()) {
                try {
                    amount = Math.max(1, Integer.parseInt(after.group("amount").replace(",", "")));
                    displayName = after.group("drop").trim();
                } catch (NumberFormatException ignored) {
                    // eine Zahl, die nicht in eine int passt, ist keine Menge - der Name bleibt, wie er ist
                }
            }
        }

        Matcher book = ENCHANTED_BOOK.matcher(displayName);
        if (book.matches()) {
            String enchant = book.group("enchant").trim();
            int level = parseLevel(book.group("level"));
            if (!enchant.isEmpty() && level > 0) {
                String key = NOT_ID_CHARS.matcher(enchant.toUpperCase(Locale.US)).replaceAll("_");
                key = trimUnderscores(key);
                List<String> candidates = new ArrayList<>(4);
                // Heisst das Buch im Basar anders als im Spiel ("Pyroclasm" ist dort MAGMARIZER), steht die Kennung des Basars vorn
                String inBazaar = com.shokiteufel.shokimod.util.BazaarIds.idKeyOfBook(key);
                if (!inBazaar.equals(key)) {
                    candidates.add("ENCHANTMENT_" + inBazaar + "_" + level);
                    candidates.add("ENCHANTMENT_ULTIMATE_" + inBazaar + "_" + level);
                }
                candidates.add("ENCHANTMENT_" + key + "_" + level);
                candidates.add("ENCHANTMENT_ULTIMATE_" + key + "_" + level);
                return new Drop(titleCase(enchant) + " " + roman(level), amount, context, candidates);
            }
        }

        List<String> candidates = new ArrayList<>(2);
        // Farben heissen bei Hypixel umgekehrt: "Necron Dye" liegt als DYE_NECRON
        // vor, nicht als NECRON_DYE. Nachgesehen an allen sechsundsechzig Farben der
        // Item-Liste - keine einzige Ausnahme. Die Regel steht trotzdem nur als
        // zusaetzliche Kandidatin da: Findet sich unter ihr kein Preis, greift die
        // gewoehnliche Bildung weiterhin
        String dye = dyeIdFor(displayName);
        if (dye != null) candidates.add(dye);
        String id = idFromDisplayName(displayName);
        if (id != null) candidates.add(id);
        return new Drop(displayName, amount, context, candidates);
    }

    /** "3" und "Ghost" werden zu 3x "Ghost Shard" mit der Kennung SHARD_GHOST */
    private static Drop shardDrop(String amountText, String shardName) {
        int amount = 1;
        // "2", "x2", "2x" und "1,234": nur die Ziffern zaehlen. "a" und "an" haben keine und bleiben bei eins
        String digits = amountText == null ? "" : amountText.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            try {
                amount = Math.max(1, Integer.parseInt(digits));
            } catch (NumberFormatException ignored) {
                // Eine Zahl, die nicht in eine int passt, ist keine Menge - eins bleibt
            }
        }
        String name = shardName.trim();
        String key = trimUnderscores(NOT_ID_CHARS.matcher(name.toUpperCase(Locale.US)).replaceAll("_"));
        List<String> candidates = new ArrayList<>(1);
        if (!key.isEmpty()) {
            // Prismarin bekommt seine gewoehnliche Kennung, damit der Jagd-Zaehler es auslaesst
            candidates.add(NOT_HUNTING.contains(key) ? key + "_SHARD" : SHARD_PREFIX + key);
        }
        return new Drop(name + " Shard", amount, null, candidates);
    }

    /** Ohne Ausrufezeichen, Klammern und Artikel. Null fuer Zeilen, die kein Fund sind */
    private static String cleanDropName(String text) {
        String clean = text.trim();
        if (clean.endsWith("!")) clean = clean.substring(0, clean.length() - 1).trim();
        if (clean.startsWith("(") && clean.endsWith(")")) clean = clean.substring(1, clean.length() - 1).trim();
        if (clean.regionMatches(true, 0, "a ", 0, 2)) clean = clean.substring(2).trim();
        else if (clean.regionMatches(true, 0, "an ", 0, 3)) clean = clean.substring(3).trim();

        if (clean.isBlank()) return null;
        // Die Griffin-Zeile nennt einen Ort, keinen Fund
        if (clean.equalsIgnoreCase("Griffin Burrow")) return null;

        // Blanke Coins sind kein Gegenstand und haben keinen Preis. Bis 1.7.13 fiel
        // deshalb alles mit "coin" darin weg - und damit auch der Rusty Coin, den man
        // angelt und der im Basar 20k bringt. Weg faellt jetzt nur, was selbst nichts
        // als Coins ist: "2,000 Coins" ja, "Rusty Coin" nein
        String ohneZahlen = clean.replaceAll("[\\d.,]", "").trim();
        if (ohneZahlen.equalsIgnoreCase("coin") || ohneZahlen.equalsIgnoreCase("coins")) return null;
        return clean;
    }

    /** "Necron Dye" wird zu DYE_NECRON, alles andere zu null */
    public static String dyeIdFor(String displayName) {
        if (displayName == null) return null;
        String clean = COLOUR_CODE.matcher(displayName).replaceAll("").trim();
        if (clean.length() <= 4 || !clean.regionMatches(true, clean.length() - 4, " Dye", 0, 4)) {
            return null;
        }
        String rest = trimUnderscores(NOT_ID_CHARS.matcher(
                clean.substring(0, clean.length() - 4).toUpperCase(Locale.US)).replaceAll("_"));
        return rest.isEmpty() ? null : "DYE_" + rest;
    }

    /** "Enchanted Diamond" wird zu ENCHANTED_DIAMOND - so heisst es im Basar */
    public static String idFromDisplayName(String displayName) {
        if (displayName == null) return null;
        String id = COLOUR_CODE.matcher(displayName).replaceAll("");
        id = NOT_ID_CHARS.matcher(id.toUpperCase(Locale.US)).replaceAll("_");
        id = trimUnderscores(id);
        if (id.isBlank()) return null;
        return ID_OVERRIDES.getOrDefault(id, id);
    }

    /** "(+289 Magic Find)" wird zu "+289 MF", ohne Klammern und ohne Sonderzeichen */
    private static String normalizeContext(String raw) {
        String text = raw.trim();
        if (text.startsWith("(")) text = text.substring(1);
        if (text.endsWith(")")) text = text.substring(0, text.length() - 1);
        text = text.replaceAll("(?i)Magic Find", "MF");
        // Hypixels Sternchen und andere Glyphen kommen im Chat nicht sauber an
        text = NOT_ASCII.matcher(text).replaceAll("");
        return text.replaceAll("\\s+", " ").trim();
    }

    private static int parseLevel(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return romanToInt(text.toUpperCase(Locale.US));
        }
    }

    private static String trimUnderscores(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == '_') start++;
        while (end > start && text.charAt(end - 1) == '_') end--;
        return text.substring(start, end);
    }

    /** "ultimate wise" wird zu "Ultimate Wise" */
    private static String titleCase(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (String word : text.toLowerCase(Locale.US).split("\\s+")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
        }
        return out.toString();
    }

    private static final int[] ROMAN_VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] ROMAN_SYMBOLS =
            {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    public static String roman(int value) {
        if (value <= 0) return String.valueOf(value);
        StringBuilder out = new StringBuilder();
        int rest = value;
        for (int i = 0; i < ROMAN_VALUES.length; i++) {
            while (rest >= ROMAN_VALUES[i]) {
                out.append(ROMAN_SYMBOLS[i]);
                rest -= ROMAN_VALUES[i];
            }
        }
        return out.toString();
    }

    private static int romanToInt(String text) {
        int total = 0;
        int previous = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            int value = switch (text.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> -1;
            };
            if (value < 0) return 0;
            total += value < previous ? -value : value;
            previous = value;
        }
        return total;
    }
}
