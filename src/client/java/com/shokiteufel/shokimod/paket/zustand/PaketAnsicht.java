package com.shokiteufel.shokimod.paket.zustand;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;

/**
 * All accesses to the fields of the packets, in one single place (like {@code ParticlePacketView}).
 *
 * <p>Packets name their fields differently depending on the Minecraft version (record access {@code owner()} versus {@code getOwner()},
 * a packet becomes a record, ...). Instead of knowing this in every class, it is only here: on each branch this file is
 * (together with {@code PaketAbgriff} and the mixin) the only one that differs. Built and tested on Minecraft 26.2.
 */
public final class PaketAnsicht {

    private PaketAnsicht() {
    }

    // ------------------------------------------------------------------ Chat

    static boolean aktionsleiste(ClientboundSystemChatPacket p) {
        return p.overlay();
    }

    static Component chatInhalt(ClientboundSystemChatPacket p) {
        return p.content();
    }

    // ------------------------------------------------------------------ Sidebar

    static boolean istSeitenleiste(ClientboundSetDisplayObjectivePacket p) {
        return p.getSlot() == DisplaySlot.SIDEBAR;
    }

    /** Name of the displayed objective; null or empty if the sidebar is cleared. */
    static String anzeigeZielName(ClientboundSetDisplayObjectivePacket p) {
        return p.getObjectiveName();
    }

    static String zielName(ClientboundSetObjectivePacket p) {
        return p.getObjectiveName();
    }

    static Component zielTitel(ClientboundSetObjectivePacket p) {
        return p.getDisplayName();
    }

    /** 0 create, 1 remove, 2 change. */
    static int zielMethode(ClientboundSetObjectivePacket p) {
        return p.getMethod();
    }

    static String punkteEintrag(ClientboundSetScorePacket p) {
        return p.owner();
    }

    static String punkteZiel(ClientboundSetScorePacket p) {
        return p.objectiveName();
    }

    static int punkteWert(ClientboundSetScorePacket p) {
        return p.score();
    }

    static Optional<Component> punkteText(ClientboundSetScorePacket p) {
        return p.display();
    }

    static String loeschenEintrag(ClientboundResetScorePacket p) {
        return p.owner();
    }

    /** Objective in which the deletion happens; null = in all. */
    static String loeschenZiel(ClientboundResetScorePacket p) {
        return p.objectiveName();
    }

    // ------------------------------------------------------------------ Teams

    enum TeamAktion { ANLEGEN, ENTFERNEN, AENDERN, HINZU, WEG }

    static TeamAktion teamAktion(ClientboundSetPlayerTeamPacket p) {
        ClientboundSetPlayerTeamPacket.Action team = p.getTeamAction();
        if (team == ClientboundSetPlayerTeamPacket.Action.ADD) {
            return TeamAktion.ANLEGEN;
        }
        if (team == ClientboundSetPlayerTeamPacket.Action.REMOVE) {
            return TeamAktion.ENTFERNEN;
        }
        ClientboundSetPlayerTeamPacket.Action spieler = p.getPlayerAction();
        if (spieler == ClientboundSetPlayerTeamPacket.Action.ADD) {
            return TeamAktion.HINZU;
        }
        return spieler == ClientboundSetPlayerTeamPacket.Action.REMOVE ? TeamAktion.WEG : TeamAktion.AENDERN;
    }

    static String teamName(ClientboundSetPlayerTeamPacket p) {
        return p.getName();
    }

    static Collection<String> teamMitglieder(ClientboundSetPlayerTeamPacket p) {
        return p.getPlayers();
    }

    static String teamPraefix(ClientboundSetPlayerTeamPacket p) {
        return p.getParameters().map(par -> Klartext.von(par.playerPrefix())).orElse("");
    }

    static String teamSuffix(ClientboundSetPlayerTeamPacket p) {
        return p.getParameters().map(par -> Klartext.von(par.playerSuffix())).orElse("");
    }

    static boolean teamHatParameter(ClientboundSetPlayerTeamPacket p) {
        return p.getParameters().isPresent();
    }

    // ------------------------------------------------------------------ Tab list

    static boolean hatAktion(ClientboundPlayerInfoUpdatePacket p, ClientboundPlayerInfoUpdatePacket.Action aktion) {
        EnumSet<ClientboundPlayerInfoUpdatePacket.Action> aktionen = p.actions();
        return aktionen.contains(aktion);
    }

    static List<ClientboundPlayerInfoUpdatePacket.Entry> infoEintraege(ClientboundPlayerInfoUpdatePacket p) {
        return p.entries();
    }

    static UUID infoId(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.profileId();
    }

    static String infoName(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.profile() == null ? "" : e.profile().name();
    }

    static boolean infoGelistet(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.listed();
    }

    static boolean infoZuschauer(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.gameMode() == GameType.SPECTATOR;
    }

    static int infoOrdnung(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.listOrder();
    }

    /** Plain text of the display name, or null if none is set. */
    static String infoAnzeigename(ClientboundPlayerInfoUpdatePacket.Entry e) {
        return e.displayName() == null ? null : Klartext.von(e.displayName());
    }

    static List<UUID> infoEntfernt(ClientboundPlayerInfoRemovePacket p) {
        return p.profileIds();
    }

    static String tabKopf(ClientboundTabListPacket p) {
        return Klartext.von(p.header());
    }

    static String tabFuss(ClientboundTabListPacket p) {
        return Klartext.von(p.footer());
    }

    // ------------------------------------------------------------------ World

    /** The world (dimension) into which the packet puts the player, as text. Same text = same world. */
    static String welt(ClientboundRespawnPacket p) {
        return String.valueOf(p.commonPlayerSpawnInfo().dimension());
    }

    static String welt(ClientboundLoginPacket p) {
        return String.valueOf(p.commonPlayerSpawnInfo().dimension());
    }

    /**
     * The dimension type as an id, for example {@code hypixel:dimension_switch} (Hypixel's intermediate world during a
     * server switch) or {@code minecraft:overworld}. Read from the text form of the key so that it is independent of
     * method names of the Minecraft version.
     */
    static String weltart(ClientboundRespawnPacket p) {
        String schluessel = p.commonPlayerSpawnInfo().dimensionType().unwrapKey().map(Object::toString).orElse("");
        int von = schluessel.lastIndexOf(" / ");
        int bis = schluessel.lastIndexOf(']');
        return von >= 0 && bis > von ? schluessel.substring(von + 3, bis) : schluessel;
    }

    /** Is the new entity an item on the ground? (26.2: {@code EntityTypes.ITEM}, 26.1.x: {@code EntityType.ITEM}) */
    public static boolean istItemEntity(net.minecraft.network.protocol.game.ClientboundAddEntityPacket p) {
        return p.getType() == net.minecraft.world.entity.EntityTypes.ITEM;
    }
}
