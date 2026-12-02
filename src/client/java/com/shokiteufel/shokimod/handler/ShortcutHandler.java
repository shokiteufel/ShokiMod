package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.Shortcut;
import com.shokiteufel.shokimod.gui.ShortcutScreen;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * Tasten, die einen Befehl oder Satz abschicken: Taste druecken, Text geht in den Chat.
 *
 * Auch eine Maustaste kann die Taste sein (seit 2.9.4, Wunsch eines Nutzers): Mitte, rechts und die Seitentasten; sie steht als Tastencode {@link #MOUSE_BASE} plus die Taste
 * des Spiels ({@link #mouseCode}). Ihren Stand liefert {@link MouseButtonState}.
 *
 * Genau einmal je Druck. Gehalten wird nichts wiederholt, und zwischen zwei Sendungen liegt
 * mindestens eine kurze Pause - die Taste ist eine Abkuerzung fuer das, was man sonst tippt, kein
 * Dauerfeuer. Es zaehlt nur der Augenblick, in dem die Taste unten ankommt.
 *
 * Die Pause ist {@link #GAP_MILLIS} lang, so wie bei Skyblocker ({@code KEY_BINDING_COOLDOWN}); bis 1.18.9
 * waren es 400, und ein weiterer Druck in dieser Zeit ging verloren. Jetzt wartet er: Eine andere Taste, die in der
 * Pause gedrueckt wird, wird gleich danach gesendet; derselbe Druck zweimal (ein Doppeltipper, ein prellender Kontakt)
 * zaehlt einmal. Und die Tasten werden nicht nur einmal je Tick (alle 50 ms) abgefragt, sondern in jedem Bild
 * ({@link #pollFrame}): Das spart im Schnitt die halbe Tickzeit und laesst keinen kurzen Tipper zwischen zwei Ticks
 * durchrutschen.
 *
 * Gesendet wird nur, wenn der Mauszeiger vom Spiel gehalten wird, also kein Fenster offen ist:
 * Wer im Chat, im Inventar oder in einem Schild tippt, loest nichts aus. Eine noch gehaltene
 * Taste zaehlt nach dem Schliessen eines Fensters nicht als neuer Druck.
 *
 * Die Tasten werden abgefragt, nicht als Tastenbelegung des Spiels eingetragen: So sind sie frei
 * waehlbar und tauchen nicht in den Steuerungs-Einstellungen auf.
 */
public final class ShortcutHandler {

    /** So viel Pause liegt mindestens zwischen zwei Sendungen: 200 ms wie bei Skyblocker, bis 1.18.9 waren es 400 */
    static final long GAP_MILLIS = 200L;

    /**
     * Eine Maustaste als Tastencode: 1000 plus die Taste des Spiels (1002 = Mitte, 1003 = rechts, 1004 = Taste 4 ...). Tastaturcodes gehen nur bis etwa 350 - die beiden
     * Bereiche beruehren sich nicht, und eine Datei aus der Zeit davor bleibt, wie sie war.
     */
    public static final int MOUSE_BASE = 1000;

    /**
     * Welche Tasten bei der letzten Abfrage unten waren - fuer den Augenblick des Druecks.
     *
     * Abgefragt wird in jedem Bild und in jedem Tick. Frueher entstanden dabei jedes Mal eine Liste, eine Tabelle Taste -> unten
     * und eine Menge der schon gesehenen Tasten, alle mit verpackten Zahlen; jetzt sind es drei Mengen aus Zahlen, die bleiben
     * und nur geleert werden. Was sie aussagen, ist dasselbe: Eine Taste, die hier nicht steht, war nicht unten.
     */
    private static IntOpenHashSet wasDown = new IntOpenHashSet();
    /** Die Tasten, die in diesem Durchgang unten sind - wird nach dem Durchgang zu {@link #wasDown} */
    private static IntOpenHashSet nowDown = new IntOpenHashSet();
    /** Die Tasten, die in diesem Durchgang schon einen Eintrag hatten: je Taste zaehlt nur der erste angeschaltete */
    private static final IntOpenHashSet seenKeys = new IntOpenHashSet();
    /** Gedrueckt, aber wegen der Pause noch nicht gesendet - in der Reihenfolge der Druecke, je Taste hoechstens einer */
    private static final java.util.ArrayDeque<Shortcut> queued = new java.util.ArrayDeque<>();
    /** Weit genug zurueck, dass der erste Druck nie in der Pause liegt - und ohne Ueberlauf bei der Rechnung */
    private static long lastSent = Long.MIN_VALUE / 2;
    private static int lastSentKey = 0;
    private static boolean openRequested = false;

    // Die Abfrage "ist die Taste unten?" heisst in 26.1 und 26.2 isKeyDown(Window, int), ab 26.3
    // isKeyDown(int). Gebaut wird fuer 26.3, dort wird sie direkt gerufen (isDown); das Nachschauen
    // hier ist nur noch der Rueckfall, falls es die Methode zur Laufzeit doch nicht gibt.
    private static boolean directMissing = false;
    private static boolean resolved = false;
    private static Method isDownKey;
    private static Method isDownWindowKey;
    private static boolean warnedKeys = false;

    private ShortcutHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ShortcutHandler::tick);
    }

    /** /shoki shortcut: Das Fenster geht im naechsten Tick auf, wenn der Chat zu ist */
    public static void requestOpen() {
        openRequested = true;
    }

    /** Der Tastencode einer Maustaste des Spiels (1 = links ... 8): {@link #MOUSE_BASE} plus die Taste */
    public static int mouseCode(int button) {
        return MOUSE_BASE + button;
    }

    /** Ist dieser Tastencode eine Maustaste? */
    public static boolean isMouseCode(int key) {
        return key > MOUSE_BASE && key <= MOUSE_BASE + InputConstants.MOUSE_BUTTON_8;
    }

    /** Der Name einer Maustaste, wie er in der Zeile des Shortcuts steht: "Mouse Middle", "Mouse Right", "Mouse 4" */
    static String mouseName(int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) return "Mouse Left";
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) return "Mouse Middle";
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) return "Mouse Right";
        return "Mouse " + button;
    }

    /** Der Name einer Taste, wie ihn das Spiel in der Steuerung schreibt */
    public static String keyName(int key) {
        if (key == 0) return "None";
        if (isMouseCode(key)) return mouseName(key - MOUSE_BASE);
        String fromGame = null;
        try {
            fromGame = InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString();
        } catch (RuntimeException e) {
            // dann gilt die eigene Tabelle
        }
        return readableKeyName(key, fromGame);
    }

    /**
     * Rein: der Name einer Taste, wie er angezeigt wird. Das Spiel nennt eine Taste manchmal nur mit ihrem Rohschluessel ("key.keyboard.341", wenn die Sprachdatei den
     * Namen nicht kennt - so stand es im Satz "Bypass by holding key.keyboard.341" der gesperrten Besucher-Knoepfe); dann gilt der eigene Name ("Left Control").
     *
     * @param fromGame was das Spiel als Namen lieferte, oder null
     */
    static String readableKeyName(int key, String fromGame) {
        if (fromGame != null && !fromGame.isBlank() && !fromGame.startsWith("key.")) return fromGame;
        return fallbackKeyName(key);
    }

    /** Der eigene Name einer Taste (GLFW-Code): Buchstaben, Ziffern, Pfeile, F-Tasten, Umschalt/Strg/Alt, Ziffernblock; sonst "Key 123" */
    static String fallbackKeyName(int key) {
        if (key >= 65 && key <= 90) return String.valueOf((char) key);
        if (key >= 48 && key <= 57) return String.valueOf((char) key);
        if (key >= 290 && key <= 314) return "F" + (key - 289);
        if (key >= 320 && key <= 329) return "Keypad " + (key - 320);
        return switch (key) {
            case 32 -> "Space";
            case 39 -> "'";
            case 44 -> ",";
            case 45 -> "-";
            case 46 -> ".";
            case 47 -> "/";
            case 59 -> ";";
            case 61 -> "=";
            case 91 -> "[";
            case 92 -> "\\";
            case 93 -> "]";
            case 96 -> "`";
            case 256 -> "Escape";
            case 257 -> "Enter";
            case 258 -> "Tab";
            case 259 -> "Backspace";
            case 260 -> "Insert";
            case 261 -> "Delete";
            case 262 -> "Right Arrow";
            case 263 -> "Left Arrow";
            case 264 -> "Down Arrow";
            case 265 -> "Up Arrow";
            case 266 -> "Page Up";
            case 267 -> "Page Down";
            case 268 -> "Home";
            case 269 -> "End";
            case 280 -> "Caps Lock";
            case 281 -> "Scroll Lock";
            case 282 -> "Num Lock";
            case 283 -> "Print Screen";
            case 284 -> "Pause";
            case 330 -> "Keypad .";
            case 331 -> "Keypad /";
            case 332 -> "Keypad *";
            case 333 -> "Keypad -";
            case 334 -> "Keypad +";
            case 335 -> "Keypad Enter";
            case 336 -> "Keypad =";
            case 340 -> "Left Shift";
            case 341 -> "Left Control";
            case 342 -> "Left Alt";
            case 343 -> "Left Super";
            case 344 -> "Right Shift";
            case 345 -> "Right Control";
            case 346 -> "Right Alt";
            case 347 -> "Right Super";
            case 348 -> "Menu";
            default -> "Key " + key;
        };
    }

    private static void tick(Minecraft client) {
        if (openRequested) {
            openRequested = false;
            client.setScreenAndShow(new ShortcutScreen());
            return;
        }

        poll(client);
    }

    /**
     * Aus dem Zeichnen jedes Bildes gerufen ({@code WorldTextRenderMixin}): Die Tasten werden nicht nur im Tick abgefragt.
     * Ein Tick ist 50 ms lang; wer die Taste kuerzer antippt, haette zwischen zwei Abfragen gedrueckt und losgelassen.
     * Wann eine Taste unten ist, merkt sich {@code wasDown} - ob Tick oder Bild sie zuerst sieht, ist gleich, gesendet wird einmal.
     */
    public static void pollFrame(Minecraft client) {
        poll(client);
    }

    private static void poll(Minecraft client) {
        // Ohne Fokus kommt das Loslassen einer Maustaste nicht an: Dann gilt keine als unten
        if (!client.isWindowActive()) MouseButtonState.clear();
        List<Shortcut> list = ModConfig.INSTANCE.shortcuts;
        ClientPacketListener connection = client.getConnection();
        if (list == null || list.isEmpty() || client.player == null || connection == null) {
            if (!wasDown.isEmpty()) wasDown.clear();
            queued.clear();
            return;
        }

        // Kein Fenster offen und das Spiel im Vordergrund: Dann gilt ein Druck
        boolean canFire = client.mouseHandler.isMouseGrabbed() && client.isWindowActive();
        List<Shortcut> fire = step(list, IS_DOWN, canFire, System.currentTimeMillis());
        // Fast immer ist nichts zu senden: dann auch keine Schleife ueber die leere Liste
        if (fire.isEmpty()) return;
        for (Shortcut shortcut : fire) send(connection, shortcut);
    }

    /** Die Frage an die Tastatur, einmal angelegt */
    private static final java.util.function.IntPredicate IS_DOWN = ShortcutHandler::isDown;

    /** Ein Durchgang: die neuen Druecke erkennen und entscheiden, was jetzt gesendet wird. Mit Uhr und Tastenstand als Parameter, damit sich das ohne Warten pruefen laesst */
    static List<Shortcut> step(List<Shortcut> list, java.util.function.IntPredicate isDown, boolean canFire, long now) {
        return schedule(due(list, isDown, canFire), canFire, now);
    }

    /**
     * Wann was gesendet wird.
     *
     * Hoechstens eine Sendung je Durchgang, und danach {@link #GAP_MILLIS} Pause. Ein Druck in der Pause geht nicht verloren, er
     * wartet und geht beim ersten Durchgang nach der Pause hinaus - es sei denn, es ist derselbe Druck wie der eben gesendete (ein
     * Doppeltipper) oder dieselbe Taste wartet schon: Dann zaehlt er nicht noch einmal. Ist kein Druck mehr erlaubt (ein Fenster ging
     * auf), verfaellt, was wartete: Ein Befehl, der erst im Chat erscheint, ist nicht der, den man meinte.
     */
    static List<Shortcut> schedule(List<Shortcut> pressed, boolean canFire, long now) {
        if (!canFire) {
            queued.clear();
            return List.of();
        }
        // Ohne neuen Druck (der Regelfall, je Bild) gibt es hier nichts durchzugehen
        if (!pressed.isEmpty()) {
            for (Shortcut press : pressed) {
                if (press.key == lastSentKey && now - lastSent < GAP_MILLIS) continue;
                boolean waiting = false;
                for (Shortcut other : queued) {
                    if (other.key == press.key) {
                        waiting = true;
                        break;
                    }
                }
                if (!waiting) queued.add(press);
            }
        }
        if (queued.isEmpty() || now - lastSent < GAP_MILLIS) return List.of();

        Shortcut next = queued.poll();
        lastSent = now;
        lastSentKey = next.key;
        return List.of(next);
    }

    /** Alles vergessen, was von frueher uebrig ist - fuer Pruefungen */
    static void reset() {
        wasDown.clear();
        nowDown.clear();
        seenKeys.clear();
        queued.clear();
        lastSent = Long.MIN_VALUE / 2;
        lastSentKey = 0;
    }

    /**
     * Welche Eintraege diesen Tick abgeschickt werden.
     *
     * Ein Eintrag ist faellig, wenn seine Taste jetzt unten ist, im Tick davor nicht war und
     * gesendet werden darf. Der Stand der Tasten wird in jedem Fall weitergefuehrt - auch wenn ein
     * Fenster offen ist -, damit eine noch gehaltene Taste beim Schliessen nicht als neuer Druck
     * zaehlt. Je Taste kommt hoechstens ein Eintrag in Frage: der erste angeschaltete.
     */
    static List<Shortcut> due(List<Shortcut> list, java.util.function.IntPredicate isDown, boolean canFire) {
        // Eine Liste entsteht erst mit dem ersten neuen Druck - in fast jedem Durchgang also keine
        List<Shortcut> out = null;
        IntOpenHashSet now = nowDown;
        now.clear();
        seenKeys.clear();
        for (Shortcut shortcut : list) {
            if (shortcut == null || !shortcut.isActive() || !seenKeys.add(shortcut.key)) continue;

            boolean down = isDown.test(shortcut.key);
            if (down) now.add(shortcut.key);
            boolean before = wasDown.contains(shortcut.key);
            if (down && !before && canFire) {
                if (out == null) out = new java.util.ArrayList<>();
                out.add(shortcut);
            }
        }
        // Erst jetzt gilt der neue Stand - bricht die Abfrage mittendrin ab, bleibt der alte, wie zuvor
        nowDown = wasDown;
        wasDown = now;
        return out == null ? List.of() : out;
    }

    private static void send(ClientPacketListener connection, Shortcut shortcut) {
        String text = shortcut.command.trim();
        if (text.isEmpty() || text.equals("/")) return;
        if (text.startsWith("/")) connection.sendCommand(text.substring(1));
        else connection.sendChat(text);
    }

    /** Ist die Taste jetzt unten? Auch fuer die Hotspot-Taste */
    public static boolean isDown(int key) {
        // Eine Maustaste: Stand aus dem Mixin (die Tastatur-Abfrage des Spiels kennt sie nicht)
        if (isMouseCode(key)) return MouseButtonState.isDown(key - MOUSE_BASE);
        // 26.3: InputConstants.isKeyDown(int), direkt. Ueber Method.invoke wurde bei jeder Frage die Taste verpackt und ein
        // Parameterfeld angelegt - und gefragt wird je Bild, je Eintrag. Es ist dieselbe Methode, die das Nachschauen fand
        if (!directMissing) {
            try {
                return InputConstants.isKeyDown(key);
            } catch (LinkageError e) {
                // Die Methode fehlt in diesem Spiel: ab jetzt der alte Weg ueber das Nachschauen
                directMissing = true;
            } catch (RuntimeException e) {
                if (!warnedKeys) {
                    warnedKeys = true;
                    ShokiMod.LOGGER.warn("[Shortcut] could not read the keyboard", e);
                }
                return false;
            }
        }
        try {
            if (!resolved) resolve();
            if (isDownKey != null) return (boolean) isDownKey.invoke(null, key);
            if (isDownWindowKey != null) {
                Window window = Minecraft.getInstance().getWindow();
                return window != null && (boolean) isDownWindowKey.invoke(null, window, key);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warnedKeys) {
                warnedKeys = true;
                ShokiMod.LOGGER.warn("[Shortcut] could not read the keyboard", e);
            }
        }
        return false;
    }

    private static void resolve() {
        resolved = true;
        for (Method method : InputConstants.class.getMethods()) {
            if (!method.getName().equals("isKeyDown") || !Modifier.isStatic(method.getModifiers())) continue;
            Class<?>[] types = method.getParameterTypes();
            if (types.length == 1 && types[0] == int.class) isDownKey = method;
            else if (types.length == 2 && types[0] == Window.class && types[1] == int.class) isDownWindowKey = method;
        }
        if (isDownKey == null && isDownWindowKey == null) {
            ShokiMod.LOGGER.warn("[Shortcut] no keyboard query found - shortcuts will not fire");
        }
    }
}
