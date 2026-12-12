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
 * Mining > Corpse tracker: after every opened corpse a chat line with the profit or loss - the key already deducted -, plus the total over all corpses:
 * what you have received, how many corpses and how many keys.
 *
 * Request from the user (28.11.2026): "for Mining Corpse, after opening a corpse there should be a message in chat saying how much you made + or -; the
 * key price should already be deducted from the amount" and "in Skyblocker /skyblocker rewardTrackers corpse list - that as an extra tracker just for corpses, so that you can see
 * exactly what you have received, how many corpses you have opened and how many keys you have used". The idea is Skyblocker's corpse profit tracker (LGPL-3.0);
 * the implementation is our own work.
 *
 * <p>The corpse's chat block is read ({@link CorpseReader}), and valued with the same prices as in the Profit Tracker ({@link ItemValue#trackedUnitPrice}):
 * the items at the time of finding, the key at the price it costs now. Lapis needs no key. If the Resourceful perk saves the key, it costs nothing - the
 * message about it comes before or up to five seconds after the block ({@link CorpseKeyCost} knows both), which is why the chat line only appears {@link #MESSAGE_DELAY_MS} after
 * the line of dashes; if the rescue comes even later, only the state is corrected.
 *
 * <p>The Profit Tracker and the mineshaft balance continue to run independently of this; the corpse tracker only reads along and changes nothing there.
 */
public final class CorpseTracker {

    /** The chat line comes this long after the line of dashes, so that a rescue of the key can still affect it */
    static final long MESSAGE_DELAY_MS = 1_500L;
    /** For this long after the line of dashes a rescue message still removes the key from the state (as in CorpseKeyCost) */
    static final long SAVE_WINDOW_MS = 5_000L;
    /** This many items are listed individually in the list in chat */
    static final int LIST_ITEMS = 14;
    static final String COMMAND = "/shoki corpsetracker";

    /** The price per unit - a hook, so that the calculation can be tested without the game. 0 or less: no price */
    interface Prices {
        double unit(String id);
    }

    static Prices prices = id -> ItemValue.trackedUnitPrice(id, mode());
    /** The IDs under which an item is looked up in the prices - replaceable for the test */
    static Function<Drop, List<String>> idsFor = RareLootHandler::candidatesFor;
    static Runnable speichern = () -> ModConfig.INSTANCE.saveNow();
    /** Keep the price lists warm when a corpse is opened - replaceable for the test (it should not fetch anything from the network) */
    static Runnable warm = ItemValue::prefetch;
    /** How the message reaches the user - replaceable for the test */
    static Consumer<Corpse> zeigen = CorpseTracker::send;

    private static final CorpseReader reader = new CorpseReader();
    /** The last counted corpse: a late rescue message corrects it */
    private static Corpse last = null;
    private static long lastAt = 0L;
    /** The corpse whose chat line is still pending, and when it comes */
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

    // ------------------------------------------------------------------ Reading

    /** A chat line (without colour codes) - from the NetworkHandler, next to {@link CorpseKeyCost} */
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
        if (!wasOpen && reader.active()) warm.run();   // a corpse is being opened: keep the price lists warm
        if (loot != null) {
            finish(loot, now);
        } else if (!wasOpen && CorpseReader.isSaved(plain)) {
            lateSaved(now);
        }
    }

    /** Turn the loot into a corpse, count it and schedule the chat line */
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

    /** The items of a corpse with their price: the first price one of the IDs has; if none, the item stays without a price (amount zero) */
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

    /** "LUCKY! Your Resourceful perk saved your key ..." after the line of dashes: the key cost nothing */
    static void lateSaved(long now) {
        if (last == null || now - lastAt > SAVE_WINDOW_MS || !last.usedKey()) return;
        Corpse fixed = new Corpse(last.type(), last.at(), last.rewards(), last.keyId(), last.keyPrice(), true);
        CorpseLedger.refundKey(cfg(), last);
        speichern.run();
        // If the chat line is still pending, it already states the correct profit
        if (pending == last) pending = fixed;
        last = fixed;
        ShokiMod.LOGGER.info("[Corpse] {} key saved by Resourceful after the loot - taken out of the count", fixed.keyId());
    }

    // ------------------------------------------------------------------ Reporting

    /** Every tick: is the scheduled chat line due? */
    static void tick(long now) {
        if (pending == null || now < pendingAt) return;
        Corpse corpse = pending;
        pending = null;
        if (cfg().message && FeatureGate.corpseTracker()) zeigen.accept(corpse);
    }

    /** The chat line after a corpse: profit or loss, the key already deducted; on hover the loot, a click opens the list */
    private static void send(Corpse corpse) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        String hover = String.join("\n", CorpseLedger.hover(corpse));
        client.player.sendSystemMessage(LegacyChat.of("§3[ShokiMod] " + CorpseLedger.message(corpse), hover, COMMAND));
    }

    // ------------------------------------------------------------------ List and reset

    /** The list of all corpses in chat - /shoki corpsetracker, and the click on the message */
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

    /** Everything to zero - without asking. The question is in {@link #askReset} */
    static void reset() {
        cfg().clear();
        last = null;
        pending = null;
        reader.reset();
        speichern.run();
        ShokiMod.LOGGER.info("[Corpse] tracker reset");
    }

    /** The reset button and /shoki corpsetracker reset: ask first */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Corpse tracker",
                "Sets the count of corpses, keys and loot back to zero.", CorpseTracker::reset);
    }

    /** Only for tests: set the replaceable hooks back to the real values */
    static void restoreDefaults() {
        prices = id -> ItemValue.trackedUnitPrice(id, mode());
        idsFor = RareLootHandler::candidatesFor;
        speichern = () -> ModConfig.INSTANCE.saveNow();
        warm = ItemValue::prefetch;
        zeigen = CorpseTracker::send;
    }

    /** Only for tests: forget the state */
    static void forgetForTests() {
        last = null;
        lastAt = 0L;
        pending = null;
        pendingAt = 0L;
        reader.reset();
    }
}
