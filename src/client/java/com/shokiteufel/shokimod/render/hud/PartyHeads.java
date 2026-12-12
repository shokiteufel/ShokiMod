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
 * The heads in front of the names in the party panel (Guild / Party > Party > Show heads). The user's request (7.12.): "in the party display the player head should also stand in front of the
 * name, like with Skysoft".
 *
 * <p>Where the image comes from, as with Skysoft: if the player is in the tab list (they are near you), it is their skin from there. Otherwise the game itself asks - via
 * {@link ResolvableProfile#createUnresolved(String)}, as with a player head as an item: it looks up the name at Mojang (only the name of the member goes out), fetches the skin
 * and remembers it; until it is there (or if the name does not exist, for example with a nick), it shows the default head.
 *
 * <p>Nothing is calculated per frame: source and profile are chosen when the panel is built ({@link #of}, at most a quarter of a second old, see SafariHud), only the
 * finished object is drawn. The game does the lookup in the background.
 */
final class PartyHeads {

    /** How many names the mod remembers as a profile - a party has few, the rest is reserve for changing members */
    private static final int MAX_PROFILES = 64;

    /**
     * The profile per name (lower case), so that the game sees ONE key for every name and does not request its skin again with every build. It is used and
     * changed only when the panel is built (one thread); the oldest ones drop out.
     */
    private static final Map<String, ResolvableProfile> PROFILES = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResolvableProfile> eldest) {
            return size() > MAX_PROFILES;
        }
    };

    /** The default head - without anything captured, so a single object */
    private static final HudPanel.Head DEFAULT = (graphics, x, y, size) -> PlayerFaceExtractor.extractRenderState(graphics, DefaultPlayerSkin.getDefaultSkin(), x, y, size);

    private PartyHeads() {
    }

    /** A finished head: either the entry of the tab list (its skin is read while drawing, it can load later) or the profile that the game looks up */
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

    /** The head for this name: from the tab list, otherwise looked up by the game, for something that cannot be a name, the default head */
    static HudPanel.Head of(String name) {
        Minecraft client = Minecraft.getInstance();
        PlayerInfo info = client == null || client.getConnection() == null || name == null ? null : client.getConnection().getPlayerInfoIgnoreCase(name);
        if (info != null) return new Face(info, null);
        // What cannot be a player name is not looked up at Mojang
        if (!PlayerNames.isName(name)) return DEFAULT;
        return new Face(null, PROFILES.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> ResolvableProfile.createUnresolved(name)));
    }

    /** The default head - for the example in the HUD editor, whose names are made up and are not supposed to look anything up */
    static HudPanel.Head placeholder(String name) {
        return DEFAULT;
    }
}
