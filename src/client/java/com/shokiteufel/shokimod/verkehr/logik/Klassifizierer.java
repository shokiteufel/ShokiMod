package com.shokiteufel.shokimod.verkehr.logik;

import com.shokiteufel.shokimod.verkehr.Basis;
import com.shokiteufel.shokimod.verkehr.Beziehung;
import com.shokiteufel.shokimod.verkehr.Einordnung;
import com.shokiteufel.shokimod.verkehr.Kontext;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAddTransientBlockPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundAwardStatsPacket;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.network.protocol.game.ClientboundBundleDelimiterPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.network.protocol.game.ClientboundCustomChatCompletionsPacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundDebugBlockValuePacket;
import net.minecraft.network.protocol.game.ClientboundDebugChunkValuePacket;
import net.minecraft.network.protocol.game.ClientboundDebugEntityValuePacket;
import net.minecraft.network.protocol.game.ClientboundDebugEventPacket;
import net.minecraft.network.protocol.game.ClientboundDebugSamplePacket;
import net.minecraft.network.protocol.game.ClientboundDeleteChatPacket;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundGameRuleValuesPacket;
import net.minecraft.network.protocol.game.ClientboundGameTestHighlightPosPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundLowDiskSpaceWarningPacket;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundMountScreenOpenPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundMoveMinecartPacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ClientboundPlaceGhostRecipePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatEndPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatEnterPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundProjectilePowerPacket;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.network.protocol.game.ClientboundRecipeBookRemovePacket;
import net.minecraft.network.protocol.game.ClientboundRecipeBookSettingsPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSelectAdvancementsTabPacket;
import net.minecraft.network.protocol.game.ClientboundServerDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderLerpSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDelayPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.network.protocol.game.ClientboundTagQueryPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundTickingStatePacket;
import net.minecraft.network.protocol.game.ClientboundTickingStepPacket;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;

/**
 * Classifies a received packet as own, other, mixed or world.
 *
 * The basis is a table that was filled with verification: for each of the 124 play packet classes of Minecraft 26.2
 * it is established which field is an entity ID or UUID, whether by its nature the packet concerns the own player
 * (health, inventory, position ...) or has no subject at all. Names are not guessed:
 * many {@code id} fields are not entity IDs (for example the confirmation number in
 * ClientboundPlayerPositionPacket or containerId), and the naming is inconsistent.
 * Source of the table: minecraft-patched-26.2.0.72-sources.jar, read 2026-11-07.
 *
 * New packets of a later version are not in the table and appear as UNBEKANNT; the
 * completeness test (AbdeckungTest) makes the build fail until they are classified.
 */
public final class Klassifizierer {
    private Klassifizierer() {
    }

    /** What a packet reveals about its subjects. */
    private record Teile(int[] ids, UUID[] uuids, boolean eigenImplizit) {
    }

    private static final int[] KEINE_IDS = new int[0];
    private static final UUID[] KEINE_UUIDS = new UUID[0];
    private static final Teile OHNE_SUBJEKT = new Teile(KEINE_IDS, KEINE_UUIDS, false);
    private static final Teile EIGEN_IMPLIZIT = new Teile(KEINE_IDS, KEINE_UUIDS, true);

    private static final Map<Class<?>, Function<Packet<?>, Teile>> TABELLE = new HashMap<>();

    static {
        // --- Packets with an entity ID: access to exactly the field that is the ID ---
        reg(ClientboundAddEntityPacket.class, p -> ids(p.getId()));
        reg(ClientboundAnimatePacket.class, p -> ids(p.getId()));
        reg(ClientboundSwingAnimationPacket.class, p -> ids(p.entityId())); // only from 26.3 on
        reg(ClientboundBlockDestructionPacket.class, p -> ids(p.getId())); // Entity that is breaking the block
        // Damage: victim plus cause and direct source; -1 means "none" and is discarded by ids()
        reg(ClientboundDamageEventPacket.class, p -> ids(p.entityId(), p.sourceCauseId(), p.sourceDirectId()));
        reg(ClientboundDebugEntityValuePacket.class, p -> ids(p.entityId()));
        reg(ClientboundEntityEventPacket.class, p -> ids(p.entityId)); // Access Transformer
        reg(ClientboundEntityPositionSyncPacket.class, p -> ids(p.id()));
        reg(ClientboundHurtAnimationPacket.class, p -> ids(p.id()));
        reg(ClientboundMoveEntityPacket.class, p -> ids(p.entityId)); // Access Transformer; also applies to Pos, PosRot, Rot
        reg(ClientboundMoveMinecartPacket.class, p -> ids(p.entityId()));
        reg(ClientboundPlayerCombatKillPacket.class, p -> ids(p.playerId()));
        // Look direction of the own player: towards the target (entity) or towards a point
        reg(ClientboundPlayerLookAtPacket.class, p -> p.atEntity ? idsMitEigenem(p.entity) : EIGEN_IMPLIZIT);
        reg(ClientboundProjectilePowerPacket.class, p -> ids(p.getId()));
        reg(ClientboundRemoveEntitiesPacket.class, p -> ids(p.entityIds().toIntArray()));
        reg(ClientboundRemoveMobEffectPacket.class, p -> ids(p.entityId()));
        reg(ClientboundRotateHeadPacket.class, p -> ids(p.entityId)); // Access Transformer
        reg(ClientboundSetCameraPacket.class, p -> ids(p.cameraId)); // Access Transformer
        reg(ClientboundSetEntityDataPacket.class, p -> ids(p.id()));
        // destId 0 means "no link"; real entity IDs start at 1
        reg(ClientboundSetEntityLinkPacket.class, p -> ids(p.getSourceId(), p.getDestId() == 0 ? -1 : p.getDestId()));
        reg(ClientboundSetEntityMotionPacket.class, p -> ids(p.id()));
        reg(ClientboundSetEquipmentPacket.class, p -> ids(p.getEntity()));
        reg(ClientboundSetPassengersPacket.class, p -> ids(verbinde(p.getVehicle(), p.getPassengers())));
        reg(ClientboundSoundEntityPacket.class, p -> ids(p.getId()));
        reg(ClientboundTakeItemEntityPacket.class, p -> ids(p.getItemId(), p.getPlayerId())); // Item, collector
        reg(ClientboundTeleportEntityPacket.class, p -> ids(p.id()));
        reg(ClientboundUpdateAttributesPacket.class, p -> ids(p.getEntityId()));
        reg(ClientboundUpdateMobEffectPacket.class, p -> ids(p.getEntityId()));
        reg(ClientboundMountScreenOpenPacket.class, p -> idsMitEigenem(p.getEntityId())); // Mount window
        reg(ClientboundLoginPacket.class, p -> idsMitEigenem(p.playerId())); // names the own ID

        // --- Packets with a player UUID ---
        reg(ClientboundPlayerChatPacket.class, p -> uuids(p.sender()));
        reg(ClientboundPlayerInfoRemovePacket.class, p -> uuids(p.profileIds().toArray(new UUID[0])));
        reg(ClientboundPlayerInfoUpdatePacket.class, p -> uuids(p.entries().stream()
                .map(ClientboundPlayerInfoUpdatePacket.Entry::profileId).toArray(UUID[]::new)));

        // --- By its nature concerns the own player, without an ID (state, windows, responses to own actions) ---
        implizit(
                ClientboundContainerClosePacket.class, ClientboundContainerSetContentPacket.class,
                ClientboundContainerSetDataPacket.class, ClientboundContainerSetSlotPacket.class,
                ClientboundOpenScreenPacket.class, ClientboundMerchantOffersPacket.class,
                ClientboundPlaceGhostRecipePacket.class, ClientboundOpenBookPacket.class,
                ClientboundOpenSignEditorPacket.class, ClientboundPlayerAbilitiesPacket.class,
                ClientboundPlayerCombatEndPacket.class, ClientboundPlayerCombatEnterPacket.class,
                ClientboundPlayerPositionPacket.class, ClientboundPlayerRotationPacket.class,
                ClientboundRespawnPacket.class, ClientboundSetCursorItemPacket.class,
                ClientboundSetExperiencePacket.class, ClientboundSetHealthPacket.class,
                ClientboundSetHeldSlotPacket.class, ClientboundSetPlayerInventoryPacket.class,
                ClientboundBlockChangedAckPacket.class, ClientboundCooldownPacket.class,
                ClientboundRecipeBookAddPacket.class, ClientboundRecipeBookRemovePacket.class,
                ClientboundRecipeBookSettingsPacket.class, ClientboundAwardStatsPacket.class,
                ClientboundUpdateAdvancementsPacket.class, ClientboundSelectAdvancementsTabPacket.class,
                ClientboundMoveVehiclePacket.class, ClientboundCommandSuggestionsPacket.class,
                ClientboundTagQueryPacket.class);

        // --- Checked: no subject (world, blocks, chunks, messages, displays, tables) ---
        ohneSubjekt(
                ClientboundAddTransientBlockPacket.class, // only from 26.3 on: a temporary block, world
                ClientboundBlockEntityDataPacket.class, ClientboundBlockEventPacket.class,
                ClientboundBlockUpdatePacket.class, ClientboundBossEventPacket.class,
                ClientboundBundleDelimiterPacket.class,
                ClientboundBundlePacket.class, // Container; the bus unpacks it and classifies the contents
                ClientboundChangeDifficultyPacket.class, ClientboundChunkBatchFinishedPacket.class,
                ClientboundChunkBatchStartPacket.class, ClientboundChunksBiomesPacket.class,
                ClientboundClearTitlesPacket.class, ClientboundCommandsPacket.class,
                ClientboundCustomChatCompletionsPacket.class, ClientboundDebugBlockValuePacket.class,
                ClientboundDebugChunkValuePacket.class, ClientboundDebugEventPacket.class,
                ClientboundDebugSamplePacket.class, ClientboundDeleteChatPacket.class,
                ClientboundDisguisedChatPacket.class,
                ClientboundExplodePacket.class, // optionally contains knockback of the player; deliberately world here
                ClientboundForgetLevelChunkPacket.class,
                ClientboundGameEventPacket.class, // mixed events (rain, game mode ...); deliberately world here
                ClientboundGameRuleValuesPacket.class, ClientboundGameTestHighlightPosPacket.class,
                ClientboundInitializeBorderPacket.class, ClientboundLevelChunkWithLightPacket.class,
                ClientboundLevelEventPacket.class, ClientboundLevelParticlesPacket.class,
                ClientboundLightUpdatePacket.class, ClientboundLowDiskSpaceWarningPacket.class,
                ClientboundMapItemDataPacket.class, ClientboundResetScorePacket.class,
                ClientboundSectionBlocksUpdatePacket.class, ClientboundServerDataPacket.class,
                ClientboundSetActionBarTextPacket.class, ClientboundSetBorderCenterPacket.class,
                ClientboundSetBorderLerpSizePacket.class, ClientboundSetBorderSizePacket.class,
                ClientboundSetBorderWarningDelayPacket.class, ClientboundSetBorderWarningDistancePacket.class,
                ClientboundSetChunkCacheCenterPacket.class, ClientboundSetChunkCacheRadiusPacket.class,
                ClientboundSetDefaultSpawnPositionPacket.class, ClientboundSetDisplayObjectivePacket.class,
                ClientboundSetObjectivePacket.class, ClientboundSetPlayerTeamPacket.class,
                ClientboundSetScorePacket.class, ClientboundSetSimulationDistancePacket.class,
                ClientboundSetSubtitleTextPacket.class, ClientboundSetTimePacket.class,
                ClientboundSetTitleTextPacket.class, ClientboundSetTitlesAnimationPacket.class,
                ClientboundSoundPacket.class, ClientboundStartConfigurationPacket.class,
                ClientboundStopSoundPacket.class, ClientboundSystemChatPacket.class,
                ClientboundTabListPacket.class, ClientboundTickingStatePacket.class,
                ClientboundTickingStepPacket.class, ClientboundTrackedWaypointPacket.class,
                ClientboundUpdateRecipesPacket.class);
    }

    // ---------- Building the table ----------

    private static <P extends Packet<?>> void reg(Class<P> typ, Function<P, Teile> teile) {
        eintragen(typ, packet -> teile.apply(typ.cast(packet)));
    }

    private static void implizit(Class<?>... typen) {
        for (Class<?> typ : typen) {
            eintragen(typ, packet -> EIGEN_IMPLIZIT);
        }
    }

    private static void ohneSubjekt(Class<?>... typen) {
        for (Class<?> typ : typen) {
            eintragen(typ, packet -> OHNE_SUBJEKT);
        }
    }

    private static void eintragen(Class<?> typ, Function<Packet<?>, Teile> teile) {
        if (TABELLE.put(typ, teile) != null) {
            throw new IllegalStateException("Paket doppelt eingeordnet: " + typ.getName());
        }
    }

    // ---------- Building blocks for parts ----------

    /** Entity IDs; negative values (for example -1 for "none") are discarded. */
    private static Teile ids(int... werte) {
        return new Teile(ohneNegative(werte), KEINE_UUIDS, false);
    }

    /** Like ids(), but the packet also concerns the own player. */
    private static Teile idsMitEigenem(int... werte) {
        return new Teile(ohneNegative(werte), KEINE_UUIDS, true);
    }

    private static Teile uuids(UUID... werte) {
        return new Teile(KEINE_IDS, werte, false);
    }

    private static int[] ohneNegative(int[] werte) {
        int gueltig = 0;
        for (int wert : werte) {
            if (wert >= 0) {
                gueltig++;
            }
        }
        if (gueltig == werte.length) {
            return werte;
        }
        int[] ergebnis = new int[gueltig];
        int pos = 0;
        for (int wert : werte) {
            if (wert >= 0) {
                ergebnis[pos++] = wert;
            }
        }
        return ergebnis;
    }

    private static int[] verbinde(int erster, int[] weitere) {
        int[] ergebnis = new int[weitere.length + 1];
        ergebnis[0] = erster;
        System.arraycopy(weitere, 0, ergebnis, 1, weitere.length);
        return ergebnis;
    }

    // ---------- Public interface ----------

    /** Whether the packet class (or a superclass, as with the subclasses of MoveEntity) is in the table. */
    public static boolean bekannt(Class<?> typ) {
        return suche(typ) != null;
    }

    /** Protocol traffic outside the game: configuration, keep-alive, ping, status, login. */
    public static boolean istProtokollKlasse(String klassenname) {
        return klassenname.startsWith("net.minecraft.network.protocol.common.")
                || klassenname.startsWith("net.minecraft.network.protocol.configuration.")
                || klassenname.startsWith("net.minecraft.network.protocol.cookie.")
                || klassenname.startsWith("net.minecraft.network.protocol.ping.")
                || klassenname.startsWith("net.minecraft.network.protocol.status.")
                || klassenname.startsWith("net.minecraft.network.protocol.login.")
                || klassenname.startsWith("net.minecraft.network.protocol.handshake.");
    }

    /**
     * Classifies the packet. Learns the context in the process: the own ID from the login packet, the own UUID
     * from the player list (entry with the name of the logged-in account).
     */
    public static Einordnung einordnen(Packet<?> packet, Kontext kontext) {
        lernen(packet, kontext);
        Function<Packet<?>, Teile> teile = suche(packet.getClass());
        if (teile == null) {
            Basis basis = istProtokollKlasse(packet.getClass().getName()) ? Basis.PROTOKOLL : Basis.UNBEKANNT;
            return new Einordnung(Beziehung.WELT, basis, KEINE_IDS, KEINE_UUIDS);
        }
        Teile t = teile.apply(packet);
        boolean eigen = t.eigenImplizit();
        boolean fremd = false;
        int eigeneId = kontext.eigeneId();
        for (int id : t.ids()) {
            if (id == eigeneId) {
                eigen = true;
            } else {
                fremd = true;
            }
        }
        UUID meine = kontext.wirksameUuid();
        for (UUID uuid : t.uuids()) {
            if (uuid == null) {
                continue;
            }
            if (uuid.equals(meine)) {
                eigen = true;
            } else {
                fremd = true;
            }
        }
        Beziehung beziehung = eigen && fremd ? Beziehung.GEMISCHT
                : eigen ? Beziehung.EIGEN
                : fremd ? Beziehung.FREMD
                : Beziehung.WELT;
        Basis basis = t.ids().length > 0 ? Basis.ID
                : t.uuids().length > 0 ? Basis.UUID
                : t.eigenImplizit() ? Basis.IMPLIZIT
                : Basis.KEINE;
        return new Einordnung(beziehung, basis, t.ids(), t.uuids());
    }

    private static Function<Packet<?>, Teile> suche(Class<?> typ) {
        for (Class<?> t = typ; t != null && t != Object.class; t = t.getSuperclass()) {
            Function<Packet<?>, Teile> teile = TABELLE.get(t);
            if (teile != null) {
                return teile;
            }
        }
        return null;
    }

    /** Learns the context from the packet (own ID, own UUID), without classifying. Repeating does no harm. */
    public static void lernen(Packet<?> packet, Kontext kontext) {
        if (packet instanceof ClientboundLoginPacket login) {
            kontext.setEigeneId(login.playerId());
        } else if (packet instanceof ClientboundPlayerInfoUpdatePacket update && kontext.eigenerName() != null) {
            for (ClientboundPlayerInfoUpdatePacket.Entry eintrag : update.entries()) {
                GameProfile profil = eintrag.profile();
                if (profil != null && kontext.eigenerName().equals(profil.name())) {
                    kontext.setEigeneUuid(eintrag.profileId());
                }
            }
        }
    }
}
