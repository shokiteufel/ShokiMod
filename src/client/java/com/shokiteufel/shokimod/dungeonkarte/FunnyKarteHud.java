package com.shokiteufel.shokimod.dungeonkarte;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.FunnyMapCategory;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.util.DungeonLog;
import com.shokiteufel.shokimod.util.TextCache;

import com.shokiteufel.shokimod.render.hud.WindowRoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;

import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.*;

/**
 * Draws the Funny Map: rooms and doors in the colors of the settings, inside them checkmarks, secrets or names, above that the players
 * with their heads. The canvas is 128 points wide like the map of Hypixel and NoammAddons; with the latter's position and size it lies
 * exactly over its map, and with its settings it looks like its map ({@link KartenEinstellungen}).
 *
 * <p>What only changes on a change is only computed and painted then: background, border, rooms and doors are one image
 * ({@link KartenBild}, repainted on a change of the grid, the settings or the offset); position of the names, widths and lines
 * are ready per room list ({@link RaumAnzeige}); the offset of the grid and the line below the map stay valid until the grid
 * changes. Per frame there remain the draw calls for checkmarks, texts and players - they lie on the map and move or change with the game.
 */
public final class FunnyKarteHud {

    private static final int GRUEN = 0xFF55FF55;
    private static final int WEISS = 0xFFFFFFFF;
    private static final int ROT = 0xFFFF0000;
    private static final int GRAU = 0xFFAAAAAA;

    /** Checkmarks and arrow: the images of NoammAddons (CC0), one draw call per checkmark instead of ten small areas */
    private static final Identifier HAKEN_GRUEN = bild("checkmarks/green_check.png");
    private static final Identifier HAKEN_WEISS = bild("checkmarks/white_check.png");
    private static final Identifier KREUZ = bild("checkmarks/cross.png");
    private static final Identifier FRAGE = bild("checkmarks/question.png");
    private static final Identifier PFEIL = bild("marker.png");

    private static Identifier bild(String pfad) {
        return Identifier.fromNamespaceAndPath("shokimod", "textures/gui/dungeonmap/" + pfad);
    }
    /** With "Show Extra Info Under Map" the map is 140 points high, as with Noamm with its line below the map */
    private static final int HOEHE = 128;
    private static final int HOEHE_MIT_ZEILE = 140;

    private FunnyKarteHud() {
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!FunnyKarte.sichtbar()) return;
        // The Dungeon log measures how long drawing the map takes (without log: no clock)
        long messung = DungeonLog.beginn();
        FunnyMapCategory c = ModConfig.INSTANCE.ikohS.dungeon.funnyMap;
        KartenEinstellungen e = FunnyKarte.einstellungen();
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        Raster raster = FunnyKarte.raster();

        NoammLage.Lage noamm = c.followNoamm ? FunnyKarte.noamm() : null;
        float x = noamm != null ? noamm.x() : c.x;
        float y = noamm != null ? noamm.y() : c.y;
        float s = noamm != null ? noamm.scale() : c.scale;
        // With Noamm's position its conversion factor also applies: its coordinates are in a reference resolution of 960 x 540, not in GUI points
        boolean zeile = e.janein(EXTRA_INFO);
        int hoehe = zeile ? HOEHE_MIT_ZEILE : HOEHE;
        float referenz = noamm != null
                ? NoammLage.referenzFaktor(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight()) : 1f;

        // Not onto an open window with slots, like every panel
        WindowRoom.Window fenster = WindowRoom.open();
        if (fenster != null) {
            WindowRoom.Spot platz = WindowRoom.fit(new WindowRoom.Spot(x * referenz, y * referenz, s * referenz), HOEHE, hoehe, fenster, g.guiWidth());
            if (platz == null) return;
            x = platz.x() / referenz;
            y = platz.y() / referenz;
            s = platz.scale() / referenz;
        }

        g.pose().pushMatrix();
        if (referenz != 1f) g.pose().scale(referenz, referenz);
        g.pose().translate(x, y);
        g.pose().scale(s, s);

        // With Noamm's position the grid begins where it begins on its side (the corner from Hypixel's map, "startCorner" there); otherwise
        // the occupied part is in the middle of the canvas
        KartenLeser.Kalibrierung kal = noamm != null ? FunnyKarte.kalibrierung() : null;
        int[] versch = verschiebung(raster, kal);

        // Background, border, rooms and doors: one image, only repainted on a change. If that does not work, area by area as before
        if (!KartenBild.zeichnen(g, raster, versch, e, hoehe)) einzeln(g, raster, versch, e, hoehe);

        inhalt(g, font, raster, versch, e);
        if (c.showPlayers) spieler(g, client, font, versch, e);
        if (zeile) zusatzzeile(g, font, raster, hoehe);

        g.pose().popMatrix();
        DungeonLog.ende(DungeonLog.Zeit.KARTE_ZEICHNEN, messung);
        DungeonLog.zaehlen(DungeonLog.Zaehler.KARTE_GEZEICHNET);
    }

    // ------------------------------------------------------------------ Leap Menu (map mode)

    /**
     * The map for the Leap Menu in map mode: on the canvas (128 points) at the caller's matrix, with all players - even if
     * "Show Players" is off, because you click on their heads. Without the line below the map and independent of where the HUD shows the map.
     *
     * @return the offset of the grid on the canvas (for {@link #punktDesSpielers})
     */
    public static int[] zeichneFuerSprung(GuiGraphicsExtractor g) {
        FunnyMapCategory c = ModConfig.INSTANCE.ikohS.dungeon.funnyMap;
        KartenEinstellungen e = FunnyKarte.einstellungen();
        Minecraft client = Minecraft.getInstance();
        Raster raster = FunnyKarte.raster();
        NoammLage.Lage noamm = c.followNoamm ? FunnyKarte.noamm() : null;
        KartenLeser.Kalibrierung kal = noamm != null ? FunnyKarte.kalibrierung() : null;
        int[] versch = verschiebung(raster, kal);
        if (!KartenBild.zeichnen(g, raster, versch, e, HOEHE)) einzeln(g, raster, versch, e, HOEHE);
        inhalt(g, client.font, raster, versch, e);
        spieler(g, client, client.font, versch, e);
        return versch;
    }

    /** Where a teammate's head is on the canvas (points), or null if neither the game nor Hypixel's map knows them */
    public static float[] punktDesSpielers(String name, int[] versch) {
        if (name == null || versch == null) return null;
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            for (AbstractClientPlayer p : client.level.players()) {
                if (p == client.player || p.getUUID().version() != 4) continue;
                if (name.equals(spielername(p))) {
                    return new float[] {versch[0] + KartenGeometrie.weltZuLeinwand(p.getX()), versch[1] + KartenGeometrie.weltZuLeinwand(p.getZ())};
                }
            }
        }
        long jetzt = System.nanoTime();
        for (Mitspieler.Eintrag t : Mitspieler.eintraege()) {
            if (t.ich || !t.hatOrt || !name.equals(t.name)) continue;
            t.fortschreiben(jetzt);
            return new float[] {versch[0] + KartenGeometrie.weltZuLeinwand(t.x), versch[1] + KartenGeometrie.weltZuLeinwand(t.z)};
        }
        return null;
    }

    // ------------------------------------------------------------------ Offset of the grid

    private static Raster verschRaster;
    private static int verschStand = -1;
    private static int verschKx = Integer.MIN_VALUE;
    private static int verschKy = Integer.MIN_VALUE;
    private static int[] verschWert = {0, 0};

    /** Where the grid begins on the canvas - computed only when the grid or the corner from the map changes, not every frame */
    private static int[] verschiebung(Raster raster, KartenLeser.Kalibrierung kal) {
        int kx = kal == null ? Integer.MIN_VALUE : kal.startX();
        int ky = kal == null ? Integer.MIN_VALUE : kal.startY();
        if (raster != verschRaster || raster.stand() != verschStand || kx != verschKx || ky != verschKy) {
            verschRaster = raster;
            verschStand = raster.stand();
            verschKx = kx;
            verschKy = ky;
            verschWert = kal != null
                    ? new int[] {KartenGeometrie.noammEcke(kx), KartenGeometrie.noammEcke(ky)}
                    : KartenGeometrie.verschiebung(KartenGeometrie.begrenzung(raster));
        }
        return verschWert;
    }

    // ------------------------------------------------------------------ Rooms and doors (fallback: drawn individually)

    /** The path without map image: background, border and every occupied tile as its own area - only if the texture could not be obtained */
    private static void einzeln(GuiGraphicsExtractor g, Raster raster, int[] versch, KartenEinstellungen e, int hoehe) {
        // Background and border: color and thickness according to the settings ("Map Background Color", "Map Border Color", "Border Thickness")
        int rand = e.farbe(BORDER_COLOR);
        int dicke = Math.max(1, e.ganz(BORDER_WIDTH));
        g.fill(0, 0, KartenGeometrie.LEINWAND, hoehe, e.farbe(BACKGROUND));
        g.fill(0, 0, KartenGeometrie.LEINWAND, dicke, rand);
        g.fill(0, hoehe - dicke, KartenGeometrie.LEINWAND, hoehe, rand);
        g.fill(0, 0, dicke, hoehe, rand);
        g.fill(KartenGeometrie.LEINWAND - dicke, 0, KartenGeometrie.LEINWAND, hoehe, rand);

        int tuerBreite = e.ganz(DOOR_WIDTH);
        for (int i = 0; i < Raster.PLAETZE; i++) {
            Kachel k = raster.get(i);
            if (k == null) continue;
            boolean tuer = k.art == Kachel.Art.TUER;
            int[] r = KartenGeometrie.rechteck(i / Raster.KANTE, i % Raster.KANTE, tuer, tuerBreite);
            int farbe = tuer ? KartenFarben.tuer(raster, i, k, e) : KartenFarben.kachel(k, e);
            g.fill(versch[0] + r[0], versch[1] + r[1], versch[0] + r[0] + r[2], versch[1] + r[1] + r[3], farbe);
        }
    }

    // ------------------------------------------------------------------ Checkmarks, secrets, names

    /** Checkmarks, secrets or names per room - at the position determined by "Center Checkmark/Text" */
    private static void inhalt(GuiGraphicsExtractor g, Font font, Raster raster, int[] versch, KartenEinstellungen e) {
        java.util.List<Raster.Raum> raeume = raster.raeume();
        // The display data stays valid as long as the room list is the same (it is only recomputed on a change of the grid)
        if (raeume != anzeigenListe || font != anzeigenSchrift) {
            ANZEIGEN.clear();
            anzeigenListe = raeume;
            anzeigenSchrift = font;
        }
        // Read the settings once per frame, not per room
        int stil = e.ganz(CHECKMARK_STYLE);
        float textMassstab = e.komma(TEXT_SCALE);
        boolean mittig = e.janein(CENTER);
        boolean blutVerbergen = e.janein(HIDE_BLOOD_TEXT);
        float haekchenGroesse = e.komma(CHECKMARK_SCALE);
        boolean unbekanntVerbergen = e.janein(HIDE_UNKNOWN_CHECK);
        boolean begrenzen = e.janein(LIMIT_NAME_SIZE);
        for (int n = 0, anzahl = raeume.size(); n < anzahl; n++) {
            Raster.Raum raum = raeume.get(n);
            RaumDaten daten = raum.daten();
            // Entrance and Fairy carry no text, as with Noamm
            if (daten.typ() == RaumTyp.EINGANG || daten.typ() == RaumTyp.FAIRY) continue;
            if (blutVerbergen && daten.typ() == RaumTyp.BLUT) continue;

            RaumAnzeige a = anzeige(font, raum, daten);
            float mitteX = a.mitteX(raum, versch, mittig);
            float mitteY = a.mitteY;
            int farbe = zustandsfarbe(raum.zustand());

            // Style 4 ("Secrets + Puzzle Name"): puzzles and rooms without secrets show the name, all others the secrets
            int wirksam = stil == 4 ? (daten.typ() == RaumTyp.PUZZLE || daten.geheimnisse() == 0 ? 2 : 1) : stil;
            switch (wirksam) {
                case 0 -> haekchen(g, raum.zustand(), mitteX, mitteY, haekchenGroesse, unbekanntVerbergen);
                case 1 -> {
                    String t = daten.istUnbekannt() ? "?" : daten.geheimnisse() == 0 ? "0" : a.geheimnisse(raum, daten);
                    text(g, font, t, mitteX, mitteY, textMassstab, farbe);
                }
                default -> namen(g, font, a, raum, daten, mitteX, mitteY, farbe, wirksam == 3, textMassstab, begrenzen);
            }
        }
    }

    private static int zustandsfarbe(Zustand z) {
        return switch (z) {
            case GRUEN -> GRUEN;
            case FEHLGESCHLAGEN -> ROT;
            case GERAEUMT -> WEISS;
            default -> GRAU;
        };
    }

    private static void namen(GuiGraphicsExtractor g, Font font, RaumAnzeige a, Raster.Raum raum, RaumDaten daten, float cx, float cy, int farbe,
                              boolean mitGeheimnissen, float grundMassstab, boolean begrenzen) {
        String[] worte = a.worte;
        boolean geheimnisse = mitGeheimnissen && !daten.istUnbekannt() && daten.geheimnisse() > 0;
        String zahlen = geheimnisse ? a.geheimnisse(raum, daten) : "";
        int zeilen = worte.length + (geheimnisse ? 1 : 0);

        // As with Noamm: with "Limit Room Name Size" the text shrinks until the widest line and all lines fit into the room (not below
        // 0.39, not above the configured value); without the setting the configured value applies, even if the name sticks out beyond the room
        float massstab = grundMassstab;
        if (begrenzen) {
            int[] platz = a.platz;
            int breit = Math.max(TextCache.breite(font, zahlen), a.breitWorte);
            float hoeheAlle = zeilen * font.lineHeight;
            if (breit > 0 && hoeheAlle > 0) {
                massstab = Math.min(platz[0] / (float) breit, platz[1] / hoeheAlle);
                massstab = Math.max(0.39f, Math.min(grundMassstab, massstab));
            }
        }

        float hoeheGesamt = zeilen * font.lineHeight * massstab;
        float y = cy - hoeheGesamt / 2f;
        for (String w : worte) {
            text(g, font, w, cx, y + font.lineHeight * massstab / 2f, massstab, farbe);
            y += font.lineHeight * massstab;
        }
        if (geheimnisse) text(g, font, zahlen, cx, y + font.lineHeight * massstab / 2f, massstab, farbe);
    }

    /**
     * What does not change about the display of a room as long as room list and font are the same: the words of its name, their widest
     * width, the slot of the room, where its center lies and the text "3/9" of the secrets (renewed only when the number changes).
     */
    private static final class RaumAnzeige {
        final String[] worte;
        final int breitWorte;
        final int[] platz;
        private final java.util.List<Integer> plaetze;

        // The center in canvas points, computed for one offset and one setting
        private int mitteV0 = Integer.MIN_VALUE;
        private int mitteV1 = Integer.MIN_VALUE;
        private boolean mitteMittig;
        private float mitteX;
        float mitteY;

        private int geheimnisWert = -1;
        private String geheimnisText = "";

        RaumAnzeige(Font font, Raster.Raum raum, RaumDaten daten) {
            this.worte = daten.istUnbekannt() ? new String[] {"?"} : daten.name().split(" ");
            int breit = 0;
            for (String w : worte) breit = Math.max(breit, font.width(w));
            this.breitWorte = breit;
            this.platz = platzDesRaums(raum);
            this.plaetze = raum.plaetze();
        }

        /** The x center; recomputes the position if offset or setting have changed (y is then in {@link #mitteY}) */
        float mitteX(Raster.Raum raum, int[] versch, boolean mittig) {
            if (versch[0] != mitteV0 || versch[1] != mitteV1 || mittig != mitteMittig) {
                int[] stelle = RaumMitte.stelle(plaetze, mittig);
                mitteX = versch[0] + (stelle[0] / 2f) * KartenGeometrie.SCHRITT + KartenGeometrie.RAUM / 2f;
                mitteY = versch[1] + (stelle[1] / 2f) * KartenGeometrie.SCHRITT + KartenGeometrie.RAUM / 2f;
                mitteV0 = versch[0];
                mitteV1 = versch[1];
                mitteMittig = mittig;
            }
            return mitteX;
        }

        /** "3/9": already found out of all; a finished (green) room has all, one without a known count zero - as with Noamm */
        String geheimnisse(Raster.Raum raum, RaumDaten daten) {
            int gesamt = daten.geheimnisse();
            int gefunden = raum.zustand() == Zustand.GRUEN ? gesamt : Math.max(0, FunnyKarte.gefundenIn(raum));
            int wert = Math.min(gefunden, gesamt);
            if (wert != geheimnisWert) {
                geheimnisWert = wert;
                geheimnisText = wert + "/" + gesamt;
            }
            return geheimnisText;
        }
    }

    private static final java.util.IdentityHashMap<Raster.Raum, RaumAnzeige> ANZEIGEN = new java.util.IdentityHashMap<>();
    private static java.util.List<Raster.Raum> anzeigenListe;
    private static Font anzeigenSchrift;

    private static RaumAnzeige anzeige(Font font, Raster.Raum raum, RaumDaten daten) {
        RaumAnzeige a = ANZEIGEN.get(raum);
        if (a == null) {
            a = new RaumAnzeige(font, raum, daten);
            ANZEIGEN.put(raum, a);
        }
        return a;
    }

    /** Width and height of the room in points: the bounding rectangle of its slots */
    private static int[] platzDesRaums(Raster.Raum raum) {
        int links = Integer.MAX_VALUE;
        int oben = Integer.MAX_VALUE;
        int rechts = Integer.MIN_VALUE;
        int unten = Integer.MIN_VALUE;
        for (int p : raum.plaetze()) {
            int[] r = KartenGeometrie.rechteck(p / Raster.KANTE, p % Raster.KANTE, false);
            links = Math.min(links, r[0]);
            oben = Math.min(oben, r[1]);
            rechts = Math.max(rechts, r[0] + r[2]);
            unten = Math.max(unten, r[1] + r[3]);
        }
        return new int[] {rechts - links, unten - oben};
    }

    /** Text whose center lies at (cx, cy), at this scale */
    private static void text(GuiGraphicsExtractor g, Font font, String s, float cx, float cy, float massstab, int farbe) {
        g.pose().pushMatrix();
        g.pose().translate(cx, cy - font.lineHeight * massstab / 2f);
        g.pose().scale(massstab, massstab);
        g.centeredText(font, s, 0, 0, farbe);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ Checkmarks

    private static void haekchen(GuiGraphicsExtractor g, Zustand z, float cx, float cy, float groesse, boolean unbekanntVerbergen) {
        Identifier bild = switch (z) {
            case GRUEN -> HAKEN_GRUEN;
            case GERAEUMT -> HAKEN_WEISS;
            case FEHLGESCHLAGEN -> KREUZ;
            case GESCHLOSSEN -> unbekanntVerbergen ? null : FRAGE;
            default -> null;
        };
        if (bild == null) return;
        // As with Noamm: "Map Checkmark Scale" times ten points, around the center of the room
        int s = Math.max(1, Math.round(groesse * 10f));
        g.blit(RenderPipelines.GUI_TEXTURED, bild, Math.round(cx - s / 2f), Math.round(cy - s / 2f), 0f, 0f, s, s, s, s, WEISS);
    }

    // ------------------------------------------------------------------ Players

    /** The names of the players that were drawn as loaded players in this frame - whoever is missing comes from the map (see {@link Mitspieler}) */
    private static final java.util.HashSet<String> GEZEICHNET = new java.util.HashSet<>();

    private static void spieler(GuiGraphicsExtractor g, Minecraft client, Font font, int[] versch, KartenEinstellungen e) {
        if (client.level == null) return;
        GEZEICHNET.clear();
        for (AbstractClientPlayer p : client.level.players()) {
            // Only real players (NPCs carry no version 4 id); yourself is drawn last so that you are on top
            if (p == client.player || p.getUUID().version() != 4) continue;
            GEZEICHNET.add(spielername(p));
            kopf(g, font, versch, p, false, client, e);
        }
        // Teammates that are not loaded (too far away): their location comes from the markers of Hypixel's map
        ferne(g, client, font, versch, e);
        if (client.player != null) kopf(g, font, versch, client.player, true, client, e);
    }

    /** The teammates without a loaded player: head at the location that the map names */
    private static void ferne(GuiGraphicsExtractor g, Minecraft client, Font font, int[] versch, KartenEinstellungen e) {
        java.util.List<Mitspieler.Eintrag> team = Mitspieler.eintraege();
        if (team.isEmpty()) return;
        long jetzt = System.nanoTime();
        for (int i = 0, n = team.size(); i < n; i++) {
            Mitspieler.Eintrag t = team.get(i);
            if (t.tot || t.ich || !t.hatOrt || GEZEICHNET.contains(t.name)) continue;
            t.fortschreiben(jetzt);
            float px = versch[0] + KartenGeometrie.weltZuLeinwand(t.x);
            float py = versch[1] + KartenGeometrie.weltZuLeinwand(t.z);
            if (px < 0 || py < 0 || px > KartenGeometrie.LEINWAND || py > KartenGeometrie.LEINWAND) continue;
            PlayerSkin haut = haut(client, t, jetzt);
            if (haut == null) continue;
            markieren(g, font, px, py, Math.toRadians(t.gier + 180f), t.name, haut, false, client, e);
        }
    }

    /** The image of a teammate from the player list, reread at most every two seconds (it rarely changes) */
    private static PlayerSkin haut(Minecraft client, Mitspieler.Eintrag t, long jetzt) {
        if (t.haut instanceof PlayerSkin s && jetzt - t.hautGelesen < 2_000_000_000L) return s;
        if (client.getConnection() == null) return t.haut instanceof PlayerSkin s ? s : null;
        net.minecraft.client.multiplayer.PlayerInfo info = client.getConnection().getPlayerInfo(t.name);
        if (info != null) {
            t.haut = info.getSkin();
            t.hautGelesen = jetzt;
        }
        return t.haut instanceof PlayerSkin s ? s : null;
    }

    /** The names of the players, read once per id (the player's Component is a new object on every call) */
    private static final java.util.HashMap<java.util.UUID, String> SPIELERNAMEN = new java.util.HashMap<>();

    private static String spielername(AbstractClientPlayer p) {
        java.util.UUID id = p.getUUID();
        String name = SPIELERNAMEN.get(id);
        if (name == null) {
            if (SPIELERNAMEN.size() >= 64) SPIELERNAMEN.clear();
            name = p.getName().getString();
            SPIELERNAMEN.put(id, name);
        }
        return name;
    }

    /**
     * A player on the map, as with Noamm: their head (12 points) in a frame (14), rotated with the view direction upwards (north is
     * up), plus on request their name below. "Vanilla Head Marker" replaces your own head with the arrow of the ordinary map.
     */
    private static void kopf(GuiGraphicsExtractor g, Font font, int[] versch, AbstractClientPlayer p, boolean selbst, Minecraft client, KartenEinstellungen e) {
        float px = versch[0] + KartenGeometrie.weltZuLeinwand(p.getX());
        float py = versch[1] + KartenGeometrie.weltZuLeinwand(p.getZ());
        // outside the canvas (boss room, far away) there is nothing to show
        if (px < 0 || py < 0 || px > KartenGeometrie.LEINWAND || py > KartenGeometrie.LEINWAND) return;
        markieren(g, font, px, py, Math.toRadians(p.getYRot() + 180f), spielername(p), p.getSkin(), selbst, client, e);
    }

    /** A player at a location on the canvas: head (or arrow) with frame, rotated, plus the name on request - the same for loaded and distant players */
    private static void markieren(GuiGraphicsExtractor g, Font font, float px, float py, double gier, String name, PlayerSkin haut,
                                  boolean selbst, Minecraft client, KartenEinstellungen e) {
        Integer klasse = DungeonKlassen.farbe(name);
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().rotate((float) gier);
        g.pose().scale(e.komma(HEAD_SCALE), e.komma(HEAD_SCALE));

        if (selbst && e.janein(VANILLA_MARKER)) {
            // The arrow of NoammAddons (7 by 7, black border, light core), stretched to 12 points and tinted in the chosen color
            g.blit(RenderPipelines.GUI_TEXTURED, PFEIL, -6, -6, 0f, 0f, 12, 12, 12, 12, e.farbe(VANILLA_MARKER_COLOR));
        } else {
            int rahmen = e.janein(HEAD_BORDER_CLASS) && klasse != null ? 0xFF000000 | klasse : e.farbe(HEAD_BORDER);
            g.fill(-7, -7, 7, 7, rahmen);
            PlayerFaceExtractor.extractRenderState(g, haut, -6, -6, 12);
        }

        int namen = e.ganz(PLAYER_NAMES);
        boolean zeigen = namen == 2 || (namen == 1 && haeltSprung(client));
        if (zeigen) {
            g.pose().rotate((float) -gier);
            g.pose().translate(0f, 8f);
            float ns = e.komma(NAME_SCALE);
            g.pose().scale(ns, ns);
            int farbe = e.janein(NAMES_CLASS) && klasse != null ? 0xFF000000 | klasse : WEISS;
            g.centeredText(font, name, 0, 0, farbe);
        }
        g.pose().popMatrix();
    }

    private static ItemStack sprungStueck;
    private static boolean sprungErgebnis;

    /** Are you holding a leap ("Spirit Leap", "Infinileap", the ghost's ability)? Then "Holding Leap" shows the names */
    private static boolean haeltSprung(Minecraft client) {
        if (client.player == null) return false;
        ItemStack hand = client.player.getMainHandItem();
        // The same item in the hand: the same answer (reading the id from the item's data costs every time)
        if (hand != sprungStueck) {
            String id = ItemChanges.countedId(hand);
            sprungErgebnis = "SPIRIT_LEAP".equals(id) || "INFINITE_SPIRIT_LEAP".equals(id) || "HAUNT_ABILITY".equals(id);
            sprungStueck = hand;
        }
        return sprungErgebnis;
    }

    // ------------------------------------------------------------------ Line below the map

    private static Raster zeileRaster;
    private static int zeileStand = -1;
    private static String zeileText = "";

    private static void zusatzzeile(GuiGraphicsExtractor g, Font font, Raster raster, int hoehe) {
        // The line stays valid until the grid changes
        if (raster != zeileRaster || raster.stand() != zeileStand) {
            int[] raeume = raster.zaehleRaeume();
            zeileText = "Secrets " + raster.geheimnisse() + (raeume[1] > 0 ? "  |  ? " + raeume[1] : "");
            zeileRaster = raster;
            zeileStand = raster.stand();
        }
        text(g, font, zeileText, KartenGeometrie.LEINWAND / 2f, KartenGeometrie.LEINWAND + (hoehe - KartenGeometrie.LEINWAND) / 2f, 0.8f, GRAU);
    }
}
