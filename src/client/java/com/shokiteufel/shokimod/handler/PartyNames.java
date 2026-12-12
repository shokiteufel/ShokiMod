package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.chat.PlayerNames;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.server.Services;
import net.minecraft.server.players.ProfileResolver;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The names for the UUIDs that Hypixel's Mod API gives for the party (Guild / Party > Party > Party from Hypixel). Two ways, in this order:
 * <ol>
 *   <li>the tab list: whoever is in the same lobby is there with their name ({@code ClientPacketListener#getPlayerInfo(UUID)}) - there right away, without a request;</li>
 *   <li>the game's profile lookup ({@code Services#profileResolver()}, the same one the game uses to fetch heads): looks up the UUID at Mojang, on its own thread, so that the tick never
 *       waits. A UUID is asked at most once per minute.</li>
 * </ol>
 * What is once known stays in memory (a member in another lobby is not on the tab list). With Skysoft the mod sends itself {@code /party list} for this; here nothing goes into
 * the chat. Only the UUID of a party member goes to Mojang, as with every player head.
 */
public final class PartyNames {

    /** After a request without success, ask again only after one minute */
    static final long RETRY_MILLIS = 60_000L;

    private static final Map<UUID, String> RESOLVED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "ShokiMod party names");
        thread.setDaemon(true);
        return thread;
    });

    private PartyNames() {
    }

    /** Pure: Should this UUID be asked (again) now? Never yet, or the last request was a minute ago */
    static boolean shouldAsk(Long askedAt, long now) {
        return askedAt == null || now - askedAt >= RETRY_MILLIS;
    }

    /** Remembers a name for the UUID; a name that is none is ignored (an empty or foreign result must not mess anything up) */
    static void remember(UUID id, String name) {
        if (id != null && PlayerNames.isName(name)) RESOLVED.put(id, name);
    }

    /** The remembered name or null */
    static String remembered(UUID id) {
        return id == null ? null : RESOLVED.get(id);
    }

    /** Forget everything (test, connection ended) */
    static void clear() {
        RESOLVED.clear();
        ASKED.clear();
    }

    /**
     * The name for this UUID, or null if it is not known yet - then a request is on its way (at most once per minute). Call on the game thread.
     */
    static String nameOf(Minecraft client, UUID id, long now) {
        if (id == null) return null;
        String tab = tabName(client, id);
        if (tab != null) {
            RESOLVED.put(id, tab);
            return tab;
        }
        String known = RESOLVED.get(id);
        if (known != null) return known;
        if (shouldAsk(ASKED.get(id), now)) {
            ASKED.put(id, now);
            resolveLater(client, id);
        }
        return null;
    }

    private static String tabName(Minecraft client, UUID id) {
        ClientPacketListener connection = client == null ? null : client.getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
        if (info == null) return null;
        String name = info.getProfile().name();
        return PlayerNames.isName(name) ? name : null;
    }

    private static void resolveLater(Minecraft client, UUID id) {
        Services services = client == null ? null : client.services();
        if (services == null) return;
        ProfileResolver resolver = services.profileResolver();
        WORKER.execute(() -> {
            try {
                Optional<GameProfile> profile = resolver.fetchById(id);
                profile.ifPresent(found -> remember(id, found.name()));
            } catch (RuntimeException e) {
                ShokiMod.LOGGER.debug("[PartyNames] could not look up a party member: {}", e.toString());
            }
        });
    }
}
