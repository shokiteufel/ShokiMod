package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.chat.LegacyChat;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CorpsePriceSource;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.scanner.CorpseKeys;
import com.shokiteufel.shokimod.util.CorpseLedger;
import com.shokiteufel.shokimod.util.CorpseLedger.Corpse;
import com.shokiteufel.shokimod.util.CorpseLedger.Reward;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Mining > Corpse tracker: Nach jeder geoeffneten Leiche eine Chatzeile mit dem Gewinn oder Verlust - der Schluessel schon abgezogen -, dazu die Summe aller Leichen:
 * was man bekommen hat, wie viele Leichen und wie viele Schluessel.
 *
 * Wunsch des Users (28.11.2026): "bei Mining Corpse soll nach dem Oeffnen von einem Corpse im Chat eine Nachricht stehen, wie viel man + oder - gemacht hat; von der
 * Menge soll der Key-Preis schon abgezogen sein" und "bei Skyblocker /skyblocker rewardTrackers corpse list - das als extra Tracker nur fuer Corpse, damit man genau
 * sieht, was man bekommen hat, wie viele Corpse man geoeffnet hat und wie viele Keys man verbraucht hat". Die Idee ist Skyblockers Corpse-Profit-Tracker (LGPL-3.0);
 * die Umsetzung ist eigene Arbeit.
 *
 * <p>Gelesen wird der Chat-Block der Leiche ({@link CorpseReader}), bewertet wird mit denselben Preisen wie im Profit Tracker ({@link ItemValue#trackedUnitPrice}):
 * die Waren beim Fund, der Schluessel zum Preis, den er jetzt kostet. Lapis braucht keinen Schluessel. Rettet der Resourceful-Perk den Schluessel, kostet er nichts - die
 * Meldung dazu kommt vor oder bis zu fuenf Sekunden nach dem Block ({@link CorpseKeyCost} kennt beides), darum steht die Chatzeile erst {@link #MESSAGE_DELAY_MS} nach
 * der Strichzeile; kommt die Rettung noch spaeter, wird nur der Stand berichtigt.
 *
 * <p>Der Profit Tracker und die Schacht-Bilanz laufen unabhaengig davon weiter; der Corpse tracker liest nur mit und aendert dort nichts.
 */
public final class CorpseTracker {

    /** Die Chatzeile kommt so lange nach der Strichzeile, damit eine Rettung des Schluessels sie noch beeinflusst */
    static final long MESSAGE_DELAY_MS = 1_500L;
    /** So lange nach der Strichzeile nimmt eine Rettungsmeldung den Schluessel noch aus dem Stand (wie in CorpseKeyCost) */
    static final long SAVE_WINDOW_MS = 5_000L;
    /** So viele Waren stehen in der Liste im Chat einzeln */
    static final int LIST_ITEMS = 14;
    static final String COMMAND = "/shoki corpsetracker";

    /** Der Preis je Stueck - ein Haken, damit sich die Rechnung ohne Spiel pruefen laesst. 0 oder weniger: kein Preis */
    interface Prices {
        double unit(String id);
    }

    static Prices prices = id -> ItemValue.trackedUnitPrice(id, mode());
    /** Die Kennungen, unter denen eine Ware im Preis gesucht wird - fuer den Test austauschbar */
    static Function<Drop, List<String>> idsFor = RareLootHandler::candidatesFor;
    static Runnable speichern = () -> ModConfig.INSTANCE.saveNow();
    /** Die Preislisten warm halten, wenn eine Leiche aufgeht - fuer den Test austauschbar (er soll nichts aus dem Netz holen) */
    static Runnable warm = ItemValue::prefetch;
    /** Wie die Meldung zum User kommt - fuer den Test austauschbar */
    static Consumer<Corpse> zeigen = CorpseTracker::send;

    private static final CorpseReader reader = new CorpseReader();
    /** Die zuletzt gezaehlte Leiche: Eine verspaetete Rettungsmeldung berichtigt sie */
    private static Corpse last = null;
    private static long lastAt = 0L;
    /** Die Leiche, deren Chatzeile noch aussteht, und wann sie kommt */
    private static Corpse pending = null;
    private static long pendingAt = 0L;

    private CorpseTracker() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(System.currentTimeMillis()));
    }

    private static CorpseTrackerCategory cfg() {
        return ModConfig.INSTANCE.mining.corpseTracker;
    }

    private static SellMode mode() {
        return cfg().source == CorpsePriceSource.INSTANT_SELL ? SellMode.INSTANT_SELL : SellMode.SELL_ORDER;
    }

    // ------------------------------------------------------------------ Lesen

    /** Eine Chatzeile (ohne Farbcodes) - vom NetworkHandler, neben {@link CorpseKeyCost} */
    public static void onChatMessage(String plain) {
        if (!FeatureGate.corpseTracker()) {
            if (reader.active()) reader.reset();
            return;
        }
        onChatMessage(plain, System.currentTimeMillis());
    }

    static void onChatMessage(String plain, long now) {
        boolean wasOpen = reader.active();
        CorpseReader.Loot loot = reader.feed(plain, now);
        if (!wasOpen && reader.active()) warm.run();   // eine Leiche geht auf: die Preislisten warm halten
        if (loot != null) {
            finish(loot, now);
        } else if (!wasOpen && CorpseReader.isSaved(plain)) {
            lateSaved(now);
        }
    }

    /** Aus der Beute eine Leiche machen, zaehlen und die Chatzeile vormerken */
    static void finish(CorpseReader.Loot loot, long now) {
        String keyId = CorpseKeys.keyFor(loot.type());
        double keyPrice = keyId == null ? 0.0 : Math.max(0.0, prices.unit(keyId));
        Corpse corpse = new Corpse(loot.type(), now, rewards(loot.drops()), keyId, keyPrice, loot.saved());
        CorpseLedger.add(cfg(), corpse);
        speichern.run();
        last = corpse;
        lastAt = now;
        pending = corpse;
        pendingAt = now + MESSAGE_DELAY_MS;
        ShokiMod.LOGGER.info("[Corpse] {}: {} items worth {}, key {}{}, profit {}", loot.type(), corpse.rewards().size(), (long) corpse.itemsValue(),
                keyId == null ? "none" : keyId, corpse.keySaved() ? " (saved by Resourceful)" : " at " + (long) keyPrice, (long) corpse.profit());
    }

    /** Die Waren einer Leiche mit ihrem Preis: der erste Preis, den eine der Kennungen hat; keiner, dann bleibt die Ware ohne Preis (Menge null) */
    static List<Reward> rewards(List<Drop> drops) {
        List<Reward> out = new ArrayList<>();
        for (Drop drop : drops) {
            String foundId = "";
            double unit = 0.0;
            for (String id : idsFor.apply(drop)) {
                if (id == null || id.isBlank()) continue;
                double price = prices.unit(id);
                if (price > 0) {
                    foundId = id;
                    unit = price;
                    break;
                }
            }
            out.add(new Reward(drop.displayName(), foundId, drop.amount(), unit));
        }
        return out;
    }

    /** "LUCKY! Your Resourceful perk saved your key ..." nach der Strichzeile: der Schluessel hat nichts gekostet */
    static void lateSaved(long now) {
        if (last == null || now - lastAt > SAVE_WINDOW_MS || !last.usedKey()) return;
        Corpse fixed = new Corpse(last.type(), last.at(), last.rewards(), last.keyId(), last.keyPrice(), true);
        CorpseLedger.refundKey(cfg(), last);
        speichern.run();
        // Steht die Chatzeile noch aus, nennt sie schon den richtigen Gewinn
        if (pending == last) pending = fixed;
        last = fixed;
        ShokiMod.LOGGER.info("[Corpse] {} key saved by Resourceful after the loot - taken out of the count", fixed.keyId());
    }

    // ------------------------------------------------------------------ Melden

    /** Jeden Tick: ist die vorgemerkte Chatzeile an der Reihe? */
    static void tick(long now) {
        if (pending == null || now < pendingAt) return;
        Corpse corpse = pending;
        pending = null;
        if (cfg().message && FeatureGate.corpseTracker()) zeigen.accept(corpse);
    }

    /** Die Chatzeile nach einer Leiche: Gewinn oder Verlust, der Schluessel schon abgezogen; beim Zeigen die Beute, ein Klick oeffnet die Liste */
    private static void send(Corpse corpse) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        String hover = String.join("\n", CorpseLedger.hover(corpse));
        client.player.sendSystemMessage(LegacyChat.of("§3[ShokiMod] " + CorpseLedger.message(corpse), hover, COMMAND));
    }

    // ------------------------------------------------------------------ Liste und Reset

    /** Die Liste aller Leichen im Chat - /shoki corpsetracker, und der Klick auf die Meldung */
    public static void printList() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        boolean first = true;
        for (String line : CorpseLedger.summary(cfg(), LIST_ITEMS)) {
            client.player.sendSystemMessage(LegacyChat.of((first ? "§3[ShokiMod] " : "") + line));
            first = false;
        }
        if (!cfg().enabled) {
            client.player.sendSystemMessage(LegacyChat.of("§7 The Corpse tracker is off: Mining > Corpse tracker > Enabled."));
        }
    }

    /** Alles auf null - ohne Frage. Die Frage steht in {@link #askReset} */
    static void reset() {
        cfg().clear();
        last = null;
        pending = null;
        reader.reset();
        speichern.run();
        ShokiMod.LOGGER.info("[Corpse] tracker reset");
    }

    /** Der Reset-Knopf und /shoki corpsetracker reset: erst fragen */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Corpse tracker",
                "Sets the count of corpses, keys and loot back to zero.", CorpseTracker::reset);
    }

    /** Nur fuer Tests: die austauschbaren Haken wieder auf die echten Werte setzen */
    static void restoreDefaults() {
        prices = id -> ItemValue.trackedUnitPrice(id, mode());
        idsFor = RareLootHandler::candidatesFor;
        speichern = () -> ModConfig.INSTANCE.saveNow();
        warm = ItemValue::prefetch;
        zeigen = CorpseTracker::send;
    }

    /** Nur fuer Tests: den Zustand vergessen */
    static void forgetForTests() {
        last = null;
        lastAt = 0L;
        pending = null;
        pendingAt = 0L;
        reader.reset();
    }
}
