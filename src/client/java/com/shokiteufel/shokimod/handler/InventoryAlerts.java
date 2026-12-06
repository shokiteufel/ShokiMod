package com.shokiteufel.shokimod.handler;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rare Loot: Alarme, die der Inventarweg schon gemeldet hat - damit die Chatzeile desselben Funds nicht noch einmal alarmiert.
 *
 * <p>Ein Fund kommt auf zwei Wegen: als Zugang im Inventar und als Chatzeile ("CRAZY RARE DROP! (Overflux Capacitor)"). Welcher zuerst da ist, haengt von der Beute ab. Bei Mob-Beute
 * (Slayer-Boss, RNG-Meter) kommt der Zugang zuerst und die Chatzeile ein bis zwei Sekunden danach (Kern-Protokoll: "drop-zeile belegt (Fund war zuerst)"). Der Inventarweg kannte schon
 * "Chat zuerst, Inventar danach" ({@code announced} in {@code RareLootHandler}); der umgekehrte Fall fehlte - der Fund alarmierte zweimal. Meldung des Users (5.12.): "bei einem einzelnen
 * boss kam jetzt 2x Loot nachricht und danach dann Doubled"; im Log vom 6.12. steht dieselbe Beute zweimal als "alert tier 1", einmal von "inventory ..." und eine Sekunde spaeter von der
 * Chatzeile.
 *
 * <p>Hier merkt sich der Inventarweg seinen Alarm, und die Chatzeile holt ihn ab ({@link #take}): Sie alarmiert dann nicht noch einmal und uebernimmt den Banner des ersten Alarms, damit "Double or
 * Nothing" ihn danach noch aendern kann ("DOUBLED!!!" oder "DELETED!!"). Ein Alarm gilt nur fuer eine Chatzeile - eine zweite Beute derselben Ware wird wieder gemeldet - und nur eine begrenzte Zeit.
 *
 * <p>Rein (ohne Minecraft): Der Banner kommt als beliebiger Wert {@code T} (null: der Alarm hatte keinen Banner). Die Kennungen einer Ware sind ihre Preis-Schreibweisen ({@code candidates}); ein
 * Treffer in einer genuegt.
 *
 * @param <T> was der Alarm eingeblendet hat (in der Mod: der Banner)
 */
final class InventoryAlerts<T> {

    /** Ein gemeldeter Alarm: wann, und was er eingeblendet hat */
    private record Entry<T>(long at, T payload) {
    }

    /** Das Ergebnis von {@link #take}: Es gab einen Alarm. {@code payload} ist, was er eingeblendet hat - null, wenn keiner Banner hatte */
    record Taken<T>(T payload) {
    }

    /** Mehr als so viele Eintraege werden nicht gehalten; vorher fliegt das Abgelaufene heraus */
    private static final int MAX_ENTRIES = 200;

    private final long windowMillis;
    private final Map<String, Entry<T>> byId = new HashMap<>();

    /**
     * @param windowMillis so lange nach dem Alarm darf die Chatzeile ihn abholen
     */
    InventoryAlerts(long windowMillis) {
        this.windowMillis = windowMillis;
    }

    /**
     * Der Inventarweg hat gemeldet.
     *
     * @param candidates die Schreibweisen der Ware
     * @param now        die Uhr in Millisekunden
     * @param payload    was der Alarm eingeblendet hat (null: nichts)
     */
    synchronized void remember(List<String> candidates, long now, T payload) {
        if (candidates == null || candidates.isEmpty()) return;
        if (byId.size() > MAX_ENTRIES) purge(now);
        Entry<T> entry = new Entry<>(now, payload);
        for (String id : candidates) {
            if (id != null) byId.put(id, entry);
        }
    }

    /**
     * Die Chatzeile fragt: Hat der Inventarweg diese Ware eben gemeldet? Wenn ja, ist der Alarm abgeholt - ein zweites Mal gibt es ihn nicht.
     *
     * @return der abgeholte Alarm, oder null, wenn keiner (oder keiner mehr) da war
     */
    synchronized Taken<T> take(List<String> candidates, long now) {
        if (candidates == null) return null;
        Entry<T> found = null;
        for (String id : candidates) {
            if (id == null) continue;
            Entry<T> e = byId.get(id);
            if (e != null && now - e.at() <= windowMillis) {
                found = e;
                break;
            }
        }
        if (found == null) return null;
        // Der Alarm gilt fuer alle Schreibweisen der Ware auf einmal: er ist weg
        Entry<T> gone = found;
        byId.values().removeIf(e -> e == gone);
        return new Taken<>(found.payload());
    }

    private void purge(long now) {
        byId.values().removeIf(e -> now - e.at() > windowMillis);
        if (byId.size() > MAX_ENTRIES) byId.clear();
    }

    synchronized int size() {
        return byId.size();
    }

    /** Neue Welt: Was noch gemerkt war, gehoert nicht mehr hierher */
    synchronized void clear() {
        byId.clear();
    }
}
