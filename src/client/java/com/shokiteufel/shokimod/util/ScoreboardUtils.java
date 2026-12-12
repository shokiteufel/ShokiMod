package com.shokiteufel.shokimod.util;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

// Hypixel's sidebar shows each line as text placed in a Team's Prefix/Suffix.
// Iterating the Team collection does not guarantee order, so for features that need "the line below a given line"
// (e.g. the Magma Boss progress bar), lines are assembled and returned in display order (score descending = top to bottom).
public class ScoreboardUtils {

    // Returns the sidebar lines from top to bottom, keeping color codes (§x)
    public static List<String> getSidebarLines(Minecraft client) {
        if (client.level == null) return List.of();

        Scoreboard scoreboard = client.level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return List.of();

        List<PlayerScoreEntry> entries = new ArrayList<>(scoreboard.listPlayerScores(objective));
        // Lines with a higher score are shown higher up
        entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());

        List<String> lines = new ArrayList<>(entries.size());
        for (PlayerScoreEntry entry : entries) {
            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            if (team == null) {
                lines.add("");
                continue;
            }
            // owner is a dummy string Hypixel uses to identify lines, so do not concatenate it
            lines.add(toLegacyString(team.getPlayerPrefix()) + toLegacyString(team.getPlayerSuffix()));
        }
        return lines;
    }

    // Sidebar title ("SKYBLOCK" on SkyBlock). Unlike the lines it lives on the Objective, so it is fetched separately
    public static String getSidebarTitle(Minecraft client) {
        if (client.level == null) return "";
        Objective objective = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return "";
        return toLegacyString(objective.getDisplayName());
    }

    public static String stripColor(String text) {
        return text == null ? "" : TextCodes.stripLegacy(text);
    }

    // Converts formatting expressed as Style back into § codes.
    // Hypixel sometimes embeds § directly in the string; those remain as is, so both cases are handled
    public static String toLegacyString(Component text) {
        StringBuilder sb = new StringBuilder();
        text.visit((Style style, String part) -> {
            TextColor color = style.getColor();
            if (color != null) {
                int rgb = color.getValue();
                // 26.2: ChatFormatting.isColor()/getColor()/getChar() sind weg; die
                // Zuordnung Farbe -> Code kommt jetzt von TextColor.fromLegacyFormat(),
                // und toString() einer ChatFormatting ist weiterhin "§c"
                for (ChatFormatting f : ChatFormatting.values()) {
                    TextColor legacy = TextColor.fromLegacyFormat(f);
                    if (legacy != null && legacy.getValue() == rgb) {
                        sb.append(f);
                        break;
                    }
                }
            }
            if (style.isObfuscated()) sb.append("§k");
            if (style.isBold()) sb.append("§l");
            if (style.isStrikethrough()) sb.append("§m");
            if (style.isUnderlined()) sb.append("§n");
            if (style.isItalic()) sb.append("§o");
            sb.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return sb.toString();
    }
}
