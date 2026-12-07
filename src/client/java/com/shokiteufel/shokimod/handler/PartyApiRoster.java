package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.handler.PartyInfoApi.Role;
import com.shokiteufel.shokimod.handler.PartyInfoApi.State;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Party from Hypixel (Guild / Party > Party): Der Party-Kasten und "Only party members" (Odin und Frozen Blaze) lesen die Party aus Hypixels Mod API ({@link PartyInfoApi}) statt aus dem Chat - ohne
 * dass die Mod {@code /party list} schicken muss.
 *
 * <p>Wunsch des Users (7.12., Punkt 1 der Mod-API-Liste): "party kasten soll ohne /party list funktionieren". Die Mod API nennt UUID und Rolle jedes Mitglieds; die Namen holt {@link PartyNames} (Tab-Liste,
 * sonst die Profilsuche des Spiels). Sind alle Namen da, ersetzt die Liste {@link PartyRoster} ({@link PartyRoster#applyApi}); davor gilt, was der Chat wusste - und kommt kein Name zusammen
 * (Mojang nicht erreichbar), fragt "Read party on join" wie bisher einmal {@code /party list}. Die Chatzeilen halten die Liste weiter auf dem Laufenden, bis Hypixel (kurz nach jeder Party-Meldung)
 * den neuen Stand nennt.
 */
public final class PartyApiRoster {

    /**
     * Was aus Hypixels Auskunft wird.
     *
     * @param ready   ob die Liste uebernommen werden kann (alle Namen bekannt)
     * @param inParty ob man in einer Party ist
     * @param others  die anderen Mitglieder (Leiter eingeschlossen, wenn er ein anderer ist), Moderatoren vor Mitgliedern, je Gruppe nach dem Namen
     * @param leader  der Leiter (bei einem selbst der eigene Name) oder null
     */
    record Plan(boolean ready, boolean inParty, List<String> others, String leader) {
        static final Plan NOT_READY = new Plan(false, false, List.of(), null);
    }

    private static State lastApplied = null;
    private static boolean pending = false;

    private PartyApiRoster() {
    }

    /**
     * Rein: Die Party nach Hypixels Auskunft. Ohne Antwort oder ohne die eigene UUID noch nichts; ohne Party leer; sonst die anderen Mitglieder - erst wenn {@code nameOf} zu JEDER UUID einen Namen
     * kennt (es wird fuer alle gefragt, auch wenn eine fehlt, damit die Anfragen zugleich laufen).
     *
     * @param self     die eigene UUID
     * @param selfName der eigene Name (er steht nie in der Liste, nur als Leiter)
     * @param nameOf   der Name zu einer UUID oder null
     */
    static Plan plan(State state, UUID self, String selfName, Function<UUID, String> nameOf) {
        if (state == null || !state.loaded() || self == null) return Plan.NOT_READY;
        if (!state.inParty()) return new Plan(true, false, List.of(), null);
        record Named(String name, Role role) {
        }
        List<Named> others = new ArrayList<>();
        String leader = null;
        boolean missing = false;
        for (Map.Entry<UUID, Role> member : state.members().entrySet()) {
            if (self.equals(member.getKey())) {
                if (member.getValue() == Role.LEADER) leader = selfName;
                continue;
            }
            String name = nameOf.apply(member.getKey());
            if (name == null) {
                missing = true;
                continue;
            }
            others.add(new Named(name, member.getValue()));
            if (member.getValue() == Role.LEADER) leader = name;
        }
        if (missing) return Plan.NOT_READY;
        others.sort(Comparator.comparingInt((Named n) -> n.role().ordinal()).thenComparing(n -> n.name().toLowerCase(Locale.ROOT)));
        List<String> names = new ArrayList<>(others.size());
        for (Named n : others) names.add(n.name());
        return new Plan(true, true, List.copyOf(names), leader);
    }

    /** Vom Tick von {@link PartyInfoApi} gerufen, solange "Party from Hypixel" an ist: uebernimmt Hypixels Auskunft in {@link PartyRoster}, sobald sie neu ist und alle Namen bekannt sind */
    static void sync(Minecraft client) {
        State state = PartyInfoApi.state();
        if (!state.loaded() || client.player == null || client.getUser() == null) return;
        if (state == lastApplied && !pending) return;
        long now = System.currentTimeMillis();
        Plan plan = plan(state, client.getUser().getProfileId(), client.player.getName().getString(), id -> PartyNames.nameOf(client, id, now));
        if (!plan.ready()) {
            // Namen fehlen noch: jeden Tick wieder nachsehen (eine Anfrage laeuft), bis sie da sind
            pending = true;
            return;
        }
        pending = false;
        lastApplied = state;
        if (plan.inParty()) PartyRoster.INSTANCE.applyApi(plan.others(), plan.leader());
        else PartyRoster.INSTANCE.applyApiEnd();
    }

    /** Alles vergessen: Verbindung zu Ende, Schalter aus */
    static void reset() {
        lastApplied = null;
        pending = false;
    }
}
