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
 * Reports when a rare sea creature appears - one's own and that of the party.
 *
 * Rebuilt from Feesh by MoonTheSadFisher (Apache 2.0, Sleepy-Panda/Feesh), there
 * features/alerts/RareCatchAlert.kt. What was taken over is the method: every catch has
 * its own sentence in the chat, and whoever knows all the sentences recognizes the catch by it. Plus
 * the patterns with which Feesh and SkyHanni write their finds into party chat -
 * that way one also sees what the others pull out of the water.
 *
 * <p>The pop-up itself comes from this mod: the same banner and the same sound as
 * for a rare find, so that there are not two different languages on the
 * screen.
 */
public final class RareCatchAlert {

    /** "It's a Double Hook!" - applies to the next catch */
    private static final Pattern DOUBLE_HOOK = Pattern.compile("^It's a Double Hook!");

    /**
     * What Feesh and SkyHanni write into party chat (and RFU, see {@link #PARTY_RFU}).
     *
     * All of them report their catches, only worded differently. Whoever fishes with people who use
     * the one or the other still sees what is coming up.
     */
    private static final Pattern PARTY_FEESH = Pattern.compile(
            "^--> (?:A|An) (?<name>.+?) has spawned ?.*<--$");
    private static final Pattern PARTY_FEESH_DOUBLE = Pattern.compile(
            "^--> DOUBLE HOOK! Two (?<name>.+?)s have spawned ?.*<--$");
    private static final Pattern PARTY_SKYHANNI = Pattern.compile(
            "^(?<dh>(?:DOUBLE HOOK: )?)I caught (?:a|an) (?<name>.+)!$");
    /**
     * What RFU (RiccioFishingUtils by Riccio, GPL-3.0) writes into party chat:
     * "WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!". In RFU the sentence is a template ("WOAH! A {name} just surfaced!
     * {dh}Catch #{count} after {time}!"); {name} gets "A"/"An" put in front, unless the name starts with "The" ("WOAH! The Loch Emperor just
     * surfaced!"), {dh} is "(Double Hook) " for a Double Hook and empty otherwise, {time} is "First Catch" or a duration like "1d 9h".
     * Whoever rewrites the template is not recognized; only the original wording is read, therefore by markers and not by the words
     * of the template: name between "WOAH!" and "just surfaced!", Double Hook if something stands between "surfaced!" and "Catch #".
     */
    private static final Pattern PARTY_RFU = Pattern.compile(
            "^WOAH! (?:(?i:an?) )?(?<name>.+?) just surfaced! (?<dh>.*?)Catch #\\d+ after .+$");
    /** The line with which Hypixel marks a party message */
    static final Pattern PARTY_LINE = Pattern.compile(
            "^(?:Party|Партия|Компания) > (?:\\[[^\\]]*\\] )?(?<player>[A-Za-z0-9_]+): (?<text>.+)$");

    /** The next catch comes doubled - the message for it is one line earlier */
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

        // The party first: a line from there is never one's own catch, and the name
        // of the creature is written differently in it than in Hypixel's own message
        Matcher party = PARTY_LINE.matcher(text);
        if (party.matches()) {
            if (cfg().fromParty) fromParty(party.group("player"), party.group("text").trim());
            return;
        }

        SeaCreatures.Creature gefangen = SeaCreatures.caughtIn(text);
        if (gefangen == null) return;
        boolean doppelt = doubleHook;
        doubleHook = false;
        // Sharing and showing are two decisions: whoever reports a catch does not
        // necessarily want it popped up for oneself too - and vice versa
        if (wantsShare(gefangen)) shareToParty(gefangen, doppelt);
        if (!wantsOwn(gefangen)) return;
        announce(gefangen, doppelt, "");
    }

    /** What a member of the party has reported */
    private static void fromParty(String spieler, String nachricht) {
        Minecraft client = Minecraft.getInstance();
        // One's own message arrives twice - once as a catch, once from the party
        if (client != null && client.player != null
                && client.player.getName().getString().equalsIgnoreCase(spieler)) {
            return;
        }

        GruppenFang fang = lesen(nachricht);
        if (fang != null) melde(fang.name(), fang.doppelt(), spieler);
    }

    /** A catch that a member of the party has reported: the name of the creature, whether doubled */
    record GruppenFang(String name, boolean doppelt) {
    }

    /**
     * Reads the text behind "Party > Name:" in one of the three wordings (Feesh, RFU, SkyHanni). Without game state, therefore testable.
     *
     * @return the catch, or null if the text reports none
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
            // {dh} is empty in RFU if it was not a Double Hook; what stands there is therefore always the sign of a doubled catch
            return new GruppenFang(m.group("name").trim(), !m.group("dh").isBlank());
        }
        m = PARTY_SKYHANNI.matcher(nachricht);
        if (m.matches()) {
            // SkyHanni calls the Loch Emperor by its old name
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
     * Should this creature report itself on one's own catch?
     *
     * If it is not in the selection, the default applies: the rare ones yes, the
     * others no. That way a creature that Hypixel adds later gets the right thing by
     * itself instead of staying silent until someone maintains the list.
     */
    public static boolean wantsOwn(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().own.getOrDefault(creature.name(), creature.rare());
    }

    /** The same for a catch from the party - the main switch takes precedence */
    public static boolean wantsParty(SeaCreatures.Creature creature) {
        if (creature == null || !cfg().fromParty) return false;
        return cfg().party.getOrDefault(creature.name(), creature.rare());
    }

    /** Flip the switch for one's own catch */
    public static void toggleOwn(SeaCreatures.Creature creature) {
        if (creature == null) return;
        cfg().own.put(creature.name(), !wantsOwn(creature));
        ModConfig.INSTANCE.saveNow();
    }

    /** The same for the party - independent of the main switch, otherwise it could not be
     *  prepared while the party is switched off */
    public static void toggleParty(SeaCreatures.Creature creature) {
        if (creature == null) return;
        boolean jetzt = cfg().party.getOrDefault(creature.name(), creature.rare());
        cfg().party.put(creature.name(), !jetzt);
        ModConfig.INSTANCE.saveNow();
    }

    /** Whether the party is ticked for this creature - without the main switch */
    public static boolean partyPicked(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().party.getOrDefault(creature.name(), creature.rare());
    }

    /**
     * Should this catch go into party chat?
     *
     * Unlike the two other switches, this one is off by default - even for the
     * rare ones. The others change what is on one's own screen; this one
     * sends something to other people.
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
     * Write the catch into party chat - in Feesh's spelling.
     *
     * Deliberately their wording: "--> A YETI has spawned <--". Whoever in the party uses
     * Feesh gets the message popped up with it just as from a
     * Feesh user, and this mod reads it anyway. An own wording would only
     * have achieved that nobody understands it.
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

    /** "An" before a vowel, otherwise "A" - that is how it is in Feesh's lines too */
    private static String artikel(String name) {
        return name.isEmpty() || "AEIOU".indexOf(name.charAt(0)) < 0 ? "A" : "An";
    }

    /** The own sound of this creature, or empty */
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
     * The pop-up.
     *
     * The name of the creature stands large, below it who has it - on one's own catch
     * the line stays empty, because then it is clear.
     */
    /**
     * The appearance of the pop-up.
     *
     * Whoever names one gets it. Without a specification, however, not the general template
     * but the one built for fishing ("Sea creature", the title with the catcher
     * above it): while fishing something appears every few minutes, and then one wants to read
     * what is there instead of watching a chest open. An own design with this
     * name takes precedence over the template - that way it can be rebuilt in the sandbox without anything
     * having to be changed here.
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
     * The heading of the banner: "2x Yeti", for a catch from the party
     * "Schiggy: 2x Yeti".
     *
     * The name stands at the front of the heading and not in a second line: the
     * plain template shows that one small, and in passing one does not read it. Who
     * pulled something is half the message when fishing with others.
     */
    static String headline(SeaCreatures.Creature creature, boolean doppelt, String spieler) {
        String fang = (doppelt ? "2x " : "") + creature.name();
        return spieler == null || spieler.isEmpty() ? fang : spieler + ": " + fang;
    }

    /**
     * The heading as Feesh writes it: the name bold, on a Double Hook a red X2 behind it,
     * on a Mythic a flickering golden x before and behind it.
     *
     * The colour of the name comes from the banner (that of the rarity): after every reset it applies again,
     * and the bold type has to be set anew.
     */
    static String feeshTitle(SeaCreatures.Creature creature, boolean doppelt) {
        String base = "§l" + creature.name() + (doppelt ? " §r§c§lX2" : "");
        if (!"MYTHIC".equals(creature.rarity())) return base;
        return "§6§kx§r " + base + "§r §6§kx";
    }

    /** Who caught it: on one's own catch one's own name */
    private static String catcher(String spieler) {
        if (spieler != null && !spieler.isEmpty()) return spieler;
        Minecraft client = Minecraft.getInstance();
        return client == null || client.player == null ? "" : client.player.getName().getString();
    }

    /** When a creature was last announced (own catch or party) - by this the nearby alert recognizes that it has already been said */
    private static final java.util.Map<String, Long> announcedAt = new java.util.concurrent.ConcurrentHashMap<>();

    /** Was this creature already announced in the last milliseconds? */
    public static boolean announcedRecently(String name, long withinMillis) {
        Long at = name == null ? null : announcedAt.get(name);
        return at != null && System.currentTimeMillis() - at <= withinMillis;
    }

    private static void announce(SeaCreatures.Creature creature, boolean doppelt, String spieler) {
        announcedAt.put(creature.name(), System.currentTimeMillis());
        // The player stands at the back in "caught by", not once more at the front
        String kopf = (doppelt ? "2x " : "") + creature.name();
        String unten = "";
        String vonWem = spieler.isEmpty() ? "" : " - caught by " + spieler;

        if (cfg().banner) {
            com.shokiteufel.shokimod.data.BannerDesign look = design();
            if (look.background == com.shokiteufel.shokimod.data.BannerDesign.Background.TITLE) {
                // As in Feesh: the creature large, below it who caught it - also on one's own catch.
                // The catcher comes in as the catcher and not as a value: that way the design can also put
                // it above the name (nameAbove)
                DropBanner.show(look, catcher(spieler), feeshTitle(creature, doppelt), "", "",
                        creature.colour(), ItemStack.EMPTY, 0d);
            } else {
                // The catcher stands small and grey above, the creature large below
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
        // The creature's own sound takes precedence; without it the general one
        String ton = soundOf(creature);
        if (ton.isBlank()) ton = cfg().sound;
        if (ton != null && !ton.isBlank()) {
            CustomSoundPlayer.play(ton, AlertVolume.factor(), RareCatchAlert.class);
        }
        ShokiMod.LOGGER.info("[RareCatch] {}{}", creature.name(),
                spieler.isEmpty() ? " (own)" : " by " + spieler);
    }

    /** The button in the settings: demonstrate once */
    /** Demonstrate a single creature - the button in the selection */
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
