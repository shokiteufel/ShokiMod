package com.shokiteufel.shokimod.sprung;

import net.minecraft.world.entity.player.PlayerSkin;

/**
 * A teammate in the Leap Menu: name, class and whether they are dead - from the tab list (see {@link SprungTeam}). As with {@code DungeonPlayer} in
 * NoammAddons, the class is kept when they die: the tab list then writes "(DEAD)" instead of the class.
 */
public final class SprungSpieler {

    public final String name;
    public SprungKlasse klasse;
    public boolean tot;
    /** The image of the head from the player list (null as long as there is none) */
    public PlayerSkin haut;
    /** When the image was read (nanoseconds) - it rarely changes and is only re-read every few seconds */
    long hautGelesen;

    public SprungSpieler(String name, SprungKlasse klasse, boolean tot) {
        this.name = name;
        this.klasse = klasse;
        this.tot = tot;
    }
}
