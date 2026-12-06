package com.shokiteufel.shokimod.chat;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chat Tabs: was eine <b>umgeschriebene</b> Zeile ist.
 *
 * <p>Der Chat schreibt manche Zeilen um, ehe sie im Verlauf stehen - vor allem Player Messages: Die Teile vor dem Doppelpunkt kommen in der eingestellten Reihenfolge, dazu Ironman
 * ({@code ♲}), Fraktion und Emblem aus der Tab-Liste ("[326] [VIP] fr1to ♲: ..."). Die Reiter sehen erst diese neue Zeile, und aus ihr ist nicht mehr zu lesen, ob ein Spieler sie schrieb: Die
 * Reihenfolge der Teile ist frei, ein Muster dafuer waere geraten. Wer es sicher weiss, ist der Zerleger in dem Augenblick, in dem er die Zeile des Servers noch vor sich hat. Dort wird die
 * Art der Zeile ({@link ChatLineKind}) mit dem Text der neuen Zeile hier eingetragen, und {@link ChatTabs} fragt zuerst hier nach, ehe es die Zeile selbst liest.
 *
 * <p>Der Schluessel ist der Klartext der fertigen Zeile (ohne Leerraum an den Enden). Zwei Zeilen mit demselben Text sind auch gleich zu behandeln. Gemerkt werden hoechstens
 * {@link #CAPACITY} Zeilen, die aeltesten fallen heraus - das sind mehr, als der Verlauf haelt (hoechstens 1000, {@code Chat Tabs > History lines}); eine Zeile, die aus dem Gedaechtnis fiel,
 * wird wieder wie eine unveraenderte gelesen. Beim Ende der Verbindung wird alles vergessen ({@link ChatTabs#reset()}), denn dann ist auch der Verlauf leer.
 */
final class ChatLineMemory {

    /** So viele umgeschriebene Zeilen werden gemerkt (der Verlauf haelt hoechstens 1000 Zeilen) */
    static final int CAPACITY = 2000;

    private static final Map<String, ChatLineKind> KINDS = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ChatLineKind> eldest) {
            return size() > CAPACITY;
        }
    };

    private ChatLineMemory() {
    }

    /**
     * Merkt die Art einer Zeile, die gerade umgeschrieben wurde.
     *
     * @param plain der Klartext der <b>neuen</b> Zeile
     * @param kind  was die Zeile des Servers war; {@code OTHER} und null werden nicht gemerkt (das liest {@link ChatLineClassifier} ohnehin so)
     */
    static synchronized void remember(String plain, ChatLineKind kind) {
        if (plain == null || kind == null || kind == ChatLineKind.OTHER) return;
        String key = plain.trim();
        if (key.isEmpty()) return;
        KINDS.put(key, kind);
    }

    /** Die gemerkte Art einer Zeile, oder null, wenn die Zeile nicht umgeschrieben wurde (oder schon vergessen ist) */
    static synchronized ChatLineKind recall(String plain) {
        if (plain == null) return null;
        return KINDS.get(plain.trim());
    }

    static synchronized int size() {
        return KINDS.size();
    }

    /** Alles vergessen: die Verbindung endet */
    static synchronized void clear() {
        KINDS.clear();
    }
}
