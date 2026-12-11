package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Meldet, wenn ein seltener Meeresbewohner auftaucht - der eigene und der der Gruppe.
 *
 * Nachgebaut aus Feesh von MoonTheSadFisher (Apache 2.0, Sleepy-Panda/Feesh), dort
 * features/alerts/RareCatchAlert.kt. Übernommen ist das Verfahren: Jeder Fang hat
 * seinen eigenen Satz im Chat, und wer alle Sätze kennt, erkennt den Fang daran. Dazu
 * die Muster, mit denen Feesh und SkyHanni ihre Funde in den Gruppenchat schreiben -
 * so sieht man auch, was die anderen aus dem Wasser ziehen.
 *
 * <p>Die Einblendung selbst kommt aus dieser Mod: dasselbe Banner und derselbe Ton wie
 * bei einem seltenen Fund, damit nicht zwei verschiedene Sprachen auf dem Bildschirm
 * stehen.
 */
public final class RareCatchAlert {

    /** "It's a Double Hook!" - gilt für den nächsten Fang */
    private static final Pattern DOUBLE_HOOK = Pattern.compile("^It's a Double Hook!");

    /**
     * Was Feesh und SkyHanni in den Gruppenchat schreiben (und RFU, siehe {@link #PARTY_RFU}).
     *
     * Alle melden ihre Fänge, nur anders formuliert. Wer mit Leuten fischt, die das
     * eine oder das andere benutzen, sieht so trotzdem, was gerade hochkommt.
     */
    private static final Pattern PARTY_FEESH = Pattern.compile(
            "^--> (?:A|An) (?<name>.+?) has spawned ?.*<--$");
    private static final Pattern PARTY_FEESH_DOUBLE = Pattern.compile(
            "^--> DOUBLE HOOK! Two (?<name>.+?)s have spawned ?.*<--$");
    private static final Pattern PARTY_SKYHANNI = Pattern.compile(
            "^(?<dh>(?:DOUBLE HOOK: )?)I caught (?:a|an) (?<name>.+)!$");
    /**
     * Was RFU (RiccioFishingUtils von Riccio, GPL-3.0) in den Gruppenchat schreibt:
     * "WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!". Der Satz ist bei RFU eine Vorlage ("WOAH! A {name} just surfaced!
     * {dh}Catch #{count} after {time}!"); {name} bekommt "A"/"An" vorgesetzt, außer der Name beginnt mit "The" ("WOAH! The Loch Emperor just
     * surfaced!"), {dh} ist bei einem Double Hook "(Double Hook) " und sonst leer, {time} ist "First Catch" oder eine Dauer wie "1d 9h".
     * Wer die Vorlage umschreibt, wird nicht erkannt; gelesen wird nur der Ausgangswortlaut, darum nach Kennzeichen und nicht nach Wörtern
     * der Vorlage: Name zwischen "WOAH!" und "just surfaced!", Double Hook, wenn zwischen "surfaced!" und "Catch #" etwas steht.
     */
    private static final Pattern PARTY_RFU = Pattern.compile(
            "^WOAH! (?:(?i:an?) )?(?<name>.+?) just surfaced! (?<dh>.*?)Catch #\\d+ after .+$");
    /** Die Zeile, mit der Hypixel eine Gruppennachricht kennzeichnet */
    static final Pattern PARTY_LINE = Pattern.compile(
            "^(?:Party|Партия|Компания) > (?:\\[[^\\]]*\\] )?(?<player>[A-Za-z0-9_]+): (?<text>.+)$");

    /** Der nächste Fang kommt doppelt - die Meldung dazu steht eine Zeile vorher */
    private static boolean doubleHook = false;

    private RareCatchAlert() {
    }

    private static ModConfig.RareCatchCategory cfg() {
        return ModConfig.INSTANCE.fishing.rareCatch;
    }

    public static void onChatMessage(String plain) {
        if (plain == null || plain.isEmpty() || !cfg().enabled) return;
        String text = plain.trim();

        if (DOUBLE_HOOK.matcher(text).find()) {
            doubleHook = true;
            return;
        }

        // Erst die Gruppe: Eine Zeile von dort ist nie der eigene Fang, und der Name
        // des Bewohners steht darin anders als in Hypixels eigener Meldung
        Matcher party = PARTY_LINE.matcher(text);
        if (party.matches()) {
            if (cfg().fromParty) fromParty(party.group("player"), party.group("text").trim());
            return;
        }

        SeaCreatures.Creature gefangen = SeaCreatures.caughtIn(text);
        if (gefangen == null) return;
        boolean doppelt = doubleHook;
        doubleHook = false;
        // Teilen und anzeigen sind zwei Entscheidungen: Wer einen Fang meldet, will
        // ihn nicht zwangsläufig auch selbst eingeblendet bekommen - und umgekehrt
        if (wantsShare(gefangen)) shareToParty(gefangen, doppelt);
        if (!wantsOwn(gefangen)) return;
        announce(gefangen, doppelt, "");
    }

    /** Was ein Mitglied der Gruppe gemeldet hat */
    private static void fromParty(String spieler, String nachricht) {
        Minecraft client = Minecraft.getInstance();
        // Die eigene Meldung kommt doppelt an - einmal als Fang, einmal aus der Gruppe
        if (client != null && client.player != null
                && client.player.getName().getString().equalsIgnoreCase(spieler)) {
            return;
        }

        GruppenFang fang = lesen(nachricht);
        if (fang != null) melde(fang.name(), fang.doppelt(), spieler);
    }

    /** Ein Fang, den ein Mitglied der Gruppe gemeldet hat: der Name des Bewohners, ob doppelt */
    record GruppenFang(String name, boolean doppelt) {
    }

    /**
     * Liest den Text hinter "Party > Name:" in einem der drei Wortlaute (Feesh, RFU, SkyHanni). Ohne Spielstand, darum prüfbar.
     *
     * @return der Fang, oder null, wenn der Text keinen meldet
     */
    static GruppenFang lesen(String nachricht) {
        if (nachricht == null) return null;
        Matcher m = PARTY_FEESH.matcher(nachricht);
        if (m.matches()) {
            return new GruppenFang(m.group("name"), false);
        }
        m = PARTY_FEESH_DOUBLE.matcher(nachricht);
        if (m.matches()) {
            return new GruppenFang(m.group("name"), true);
        }
        m = PARTY_RFU.matcher(nachricht);
        if (m.matches()) {
            // {dh} ist bei RFU leer, wenn es kein Double Hook war; was dort steht, ist darum immer das Zeichen für einen doppelten Fang
            return new GruppenFang(m.group("name").trim(), !m.group("dh").isBlank());
        }
        m = PARTY_SKYHANNI.matcher(nachricht);
        if (m.matches()) {
            // SkyHanni nennt den Loch Emperor beim alten Namen
            String name = m.group("name");
            if ("The Sea Emperor".equalsIgnoreCase(name)) name = "The Loch Emperor";
            return new GruppenFang(name, !m.group("dh").isEmpty());
        }
        return null;
    }

    private static void melde(String name, boolean doppelt, String spieler) {
        SeaCreatures.Creature creature = SeaCreatures.byName(name);
        if (creature == null || !wantsParty(creature)) return;
        announce(creature, doppelt, spieler);
    }

    /**
     * Soll sich dieser Bewohner beim eigenen Fang melden?
     *
     * Steht er nicht in der Auswahl, gilt die Voreinstellung: die seltenen ja, die
     * übrigen nein. Dadurch bekommt ein Bewohner, den Hypixel später hinzufügt, von
     * selbst das Richtige, statt stumm zu bleiben, bis jemand die Liste pflegt.
     */
    public static boolean wantsOwn(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().own.getOrDefault(creature.name(), creature.rare());
    }

    /** Dasselbe für einen Fang aus der Gruppe - der Hauptschalter geht vor */
    public static boolean wantsParty(SeaCreatures.Creature creature) {
        if (creature == null || !cfg().fromParty) return false;
        return cfg().party.getOrDefault(creature.name(), creature.rare());
    }

    /** Den Schalter für den eigenen Fang umlegen */
    public static void toggleOwn(SeaCreatures.Creature creature) {
        if (creature == null) return;
        cfg().own.put(creature.name(), !wantsOwn(creature));
        ModConfig.INSTANCE.saveNow();
    }

    /** Dasselbe für die Gruppe - unabhängig vom Hauptschalter, sonst liesse es sich
     *  bei ausgeschalteter Gruppe nicht vorbereiten */
    public static void toggleParty(SeaCreatures.Creature creature) {
        if (creature == null) return;
        boolean jetzt = cfg().party.getOrDefault(creature.name(), creature.rare());
        cfg().party.put(creature.name(), !jetzt);
        ModConfig.INSTANCE.saveNow();
    }

    /** Ob die Gruppe für diesen Bewohner angehakt ist - ohne den Hauptschalter */
    public static boolean partyPicked(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().party.getOrDefault(creature.name(), creature.rare());
    }

    /**
     * Soll dieser Fang in den Gruppenchat?
     *
     * Anders als die beiden anderen Schalter ist dieser von Haus aus aus - auch bei den
     * seltenen. Die anderen ändern, was auf dem eigenen Bildschirm steht; dieser
     * schickt etwas an andere Leute.
     */
    public static boolean wantsShare(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().share.getOrDefault(creature.name(), false);
    }

    public static void toggleShare(SeaCreatures.Creature creature) {
        if (creature == null) return;
        cfg().share.put(creature.name(), !wantsShare(creature));
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Den Fang in den Gruppenchat schreiben - in der Schreibweise von Feesh.
     *
     * Absichtlich deren Wortlaut: "--> A YETI has spawned <--". Wer in der Gruppe Feesh
     * benutzt, bekommt die Meldung damit genauso eingeblendet wie von einem
     * Feesh-Nutzer, und diese Mod liest sie ohnehin schon. Ein eigener Wortlaut hätte
     * nur erreicht, dass niemand ihn versteht.
     */
    private static void shareToParty(SeaCreatures.Creature creature, boolean doppelt) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getConnection() == null) return;

        String gross = creature.name().toUpperCase(java.util.Locale.ROOT);
        String text = doppelt
                ? "--> DOUBLE HOOK! Two " + gross + "s have spawned <--"
                : "--> " + artikel(gross) + " " + gross + " has spawned <--";
        if (PartyChat.send(client.getConnection(), text)) ShokiMod.LOGGER.info("[RareCatch] shared to party: {}", text);
    }

    /** "An" vor einem Selbstlaut, sonst "A" - so steht es auch in Feeshs Zeilen */
    private static String artikel(String name) {
        return name.isEmpty() || "AEIOU".indexOf(name.charAt(0)) < 0 ? "A" : "An";
    }

    /** Der eigene Klang dieses Bewohners, oder leer */
    public static String soundOf(SeaCreatures.Creature creature) {
        if (creature == null) return "";
        String ton = cfg().sounds.get(creature.name());
        return ton == null ? "" : ton;
    }

    public static void setSound(SeaCreatures.Creature creature, String datei) {
        if (creature == null) return;
        if (datei == null || datei.isBlank()) cfg().sounds.remove(creature.name());
        else cfg().sounds.put(creature.name(), datei);
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Die Einblendung.
     *
     * Der Name des Bewohners steht groß, darunter wer ihn hat - bei einem eigenen Fang
     * bleibt die Zeile leer, denn dann ist es klar.
     */
    /**
     * Das Aussehen der Einblendung.
     *
     * Wer eines benennt, bekommt es. Ohne Angabe aber nicht die allgemeine Vorlage,
     * sondern die fürs Angeln gebaute ("Sea creature", der Titel mit dem Fangenden
     * darüber): Beim Angeln taucht alle paar Minuten etwas auf, und dann will man lesen,
     * was da ist, statt einer Kiste beim Öffnen zuzusehen. Ein eigenes Design mit diesem
     * Namen geht der Vorlage vor - so lässt es sich im Sandkasten umbauen, ohne dass hier
     * etwas zu ändern wäre.
     */
    public static com.shokiteufel.shokimod.data.BannerDesign design() {
        String name = cfg().bannerDesign;
        if (name != null && !name.isBlank()) {
            return ModConfig.INSTANCE.chat.banner.designOrDefault(name);
        }
        com.shokiteufel.shokimod.data.BannerDesign eigenes =
                ModConfig.INSTANCE.chat.banner.design(
                        com.shokiteufel.shokimod.data.BannerDesign.SEA_CREATURE);
        if (eigenes != null) return eigenes;
        for (com.shokiteufel.shokimod.data.BannerDesign vorlage
                : com.shokiteufel.shokimod.data.BannerDesign.presets()) {
            if (com.shokiteufel.shokimod.data.BannerDesign.SEA_CREATURE.equals(vorlage.name)) {
                return vorlage;
            }
        }
        return ModConfig.INSTANCE.chat.banner.designOrDefault("");
    }

    /**
     * Die Überschrift des Banners: "2x Yeti", bei einem Fang aus der Gruppe
     * "Schiggy: 2x Yeti".
     *
     * Der Name steht vorn in der Überschrift und nicht in einer zweiten Zeile: Die
     * schlichte Vorlage zeigt die klein, und im Vorbeigehen liest man sie nicht. Wer
     * etwas gezogen hat, ist beim Angeln mit anderen die halbe Meldung.
     */
    static String headline(SeaCreatures.Creature creature, boolean doppelt, String spieler) {
        String fang = (doppelt ? "2x " : "") + creature.name();
        return spieler == null || spieler.isEmpty() ? fang : spieler + ": " + fang;
    }

    /**
     * Die Überschrift, wie Feesh sie schreibt: der Name fett, bei einem Double Hook dahinter ein rotes X2,
     * bei einem Mythic davor und dahinter ein flackerndes goldenes x.
     *
     * Die Farbe des Namens kommt vom Banner (die der Seltenheit): Nach jedem Zurücksetzen gilt sie wieder,
     * und die Fettschrift muss neu gesetzt werden.
     */
    static String feeshTitle(SeaCreatures.Creature creature, boolean doppelt) {
        String base = "§l" + creature.name() + (doppelt ? " §r§c§lX2" : "");
        if (!"MYTHIC".equals(creature.rarity())) return base;
        return "§6§kx§r " + base + "§r §6§kx";
    }

    /** Wer es gefangen hat: bei einem eigenen Fang der eigene Name */
    private static String catcher(String spieler) {
        if (spieler != null && !spieler.isEmpty()) return spieler;
        Minecraft client = Minecraft.getInstance();
        return client == null || client.player == null ? "" : client.player.getName().getString();
    }

    /** Wann zuletzt ein Bewohner angesagt wurde (eigener Fang oder Gruppe) - daran erkennt der Alarm in der Nähe, dass es schon gesagt ist */
    private static final java.util.Map<String, Long> announcedAt = new java.util.concurrent.ConcurrentHashMap<>();

    /** Wurde dieser Bewohner in den letzten Millisekunden schon angesagt? */
    public static boolean announcedRecently(String name, long withinMillis) {
        Long at = name == null ? null : announcedAt.get(name);
        return at != null && System.currentTimeMillis() - at <= withinMillis;
    }

    private static void announce(SeaCreatures.Creature creature, boolean doppelt, String spieler) {
        announcedAt.put(creature.name(), System.currentTimeMillis());
        // Der Spieler steht hinten in "caught by", nicht noch einmal vorn
        String kopf = (doppelt ? "2x " : "") + creature.name();
        String unten = "";
        String vonWem = spieler.isEmpty() ? "" : " - caught by " + spieler;

        if (cfg().banner) {
            com.shokiteufel.shokimod.data.BannerDesign look = design();
            if (look.background == com.shokiteufel.shokimod.data.BannerDesign.Background.TITLE) {
                // Wie bei Feesh: der Bewohner groß, darunter wer ihn gefangen hat - auch bei einem eigenen Fang.
                // Der Fangende kommt als der Fangende herein und nicht als Wert: So kann das Design ihn auch
                // über den Namen stellen (nameAbove)
                DropBanner.show(look, catcher(spieler), feeshTitle(creature, doppelt), "", "",
                        creature.colour(), ItemStack.EMPTY, 0d);
            } else {
                // Der Fangende steht klein und grau darüber, der Bewohner groß darunter
                DropBanner.show(look, spieler, (doppelt ? "2x " : "") + creature.name(), unten,
                        creature.rarity(), creature.colour(), ItemStack.EMPTY, 0d);
            }
        }
        if (cfg().chatLine) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.player != null) {
                client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                        .withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal(kopf).withStyle(style -> style
                                .withColor(creature.colour()).withBold(true)))
                        .append(Component.literal(vonWem).withStyle(ChatFormatting.GRAY)));
            }
        }
        // Der eigene Klang des Bewohners geht vor; ohne ihn der allgemeine
        String ton = soundOf(creature);
        if (ton.isBlank()) ton = cfg().sound;
        if (ton != null && !ton.isBlank()) {
            CustomSoundPlayer.play(ton, AlertVolume.factor(), RareCatchAlert.class);
        }
        ShokiMod.LOGGER.info("[RareCatch] {}{}", creature.name(),
                spieler.isEmpty() ? " (own)" : " by " + spieler);
    }

    /** Der Knopf in den Einstellungen: einmal vorführen */
    /** Einen einzelnen Bewohner vorführen - der Knopf in der Auswahl */
    public static void preview(SeaCreatures.Creature creature) {
        if (creature != null) announce(creature, false, "");
    }

    public static void test() {
        SeaCreatures.Creature probe = SeaCreatures.byName("Yeti");
        if (probe == null) {
            java.util.List<SeaCreatures.Creature> selten = SeaCreatures.rare();
            if (selten.isEmpty()) return;
            probe = selten.get(0);
        }
        announce(probe, false, "");
    }
}
