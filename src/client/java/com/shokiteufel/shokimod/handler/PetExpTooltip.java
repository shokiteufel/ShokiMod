package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.PetLevels;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pet exp tooltip: Haelt man Umschalt, waehrend man ueber einem Pet zeigt, steht in seiner Beschreibung, wie viel Erfahrung es von der Stufe 100 (bei den Pets, die bis 200
 * gehen, danach von der Stufe 200) schon hat - der Fortschritt in Prozent, ein Balken und "Erfahrung/Ziel".
 *
 * <p>Wunsch des Users (3.12.): "bei einer Mod sollte es eine Anzeige geben, wie viel EXP das Pet hat von Lvl 100, sobald man ueber ein Pet hovert und Shift drueckt (sollte SH einmal
 * selber ueberpruefen)". Nachgesehen bei SkyHanni ({@code features/pets/PetExpTooltip.kt}, am Klon gelesen): Dort haengt sich die Mod an die Beschreibung jedes Pets und fuegt bei
 * gehaltener Umschalttaste (oder immer, mit "Show always") zwei Zeilen ein - "Progress to Level 100: 48.7%" und einen Balken mit "Erfahrung/Ziel" -, und zwar hinter der Zeile
 * "MAX LEVEL" oder der Zeile "Progress to Level" des Spiels. Die Erfahrung kommt aus den eigenen Daten des Pet-Items ({@code petInfo}). Uebernommen ist die Anzeige, nicht der
 * Code.
 *
 * <p><b>Anders als SkyHanni:</b> SkyHanni rechnet fuer jede Seltenheit ausser Bingo mit den Zahlen eines legendaeren Pets (25.353.230 bis Stufe 100); die Erfahrung bis Stufe 100
 * ist aber je Seltenheit eine andere (ein seltenes Pet braucht 12.626.665, ein gewoehnliches 5.624.785). Hier kommt das Ziel aus den Tabellen der Mod ({@link PetLevels}, aus dem
 * NotEnoughUpdates-Verzeichnis): je Art und Seltenheit genau. Bei einem Pet, das bis 200 geht (Golden, Jade, Rose Dragon), gilt erst die Stufe 100 als Ziel und danach die Stufe 200
 * - SkyHanni hat dafuer eine eigene Einstellung ("Show Dragon Egg"), hier ist es der Verlauf selbst. Ein Pet auf seiner letzten Stufe bekommt keine Zeilen.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#petExpTooltip()}), von Haus aus aus. Die Tabellen laden im Hintergrund: Solange sie nicht da sind, bekommt ein Pet
 * keine Zeilen, und sie erscheinen, sobald sie da sind. Die Daten eines Stuecks werden je Stueck (nach Identitaet) gemerkt, damit das Lesen nicht in jedem Bild neu geschieht.
 */
public final class PetExpTooltip {

    /** Die Stufe, bis zu der jedes Pet geht; die, die weiter gehen, haben danach ihre letzte Stufe als Ziel */
    static final int LEVEL_100 = 100;
    /** So viele Zeichen hat der Balken */
    static final int BAR_WIDTH = 20;

    /** Was das Pet-Item ueber sich weiss: Art ("GOLDEN_DRAGON"), Seltenheit ("LEGENDARY") und die Erfahrung auf die Nachkommastelle genau */
    record Info(String type, String tier, double exp) {
    }

    private static ItemStack lastStack = ItemStack.EMPTY;
    private static Info lastInfo = null;

    private PetExpTooltip() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Art, Seltenheit und Erfahrung aus dem Text von {@code petInfo}, oder null, wenn etwas davon fehlt oder der Text kein Json ist */
    static Info parse(String petInfo) {
        if (petInfo == null || petInfo.isBlank()) return null;
        try {
            JsonElement root = JsonParser.parseString(petInfo);
            if (!root.isJsonObject()) return null;
            JsonObject o = root.getAsJsonObject();
            if (!o.has("type") || !o.has("tier") || !o.has("exp")) return null;
            String type = o.get("type").getAsString();
            String tier = o.get("tier").getAsString();
            double exp = o.get("exp").getAsDouble();
            if (type.isEmpty() || tier.isEmpty() || exp < 0 || Double.isNaN(exp) || Double.isInfinite(exp)) return null;
            return new Info(type, tier, exp);
        } catch (JsonSyntaxException | UnsupportedOperationException | IllegalStateException | NumberFormatException e) {
            return null;
        }
    }

    /**
     * Rein: Auf welche Stufe zielt die Anzeige? Auf die 100, solange das Pet sie nicht hat; hat es sie und geht bis 200, auf die 200; hat es auch die, oder geht es nicht weiter,
     * auf keine (0). Die Stufe ist hoechstens die letzte des Pets - ein Pet, das nur bis 100 geht, zielt nie weiter.
     */
    static int goalLevel(double exp, PetLevels.Table table) {
        int max = table.maxLevel();
        int first = Math.min(LEVEL_100, max);
        if (exp < table.totalTo(first)) return first;
        if (max > LEVEL_100 && exp < table.totalTo(max)) return max;
        return 0;
    }

    /** Rein: Anteil als Text mit einer Nachkommastelle, abgerundet - "100.0%" steht nie da, solange das Ziel nicht erreicht ist */
    static String percent(double ratio) {
        double clamped = Math.max(0.0, Math.min(ratio, 1.0));
        return String.format(Locale.ROOT, "%.1f%%", Math.floor(clamped * 1000.0) / 10.0);
    }

    /** Rein: Die Zahl der gefuellten Zeichen des Balkens, abgerundet, von 0 bis {@link #BAR_WIDTH} */
    static int filled(double ratio) {
        return Math.max(0, Math.min(BAR_WIDTH, (int) Math.floor(ratio * BAR_WIDTH)));
    }

    /** Rein: Eine ganze Zahl mit Tausenderkomma ("12,345,678") */
    static String number(double value) {
        return String.format(Locale.ROOT, "%,d", Math.round(value));
    }

    /**
     * Rein: Die Zeilen, die in die Beschreibung kommen: der Fortschritt in Prozent, der Balken mit "Erfahrung/Ziel", und eine leere Zeile dahinter. Der Balken ist wie der des Spiels
     * (durchgestrichene Leerzeichen: gruen der gefuellte Teil, weiss der Rest).
     *
     * @param exp     die Erfahrung des Pets
     * @param level   die Stufe, auf die die Anzeige zielt (100 oder 200)
     * @param goalExp die Erfahrung, die bis zu dieser Stufe insgesamt gesammelt sein muss
     */
    static List<String> linesFor(double exp, int level, double goalExp) {
        double ratio = goalExp <= 0 ? 0.0 : exp / goalExp;
        int full = filled(ratio);
        String bar = "§2§l§m" + " ".repeat(full) + "§f§l§m" + " ".repeat(BAR_WIDTH - full) + "§r";
        return List.of(
                "§7Progress to Level " + level + ": §e" + percent(ratio),
                bar + " §e" + number(exp) + "§6/§e" + number(goalExp),
                " ");
    }

    /**
     * Rein: Wo die Zeilen in die Beschreibung kommen, oder -1, wenn es keinen Anhaltspunkt gibt: zwei Zeilen hinter "MAX LEVEL", drei hinter "Progress to Level" (dort stehen
     * der Balken und eine leere Zeile dazwischen) - wie bei SkyHanni. Kann hinter das Ende der Liste zeigen; der Aufrufer kuerzt.
     */
    static int insertIndex(List<String> plain) {
        for (int i = 0; i < plain.size(); i++) {
            if (plain.get(i).contains("MAX LEVEL")) return i + 2;
        }
        for (int i = 0; i < plain.size(); i++) {
            if (plain.get(i).contains("Progress to Level")) return i + 3;
        }
        return -1;
    }

    // ------------------------------------------------------------------ Lesen

    private static boolean shiftDown() {
        return ShortcutHandler.isDown(InputConstants.KEY_LSHIFT) || ShortcutHandler.isDown(InputConstants.KEY_RSHIFT);
    }

    /** Die Daten des Pets im Stueck, oder null, wenn es kein Pet ist; je Stueck (nach Identitaet) einmal gelesen */
    private static Info infoOf(ItemStack stack) {
        if (stack == lastStack) return lastInfo;
        lastStack = stack;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        lastInfo = data == null ? null : parse(data.copyTag().getStringOr("petInfo", ""));
        return lastInfo;
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || lines.isEmpty() || !FeatureGate.petExpTooltip() || !GameState.Server.isSkyblock()) return;
        if (!ModConfig.INSTANCE.inventory.pets.petExpTooltip.showAlways && !shiftDown()) return;
        Info info = infoOf(stack);
        if (info == null) return;
        // Die Tabellen laden im Hintergrund; solange sie fehlen, gibt es nichts zu zeigen
        PetLevels.Table table = PetLevels.tableFor(info.type(), info.tier());
        if (table == null) return;
        int goal = goalLevel(info.exp(), table);
        if (goal == 0) return;

        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int at = insertIndex(plain);
        if (at < 0) return;
        List<Component> add = new ArrayList<>(3);
        for (String text : linesFor(info.exp(), goal, table.totalTo(goal))) add.add(Component.literal(text));
        lines.addAll(Math.min(at, lines.size()), add);
    }
}
