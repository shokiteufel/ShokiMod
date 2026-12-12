package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ChatRule;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.ShokiModToast;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * Applies your own chat rules.
 *
 * Feature set modelled on Skyblocker's Chat Rules (LGPL-3.0): hide, replace,
 * action bar, on-screen overlay, toast and sound - plus your own audio files, which Skyblocker
 * cannot play. Implemented with vanilla APIs instead of Skyblocker's internals.
 */
public final class ChatRuleHandler {

    private ChatRuleHandler() {
    }

    /**
     * @return false if the original message should be suppressed
     */
    public static boolean handleMessage(Component message, String formatted, String plain) {
        var rules = ModConfig.INSTANCE.chat.chatRules;
        if (rules == null || rules.isEmpty()) return true;

        Minecraft client = Minecraft.getInstance();
        String area = GameState.Server.map;
        boolean keepOriginal = true;

        // Rules that a previous one has blocked. So the order of the list decides
        // who strikes first and thus whom it may lock out
        Set<String> blocked = new HashSet<>();

        for (ChatRule rule : rules) {
            if (blocked.contains(rule.id)) continue;

            Matcher matcher = rule.match(formatted, plain, area);
            if (matcher == null) continue;

            if (rule.blocks != null) blocked.addAll(rule.blocks);

            apply(client, rule, matcher);

            // Replace means: original gone, own text in its place
            if (!rule.replacement.isBlank()) {
                String text = ChatRule.applyGroups(rule.replacement, matcher);
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(text));
                }
                keepOriginal = false;
            } else if (rule.hideMessage) {
                keepOriginal = false;
            }
        }
        return keepOriginal;
    }

    private static void apply(Minecraft client, ChatRule rule, Matcher matcher) {
        if (!rule.actionBar.isBlank()) {
            client.gui.hud.setOverlayMessage(
                    Component.literal(ChatRule.applyGroups(rule.actionBar, matcher)), false);
        }

        if (!rule.announcement.isBlank()) {
            // The duration is set per rule and takes precedence; the appearance is one for all rules
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(ModConfig.INSTANCE.chat.announcementDesign),
                    "", ChatRule.applyGroups(rule.announcement, matcher), "", "", 0xFFFFFF, ItemStack.EMPTY, 0d,
                    rule.announcementMillis);
        }

        if (!rule.toast.isBlank()) {
            client.gui.toastManager().addToast(new ShokiModToast(
                    Component.literal(ChatRule.applyGroups(rule.toast, matcher)),
                    rule.toastMillis, iconOf(rule.toastIcon)));
        }

        if (!rule.soundId.isBlank() && client.player != null) {
            SoundEvent sound = soundOf(rule.soundId);
            if (sound != null) com.shokiteufel.shokimod.util.ModSound.play(client.player, sound, AlertVolume.scale(rule.volume), 1.0f);
        }

        if (!rule.soundFile.isBlank()) {
            // Every rule is its own channel - two hits in quick succession should both be audible
            CustomSoundPlayer.play(rule.soundFile, AlertVolume.scale(rule.volume), rule);
        }
    }

    /** Item ID as with /give. An unknown ID gives no icon instead of an error */
    private static ItemStack iconOf(String id) {
        if (id == null || id.isBlank()) return null;
        try {
            Identifier identifier = Identifier.parse(id.trim());
            Item item = BuiltInRegistries.ITEM.getValue(identifier);
            return item == null ? null : new ItemStack(item);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static SoundEvent soundOf(String id) {
        try {
            Identifier identifier = Identifier.parse(id.trim());
            SoundEvent registered = BuiltInRegistries.SOUND_EVENT.getValue(identifier);
            // Unregistered IDs can still be played
            return registered != null ? registered : SoundEvent.createVariableRangeEvent(identifier);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
