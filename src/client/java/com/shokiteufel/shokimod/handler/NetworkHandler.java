package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.render.ShinyAlert;
import com.shokiteufel.shokimod.scanner.EssenceState;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.scanner.MiningState;
import com.shokiteufel.shokimod.scanner.NestTracker;
import com.shokiteufel.shokimod.session.SessionManager;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.chat.Component;

/** Serverwechsel und eingehende Chatnachrichten. */
public class NetworkHandler {

    /**
     * "[Sacks] +269 items. (Last 5s.)" - die Sammelzeile, die Hypixel alle paar
     * Sekunden schickt.
     *
     * Menge und Zeitraum stehen nie fest, und manchmal sind es zwei Hälften:
     * "+10,144 items, -812,640 items. (Last 10s.)". Das Muster lässt beides zu, bleibt
     * aber streng genug, dass andere Zeilen mit demselben Kopf stehen bleiben - "Moved
     * 9 Enchanted Bone from your Sacks to your inventory." etwa soll man weiter sehen.
     */
    private static final java.util.regex.Pattern SACK_SUMMARY = java.util.regex.Pattern.compile(
            "^\\[Sacks\\]\\s*[+-][\\d,.]+ items?(?:,\\s*[+-][\\d,.]+ items?)*\\.?(?:\\s*\\(Last [^)]*\\))?\\.?$");

    /** Farbcodes einer Chatzeile. Vorbereitet, weil jede Nachricht hier durchläuft */
    private static final java.util.regex.Pattern COLOUR_CODE = java.util.regex.Pattern.compile("§[0-9a-fk-or]");

    public static void init() {
        // Chat (Teil 1): der Blick auf die Spieler in der Nähe (Hide Far Deaths)
        com.shokiteufel.shokimod.chat.ChatFilters.register();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            GameState.resetAll();
            // Gemeldete Funde gelten nur für die Welt, in der sie gesehen wurden
            ShinyAlert.reset();
            FloorDropHandler.reset();
            NestTracker.reset();
            SessionManager.onWorldChange();
            RareLootHandler.reset();
            com.shokiteufel.shokimod.scanner.ItemChanges.reset();
            // Der erste Essence-Stand im neuen Profil ist der Anfang, kein Fund
            com.shokiteufel.shokimod.scanner.EssenceState.reset();
            PestReminder.reset();
            VisitorReminder.reset();
            HotspotTracker.reset();
            // Das Pet bleibt über den Weltwechsel (im Dungeon steht in der Tab-Liste keins); ein anderes Profil meldet sich per "Profile ID"
            com.shokiteufel.shokimod.scanner.PetState.worldJoined();
            com.shokiteufel.shokimod.scanner.PerformanceState.reset();
            // Beim Betreten eines Mineshafts setzt Hypixel die Abklingzeit der Fähigkeit zurück: das ist keine Bereitschaft
            com.shokiteufel.shokimod.scanner.MiningState.worldJoined();
            // Jeder Mineshaft ist eine eigene Welt: Die Meldung, in welchem man steht, kommt in jedem neuen einmal
            com.shokiteufel.shokimod.scanner.MineshaftState.worldJoined();
            // Chat (Teil 1): was ein Chat-Filter über mehrere Zeilen hinweg merkt (offene Blöcke, Stash-Stand), gilt nur für diese Welt
            com.shokiteufel.shokimod.chat.ChatFilters.worldChanged();
            // Dojo: die Arena und der Test gelten nur für diese Welt
            DojoState.reset();
        });

        // Die Action Bar: alle Leser UND die Änderung (Skill progress > Hide in action bar) stehen in MODIFY_GAME. Dort wird das ORIGINAL gelesen, danach erst
        // geändert; ALLOW_GAME lässt sie nur durch. Wer zuerst läuft, ALLOW_GAME oder MODIFY_GAME, ist damit gleich: Jeder Leser sieht die Leiste genau einmal,
        // und zwar so, wie Hypixel sie schickte (ein Leser in ALLOW_GAME sähe sie, je nach Reihenfolge, schon ohne den Zugewinn)
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? onActionBar(message) : message);

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            // Die Action Bar ist keine Chatzeile, dort greifen keine Regeln: Ihre Leser stehen in onActionBar (MODIFY_GAME)
            if (overlay) return true;

            String msg = message.getString();

            String unformattedMsg = COLOUR_CODE.matcher(msg).replaceAll("");

            // Dojo: Master Taos Zeilen sagen, ob man in der Arena steht und welcher Test läuft - nur mit einem Helfer an; sonst bleibt der Stand leer
            if (com.shokiteufel.shokimod.data.FeatureGate.dojo()) DojoState.onChatMessage(unformattedMsg);
            else DojoState.reset();
            // Die Lauf-Mitschrift liest nur mit und ändert an der Zeile nichts
            SessionManager.onChatMessage(msg);
            // Das Dungeon log merkt sich, was für den Lauf wichtig ist (Türen, Boss, Tode, Wertung) - nur während eines Laufs
            com.shokiteufel.shokimod.util.DungeonLog.chat(unformattedMsg);
            // Das Leap Menu: die Meldung nach einem Sprung (Partychat, Spieler ausblenden) und der Stand von Tür, Blutraum und Kern
            com.shokiteufel.shokimod.sprung.SprungMenue.chat(unformattedMsg);
            // Seltene Funde ebenso: bewerten und melden, die Zeile bleibt
            // Ein Pet nennt seine Seltenheit nur als Farbe, deshalb bekommt der Alarm sie als Wort. Die von "Pet Drop Rarity" neu geschriebene Zeile ist
            // derselbe Fund und wird nicht noch einmal gewertet
            if (!(com.shokiteufel.shokimod.chat.ChatFilters.isSending() && unformattedMsg.contains("PET DROP!"))) {
                RareLootHandler.onChatMessage(com.shokiteufel.shokimod.chat.ChatFilters.plainWithPetRarity(message, unformattedMsg));
            }
            // Die Crystal Hollows: eine Zeile, die einen Ort belegt (ein NPC spricht, ein Kristall wird gemeldet), setzt ihn auf die eigene Stelle
            com.shokiteufel.shokimod.handler.CrystalMap.onChatMessage(unformattedMsg);
            // Ein Pet auf Höchststufe gehört in den Kasten - es fällt nie ins Inventar
            com.shokiteufel.shokimod.handler.ProfitTracker.onChatMessage(msg, unformattedMsg);
            // Der Shiny-Ruf eines anderen: nur hören, nichts ändern
            ShinyAlert.onChatMessage(unformattedMsg);
            // Der Kuchen-Alarm merkt sich, wann welcher Kuchen gegessen wurde
            CakeReminder.onChatMessage(unformattedMsg);
            // Ubik's Cube: die Zeile mit der Restzeit, wenn man zu früh wiederkommt
            UbikReminder.onChatMessage(unformattedMsg);
            RareCatchAlert.onChatMessage(unformattedMsg);
            // Ein eigenes Cocoon: Titel und Gruppenchat, wie eingestellt
            com.shokiteufel.shokimod.handler.SeaCreatureCocoon.onChatMessage(unformattedMsg);
            // Inventory > Bazaar: Kauf und Verkauf merken; die Abbruchzeile eines Kaufauftrags ersetzt die Mod durch ihre eigene
            boolean bazaarCancelled = com.shokiteufel.shokimod.handler.BazaarHelpers.onChatMessage(unformattedMsg);
            // Misc: ein Verkauf an einen NPC geht in die Summe des Tages
            com.shokiteufel.shokimod.handler.NpcDayLimit.onChatMessage(unformattedMsg);
            // Der eigene Slayer-Boss wurde eingesponnen: Titel und Ton
            com.shokiteufel.shokimod.handler.SlayerCocoon.onChatMessage(unformattedMsg);
            // Der Zähler für Fänge, Double Hooks und Cocoons liest dieselbe Zeile
            com.shokiteufel.shokimod.handler.SeaCreatureTracker.onChatMessage(unformattedMsg);
            com.shokiteufel.shokimod.handler.MineshaftProfit.onChatMessage(unformattedMsg);
            com.shokiteufel.shokimod.handler.EffectsTracker.onChatMessage(unformattedMsg);
            // "Your Plasmaflux Power Orb despawned." - die Meldung, wenn ein Deployable abläuft
            com.shokiteufel.shokimod.handler.DeployableReminder.onChatMessage(unformattedMsg);
            // Der Wechsel per Autopet ist die einzige Meldung über das aktive Pet,
            // die ohne offenes Menü kommt
            // (mit der Komponente: der Mauszeiger-Text der Zeile nennt das Pet-Item)
            com.shokiteufel.shokimod.scanner.PetState.onChatMessage(message, unformattedMsg);

            // Der Sky-Mall-Buff wird nur einmal am Tag angekündigt - diese Zeile ist
            // die einzige Gelegenheit, ihn mitzubekommen
            MiningState.onChatMessage(unformattedMsg);
            // Eine Leichen-Stelle aus der Party ist ein Marker wert - sie kommt von
            // jemandem, der davorsteht
            com.shokiteufel.shokimod.scanner.CorpseFinder.onChatMessage(unformattedMsg);
            // Ein Plus im Gildenchat nach dem Vanguard-Ruf bekommt einen Einladen-Knopf
            com.shokiteufel.shokimod.handler.VanguardGuildCall.onChatMessage(unformattedMsg);
            // Party-Einladungen: die wartende merken (Annehmen-Taste) und ein Wort im Gildenchat zum Einladen anbieten
            PartyInvites.onChatMessage(message, unformattedMsg);
            // Was ein Slayer-Boss zu starten kostet, geht in die Bilanz
            com.shokiteufel.shokimod.handler.SlayerSpawnCost.onChatMessage(unformattedMsg);
            // Wie lange der Boss gedauert hat: Beginn der Quest, Erscheinen und Tod des Bosses
            com.shokiteufel.shokimod.handler.SlayerKillTime.onChatMessage(unformattedMsg);
            // Ein Schlüssel kostet, wenn die Leiche ihre Beute ausschüttet
            com.shokiteufel.shokimod.handler.CorpseKeyCost.onChatMessage(unformattedMsg);
            // Mining > Corpse tracker: der Block einer geöffneten Leiche (Beute minus Schlüssel) - nur mit Schalter, liest nur mit
            com.shokiteufel.shokimod.handler.CorpseTracker.onChatMessage(unformattedMsg);
            // "Your Divan's Drill has 50% fuel remaining!" bekommt eine Zeile zum Auftanken
            com.shokiteufel.shokimod.handler.DrillRefuel.onChatMessage(unformattedMsg);
            // Garden > Pest Timer: "GROSS! A Pest has appeared in Plot - 4!" beginnt den Cooldown - nur mit Schalter, liest nur mit
            com.shokiteufel.shokimod.handler.PestTimer.onChatMessage(unformattedMsg);
            // Chat (Teil 3): Sound Responses, Current Chat Display und die Listen für Tab Complete lesen die Zeile - jeder mit seinem Schalter, vor dem Ausblenden
            com.shokiteufel.shokimod.chat.ChatLineReaders.onChatMessage(message, unformattedMsg);
            // Der Profit-Tracker liest seine Chat-Quellen (Säcke, Leichen, Shards) aus dem Paketstrom (KernAnschluss), nicht hier

            // Ein "false" blendet die Originalzeile aus
            boolean zeigen = ChatRuleHandler.handleMessage(message, msg, unformattedMsg);
            // Hypixels Zeilen zu den Deployables lassen sich ausblenden - die Meldung hat sie schon gesehen
            if (zeigen && com.shokiteufel.shokimod.handler.DeployableReminder.hides(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: Im ganzen Set kommt mit jedem Kill der Party eine Lootshare-Zeile - sie ist gelesen (Jagd-Zähler, Rare Loot), jetzt darf sie weg
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesLootshare(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: Die Zeilen des NPC "Tribe Member" auf Wunsch auch
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesTribeMember(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: Handelsanfragen und ihr "expired" auf Wunsch auch
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesTradeRequests(unformattedMsg)) zeigen = false;
            // Party: die Antwort auf den eigenen, stillen /party list ist gelesen (ChatLineReaders oben) und darf weg
            if (zeigen && PartySync.hides(unformattedMsg)) zeigen = false;
            // Misc > Prevent early commands: Hypixels "You may only use this command after Ns on the server!" ist gelesen (der Befehl wartet und geht nochmal hinaus) und darf weg
            if (zeigen && com.shokiteufel.shokimod.handler.EarlyCommands.hides(unformattedMsg)) zeigen = false;
            // Garden > Visitor chat: die Sprechzeilen der Besucher weg, der Block nach "OFFER ACCEPTED" als eine kurze Zeile - nach allen Lesern
            if (zeigen && com.shokiteufel.shokimod.handler.VisitorChat.onChatMessage(message, unformattedMsg)) zeigen = false;
            // Inventory > Bazaar: Hypixels Abbruchzeile weicht der Zeile mit dem Klick
            if (zeigen && bazaarCancelled) zeigen = false;
            // Chat (Teil 1): ausblenden oder durch eine kompakte Zeile ersetzen - zuletzt, damit jeder Handler oben die Zeile schon gesehen hat
            // Chat (Teil 2): dazu die Komponente der Zeile - wer sie umschreibt (Münzen kürzen, Pet-Seltenheit ...), baut die neue aus ihren Teilen
            if (zeigen && com.shokiteufel.shokimod.chat.ChatFilters.hides(unformattedMsg, message)) zeigen = false;

            // Die Sammelzeile der Säcke zuletzt - erst muss jeder sie gelesen haben.
            //
            // Sie steht hier ganz unten und nicht oben: Was in einen Sack fällt, sieht
            // das Inventar nie, und diese Zeile ist die einzige Meldung darüber. Wer
            // sie früher abfangen würde, hätte einen Kasten, der nichts mehr zählt
            if (zeigen && com.shokiteufel.shokimod.data.ModConfig.INSTANCE.profit.hideSackLine
                    && SACK_SUMMARY.matcher(unformattedMsg.trim()).matches()) {
                return false;
            }
            return zeigen;
        });
    }

    /**
     * Die Aktionsleiste: erst lesen alle Leser das ORIGINAL (jeder einmal), dann schneidet "Hide in action bar" auf Wunsch den Zugewinn der Fähigkeit heraus.
     * Gibt die Zeile zurück, die angezeigt wird: bei ausgeschaltetem Schalter (oder wenn nichts zu entfernen ist) dieselbe Komponente, sonst eine neue.
     *
     * Beim Abbauen steht der Essence-Zugang dort ("+3 Fossil Essence") und sonst nirgends. Wer das Widget der Tab-Liste nicht anhat, wird nur hier gezählt.
     * Die Zeile kommt in jedem Tick, deshalb erst der billige Blick auf das Wort und nur dann die Arbeit.
     */
    static Component onActionBar(Component message) {
        String msg = message.getString();

        // Der Skill-XP-Zähler liest den Zugewinn "+3,909.8 Fishing (...)": nur bei einem Plus, und nur wenn er an ist
        if (FeatureGate.skillXp() && msg.indexOf('+') >= 0 && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.handler.SkillXpTracker.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Skill progress: Stufe und Fortschritt aus derselben Zeile; nur bei einem Plus, und nur wenn es an ist.
        // skillShown: Der Zugewinn ist in den Kasten gegangen - nur dann darf er unten aus der Leiste
        boolean skillShown = false;
        if (FeatureGate.skillProgress() && msg.indexOf('+') >= 0 && GameState.Server.isSkyblock()) {
            skillShown = com.shokiteufel.shokimod.handler.SkillProgress.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Chat (Teil 2): SkyBlock XP in Chat - erst der Schalter, dann ein Blick auf das Wort, dann erst wird die Leiste gelesen
        if (FeatureGate.skyblockXpInChat() && msg.indexOf("SkyBlock XP") >= 0 && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.chat.SkyblockXpInChat.onActionBar(message);
        }
        // Im Dungeon steht dort "0/6 Secrets": wie viele des Raums schon gefunden sind (Funny Map: "3/9" statt nur "9")
        if (msg.indexOf("Secrets") >= 0 && FeatureGate.funnyMap() && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Misc > Hotbar cooldowns: der Name der Fähigkeit aus "-24 Mana (Name)". Auch die Leiste ohne ihn wird gemeldet (leer): An ihr merkt der Leser,
        // dass dieselbe Zeile nicht mehr steht
        if (FeatureGate.hotbarCooldown()) {
            HotbarCooldown.onActionBar(msg.indexOf("Mana (") >= 0 ? COLOUR_CODE.matcher(msg).replaceAll("") : "");
        }
        if (FeatureGate.itemChanges() && GameState.Server.isSkyblock()) {
            // Auch die Zeile ohne Essence wird gemeldet: An ihr merkt der
            // Zähler, dass das Segment weg ist, und lässt denselben Betrag
            // später wieder zählen
            ItemChanges.report(EssenceState.processActionBar(msg.contains("Essence")
                    ? COLOUR_CODE.matcher(msg).replaceAll("")
                    : ""), "essence bar");
        }

        // Zuletzt, nach allen Lesern: Skill progress > Hide in action bar
        if (!skillShown || !FeatureGate.hideSkillGain()) return message;
        String legacy = ScoreboardUtils.toLegacyString(message);
        String stripped = SkillProgress.stripSkillGain(legacy);
        // Nichts zu entfernen: dieselbe Komponente, nichts neu gebaut
        return stripped.equals(legacy) ? message : Component.literal(stripped);
    }
}
