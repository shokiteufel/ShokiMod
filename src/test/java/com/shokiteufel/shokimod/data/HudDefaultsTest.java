package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die Vorgaben des HUDs (Wunsch des Users, 4.12.): Der Untergrund jedes Kastens beginnt bei 0 % ("background soll allgemein standard bei 0% sein"), und der Editor zeigt von Haus aus nur die
 * Kaesten, die gerade an sind ("active only soll standard sein"). Der Baum wird per Reflexion gelesen: Ein Kasten, der spaeter dazukommt, faellt hier auf, wenn er mit etwas anderem beginnt.
 */
class HudDefaultsTest {

    /** Alle Zahlen im Baum von ModConfig, deren Name auf hudAlpha oder hudOpacity endet (Deckkraft des Untergrunds), mit ihrem Pfad */
    private static Map<String, Float> backgroundFields(Object root) throws IllegalAccessException {
        Map<String, Float> out = new java.util.TreeMap<>();
        walk(root, "config", out, new IdentityHashMap<>());
        return out;
    }

    private static void walk(Object node, String path, Map<String, Float> out, IdentityHashMap<Object, Boolean> seen) throws IllegalAccessException {
        if (node == null || seen.put(node, Boolean.TRUE) != null) return;
        for (Field field : node.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            Class<?> type = field.getType();
            String name = field.getName();
            if (type == float.class && name.matches("(?i).*hud(alpha|opacity)")) {
                out.put(path + "." + name, field.getFloat(node));
            } else if (!type.isPrimitive() && type.getName().startsWith("com.shokiteufel.shokimod.data.ModConfig$")) {
                walk(field.get(node), path + "." + name, out, seen);
            }
        }
    }

    @Test
    void everyBackgroundOpacityStartsAtZero() throws IllegalAccessException {
        Map<String, Float> fields = backgroundFields(new ModConfig());
        assertTrue(fields.size() >= 36, "der Baum hat die Deckkraft jedes Kastens: gefunden " + fields.size());
        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, Float> e : fields.entrySet()) {
            if (e.getValue() != 0.0f) wrong.add(e.getKey() + "=" + e.getValue());
        }
        assertTrue(wrong.isEmpty(), "diese Kaesten beginnen mit Untergrund: " + wrong);
    }

    @Test
    void everyBoxOfTheEditorStartsWithoutABackground() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            for (SafariHud.Panel panel : SafariHud.Panel.values()) {
                assertEquals(0.0f, panel.alpha(), panel + " soll ohne eigene Wahl keinen Untergrund haben");
            }
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theConstantIsZero() {
        assertEquals(0.0f, ModConfig.HUD_BACKGROUND);
    }

    @Test
    void aSavedChoiceIsNotTouched() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"shoppingList\":{\"hudAlpha\":1.0}},\"profit\":{\"hudAlpha\":0.75}}", ModConfig.class);
        assertEquals(1.0f, loaded.garden.shoppingList.hudAlpha, "was gespeichert ist, bleibt");
        assertEquals(0.75f, loaded.profit.hudAlpha);
        assertEquals(0.0f, loaded.mining.map.hudAlpha, "was nicht in der Datei steht, bekommt die neue Vorgabe");
    }

    @Test
    void anUnreadableValueOfTheThreeRepairedBoxesBecomesTheNewDefault() {
        ModConfig loaded = new ModConfig();
        loaded.garden.shoppingList.hudAlpha = Float.NaN;
        loaded.garden.plots.hudAlpha = Float.NaN;
        loaded.garden.pestTimer.hudAlpha = Float.NaN;
        ModConfig.repairGardenTools(loaded.garden);
        assertEquals(0.0f, loaded.garden.shoppingList.hudAlpha);
        assertEquals(0.0f, loaded.garden.plots.hudAlpha);
        assertEquals(0.0f, loaded.garden.pestTimer.hudAlpha);
    }

    @Test
    void theEditorShowsOnlyTheActiveBoxesFromTheStart() {
        assertFalse(new ModConfig().hud.editorShowsAll);
        ModConfig empty = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertFalse(empty.hud.editorShowsAll);
    }

    @Test
    void aSavedChoiceOfTheEditorIsKept() {
        ModConfig all = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":true}}", ModConfig.class);
        assertTrue(all.hud.editorShowsAll, "wer auf All panels gestellt hat, behaelt es");
        ModConfig c = new ModConfig();
        c.hud.editorShowsAll = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.hud.editorShowsAll);
    }
}
