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
 * Party from Hypixel (Guild / Party > Party): The party box and "Only party members" (Odin and Frozen Blaze) read the party from Hypixel's Mod API ({@link PartyInfoApi}) instead of from the chat - without
 * the mod having to send {@code /party list}.
 *
 * <p>Request from the user (7.12., item 1 of the Mod API list): "party kasten soll ohne /party list funktionieren". The Mod API gives the UUID and role of each member; the names are fetched by {@link PartyNames} (tab list,
 * otherwise the game's profile lookup). Once all names are there, the list replaces {@link PartyRoster} ({@link PartyRoster#applyApi}); until then what the chat knew applies - and if no name comes together
 * (Mojang not reachable), "Read party on join" asks for {@code /party list} once, as before. The chat lines keep updating the list until Hypixel (shortly after every party message)
 * states the new state.
 */
public final class PartyApiRoster {

    /**
     * What becomes of Hypixel's information.
     *
     * @param ready   whether the list can be applied (all names known)
     * @param inParty whether you are in a party
     * @param others  the other members (leader included, if it is someone else), moderators before members, each group by name
     * @param leader  the leader (if it is yourself, your own name) or null
     */
    record Plan(boolean ready, boolean inParty, List<String> others, String leader) {
        static final Plan NOT_READY = new Plan(false, false, List.of(), null);
    }

    private static State lastApplied = null;
    private static boolean pending = false;

    private PartyApiRoster() {
    }

    /**
     * Pure: The party according to Hypixel's information. Without an answer or without your own UUID nothing yet; without a party empty; otherwise the other members - only once {@code nameOf} knows a name for EVERY
     * UUID (it is asked for all of them, even if one is missing, so that the requests run at the same time).
     *
     * @param self     your own UUID
     * @param selfName your own name (it is never in the list, only as leader)
     * @param nameOf   the name for a UUID or null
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

    /** Called by the tick of {@link PartyInfoApi} as long as "Party from Hypixel" is on: applies Hypixel's information to {@link PartyRoster} as soon as it is new and all names are known */
    static void sync(Minecraft client) {
        State state = PartyInfoApi.state();
        if (!state.loaded() || client.player == null || client.getUser() == null) return;
        if (state == lastApplied && !pending) return;
        long now = System.currentTimeMillis();
        Plan plan = plan(state, client.getUser().getProfileId(), client.player.getName().getString(), id -> PartyNames.nameOf(client, id, now));
        if (!plan.ready()) {
            // Names still missing: check again every tick (a request is running) until they are there
            pending = true;
            return;
        }
        pending = false;
        lastApplied = state;
        if (plan.inParty()) PartyRoster.INSTANCE.applyApi(plan.others(), plan.leader());
        else PartyRoster.INSTANCE.applyApiEnd();
    }

    /** Forget everything: connection ended, switch off */
    static void reset() {
        lastApplied = null;
        pending = false;
    }
}
