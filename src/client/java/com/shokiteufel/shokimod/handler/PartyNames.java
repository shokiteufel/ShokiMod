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
 * Die Namen zu den UUIDs, die Hypixels Mod API fuer die Party nennt (Guild / Party > Party > Party from Hypixel). Zwei Wege, in dieser Reihenfolge:
 * <ol>
 *   <li>die Tab-Liste: wer in derselben Lobby ist, steht dort mit seinem Namen ({@code ClientPacketListener#getPlayerInfo(UUID)}) - gleich da, ohne Anfrage;</li>
 *   <li>die Profilsuche des Spiels ({@code Services#profileResolver()}, dieselbe, mit der das Spiel Koepfe holt): schlaegt die UUID bei Mojang nach, auf einem eigenen Faden, damit der Tick nie
 *       wartet. Eine UUID wird hoechstens einmal je Minute gefragt.</li>
 * </ol>
 * Was einmal bekannt ist, bleibt im Speicher (ein Mitglied in einer anderen Lobby steht nicht auf der Tab-Liste). Bei Skysoft schickt sich die Mod dafuer {@code /party list}; hier geht nichts in
 * den Chat. Nur die UUID eines Party-Mitglieds geht an Mojang, wie bei jedem Spielerkopf.
 */
public final class PartyNames {

    /** Nach einer Anfrage ohne Erfolg erst nach einer Minute wieder fragen */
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

    /** Rein: Soll diese UUID jetzt (wieder) gefragt werden? Noch nie, oder die letzte Anfrage ist eine Minute her */
    static boolean shouldAsk(Long askedAt, long now) {
        return askedAt == null || now - askedAt >= RETRY_MILLIS;
    }

    /** Merkt einen Namen zur UUID; ein Name, der keiner ist, wird uebergangen (ein leeres oder fremdes Ergebnis darf nichts verstellen) */
    static void remember(UUID id, String name) {
        if (id != null && PlayerNames.isName(name)) RESOLVED.put(id, name);
    }

    /** Der gemerkte Name oder null */
    static String remembered(UUID id) {
        return id == null ? null : RESOLVED.get(id);
    }

    /** Alles vergessen (Test, Verbindung zu Ende) */
    static void clear() {
        RESOLVED.clear();
        ASKED.clear();
    }

    /**
     * Der Name zu dieser UUID, oder null, wenn er noch nicht bekannt ist - dann ist eine Anfrage unterwegs (hoechstens einmal je Minute). Auf dem Spielfaden rufen.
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
