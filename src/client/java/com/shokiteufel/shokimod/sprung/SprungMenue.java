package com.shokiteufel.shokimod.sprung;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.LeapCustomType;
import com.shokiteufel.shokimod.data.ModConfig.LeapKeyMode;
import com.shokiteufel.shokimod.data.ModConfig.LeapMenuCategory;
import com.shokiteufel.shokimod.data.ModConfig.LeapRender;
import com.shokiteufel.shokimod.dungeonkarte.FunnyKarte;
import com.shokiteufel.shokimod.handler.DungeonLauf;
import com.shokiteufel.shokimod.handler.MouseButtons;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NoammAddons' Leap Menu ({@code LeapMenu.kt}, CC0) with all its settings: the Spirit Leap window ("Spirit Leap" or
 * "Teleport to Player") is replaced by a menu of our own - grid, map or wheel -, the teammates appear in the chosen order, a
 * click or a key leaps to them. Plus the message in party chat after a leap and hiding the players next to you.
 *
 * <p>In Noamm the map mode depends on his own map; switching it off (it exists here as the Funny Map) crippled the mode there. Here
 * the teammates come from the tab list ({@link SprungTeam}) and the map from the Funny Map, independent of the NoammAddons map.
 *
 * <p>The hook into the window is in {@code SprungMenueMixin}; it only asks {@link #uebernimmt}, and without the Leap Menu it costs one comparison.
 */
public final class SprungMenue {

    /** A slot in the menu: the slot in the server's window (the head that the click clicks) and the teammate belonging to it */
    public record Eintrag(int slot, SprungSpieler spieler) {
    }

    /** What the custom order needs */
    record Sortierdaten(LeapCustomType typ, List<String> reihenfolge) {
    }

    private static final Pattern KOPFNAME = Pattern.compile("(?:\\[.+?\\] )?(\\w+)");
    private static final Pattern TUER = Pattern.compile("^(?:\\[.+?\\] )?(\\w+) opened a WITHER door!$");
    private static final Pattern WACHTER = Pattern.compile("^\\[BOSS\\] The Watcher: .+$");
    private static final String SPRUNG = "You have teleported to ";
    private static final String BLUTTUER = "The BLOOD DOOR has been opened!";
    private static final String KERN = "The Core entrance is opening!";
    /** The core chamber of F7 (blocks) in which a teammate is shown green: x 42 to 68, y 106 to 155, z 54 to 119 */
    private static final double[] KERN_KASTEN = {42, 106, 54, 68, 155, 119};
    private static final long AKTUALISIERUNG_NANOS = 100_000_000L;
    /** The text for when the server shows no head - built once, only passed along per frame */
    private static final Component KEINER = Component.literal("No players found").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);

    private static final Eintrag[] PLAETZE = new Eintrag[4];

    private static AbstractContainerScreen<?> bildschirm;
    private static boolean istSprung;
    private static boolean geklickt;
    private static AbstractContainerMenu letztesMenue;
    private static long letzteAktualisierung;

    private static volatile long versteckenBis;
    private static boolean blutOffen;
    private static boolean kernOffen;
    private static SprungSpieler letzterTuerOeffner;

    private static String reihenfolgeText;
    private static List<String> reihenfolgeListe = List.of();

    private SprungMenue() {
    }

    static LeapMenuCategory cfg() {
        return ModConfig.INSTANCE.ikohS.dungeon.leapMenu;
    }

    // ------------------------------------------------------------------ Detection

    /**
     * Is this the Spirit Leap window, and should the menu replace it? The title is read once per window. Noamm: only in the dungeon, with
     * "Leap Menu" on, title contains "spirit leap" or "teleport to player".
     */
    public static boolean uebernimmt(AbstractContainerScreen<?> screen) {
        LeapMenuCategory c = cfg();
        if (!c.enabled || !c.customMenu || gestoert || !DungeonLauf.imDungeon()) return false;
        if (screen != bildschirm) {
            bildschirm = screen;
            String titel = screen.getTitle().getString().toLowerCase(Locale.ROOT);
            istSprung = titel.contains("spirit leap") || titel.contains("teleport to player");
            geklickt = false;
        }
        return istSprung;
    }

    /** Which presentation applies: the map only if the Funny Map has something to show (and, if chosen, the blood room is open) */
    private static SprungDarstellung darstellung() {
        LeapMenuCategory c = cfg();
        if (c.renderMode == LeapRender.MAP && karteMoeglich(c)) return SprungKarte.INSTANZ;
        if (c.renderMode == LeapRender.WHEEL) return SprungRad.INSTANZ;
        return SprungGitter.INSTANZ;
    }

    /** Like {@code mapLeapAvailable} in Noamm: the map on and not in the boss room, and with "After Blood Only" only once the blood room is open */
    private static boolean karteMoeglich(LeapMenuCategory c) {
        return FeatureGate.funnyMap() && !FunnyKarte.raster().leer() && !DungeonLauf.imBoss() && (!c.mapAfterBlood || blutOffen);
    }

    // ------------------------------------------------------------------ Slots

    static Eintrag platz(int i) {
        return i >= 0 && i < PLAETZE.length ? PLAETZE[i] : null;
    }

    /** Which menu slot is this player in? -1 if in none */
    static int platzVon(SprungSpieler spieler) {
        for (int i = 0; i < PLAETZE.length; i++) {
            if (PLAETZE[i] != null && PLAETZE[i].spieler() == spieler) return i;
        }
        return -1;
    }

    static SprungKlasse eigeneKlasse() {
        SprungSpieler ich = SprungTeam.ich();
        return ich == null ? null : ich.klasse;
    }

    static Sortierdaten sortierDaten() {
        LeapMenuCategory c = cfg();
        if (!Objects.equals(c.customOrder, reihenfolgeText)) {
            reihenfolgeText = c.customOrder;
            reihenfolgeListe = SprungSortierung.liste(c.customOrder);
        }
        return new Sortierdaten(c.customType, reihenfolgeListe);
    }

    /**
     * Re-read the slots from the server's window ({@code updateLeapMenu}): which slot carries the head of which teammate - the first four
     * of the chosen order, as far as the server shows their head. At most ten times per second.
     */
    private static void aktualisieren(AbstractContainerMenu menu) {
        long jetzt = System.nanoTime();
        if (menu == letztesMenue && jetzt - letzteAktualisierung < AKTUALISIERUNG_NANOS) return;
        letztesMenue = menu;
        letzteAktualisierung = jetzt;

        Arrays.fill(PLAETZE, null);
        Map<String, Integer> koepfe = new HashMap<>();
        int ende = menu.slots.size() - 36;
        for (int i = 0; i < ende; i++) {
            ItemStack stueck = menu.slots.get(i).getItem();
            if (stueck.isEmpty() || !stueck.is(Items.PLAYER_HEAD)) continue;
            Matcher m = KOPFNAME.matcher(stueck.getHoverName().getString());
            if (m.find()) koepfe.put(m.group(1), i);
        }
        Sortierdaten daten = sortierDaten();
        List<SprungSpieler> sortiert = SprungSortierung.sortieren(SprungTeam.andere(), cfg().sorting, eigeneKlasse(), daten.typ(), daten.reihenfolge());
        for (int i = 0; i < PLAETZE.length && i < sortiert.size(); i++) {
            SprungSpieler spieler = sortiert.get(i);
            Integer slot = koepfe.get(spieler.name);
            if (slot != null) PLAETZE[i] = new Eintrag(slot, spieler);
        }
    }

    // ------------------------------------------------------------------ Drawing

    /** Draws the menu instead of the window (called by the hook after {@link #uebernimmt} has said yes) */
    public static void zeichnen(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int mausX, int mausY) {
        Minecraft client = Minecraft.getInstance();
        aktualisieren(screen.getMenu());
        int breite = client.getWindow().getGuiScaledWidth();
        int hoehe = client.getWindow().getGuiScaledHeight();

        boolean keiner = true;
        for (Eintrag e : PLAETZE) {
            if (e != null) {
                keiner = false;
                break;
            }
        }
        if (keiner) {
            g.pose().pushMatrix();
            g.pose().translate(breite / 2f, hoehe / 2f);
            g.pose().scale(4f, 4f);
            g.centeredText(client.font, KEINER, 0, 0, 0xFFAA0000);
            g.pose().popMatrix();
            return;
        }
        darstellung().zeichnen(g, client.font, breite, hoehe, mausX, mausY);
    }

    /** The colour of a box (ARGB without transparency): according to the settings and the state of the run */
    static int kastenFarbe(SprungSpieler spieler, boolean zeiger) {
        LeapMenuCategory c = cfg();
        boolean imKern = c.highlightInCore && kernOffen && imKern(spieler);
        return SprungFarben.kasten(zeiger, c.showLastDoorOpener, spieler == letzterTuerOeffner, c.tintDeadPlayers, spieler.tot, c.highlightInCore,
                kernOffen, imKern);
    }

    private static boolean imKern(SprungSpieler spieler) {
        AbstractClientPlayer p = entitaet(spieler.name);
        if (p == null) return false;
        return p.getX() >= KERN_KASTEN[0] && p.getX() < KERN_KASTEN[3]
                && p.getY() >= KERN_KASTEN[1] && p.getY() < KERN_KASTEN[4]
                && p.getZ() >= KERN_KASTEN[2] && p.getZ() < KERN_KASTEN[5];
    }

    private static AbstractClientPlayer entitaet(String name) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        for (AbstractClientPlayer p : client.level.players()) {
            if (name.equals(p.getName().getString())) return p;
        }
        return null;
    }

    // ------------------------------------------------------------------ Click and keys

    /**
     * A click in the window. If the menu applies, the click belongs to it (true): with "Left Click Only" other buttons do not leap, and a click next to
     * a box never hits a server slot underneath - in Noamm it would then pass through to the window after all.
     */
    public static boolean klick(AbstractContainerScreen<?> screen, int taste, double x, double y) {
        if (!uebernimmt(screen)) return false;
        if (!MouseButtons.isLeft(taste) && cfg().leftClickOnly) return true;
        Minecraft client = Minecraft.getInstance();
        Integer index = darstellung().index(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight(), x, y);
        if (index != null) springen(index);
        return true;
    }

    /**
     * A key in the window. After a click, the first key closes the window (it should not stay open if the server does not
     * close it); otherwise a key from the settings leaps to its player.
     *
     * @return true if the key has been consumed
     */
    public static boolean taste(AbstractContainerScreen<?> screen, int taste) {
        if (!uebernimmt(screen)) return false;
        Minecraft client = Minecraft.getInstance();
        if (geklickt) {
            geklickt = false;
            if (client.player != null) client.player.closeContainer();
            return false;
        }
        LeapMenuCategory c = cfg();
        if (!c.keybinds) return false;

        Integer index = null;
        if (c.keyMode == LeapKeyMode.CORNERS) {
            int platz = -1;
            for (int i = 0; i < 4; i++) {
                if (c.slotKey(i) == taste) {
                    platz = i;
                    break;
                }
            }
            if (platz != -1) index = darstellung() == SprungRad.INSTANZ ? SprungRad.tastenPlatz(platz) : Integer.valueOf(platz);
        } else {
            SprungKlasse klasse = null;
            for (int k = 0; k < 5; k++) {
                if (c.classKey(k) == taste) {
                    klasse = SprungKlasse.values()[k];
                    break;
                }
            }
            if (klasse != null) {
                for (int i = 0; i < PLAETZE.length; i++) {
                    if (PLAETZE[i] != null && PLAETZE[i].spieler().klasse == klasse) {
                        index = i;
                        break;
                    }
                }
            }
        }
        if (index == null) return false;
        springen(index);
        return true;
    }

    /** Leaps to the player in this slot: a click on their head in the server's window ({@code triggerLeap}) */
    private static void springen(int index) {
        Eintrag e = platz(index);
        Minecraft client = Minecraft.getInstance();
        if (e == null || client.player == null || client.gameMode == null) return;
        if (e.spieler().tot) {
            client.player.sendSystemMessage(Component.literal("LeapMenu >> ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(e.spieler().name + " is dead!").withStyle(ChatFormatting.RED)));
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.25f);
        client.gameMode.handleContainerInput(client.player.containerMenu.containerId, e.slot(), 0, ContainerInput.PICKUP, client.player);
        geklickt = true;
    }

    // ------------------------------------------------------------------ Chat

    /**
     * The menu's chat lines (without colour codes): the leap ("You have teleported to X!") writes to party chat and, if desired, hides the
     * players next to you; door, blood room and core record the state for the colours and the map.
     */
    public static void chat(String zeile) {
        if (zeile == null || !FeatureGate.leapMenu()) return;
        if (zeile.startsWith(SPRUNG) && zeile.endsWith("!")) {
            sprungGemeldet(zeile.substring(SPRUNG.length(), zeile.length() - 1));
            return;
        }
        if (!DungeonLauf.imDungeon()) return;
        Matcher tuer = TUER.matcher(zeile);
        if (tuer.matches()) {
            letzterTuerOeffner = SprungTeam.mitName(tuer.group(1));
        } else if (BLUTTUER.equals(zeile)) {
            // In Noamm "last door opener" ends once the blood room is discovered; here when the door is opened
            letzterTuerOeffner = null;
        } else if (WACHTER.matcher(zeile).matches()) {
            if (!blutOffen) blutOffen = true;
            letzterTuerOeffner = null;
        } else if (KERN.equals(zeile)) {
            Integer stockwerk = DungeonLauf.stockwerk();
            if (stockwerk != null && stockwerk == 7 && DungeonLauf.imBoss()) kernOffen = true;
        }
    }

    private static void sprungGemeldet(String name) {
        LeapMenuCategory c = cfg();
        Minecraft client = Minecraft.getInstance();
        if (c.announceLeap && client.getConnection() != null) {
            String text = c.leapMessage == null ? "" : c.leapMessage.replace("{name}", name);
            if (!text.isBlank()) com.shokiteufel.shokimod.handler.PartyChat.send(client.getConnection(), text);
        }
        if (c.hideAfterLeap) versteckenBis = System.currentTimeMillis() + (long) (c.hideTime * 1000L);
    }

    // ------------------------------------------------------------------ Hiding after the leap

    /** Is the hiding still running? A single comparison, asked per figure by the hook into the rendering */
    public static boolean versteckenAktiv() {
        long bis = versteckenBis;
        return bis != 0L && System.currentTimeMillis() <= bis;
    }

    /** Should this figure not be drawn after the leap: a teammate, at most two blocks away from you */
    public static boolean versteckt(Player figur) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || figur == client.player) return false;
        if (figur.distanceToSqr(client.player) > 4) return false;
        String name = figur.getName().getString();
        for (SprungSpieler s : SprungTeam.alle()) {
            if (s.name.equals(name) && !name.equals(client.player.getName().getString())) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Errors

    /** Has the menu thrown an error? Then the server's window applies again until the end of the dungeon */
    private static boolean gestoert;

    /**
     * An error in the menu (drawing, click, key): into the log, a notice in chat - and the menu is off for the rest of the run, the server's
     * window works again. The hook sits in a window that everyone opens; a crash there would be worse than a missing menu.
     */
    public static void gestoert(String wo, RuntimeException e) {
        if (gestoert) return;
        gestoert = true;
        com.shokiteufel.shokimod.ShokiMod.LOGGER.warn("[LeapMenu] error while {}: the normal leap menu is shown for the rest of this run", wo, e);
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] The leap menu hit an error (" + e + ") - the normal menu is shown until you leave the dungeon.")
                    .withStyle(ChatFormatting.RED));
        }
    }

    // ------------------------------------------------------------------ Reset

    /** The dungeon is over (or you have left it): everything the run remembered is forgotten */
    static void dungeonVorbei() {
        gestoert = false;
        Arrays.fill(PLAETZE, null);
        blutOffen = false;
        kernOffen = false;
        letzterTuerOeffner = null;
        bildschirm = null;
        istSprung = false;
        geklickt = false;
        letztesMenue = null;
    }
}
