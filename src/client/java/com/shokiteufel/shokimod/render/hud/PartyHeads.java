package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PlayerNames;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Die Koepfe vor den Namen im Party-Kasten (Guild / Party > Party > Show heads). Wunsch des Users (7.12.): "bei der Party-Anzeige soll wie bei Skysoft der Player head noch vor dem
 * Namen stehen".
 *
 * <p>Woher das Bild kommt, wie bei Skysoft: Steht der Spieler in der Tab-Liste (er ist in deiner Naehe), ist es seine Haut von dort. Sonst fragt das Spiel selbst nach - ueber
 * {@link ResolvableProfile#createUnresolved(String)}, wie bei einem Spielerkopf als Gegenstand: Es schlaegt den Namen bei Mojang nach (nur der Name des Mitglieds geht hinaus), holt die Haut
 * und merkt sie sich; bis sie da ist (oder wenn es den Namen nicht gibt, etwa bei einem Nick), zeigt es den Standardkopf.
 *
 * <p>Je Bild wird nichts gerechnet: Quelle und Profil werden beim Bau des Kastens gewaehlt ({@link #of}, hoechstens eine Viertelsekunde alt, siehe SafariHud), gezeichnet wird nur noch
 * das fertige Objekt. Das Nachschlagen macht das Spiel im Hintergrund.
 */
final class PartyHeads {

    /** Wie viele Namen sich die Mod als Profil merkt - eine Party hat wenige, der Rest ist Reserve fuer wechselnde Mitglieder */
    private static final int MAX_PROFILES = 64;

    /**
     * Das Profil je Name (klein geschrieben), damit das Spiel zu jedem Namen EINEN Schluessel sieht und seine Haut nicht bei jedem Bau neu anfragt. Gebraucht und
     * geaendert wird es nur beim Bau des Kastens (ein Faden); die aeltesten fallen heraus.
     */
    private static final Map<String, ResolvableProfile> PROFILES = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResolvableProfile> eldest) {
            return size() > MAX_PROFILES;
        }
    };

    /** Der Standardkopf - ohne Eingefangenes, also ein einziges Objekt */
    private static final HudPanel.Head DEFAULT = (graphics, x, y, size) -> PlayerFaceExtractor.extractRenderState(graphics, DefaultPlayerSkin.getDefaultSkin(), x, y, size);

    private PartyHeads() {
    }

    /** Ein fertiger Kopf: entweder der Eintrag der Tab-Liste (seine Haut wird beim Zeichnen gelesen, sie kann nachladen) oder das Profil, das das Spiel nachschlaegt */
    private static final class Face implements HudPanel.Head {
        private final PlayerInfo info;
        private final ResolvableProfile profile;

        Face(PlayerInfo info, ResolvableProfile profile) {
            this.info = info;
            this.profile = profile;
        }

        @Override
        public void draw(GuiGraphicsExtractor graphics, int x, int y, int size) {
            if (info != null) PlayerFaceExtractor.extractRenderState(graphics, info.getSkin(), x, y, size);
            else PlayerFaceExtractor.extractRenderState(graphics, profile, x, y, size);
        }
    }

    /** Der Kopf zu diesem Namen: aus der Tab-Liste, sonst vom Spiel nachgeschlagen, bei etwas, das kein Name sein kann, der Standardkopf */
    static HudPanel.Head of(String name) {
        Minecraft client = Minecraft.getInstance();
        PlayerInfo info = client == null || client.getConnection() == null || name == null ? null : client.getConnection().getPlayerInfoIgnoreCase(name);
        if (info != null) return new Face(info, null);
        // Was kein Spielername sein kann, wird nicht bei Mojang gesucht
        if (!PlayerNames.isName(name)) return DEFAULT;
        return new Face(null, PROFILES.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> ResolvableProfile.createUnresolved(name)));
    }

    /** Der Standardkopf - fuer das Beispiel im HUD-Editor, dessen Namen erfunden sind und nichts nachschlagen sollen */
    static HudPanel.Head placeholder(String name) {
        return DEFAULT;
    }
}
