package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What happens on a cocoon: a title and a sound for yourself, a line in party chat for the others.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Cocoon Settings", {@code SeaCreatureCocoonWarning}). The rule comes from there: Hypixel writes
 * "CAUGHT! You cocooned a Yeti!" when the belt The Primordial or the reforge Blood Shot cocoons a sea creature; for each creature it is
 * set individually whether it gets a title ("<Name> Has Been Cocooned", red, plus a sound) and whether the party hears about it ("My <Name> has been
 * cocooned!"). A creature the list does not know reports nothing. Without your own choice the rare ones report. The implementation is our own work:
 * Java, the title runs through this mod's banners (design in the sandbox), the sound is selectable, and the list has its own window.
 */
public final class SeaCreatureCocoon {

    private static final Pattern COCOONED = Pattern.compile("^CAUGHT! You cocooned (?:a|an) (?<name>.+)!$");
    private static final int COLOUR = 0xFF5555;
    /** Five sounds in a row, one per tick - as in SkyHanni (five repetitions) */
    private static final int PINGS = 5;

    private static int pingsLeft = 0;

    private SeaCreatureCocoon() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SeaCreatureCocoon::tick);
    }

    private static ModConfig.SeaCocoonCategory cfg() {
        return ModConfig.INSTANCE.fishing.cocoon;
    }

    /** The name of the creature in a cocoon line, otherwise null */
    static String nameIn(String plain) {
        if (plain == null) return null;
        Matcher m = COCOONED.matcher(plain);
        return m.matches() ? m.group("name").trim() : null;
    }

    /** Does this creature get a title? Without your own choice: yes, if it is rare (without the main switch) */
    public static boolean wantsWarn(SeaCreatures.Creature c) {
        if (c == null) return false;
        return cfg().warnPicks.getOrDefault(c.name(), c.rare());
    }

    /** Does this creature go into party chat? Without your own choice: yes, if it is rare (without the main switch) */
    public static boolean wantsShare(SeaCreatures.Creature c) {
        if (c == null) return false;
        return cfg().sharePicks.getOrDefault(c.name(), c.rare());
    }

    public static void toggleWarn(SeaCreatures.Creature c) {
        if (c == null) return;
        cfg().warnPicks.put(c.name(), !wantsWarn(c));
        ModConfig.INSTANCE.saveNow();
    }

    public static void toggleShare(SeaCreatures.Creature c) {
        if (c == null) return;
        cfg().sharePicks.put(c.name(), !wantsShare(c));
        ModConfig.INSTANCE.saveNow();
    }

    /** The chat line: a cocoon of your own? Then title and party chat, as configured */
    public static void onChatMessage(String plain) {
        if (!FeatureGate.seaCocoon() || !GameState.Server.isSkyblock()) return;
        String name = nameIn(plain);
        if (name == null) return;
        SeaCreatures.Creature creature = SeaCreatures.byName(name);
        if (creature == null) return;

        Minecraft client = Minecraft.getInstance();
        if (cfg().warn && wantsWarn(creature)) {
            announce(client, creature.name());
        }
        if (cfg().share && wantsShare(creature) && client.getConnection() != null) {
            if (PartyChat.send(client.getConnection(), shareText(creature.name()))) ShokiMod.LOGGER.info("[Cocoon] shared to party: {}", creature.name());
        }
    }

    /** The line for party chat - with Hypixel's wording from SkyHanni, so that all mods understand it */
    static String shareText(String name) {
        return "My " + name + " has been cocooned!";
    }

    /** The title: "<Name> Has Been Cocooned", red, in the chosen design */
    static String headline(String name) {
        return name + " Has Been Cocooned";
    }

    private static void announce(Minecraft client, String name) {
        ModConfig.SeaCocoonCategory c = cfg();
        BannerDesign look = ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign);
        DropBanner.show(look, "", headline(name), "", "", COLOUR, ItemStack.EMPTY, 0d);
        if (c.sound) startSound(client);
        ShokiMod.LOGGER.info("[Cocoon] title shown: {}", name);
    }

    /** The chosen file, otherwise five sounds in a row (one per tick, in the tick event) */
    private static void startSound(Minecraft client) {
        String file = cfg().soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), SeaCreatureCocoon.class);
            return;
        }
        pingsLeft = PINGS;
    }

    private static void tick(Minecraft client) {
        if (pingsLeft <= 0) return;
        if (client.player == null) {
            pingsLeft = 0;
            return;
        }
        pingsLeft--;
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 1.0f);
    }

    /** The button in the settings: demonstrate once, even if the title is off */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) announce(client, "Yeti");
    }
}
