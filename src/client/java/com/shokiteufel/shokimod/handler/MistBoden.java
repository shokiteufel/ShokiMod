package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.MistFloor;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.List;
import java.util.Locale;

/**
 * The floor of the Mist (Dwarven Mines): Hypixel places white glass there ("white_stained_glass" blocks in two layers, with barriers in between;
 * recording Schiggy 09.11.). If desired, the client shows it gray or black - the white Ghosts are otherwise hard to see.
 *
 * This is done in the client: in the loaded chunks around the player the white glass is replaced by gray or black; the server
 * learns nothing of it, and the collision is the same (glass stays glass). If the server sends the block anew, the next pass replaces
 * it again. It only counts in the Mist (sidebar "The Mist"); every replaced spot is remembered, so that "White" gives everything back.
 */
public final class MistBoden {

    /** One pass per second: the glass is fixed, and a newly sent block may well stay white for a second */
    private static final int TAKT = 20;
    /** How far around the player the search goes, in chunks - the server's view distance, no more is sent */
    private static final int RADIUS = 8;

    /** Chunk (ChunkPos.asLong) -> spots (BlockPos.asLong) where white glass was replaced */
    private static final Long2ObjectOpenHashMap<LongOpenHashSet> ersetzt = new Long2ObjectOpenHashMap<>();
    private static Object letzteWelt;
    private static int ticks;
    private static int geloggt = -1;

    private MistBoden() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MistBoden::tick);
    }

    private static void tick(Minecraft client) {
        if (++ticks % TAKT != 0) return;
        ClientLevel welt = client.level;
        if (welt == null || client.player == null) {
            ersetzt.clear();
            letzteWelt = null;
            return;
        }
        // A new world has new chunks: what was remembered no longer applies
        if (welt != letzteWelt) {
            letzteWelt = welt;
            ersetzt.clear();
            geloggt = -1;
        }
        MistFloor soll = ModConfig.INSTANCE.ikohS.mist.floor;
        if (soll == null) soll = MistFloor.WHITE;

        if (soll == MistFloor.WHITE) {
            // Off: give back everything that was replaced - also outside the Mist, because the chunks stay loaded
            if (!ersetzt.isEmpty()) zurueck(client, welt);
            return;
        }
        if (!GameState.Server.isSkyblock() || !inMist(client)) return;
        durchgang(client, welt, glas(soll == MistFloor.GRAY ? "gray" : "black").defaultBlockState());
    }

    /**
     * A stained glass by its name. 26.1 has a field per color in {@code Blocks}, 26.2 a color collection: only the registry knows
     * the same way in both versions.
     */
    private static Block glas(String farbe) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:" + farbe + "_stained_glass"));
    }

    private static Block weiss;
    private static Block grau;
    private static Block schwarz;

    private static void bloeckeHolen() {
        if (weiss != null) return;
        weiss = glas("white");
        grau = glas("gray");
        schwarz = glas("black");
    }

    /** Does the sidebar say "The Mist"? */
    static boolean inMist(Minecraft client) {
        List<String> seite = ScoreboardUtils.getSidebarLines(client);
        for (String zeile : seite) {
            if (ScoreboardUtils.stripColor(zeile).toLowerCase(Locale.ROOT).contains("the mist")) return true;
        }
        return false;
    }

    private static boolean istWeiss(BlockState s) {
        bloeckeHolen();
        return s.is(weiss);
    }

    private static boolean istUnsers(BlockState s) {
        bloeckeHolen();
        return s.is(grau) || s.is(schwarz);
    }

    /** Replace white glass in the chunks around the player with {@code ziel}; set already replaced glass to a different color if that was chosen */
    private static void durchgang(Minecraft client, ClientLevel welt, BlockState ziel) {
        int pcx = client.player.getBlockX() >> 4;
        int pcz = client.player.getBlockZ() >> 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int neu = 0;
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int cx = pcx + dx;
                int cz = pcz + dz;
                LevelChunk chunk = welt.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                long schluessel = ChunkPos.pack(cx, cz);
                LongOpenHashSet gemerkt = ersetzt.get(schluessel);
                boolean[] schmutzig = new boolean[chunk.getSections().length];

                // Already replaced spots: bring them to the now chosen color (or, if sent anew by the server, replace them again)
                if (gemerkt != null) {
                    for (long p : gemerkt) {
                        pos.set(p);
                        BlockState s = chunk.getBlockState(pos);
                        if (s == ziel || !(istWeiss(s) || istUnsers(s))) continue;
                        if (setzen(chunk, pos, ziel)) schmutzig[chunk.getSectionIndex(pos.getY())] = true;
                    }
                }

                // Look for new white glass: only sections whose palette knows it at all
                LevelChunkSection[] abschnitte = chunk.getSections();
                for (int i = 0; i < abschnitte.length; i++) {
                    LevelChunkSection a = abschnitte[i];
                    if (a == null || a.hasOnlyAir() || !a.maybeHas(MistBoden::istWeiss)) continue;
                    int untenY = welt.getSectionYFromSectionIndex(i) << 4;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (!istWeiss(a.getBlockState(x, y, z))) continue;
                                a.setBlockState(x, y, z, ziel, false);
                                if (gemerkt == null) {
                                    gemerkt = new LongOpenHashSet();
                                    ersetzt.put(schluessel, gemerkt);
                                }
                                gemerkt.add(BlockPos.asLong((cx << 4) + x, untenY + y, (cz << 4) + z));
                                schmutzig[i] = true;
                                neu++;
                            }
                        }
                    }
                }
                neuZeichnen(client, welt, cx, cz, schmutzig);
            }
        }
        if (neu > 0) {
            int summe = 0;
            for (LongOpenHashSet s : ersetzt.values()) summe += s.size();
            if (summe != geloggt) {
                geloggt = summe;
                ShokiMod.LOGGER.info("[Mist] floor: {} glass blocks shown as {} now ({} in all)", neu,
                        ziel.is(grau) ? "gray" : "black", summe);
            }
        }
    }

    /** Make everything replaced white again */
    private static void zurueck(Minecraft client, ClientLevel welt) {
        bloeckeHolen();
        BlockState weiss = MistBoden.weiss.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int zurueck = 0;
        for (Long2ObjectOpenHashMap.Entry<LongOpenHashSet> e : ersetzt.long2ObjectEntrySet()) {
            int cx = ChunkPos.getX(e.getLongKey());
            int cz = ChunkPos.getZ(e.getLongKey());
            LevelChunk chunk = welt.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            boolean[] schmutzig = new boolean[chunk.getSections().length];
            for (long p : e.getValue()) {
                pos.set(p);
                if (!istUnsers(chunk.getBlockState(pos))) continue;
                if (setzen(chunk, pos, weiss)) {
                    schmutzig[chunk.getSectionIndex(pos.getY())] = true;
                    zurueck++;
                }
            }
            neuZeichnen(client, welt, cx, cz, schmutzig);
        }
        ersetzt.clear();
        geloggt = -1;
        if (zurueck > 0) ShokiMod.LOGGER.info("[Mist] floor: {} glass blocks white again", zurueck);
    }

    private static boolean setzen(LevelChunk chunk, BlockPos pos, BlockState zustand) {
        int index = chunk.getSectionIndex(pos.getY());
        if (index < 0 || index >= chunk.getSections().length) return false;
        LevelChunkSection a = chunk.getSections()[index];
        if (a == null) return false;
        a.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, zustand, false);
        return true;
    }

    /** Have the renderer rebuild the sections in which something changed */
    private static void neuZeichnen(Minecraft client, ClientLevel welt, int cx, int cz, boolean[] schmutzig) {
        for (int i = 0; i < schmutzig.length; i++) {
            if (schmutzig[i]) welt.setSectionDirtyWithNeighbors(cx, welt.getSectionYFromSectionIndex(i), cz);
        }
    }
}
