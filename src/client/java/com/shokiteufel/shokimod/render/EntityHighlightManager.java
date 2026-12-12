package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.CustomMob;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.HideyhoTarget;
import com.shokiteufel.shokimod.data.MobVisual;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.PestTarget;
import com.shokiteufel.shokimod.data.RunicGhostTarget;
import com.shokiteufel.shokimod.data.SlayerBossTarget;
import com.shokiteufel.shokimod.data.SlayerMinibossTarget;
import com.shokiteufel.shokimod.data.SlayerMobKind;
import com.shokiteufel.shokimod.data.SlayerOwnBoss;
import com.shokiteufel.shokimod.data.SparklingTarget;
import com.shokiteufel.shokimod.data.StarMobTarget;
import com.shokiteufel.shokimod.data.SvenT5;
import com.shokiteufel.shokimod.handler.SlayerBossSpawn;
import com.shokiteufel.shokimod.util.CustomMobDebug;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sucht jeden Tick die Mobs heraus, die markiert werden sollen, und legt das Ergebnis
 * für die drei Anzeigen ab: Glow (über die Mixins), Tracer und Namensschild.
 *
 * Gesucht wird zweierlei: selbst hinzugefügte Mobs - nach Name oder nach Entity-Typ -
 * und seltene Critter am Präfix "Sparkling".
 */
public class EntityHighlightManager {

    /** Grenze zwischen den vier Safari-Biomen. Sie liegen kreuzförmig um diesen Punkt */
    private static final double SAFARI_CENTER_X = -50.0;
    private static final double SAFARI_CENTER_Z = 0.0;

    // Display position for Display (item/block display) entities.
    // A Display's origin is its visual center, so no offset from the feet is needed
    private static final double DISPLAY_ANCHOR = 0.0;
    // Radius (blocks) for searching for the body from a name tag
    private static final double NAMETAG_SEARCH_RADIUS = 4.0;
    // An armor stand wearing a skull has its visual at the head, not at the feet.
    // Height from the feet (blocks) used to move the display there
    private static final double HEAD_STAND_ANCHOR = 1.7;
    private static final double SMALL_HEAD_STAND_ANCHOR = 0.85;

    /** Alles, was gerade leuchten soll. Die Mixins fragen genau diese Menge ab */
    public static final Set<Entity> highlightedEntities = new HashSet<>();

    /** Leuchtfarbe je Mob. Gleiche Art kann je Eintrag eine andere Farbe haben */
    public static final Map<Entity, Integer> customGlowColors = new HashMap<>();

    /** Namensschild-Text je Mob */
    public static final Map<Entity, String> nameplateEntities = new LinkedHashMap<>();

    /** Tracer-Ziele mit ihrer Linienfarbe */
    public static final Map<Entity, Integer> tracerEntities = new LinkedHashMap<>();

    /** Kasten-Ziele mit ihrer Linienfarbe - die zweite Hervorhebung */
    public static final Map<Entity, Integer> boxedEntities = new LinkedHashMap<>();

    /** Aufhängehöhe, wenn die Trefferbox nicht zum Aussehen passt */
    public static final Map<Entity, Double> renderAnchors = new HashMap<>();

    /**
     * Armor Stands, deren Umriss auf den Kopf begrenzt werden soll.
     * Ohne das umreißt der Glow auch Arme, Rumpf und Beine, die gar nicht zu sehen sind.
     */
    public static final Set<Entity> headOnlyGlowEntities = new HashSet<>();

    // Je Art nur die nächste Linie, sofern nicht "All" eingestellt ist
    private static final Map<Object, Entity> tracerNearest = new HashMap<>();

    /**
     * Sichtbare Mobs werden jeden Tick neu bestimmt.
     * Armor Stands und Displays lassen sich nicht am Typ erkennen, deshalb diese Merkliste.
     */
    private static final Set<Entity> rebuiltVisuals = new HashSet<>();

    /** Damit ein Mob nicht zusätzlich über seinen Typ ein zweites Mal erfasst wird */
    private static final Set<Entity> nametagClaimedEntities = new HashSet<>();
    /** Die Körper, die in diesem Durchgang schon zu einem Pest gehören - zwei Namensschilder dicht beieinander teilen sich keinen */
    private static final Set<Entity> pestClaimed = new HashSet<>();
    /** Die Modelle (Armor Stands mit Kopf, Displays), die in diesem Durchgang schon einen Pest tragen - dicht beieinander teilen sich zwei Pests keins */
    private static final Set<Entity> pestModelClaimed = new HashSet<>();
    private static final Set<Integer> pestLogged = new HashSet<>();
    /** Die Pests, die außerhalb des eigenen Plots standen und deshalb nicht markiert wurden - einmal je Pest im Protokoll */
    private static final Set<Integer> pestSkipped = new HashSet<>();
    private static final int PEST_LOG_MAX = 60;
    /** So weit (Blöcke, in jede Richtung) um das Namensschild wird nach dem Körper des Pests gesucht */
    private static final double PEST_SEARCH_RADIUS = 3.0;

    private static int debugNamedCount = 0;
    /** Die Prüfung "steht man im Dungeon?" läuft zweimal je Sekunde, nicht in jedem Tick */
    private static int starTicks = 0;
    private static int debugMatchCount = 0;

    /**
     * Der Mob zu einer Zeile "Spawned by" oder einem Namensschild: wie viele Kennungen davor er angelegt sein darf.
     *
     * Hypixel legt den Mob und gleich danach seine Namensschilder an. SkyHanni rechnet mit der zweiten
     * Zeile hinter dem ersten Namensschild; ob es immer genau so viele sind, ist nicht gesichert, und bei
     * der Tarantel sitzt noch eine Höhlenspinne dazwischen. Deshalb wird ein Stück weiter zurück gesucht.
     */
    private static final int SLAYER_ID_SPAN = 6;
    private static final double SLAYER_NEAR_SQR = 16.0;
    private static final double SLAYER_NEAR_Y = 5.0;
    /**
     * Der Mob, der kurz vor dem Schild angelegt ist, darf weiter weg stehen: Stand und Mob laufen auseinander, wenn der
     * Boss springt (im Log stand das Schild einmal vier Blöcke neben seinem Mob).
     */
    private static final double SLAYER_FAR_SQR = 100.0;
    private static final double SLAYER_FAR_Y = 8.0;
    /** Gesetzt von slayerBody: Der Mob zu diesem Schild ist gerade gestorben - "kein Mob" ist dann zu erwarten, kein Fehler */
    private static boolean bodyDied = false;
    /**
     * Wie ein Kandidat für den Mob bewertet wird - je kleiner, desto besser. Die Strafen stehen vor der Nähe:
     * Eine falsche Art ist das stärkste Zeichen gegen einen Mob (ein Huhn neben dem Revenant), dann kommt eine
     * Kennung weit vor dem Schild, dann ein Mob, der als unsichtbar gilt. Unsichtbar zählt nur wenig: Hypixel
     * baut manche Mobs unsichtbar und mit Rüstung, SkyHanni und Skyblocker nehmen sie trotzdem.
     */
    private static final double SLAYER_WRONG_KIND = 10_000.0;
    private static final double SLAYER_NOT_ADJACENT = 5_000.0;
    private static final double SLAYER_INVISIBLE = 2_500.0;
    /** Wie oft das Log höchstens aufzählt, was um ein Schild herum steht; danach genügt die eine Zeile */
    private static final int SLAYER_DUMP_MAX = 12;
    private static final int SLAYER_DUMP_LINES = 24;
    private static int slayerDumps = 0;
    /* Die Namen der Slayer-Bosse stehen in SlayerBossTarget.isBossName (dort ohne Spiel prüfbar) */
    /**
     * Wofür schon ins Log geschrieben wurde: je Zeile und Mob einmal, nicht jeden Tick.
     * Zwei eigene Zeilen gleichzeitig kommen vor; mit nur dem letzten Paar im Gedächtnis
     * würde das Log dann bei jedem Tick füllen. Die Menge bleibt klein und wird geleert.
     */
    private static final Set<Long> slayerLogged = new HashSet<>();
    private static final int SLAYER_LOGGED_MAX = 64;
    /** Dasselbe für die Minibosse: je Namensschild und Mob einmal */
    private static final Set<Long> minibossLogged = new HashSet<>();

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(EntityHighlightManager::updateHighlights);
    }

    /** Liegt aus einem früheren Tick noch etwas herum, das aufgeräumt werden muss? */
    private static boolean nothingHeld() {
        return highlightedEntities.isEmpty() && customGlowColors.isEmpty()
                && nameplateEntities.isEmpty() && tracerEntities.isEmpty()
                && renderAnchors.isEmpty() && headOnlyGlowEntities.isEmpty()
                && rebuiltVisuals.isEmpty() && nametagClaimedEntities.isEmpty()
                && tracerNearest.isEmpty() && boxedEntities.isEmpty();
    }

    private static void updateHighlights(Minecraft client) {
        // Ist nichts eingestellt und liegt auch nichts mehr herum, endet der Tick hier -
        // ohne jede Sammlung anzufassen. Erst wenn wieder etwas markiert werden soll,
        // fällt überhaupt Arbeit an
        // Die Fehlersuche ist selbst eine Funktion: ist sie an, darf sie melden, dass
        // gerade nichts eingestellt ist - sonst schwiege genau der Fall, den man sucht
        // Dojo > Discipline helper: läuft nur im Test, schreibt aber in dieselben Mengen - darum hier mit gefragt
        boolean wanted = FeatureGate.mobMarkers() || com.shokiteufel.shokimod.handler.DojoDiscipline.active() || com.shokiteufel.shokimod.handler.DojoForce.active() || com.shokiteufel.shokimod.handler.DojoControl.active() || com.shokiteufel.shokimod.handler.DojoTenacity.active() || com.shokiteufel.shokimod.handler.DojoStamina.active();
        if (!wanted && nothingHeld() && !CustomMobDebug.enabled()) return;

        customGlowColors.clear();
        nameplateEntities.clear();
        // Visual entities that cannot be removed by type are rebuilt every tick
        highlightedEntities.removeAll(rebuiltVisuals);
        rebuiltVisuals.clear();
        nametagClaimedEntities.clear();
        pestClaimed.clear();
        pestModelClaimed.clear();
        renderAnchors.clear();
        headOnlyGlowEntities.clear();
        tracerEntities.clear();
        tracerNearest.clear();
        boxedEntities.clear();

        if (CustomMobDebug.enabled()) {
            List<CustomMob> customs = ModConfig.INSTANCE.mobVisuals.customTargets;
            // Die Regeln gehören zur Übersicht darüber und werden nur mit ihr
            // geschrieben. Sonst stehen sie in jedem Durchgang da - bei sechs Regeln
            // und mehreren Durchgängen je Sekunde ist das Log danach unlesbar, und
            // genau das ist passiert
            boolean geschrieben = CustomMobDebug.summary(customs.size(), debugNamedCount,
                    debugMatchCount, highlightedEntities.size(),
                    ModConfig.INSTANCE.mobVisuals.enableHighlight);
            if (geschrieben) {
                for (CustomMob c : customs) {
                    CustomMobDebug.rule(c.pattern, c.enabled, c.anyEnabled(), c.highlight(),
                            customs.contains(c));
                }
            }
        }
        debugNamedCount = 0;
        debugMatchCount = 0;

        if (!wanted || client.level == null || client.player == null) {
            highlightedEntities.clear();
            return;
        }

        // Dojo: die Zombies zum Schwert in der Hand (vor allen Früh-Enden unten)
        com.shokiteufel.shokimod.handler.DojoDiscipline.mark(client);
        com.shokiteufel.shokimod.handler.DojoForce.mark(client);
        // Dojo > Control helper: alle drei Ticks messen, wohin das Skelett läuft
        com.shokiteufel.shokimod.handler.DojoControl.tick(client);
        // Dojo > Tenacity helper: die Bahnen der Feuerbälle jeden Tick neu berechnen
        com.shokiteufel.shokimod.handler.DojoTenacity.tick(client);
        // Dojo > Stamina helper: alle drei Ticks die Wände und ihre Löcher suchen
        com.shokiteufel.shokimod.handler.DojoStamina.tick(client);

        // Die Stern-Mobs im Dungeon: ob man dort steht, kommt aus der Tab-Liste und der Seitenleiste und wird zweimal je Sekunde gelesen
        if (StarMobTarget.enabled() && ++starTicks >= 10) {
            starTicks = 0;
            StarMobTarget.setInDungeon(com.shokiteufel.shokimod.handler.HidePlayers.detectDungeon(
                    com.shokiteufel.shokimod.scanner.TabListScanner.lastLines(),
                    com.shokiteufel.shokimod.util.ScoreboardUtils.getSidebarLines(client)));
        } else if (!StarMobTarget.enabled()) {
            StarMobTarget.setInDungeon(false);
        }

        // Ein Durchgang für beide Fragen, ohne Stream und ohne Lambda: diese Schleife
        // läuft jeden Tick, und jede Allokation darin wäre eine je Tick
        boolean scanCustom = false;
        boolean scanCustomType = false;
        List<CustomMob> targets = ModConfig.INSTANCE.mobVisuals.customTargets;
        for (int i = 0; i < targets.size(); i++) {
            CustomMob mob = targets.get(i);
            if (mob == null || !mob.isUsable() || !mob.anyEnabled()) continue;
            scanCustom = true;
            // Type-based rules target mobs without names, so they must run outside the name filter
            if (!mob.isNameMode()) {
                scanCustomType = true;
                break;
            }
        }
        // Rare individuals have a prefixed name, so they can be picked up inside the name loop
        boolean scanSparkling = SparklingTarget.INSTANCE.anyEnabled();
        boolean scanHideyho = HideyhoTarget.enabled();
        // Die Pests im Garden: nur dort, mit eigenen Schaltern
        boolean scanPests = PestTarget.scanning();
        boolean scanStars = StarMobTarget.scanning();
        if (scanStars) {
            com.shokiteufel.shokimod.util.DungeonLog.zaehlen(com.shokiteufel.shokimod.util.DungeonLog.Zaehler.STERN_MOBS);
            starClaimed.clear();
        }
        // "Only in my room": der Raum, in dem man steht, einmal je Durchgang; null (nicht bekannt) heißt: alle Stern-Mobs zeigen
        boolean nurRaum = scanStars && StarMobTarget.onlyCurrentRoom();
        java.util.List<Integer> meinRaum = nurRaum
                ? com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.raumPlaetzeAn(client.player.getX(), client.player.getZ()) : null;
        // Die Runic Ghosts der Mist: Creeper ohne Namen, erkannt am Leben (kein Namensschild zum Suchen)
        boolean scanRunic = RunicGhostTarget.scanning();
        if (!scanRunic && !runicSeen.isEmpty()) runicSeen.clear();
        // Der eigene Slayer-Boss: nur in SkyBlock und nur mit dem Schalter. Der eigene Name einmal je Tick
        boolean skyblock = GameState.Server.isSkyblock();
        boolean scanSlayer = SlayerBossTarget.scanning() && skyblock;
        boolean scanMiniboss = SlayerMinibossTarget.scanning() && skyblock;
        String ownName = scanSlayer && client.getUser() != null ? client.getUser().getName() : null;
        // Sven Stufe V: Was über seine Sichtbarkeit gemerkt ist, gilt nur für den laufenden Kampf
        if (!scanSlayer || !SlayerBossSpawn.bossPhase(client)) SvenT5.reset();

        if (!scanCustom && !scanSparkling && !scanHideyho && !scanSlayer && !scanMiniboss && !scanPests && !scanStars && !scanRunic) return;

        if (scanRunic) markRunicGhosts(client);
        if (scanStars) {
            long sternMessung = com.shokiteufel.shokimod.util.DungeonLog.beginn();
            markStarExtras(client, nurRaum, meinRaum);
            com.shokiteufel.shokimod.util.DungeonLog.ende(com.shokiteufel.shokimod.util.DungeonLog.Zeit.STERN_ARBEIT, sternMessung);
        }

        if (scanCustomType) {
            for (Entity entity : client.level.entitiesForRendering()) {
                for (CustomMob custom : ModConfig.INSTANCE.mobVisuals.customTargets) {
                    if (custom.isNameMode() || !custom.isUsable() || !custom.anyEnabled()) continue;
                    if (!custom.matchesType(entity)) continue;

                    // An invisible individual is a hitbox. Switch to the stand or Display that provides the visual
                    Entity visual = entity;
                    if (entity.isInvisible()) {
                        Entity companion = nametagVisual(client, entity);
                        if (companion != null) visual = companion;
                    }
                    CustomMobDebug.typeMatched(custom.label(), entity, visual);

                    // Glowing something invisible shows nothing, so skip the Glow only in that case
                    if (custom.highlight() && !visual.isInvisible()) {
                        registerHighlight(visual, custom);
                        CustomMobDebug.registered(custom.label(), visual, custom.glowColorRGB());
                    }
                    registerTracer(visual, custom);
                    registerBox(visual, custom);
                    if (custom.nameplate()) {
                        nameplateEntities.put(visual, nameplateLabel(custom, custom.plainLabel()));
                    }
                    break;
                }
            }
        }

        // Die Pest-Namen dieses Durchgangs: welcher Körper zu welchem Namen gehört, lässt sich erst sagen, wenn alle da sind
        List<PestName> pestNames = null;
        // Ebenso die Schilder der Slayer-Bosse: welcher der eigene ist, lässt sich erst sagen, wenn alle da sind
        List<Entity> bossTags = null;
        for (Entity entity : client.level.entitiesForRendering()) {
            Component customName = entity.getCustomName();
            if (customName == null) continue;
            String nameStr = customName.getString();
            debugNamedCount++;

            if (scanSlayer && entity instanceof ArmorStand && isBossName(nameStr)) {
                if (bossTags == null) bossTags = new ArrayList<>();
                bossTags.add(entity);
            }
            // Die Slayer-Minibosse: das Namensschild nennt sie, der Mob steht daneben - er gehört niemandem
            if (scanMiniboss && entity instanceof ArmorStand
                    && (SlayerMinibossTarget.matches(nameStr) || SlayerMinibossTarget.isLabel(nameStr))) {
                markSlayerMiniboss(client, entity, nameStr);
            }

            // Die Pests im Garden: jeder bekommt Umriss und Linie
            if (scanPests && PestTarget.isPest(nameStr)) {
                if (PestTarget.inRange(client.player.getX(), client.player.getZ(), entity.getX(), entity.getZ())) {
                    if (pestNames == null) pestNames = new ArrayList<>();
                    pestNames.add(new PestName(entity, nameStr));
                } else if (pestSkipped.size() < PEST_LOG_MAX && pestSkipped.add(entity.getId())) {
                    // Einmal je Pest: sonst fragt man sich auf Hypixel, warum einer fehlt
                    com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Pests] {} ({} #{}) at {} {} not marked: not on your plot (you are at {} {})",
                            PestTarget.displayName(nameStr), entity.getType().getDescriptionId(), entity.getId(), (int) entity.getX(),
                            (int) entity.getZ(), (int) client.player.getX(), (int) client.player.getZ());
                }
            }

            // Sparkling (rare individual). Checked by both the prefix and the species name after it
            if (scanSparkling && SparklingTarget.isSparkling(nameStr)) {
                SparklingTarget target = SparklingTarget.INSTANCE;
                Entity visualTarget = customVisual(client, entity);
                Entity visual = visualTarget != null ? visualTarget : entity;
                if (visualTarget != null) {
                    nametagClaimedEntities.add(visualTarget);
                    if (target.highlight()) registerHighlight(visualTarget, target);
                }
                registerTracer(visual, target);
                registerBox(visual, target);
                if (target.nameplate()) {
                    nameplateEntities.put(visual,
                            nameplateLabel(target, SparklingTarget.displayName(nameStr)));
                }
                // Einmalige Einblendung. Die Entprellung steckt in ShinyAlert
                ShinyAlert.onSighting(entity, SparklingTarget.displayName(nameStr), visualTarget);
            }

            // Der Hideyho-Finder: Umriss und Linie zum nächsten, sonst nichts
            if (scanHideyho && HideyhoTarget.isHideyho(nameStr)) {
                HideyhoTarget target = HideyhoTarget.INSTANCE;
                Entity visualTarget = customVisual(client, entity);
                Entity visual = visualTarget != null ? visualTarget : entity;
                if (visualTarget != null) {
                    nametagClaimedEntities.add(visualTarget);
                    if (target.highlight()) registerHighlight(visualTarget, target);
                }
                registerTracer(visual, target);
                registerBox(visual, target);
            }

            // Die Stern-Mobs im Dungeon: das Schild mit dem Sternchen, darunter steht der Mob. Umriss durch die Wände, auf Wunsch Linie und Kasten
            if (scanStars && entity instanceof ArmorStand && StarMobTarget.isStarTag(nameStr)) {
                long sternMessung = com.shokiteufel.shokimod.util.DungeonLog.beginn();
                Entity visualTarget = starBody(client, entity, nameStr);
                com.shokiteufel.shokimod.util.DungeonLog.ende(com.shokiteufel.shokimod.util.DungeonLog.Zeit.STERN_ARBEIT, sternMessung);
                Entity visual = visualTarget != null ? visualTarget : entity;
                // Ein Enderman unter dem Schild ist ein Fel: eigene Farbe (bei Noamm rosa)
                MobVisual target = visualTarget != null && visualTarget.getType().getDescriptionId().equals("entity.minecraft.enderman")
                        ? StarMobTarget.FEL : StarMobTarget.INSTANCE;
                if (visualTarget != null) {
                    nametagClaimedEntities.add(visualTarget);
                }
                // Mit der Raum-Regel nur die Mobs im Raum, in dem man steht (den Körper des Mobs fragen, nicht das Schild)
                if (!nurRaum || com.shokiteufel.shokimod.dungeonkarte.RaumRegel.erlaubt(meinRaum, visual.getX(), visual.getZ())) {
                    if (visualTarget != null && target.highlight()) registerHighlight(visualTarget, target);
                    registerTracer(visual, target);
                    registerBox(visual, target);
                }
            }

            // Mobs the user added via Customize. Not limited to an area, so checked every time.
            // The health display keeps changing, so match by partial match on the name normalized at save time
            // Der Name wird für alle Regeln einmal aufbereitet (und nur, wenn überhaupt eine Namensregel fragt), nicht je Regel neu
            String hay = null;
            for (CustomMob custom : ModConfig.INSTANCE.mobVisuals.customTargets) {
                if (!custom.isUsable()) continue;
                if (!custom.anyEnabled()) continue;
                if (!custom.isNameMode()) continue;
                if (hay == null) hay = CustomMob.haystack(nameStr);
                if (!custom.matchesNormalized(hay)) continue;
                debugMatchCount++;
                CustomMobDebug.matched(CustomMob.normalize(custom.pattern), CustomMob.normalize(nameStr), entity);

                // Hypixel keeps the name tag on a separate armor stand, so look for the body below it
                Entity visualTarget = customVisual(client, entity);
                CustomMobDebug.resolved(custom.pattern, entity, visualTarget);
                // If no body is found, target the name tag itself,
                // so that the Tracer and nameplate, which only need coordinates, are still shown
                Entity visual = visualTarget != null ? visualTarget : entity;
                if (visualTarget != null) {
                    nametagClaimedEntities.add(visualTarget);
                    if (custom.highlight()) {
                        registerHighlight(visualTarget, custom);
                        CustomMobDebug.registered(custom.pattern, visualTarget, custom.glowColorRGB());
                    }
                }
                registerTracer(visual, custom);
                registerBox(visual, custom);
                if (custom.nameplate()) {
                    nameplateEntities.put(visual, nameplateLabel(custom, custom.plainLabel()));
                }
                break;
            }
        }

        if (pestNames != null) markPests(client, pestNames);
        if (scanSlayer) markOwnSlayerBoss(client, bossTags == null ? List.of() : bossTags, ownName);
    }

    /**
     * Der Körper eines Stern-Mobs. Hypixel legt ihn unmittelbar vor seinem Namensschild an: Entity-ID des Schilds minus 1, beim
     * Withermancer minus 3 (dazwischen stehen die Wither-Schädel, die er schiesst). Im Mitschnitt vom 09.11. stimmte das bei allen
     * 46 Schildern (27 Zombies, 9 Skelette, 8 Spieler-NPCs, 1 Enderman, 1 Withermancer). Findet sich dort nichts Brauchbares, wird wie bei
     * den anderen Markierungen in der Nähe gesucht.
     */
    private static Entity starBody(Minecraft client, Entity nameTag, String name) {
        Entity byId = client.level.getEntity(nameTag.getId() - StarMobTarget.bodyIdOffset(name));
        if (byId != null && !(byId instanceof ArmorStand) && byId != client.player && starClaimed.add(byId.getId())) return byId;
        // Wie bei Noamm (checkStarMob): sonst im Kasten des Schilds, einen Block nach unten verschoben, der erste Körper, den noch kein Schild hat -
        // kein Rüstungsständer, keine Erfahrungskugel; ein Spieler nur, wenn er sichtbar ist und eine NPC-Kennung (Version 2) hat; kein Wither, kein Pfeil
        AABB kasten = nameTag.getBoundingBox().move(0.0, -1.0, 0.0);
        List<Entity> kandidaten = client.level.getEntities(nameTag, kasten, e -> !(e instanceof ArmorStand) && !(e instanceof ExperienceOrb));
        for (int i = 0, n = kandidaten.size(); i < n; i++) {
            Entity e = kandidaten.get(i);
            if (starClaimed.contains(e.getId())) continue;
            boolean gilt;
            if (e instanceof Player p) {
                gilt = !p.isInvisible() && p.getUUID().version() == 2 && p != client.player;
            } else if (e instanceof WitherBoss) {
                gilt = false;
            } else {
                String art = e.getType().getDescriptionId();
                gilt = !(art.equals("entity.minecraft.arrow") || art.equals("entity.minecraft.spectral_arrow") || art.equals("entity.minecraft.trident"));
            }
            if (gilt) {
                starClaimed.add(e.getId());
                return e;
            }
        }
        return null;
    }

    /** Die Körper, die in diesem Durchgang schon ein Stern-Schild bekommen haben (Noamm: {@code starMobs}) - zwei Schilder teilen sich keinen Mob */
    private static final Set<Integer> starClaimed = new HashSet<>();

    /**
     * Stern-Mobs ohne Schild und die Fledermäuse (NoammAddons, {@code StarMobESP}): Spieler-Figuren, deren Name in der Spielerliste Shadow
     * Assassin, Lost Adventurer, Diamond Guy oder King Midas lautet, sind immer Stern-Mobs - sie tragen kein Sternchen-Schild; Umriss auch dann, wenn
     * sie unsichtbar sind (der Shadow Assassin ist es). Ausnahme: die Räume, in denen diese Namen nur Figuren am Rand sind. Dazu auf Wunsch die
     * Fledermäuse des Dungeons (Leben 100, 200, 400, 800). Mit "Only in my room" nur die Figuren des eigenen Raums.
     */
    private static void markStarExtras(Minecraft client, boolean nurRaum, List<Integer> meinRaum) {
        boolean fledermaeuse = StarMobTarget.highlightBats();
        net.minecraft.client.multiplayer.ClientPacketListener verbindung = client.getConnection();
        StarMobTarget stern = StarMobTarget.INSTANCE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof Player spieler) {
                if (spieler == client.player || verbindung == null) continue;
                net.minecraft.client.multiplayer.PlayerInfo info = verbindung.getPlayerInfo(spieler.getUUID());
                if (info == null || !StarMobTarget.isNamedStar(info.getProfile().name())) continue;
                if (!StarMobTarget.raumErlaubt(com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.raumNameAn(spieler.getX(), spieler.getZ()), spieler.getY())) continue;
                if (nurRaum && !com.shokiteufel.shokimod.dungeonkarte.RaumRegel.erlaubt(meinRaum, spieler.getX(), spieler.getZ())) continue;
                if (stern.highlight()) registerHighlight(spieler, stern);
                registerTracer(spieler, stern);
                registerBox(spieler, stern);
            } else if (fledermaeuse && entity instanceof LivingEntity tier && entity.getType().getDescriptionId().equals("entity.minecraft.bat")
                    && StarMobTarget.isDungeonBatHealth(tier.getMaxHealth())) {
                registerHighlight(entity, StarMobTarget.BAT);
            }
        }
    }

    /**
     * Die Ghosts der Mist, die als Runic gelten: Creeper ohne Namen, die mehr Leben gezeigt haben als ein gewöhnlicher. Gemerkt wird der Mob
     * selbst (nicht seine ID, die in einer anderen Welt wieder vergeben wird): Wer einmal so viel Leben hatte, bleibt markiert, auch wenn man
     * ihn danach unter die Grenze schlägt.
     */
    private static final Set<Entity> runicSeen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static void markRunicGhosts(Minecraft client) {
        RunicGhostTarget target = RunicGhostTarget.INSTANCE;
        if (!runicSeen.isEmpty()) runicSeen.removeIf(Entity::isRemoved);
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!RunicGhostTarget.isGhostBody(entity.getType().getDescriptionId())) continue;
            if (!runicSeen.contains(entity)) {
                if (!(entity instanceof LivingEntity living) || !RunicGhostTarget.isRunicHealth(living.getHealth())) continue;
                runicSeen.add(entity);
                // Einmal je Mob: auf Hypixel hat sich die Deutung (Leben über 1,5 Mio. = Runic) noch nicht an einem echten bestätigt
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Mist] Runic ghost? {} #{} at {} {} {} with health {}",
                        entity.getType().getDescriptionId(), entity.getId(), (int) entity.getX(), (int) entity.getY(), (int) entity.getZ(),
                        living.getHealth());
            }
            // Auch unsichtbare Ghosts bekommen den Umriss: Hypixel macht sie unsichtbar (Flag + Effekt), und der Vanilla-Umriss zeichnet ein
            // leuchtendes Wesen auch dann, wenn sein Körper nicht gezeichnet wird - gerade deshalb sind sie sonst kaum zu finden
            if (target.highlight()) registerHighlight(entity, target);
            registerTracer(entity, target);
            registerBox(entity, target);
        }
    }

    /** Ist das ein Silverfisch oder eine Fledermaus - die beiden Körper, die Pests im Garden haben (so führt SkyHanni sie) */
    private static boolean isInsect(Entity entity) {
        String type = entity.getType().getDescriptionId();
        return type.equals("entity.minecraft.silverfish") || type.equals("entity.minecraft.bat");
    }

    /**
     * Der Umriss eines Pests - auf dem, was man sieht.
     *
     * Hypixel baut das Aussehen eines Mobs oft aus einem eigenen Modell (ein Armor Stand mit Kopf, oder ein Display) und lässt den eigentlichen Mob,
     * hier den Silverfisch oder die Fledermaus, unsichtbar als Trefferfläche darunter stehen. Ein Umriss auf dieser Trefferfläche zeigt den
     * Silverfisch mitten im Modell - das ist es nicht, was man sehen will (so macht es auch die Mob-Liste: nametagVisual). Ist der Körper
     * unsichtbar, bekommt darum das Modell den Umriss; findet sich keins, gibt es keinen Umriss, Linie und Kasten bleiben. Ein sichtbarer Körper
     * trägt seinen Umriss selbst.
     */
    private static void highlightPest(Minecraft client, Entity body, PestTarget target) {
        if (!target.highlight()) return;
        if (!body.isInvisible()) {
            registerHighlight(body, target);
            return;
        }
        Entity model = pestModel(client, body);
        if (model != null) {
            pestModelClaimed.add(model);
            registerHighlight(model, target);
        }
        if (pestLogged.size() < PEST_LOG_MAX && pestLogged.add(-body.getId() - 1)) {
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Pests] {} #{} is invisible: outline on {}", body.getType().getDescriptionId(), body.getId(),
                    model == null ? "nothing (no model found within " + (int) PEST_SEARCH_RADIUS + " blocks)"
                            : model.getType().getDescriptionId() + " #" + model.getId());
        }
    }

    /**
     * Das sichtbare Modell zu einem unsichtbaren Pest-Körper: der nächste Armor Stand mit einem Gegenstand auf dem Kopf (die Pests sind
     * Kopf-Modelle), sonst ein Display. Den Namens-Armor-Stand trägt kein Kopf - er kommt nicht in Frage. Ein Modell, das schon einem anderen
     * Pest gehört, auch nicht.
     */
    private static Entity pestModel(Minecraft client, Entity body) {
        AABB box = body.getBoundingBox().inflate(PEST_SEARCH_RADIUS);
        Entity stand = headStandUnderNameTag(client.level.getEntitiesOfClass(ArmorStand.class, box,
                s -> !s.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && !pestModelClaimed.contains(s)), body);
        if (stand != null) return stand;
        return headStandUnderNameTag(client.level.getEntitiesOfClass(Display.class, box, d -> !pestModelClaimed.contains(d)), body);
    }

    /** Ein Name aus dem Garden, der einem Pest gehören könnte: das Entity, das ihn trägt, und sein Text */
    private record PestName(Entity named, String rawName) {
    }

    /** Ein möglicher Körper zu einem Namen, mit dem Abstand zwischen beiden (im Quadrat) */
    private record PestPairing(PestName name, LivingEntity body, double distanceSq) {
    }

    /**
     * Markiert die Pests im Garden: Umriss auf ihrem Körper, eine Linie zu jedem - und zwar zu jedem, nicht nur zum nächsten.
     *
     * Zu einem Pest gehört immer ein Körper, ein Silverfisch oder eine Fledermaus (so führt SkyHanni sie). Das unterscheidet ihn von allem
     * anderen, das denselben Namen trägt: Das eigene Pet "Mosquito" ist ein Armor Stand mit Kopf und einem Schild gleichen Namens, aber ohne
     * Silverfisch darunter. Bis 2.1.3 galt ein Name ohne Körper als "besser eine Linie als keine" - und das Pet bekam Linie und Namensschild.
     * Jetzt wird ohne Körper in der Nähe nichts markiert (und einmal je Schild ins Protokoll geschrieben).
     *
     * Der Name steht entweder am Körper selbst oder an einem Armor Stand über ihm (Hypixels übliche Art, einen Namen zu schreiben). Bei den
     * Armor Stands bekommt jeder Name den nächsten freien Körper, die dichtesten Paare zuerst: Steht ein Pet neben einem echten Pest, gehört
     * der Silverfisch dem Schild, das ihm am nächsten ist, und nicht dem, das zufällig zuerst an die Reihe kommt.
     */
    private static void markPests(Minecraft client, List<PestName> names) {
        Set<Entity> marked = new HashSet<>();
        List<PestPairing> pairs = new ArrayList<>();
        for (PestName pest : names) {
            Entity named = pest.named();
            if (named instanceof LivingEntity && !(named instanceof ArmorStand) && !(named instanceof Player)) {
                // Der Mob trägt den Namen selbst: er ist der Körper - wenn er ein Silverfisch oder eine Fledermaus ist
                if (isInsect(named)) {
                    markPest(client, named, named, pest.rawName());
                    marked.add(named);
                }
                continue;
            }
            AABB box = named.getBoundingBox().inflate(PEST_SEARCH_RADIUS);
            for (LivingEntity body : client.level.getEntitiesOfClass(LivingEntity.class, box, EntityHighlightManager::isInsect)) {
                pairs.add(new PestPairing(pest, body, body.distanceToSqr(named)));
            }
        }

        pairs.sort(Comparator.comparingDouble(PestPairing::distanceSq));
        for (PestPairing pair : pairs) {
            Entity named = pair.name().named();
            if (marked.contains(named) || pestClaimed.contains(pair.body())) continue;
            marked.add(named);
            markPest(client, named, pair.body(), pair.name().rawName());
        }

        for (PestName pest : names) {
            if (marked.contains(pest.named())) continue;
            Entity named = pest.named();
            // Einmal je Schild: sonst fragt man sich auf Hypixel, warum eines fehlt - und ob es ein Pet war
            if (pestSkipped.size() < PEST_LOG_MAX && pestSkipped.add(-named.getId() - 1)) {
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Pests] {} ({} #{}) at {} {} not marked: no free silverfish or bat within {} blocks"
                        + " (a pet or a decoration with a pest's name?)", PestTarget.displayName(pest.rawName()),
                        named.getType().getDescriptionId(), named.getId(), (int) named.getX(), (int) named.getZ(), (int) PEST_SEARCH_RADIUS);
            }
        }
    }

    /** Markiert einen Pest: Umriss und Kasten auf seinem Körper, eine Linie zu ihm, das Namensschild an ihm */
    private static void markPest(Minecraft client, Entity named, Entity body, String rawName) {
        PestTarget target = PestTarget.INSTANCE;
        pestClaimed.add(body);
        highlightPest(client, body, target);
        // Der Schlüssel ist der Pest selbst, nicht die Art: So bekommt jeder seine Linie. Nur zum nächsten: ein gemeinsamer Schlüssel,
        // dann behält addTracer die Linie zum Pest, der dem Spieler am nächsten ist
        if (target.tracer()) addTracer(body, PestTarget.lineToAll() ? body : target, target.tracerColorARGB());
        registerBox(body, target);
        if (target.nameplate()) {
            nameplateEntities.put(body, nameplateLabel(target, PestTarget.displayName(rawName)));
        }

        if (pestLogged.size() < PEST_LOG_MAX && pestLogged.add(named.getId())) {
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Pests] {} ({} #{}) -> {} #{} {} blocks from it", PestTarget.displayName(rawName),
                    named.getType().getDescriptionId(), named.getId(), body.getType().getDescriptionId(), body.getId(),
                    String.format(java.util.Locale.ROOT, "%.1f", body.distanceTo(named)));
        }
    }

    /** So viele Kennungen nach dem Schild eines Bosses kommen die Zeilen darüber: Hypixel legt den Stapel in einem Zug an */
    private static final int BOSS_STACK_SPAN = 4;

    /** Die Zeilen bei einem Boss-Schild, ohne Farbcodes: die seines Stapels; nennt keine davon einen Besitzer, alle dicht darüber */
    private static List<String> bossLines(Minecraft client, Entity tag) {
        List<ArmorStand> near = client.level.getEntitiesOfClass(ArmorStand.class, tag.getBoundingBox().inflate(1.0, 3.0, 1.0),
                s -> s != tag && s.hasCustomName());
        List<String> stack = new ArrayList<>();
        List<String> all = new ArrayList<>();
        boolean stackNamesOwner = false;
        for (ArmorStand stand : near) {
            String line = MobVisual.COLOUR_CODE.matcher(stand.getName().getString()).replaceAll("");
            all.add(line);
            int after = stand.getId() - tag.getId();
            if (after < 1 || after > BOSS_STACK_SPAN) continue;
            stack.add(line);
            if (SlayerBossTarget.owner(line) != null) stackNamesOwner = true;
        }
        return stackNamesOwner ? stack : all;
    }

    /**
     * Umreißt den eigenen Boss unter den Schildern mit dem Namen eines Slayer-Bosses.
     *
     * Wem ein Boss gehört, steht darüber ("Name's SLAYER BOSS", früher "Spawned by: <Name>"). Welcher es ist, entscheidet {@link SlayerOwnBoss}: höchstens einer. Die Zeile
     * "Spawned by" tragen auch gewöhnliche Mobs der Quest (1.19.0 zeichnete so eine Linie zu einem Crypt Ghoul); darum zählt sie nur neben dem Schild eines Bosses. Der Mob steht
     * nicht im Schild, er wird in der Nähe gesucht, mit der Art, die der Name nennt. Jede Entscheidung steht einmal im Log, mit den gelesenen Zeilen; wird kein Mob gefunden,
     * folgt die Aufzählung des Umkreises.
     */
    private static void markOwnSlayerBoss(Minecraft client, List<Entity> tags, String ownName) {
        List<SlayerOwnBoss.Candidate> candidates = new ArrayList<>(tags.size());
        List<List<String>> read = new ArrayList<>(tags.size());
        for (Entity tag : tags) {
            List<String> lines = bossLines(client, tag);
            read.add(lines);
            candidates.add(new SlayerOwnBoss.Candidate(tag.getId(), SlayerBossTarget.ownerOf(lines, ownName), tag.distanceToSqr(client.player)));
        }
        int chosen = SlayerOwnBoss.pick(candidates, SlayerBossSpawn.bossPhase(client),
                id -> client.level.getEntity(id) instanceof ArmorStand stand && stand.hasCustomName() && isBossName(stand.getName().getString()));

        for (int i = 0; i < tags.size(); i++) {
            Entity tag = tags.get(i);
            String tagText = tag.getCustomName().getString();
            boolean mine = tag.getId() == chosen;
            Entity body = mine ? slayerBody(client, tag, SlayerMobKind.of(tagText)) : null;
            int bodyId = body == null ? -1 : body.getId();
            SlayerOwnBoss.Owner owner = candidates.get(i).owner();
            if (slayerLogged.size() >= SLAYER_LOGGED_MAX) slayerLogged.clear();
            // Schild, Mob und Entscheidung in einer Zahl; ohne Mob ist die Kennung -1
            if (slayerLogged.add(tag.getId() * 4_000_000_007L + (bodyId + 1L) * 8L + owner.ordinal() * 2L + (mine ? 1L : 0L))) {
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info(
                        "[Slayer] boss name tag #{} '{}' at {} {} {}: lines {} say {} -> {}; mob {}",
                        tag.getId(), MobVisual.COLOUR_CODE.matcher(tagText).replaceAll(""),
                        (int) tag.getX(), (int) tag.getY(), (int) tag.getZ(), read.get(i), owner, mine ? "mine" : "not mine",
                        !mine ? "not looked for" : body == null ? (bodyDied ? "it just died - not highlighted" : "none found - not highlighted")
                                : describeMob(body) + " - highlighted");
                if (mine && body == null && !bodyDied) logAround(client, "boss name tag #" + tag.getId(), tag);
            }
            if (body != null) markOwnBossBody(client, tag, tagText, body);
        }
    }

    /** Umriss und Linie für den Mob des eigenen Bosses */
    private static void markOwnBossBody(Minecraft client, Entity tag, String tagText, Entity body) {
        if (SvenT5.isBoss(tagText, tagText.contains("Packmaster") ? SlayerBossSpawn.bossQuest(client) : null)) {
            markSvenT5(client, tag, tagText, body);
            return;
        }
        if (SlayerBossTarget.INSTANCE.highlight()) registerHighlight(body, SlayerBossTarget.INSTANCE);
        registerTracer(body, SlayerBossTarget.INSTANCE);
    }

    /** Was beim Sven der Stufe V zuletzt im Log stand, und wie viele Zeilen und Umkreis-Listen es schon sind */
    private static SvenT5.View svenT5Logged = null;
    private static int svenT5LogLines = 0;
    private static int svenT5Dumps = 0;

    /**
     * Umriss und Linie beim Sven der Stufe V (siehe {@link SvenT5}). Der Mob mit der Kennung vor dem Schild zählt mit: Ist er unsichtbar und der gefundene ein anderer (weil er zu
     * weit vom Schild steht), ist er die echte Hitbox, nicht der andere. Der Sven T5 Helper (ikohS) markiert die echte Hitbox immer, unabhängig von den Schaltern im Slayer-Reiter.
     */
    private static void markSvenT5(Minecraft client, Entity tag, String tagText, Entity body) {
        Entity anchor = null;
        for (int back = 1; back <= SLAYER_ID_SPAN && anchor == null; back++) {
            Entity before = client.level.getEntity(tag.getId() - back);
            if (before instanceof LivingEntity && !(before instanceof ArmorStand) && !isRealPlayer(before)) anchor = before;
        }
        Entity hitbox = anchor != null && anchor.isInvisible() ? anchor : body;
        boolean invisible = hitbox.isInvisible();
        boolean first = SvenT5.firstPhase(tagText);
        Entity host = invisible && first ? svenHost(client, hitbox) : null;
        SvenT5.View view = SvenT5.view(invisible, first, host != null);

        // Jeder Wechsel einmal ins Log, mit dem Schild (darauf steht das Leben), dazu ein paarmal, was um die Hitbox steht: Daran lässt sich prüfen, ob der Wolf stimmt
        if (view != svenT5Logged && svenT5LogLines < 60) {
            svenT5Logged = view;
            svenT5LogLines++;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Slayer] Sven T5 shows {}: '{}'; hitbox {}{}",
                    view, MobVisual.COLOUR_CODE.matcher(tagText).replaceAll(""), describeMob(hitbox), host == null ? "" : "; wolf " + describeMob(host));
            if (invisible && svenT5Dumps < 6) {
                svenT5Dumps++;
                dumpAround(client, "Sven T5 hitbox #" + hitbox.getId(), hitbox);
            }
        }

        if (SvenT5.helper()) {
            registerHighlight(hitbox, SlayerBossTarget.INSTANCE);
            addTracer(hitbox, SlayerBossTarget.INSTANCE, SlayerBossTarget.INSTANCE.tracerColorARGB());
            return;
        }
        Entity shown = switch (view) {
            case BOSS -> body;
            case HOST -> host;
            case NOTHING -> null;
        };
        if (shown == null) return;
        if (SlayerBossTarget.INSTANCE.highlight()) registerHighlight(shown, SlayerBossTarget.INSTANCE);
        registerTracer(shown, SlayerBossTarget.INSTANCE);
    }

    /** Der Wolf, in dem die unsichtbare Hitbox steckt: erst, wer auf wem sitzt, sonst der eine Wolf an ihrer Stelle ({@link SvenT5#hostOf}); null, wenn das nicht eindeutig ist */
    private static Entity svenHost(Minecraft client, Entity hitbox) {
        Entity vehicle = hitbox.getVehicle();
        if (vehicle != null && isMobType(vehicle, "wolf")) return vehicle;
        for (Entity passenger : hitbox.getPassengers()) {
            if (isMobType(passenger, "wolf") && !passenger.isInvisible()) return passenger;
        }
        List<LivingEntity> wolves = client.level.getEntitiesOfClass(LivingEntity.class, hitbox.getBoundingBox().inflate(1.5, 1.5, 1.5),
                e -> e != hitbox && e.isAlive() && !e.isInvisible() && isMobType(e, "wolf"));
        double[] distances = new double[wolves.size()];
        for (int i = 0; i < distances.length; i++) {
            distances[i] = Math.hypot(wolves.get(i).getX() - hitbox.getX(), wolves.get(i).getZ() - hitbox.getZ());
        }
        int host = SvenT5.hostOf(distances);
        return host < 0 ? null : wolves.get(host);
    }

    /**
     * Umreißt den Slayer-Miniboss, zu dem dieses Namensschild gehört.
     *
     * Der Mob wird wie beim eigenen Boss gesucht, mit der Art, die der Name des Minibosses nennt. Auch die Zeile
     * "SLAYER MINIBOSS" darüber löst die Suche aus (ohne Namen, also ohne Art). Eine Gegenprobe gibt es hier nicht -
     * Name und Zeile sind das Zeichen selbst.
     * Umriss und Linie sind getrennt zu schalten; gesucht wird, wenn eines von beiden an ist.
     */
    private static void markSlayerMiniboss(Minecraft client, Entity tag, String tagName) {
        Entity body = slayerBody(client, tag, SlayerMobKind.of(tagName));
        int bodyId = body == null ? -1 : body.getId();
        if (minibossLogged.size() >= SLAYER_LOGGED_MAX) minibossLogged.clear();
        if (minibossLogged.add(tag.getId() * 4_000_000_007L + (bodyId + 1L))) {
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Slayer] miniboss name tag #{} at {} {} {}: mob {}",
                    tag.getId(), (int) tag.getX(), (int) tag.getY(), (int) tag.getZ(),
                    body == null ? (bodyDied ? "it just died - not highlighted" : "none found - not highlighted")
                            : describeMob(body) + " - highlighted");
            if (body == null && !bodyDied) logAround(client, "miniboss name tag #" + tag.getId(), tag);
        }
        if (body == null) return;
        if (SlayerMinibossTarget.INSTANCE.highlight()) registerHighlight(body, SlayerMinibossTarget.INSTANCE);
        // Die Linie nur, solange die eigene Quest noch Kills braucht (Wunsch 08.12.): nicht ohne Quest und nicht, während der eigene Boss lebt.
        // Je Art nur die nächste Linie: sonst füllt ein Rudel von Minibossen den Bildschirm
        if (SlayerBossSpawn.killsOpen(client)) registerTracer(body, SlayerMinibossTarget.INSTANCE);
    }

    /**
     * Der Mob zu einem Namensschild.
     *
     * Zuerst nach der Kennung: Auf Hypixel steht der Mob unmittelbar vor seinem Schild (so im Log: Mob #53464, Schild
     * #53465, Zeile "SLAYER MINIBOSS" #53466; beim Boss Mob #53501, Schild #53502, Restzeit und "SLAYER BOSS" dahinter).
     * Das ist sicherer als die Nähe, denn im Slayer-Gebiet laufen Mobs derselben Gattung herum, und ein Boss springt. Nach
     * Kennungen davor wird rückwärts gesucht, ein fremdes Wesen anderer Art dazwischen wird übergangen. Ist der Mob
     * gerade gestorben (sein Schild bleibt noch kurz stehen), gibt es keinen: Ein anderer Zombie darf nicht einspringen.
     *
     * Nur wenn so nichts zu finden ist (die Schilder wurden vor dem Mob angelegt, oder der Mob steht zu weit weg), wird in
     * der Nähe gesucht und bewertet: nach Art (siehe SlayerMobKind), Kennung kurz vor dem Schild, Sichtbarkeit und Nähe,
     * in dieser Reihenfolge. Ein als unsichtbar gekennzeichneter Mob ist nicht ausgeschlossen, ein NPC-Spieler auch nicht.
     */
    private static Entity slayerBody(Minecraft client, Entity line, SlayerMobKind kind) {
        bodyDied = false;
        for (int back = 1; back <= SLAYER_ID_SPAN; back++) {
            Entity before = client.level.getEntity(line.getId() - back);
            if (!(before instanceof LivingEntity) || before instanceof ArmorStand || isRealPlayer(before)) continue;
            if (!kindMatches(kind, before)) continue;
            if (!before.isAlive()) {
                bodyDied = true;
                return null;
            }
            double dx = before.getX() - line.getX();
            double dz = before.getZ() - line.getZ();
            if (dx * dx + dz * dz > SLAYER_FAR_SQR || Math.abs(before.getY() - line.getY()) > SLAYER_FAR_Y) break;
            return lowestOfRun(client, before, line, kind);
        }

        AABB box = line.getBoundingBox().inflate(Math.sqrt(SLAYER_NEAR_SQR), SLAYER_NEAR_Y, Math.sqrt(SLAYER_NEAR_SQR));
        List<LivingEntity> mobs = client.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isSlayerBodyCandidate(e, line));
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < mobs.size(); i++) {
            LivingEntity mob = mobs.get(i);
            double score = slayerBodyScore(mob, line, kind);
            if (score < bestScore || (score == bestScore && best != null && mob.getId() < best.getId())) {
                best = mob;
                bestScore = score;
            }
        }
        return best == null ? null : lowestOfRun(client, best, line, kind);
    }

    /**
     * Die Tarantel: Ihre Höhlenspinne wird nach der Spinne angelegt und gehört zu ihr, der Körper ist die Spinne - so macht es
     * SkyHanni (die Höhlenspinne gehört dort zur Tarantel davor). Nur dieser Fall: Bei Zombies etwa stehen oft Mobs derselben
     * Art mit der Kennung davor, und die gehören nicht dazu.
     */
    private static Entity lowestOfRun(Minecraft client, Entity best, Entity line, SlayerMobKind kind) {
        if (kind != SlayerMobKind.SPIDER || !isMobType(best, "cave_spider")) return best;
        Entity before = client.level.getEntity(best.getId() - 1);
        if (before != null && isMobType(before, "spider") && isSlayerBodyCandidate(before, line)) return before;
        return best;
    }

    /** Ist das Wesen von dieser Art? Nach dem Namen der Art statt nach der Konstante: Sie heißt je Spielversion anders */
    private static boolean isMobType(Entity entity, String name) {
        return ("entity.minecraft." + name).equals(entity.getType().getDescriptionId());
    }

    /**
     * Ein echter Spieler (Kennung der Version 4) oder man selbst. Hypixels NPCs tragen keine Version 4: aus ihnen baut
     * Hypixel viele Mobs - vermutlich auch die Slayer-Bosse und -Minibosse (Menschenkörper mit eigenem Aussehen).
     */
    private static boolean isRealPlayer(Entity entity) {
        if (!(entity instanceof Player)) return false;
        return entity == Minecraft.getInstance().player || entity.getUUID().version() == 4;
    }

    private static boolean isSlayerBodyCandidate(Entity candidate, Entity line) {
        if (!(candidate instanceof LivingEntity) || candidate instanceof ArmorStand || isRealPlayer(candidate)) return false;
        if (!candidate.isAlive()) return false;
        double dx = candidate.getX() - line.getX();
        double dz = candidate.getZ() - line.getZ();
        return dx * dx + dz * dz <= SLAYER_NEAR_SQR && Math.abs(candidate.getY() - line.getY()) <= SLAYER_NEAR_Y;
    }

    private static double slayerBodyScore(LivingEntity mob, Entity line, SlayerMobKind kind) {
        double dx = mob.getX() - line.getX();
        double dz = mob.getZ() - line.getZ();
        // Die waagerechte Abweichung zählt stark, die Höhe nur wenig - der Mob steht unter seinem Schild
        double score = (dx * dx + dz * dz) * 100.0 + Math.abs(mob.getY() - line.getY());
        int back = line.getId() - mob.getId();
        if (back < 1 || back > SLAYER_ID_SPAN) score += SLAYER_NOT_ADJACENT;
        if (!kindMatches(kind, mob)) score += SLAYER_WRONG_KIND;
        if (mob.isInvisible()) score += SLAYER_INVISIBLE;
        return score;
    }

    /** Passt der Mob zur Art, die das Schild nennt? Ohne Angabe passt jeder */
    private static boolean kindMatches(SlayerMobKind kind, Entity mob) {
        // Ein NPC-Spieler (echte Spieler kommen gar nicht erst in die Auswahl) ist ein Modell für jede Art
        if (mob instanceof Player) return true;
        EntityType<?> type = mob.getType();
        return switch (kind) {
            case ZOMBIE -> type == EntityTypes.ZOMBIE || type == EntityTypes.HUSK || type == EntityTypes.DROWNED
                    || type == EntityTypes.ZOMBIE_VILLAGER;
            case SPIDER -> type == EntityTypes.SPIDER || type == EntityTypes.CAVE_SPIDER;
            case WOLF -> type == EntityTypes.WOLF;
            case ENDERMAN -> type == EntityTypes.ENDERMAN;
            case BLAZE -> type == EntityTypes.BLAZE;
            case UNKNOWN -> true;
        };
    }

    /** Nennt der Text einen Slayer-Boss? Der Totenkopf allein sagt nichts: Er steht auf jedem Untoten */
    private static boolean isBossName(String text) {
        return SlayerBossTarget.isBossName(text);
    }

    private static String describeMob(Entity mob) {
        return mob.getType().getDescriptionId() + " #" + mob.getId() + (mob instanceof Player ? " (NPC player)" : "")
                + (mob.isInvisible() ? " (flagged invisible)" : "");
    }

    /**
     * Fürs Log: was im Umkreis um eine Zeile oder ein Schild steht, wenn zu ihr kein Mob zu finden war.
     *
     * Mit Kennung (und ihrem Abstand zur Zeile), Art, Zustand, Abstand und bei Schildern dem Text, die mit der
     * nächsten Kennung zuerst. Echte Spieler, Gegenstände und Erfahrungskugeln stehen nicht darin: Sie füllten
     * das Log, und der Mob zum Schild hängt an den Kennungen dicht davor. Nur wenige Male je Sitzung.
     */
    private static void logAround(Minecraft client, String what, Entity centre) {
        if (slayerDumps >= SLAYER_DUMP_MAX) return;
        slayerDumps++;
        dumpAround(client, what, centre);
    }

    /** Die Aufzählung selbst; wer sie ruft, begrenzt, wie oft */
    private static void dumpAround(Minecraft client, String what, Entity centre) {
        List<Entity> near = client.level.getEntitiesOfClass(Entity.class, centre.getBoundingBox().inflate(6.0, 6.0, 6.0),
                e -> e != centre && !isRealPlayer(e)
                        && e.getType() != EntityTypes.ITEM && e.getType() != EntityTypes.EXPERIENCE_ORB);
        near.sort(Comparator.comparingInt((Entity e) -> Math.abs(e.getId() - centre.getId())).thenComparingInt(Entity::getId));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < near.size() && i < SLAYER_DUMP_LINES; i++) {
            Entity e = near.get(i);
            int rel = e.getId() - centre.getId();
            out.append("\n    #").append(e.getId()).append(" (").append(rel > 0 ? "+" : "").append(rel).append(") ")
                    .append(e.getType().getDescriptionId()).append(e.isInvisible() ? " invisible" : "").append(e.isAlive() ? "" : " dead")
                    .append(" d=").append(offset(e.getX() - centre.getX())).append('/').append(offset(e.getY() - centre.getY()))
                    .append('/').append(offset(e.getZ() - centre.getZ()));
            if (e instanceof ArmorStand && e.hasCustomName()) {
                String text = MobVisual.COLOUR_CODE.matcher(e.getName().getString()).replaceAll("");
                out.append(" '").append(text.length() > 48 ? text.substring(0, 48) : text).append('\'');
            }
        }
        com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Slayer] around {}: {} entities within 6 blocks{}", what, near.size(), out);
    }

    private static String offset(double value) {
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private static String nameplateLabel(MobVisual target, String text) {
        String label = BossNameplateRenderer.colorCode(target.tracerColorARGB()) + "§l" + text;
        return BossNameplateRenderer.buildLabel(label, null);
    }

    /** Ein Umriss für diesen Tick in einer Farbe (0xRRGGBB), ohne eigenes Ziel - für die Dojo-Helfer. Wie registerHighlight wird er jeden Tick neu gesetzt */
    public static void markGlow(Entity entity, int rgb) {
        highlightedEntities.add(entity);
        rebuiltVisuals.add(entity);
        customGlowColors.put(entity, rgb);
    }

    private static void registerHighlight(Entity visual, MobVisual target) {
        // A non-marker armor stand would otherwise also show outlines of arms, torso and legs.
        // Treat it as a marker during rendering only, for a head-only outline
        if (visual instanceof ArmorStand stand && !stand.isMarker()) headOnlyGlowEntities.add(visual);

        highlightedEntities.add(visual);
        // Armor stands and Displays cannot be cleared in bulk by type, so put them in a set rebuilt every tick
        rebuiltVisuals.add(visual);
        // The color differs by name even for the same type, so record it for the mixin to look up
        customGlowColors.put(visual, target.glowColorRGB());
    }

    private static void registerBox(Entity entity, MobVisual target) {
        if (entity != null && target.box()) boxedEntities.put(entity, target.tracerColorARGB());
    }

    private static void registerTracer(Entity entity, MobVisual target) {
        if (target.tracer()) addTracer(entity, target, target.tracerColorARGB());
    }

    // Registers a Tracer target. By default, to avoid a clutter of lines, only the one closest
    // to the player is kept per mob (key). The scan order differs by detection method,
    // so narrow down by replacing whenever a closer individual shows up.
    // When the setting is All, no narrowing: draw a line to every mob found
    private static void addTracer(Entity entity, Object key, int colorARGB) {
        if (entity == null) return;
        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        Entity current = tracerNearest.get(key);
        if (current != null) {
            if (current.distanceToSqr(player) <= entity.distanceToSqr(player)) return;
            // Replacing, so remove the previous individual's line
            tracerEntities.remove(current);
        }
        tracerNearest.put(key, entity);
        tracerEntities.put(entity, colorARGB);
    }

    /**
     * Height (blocks from the feet) at which the nameplate and Tracer are aligned.
     *
     * Normally the hitbox center is fine, but for mobs whose looks Hypixel builds from an
     * "armor stand wearing a skull", the hitbox center does not match the visual.
     */
    public static double renderAnchorHeight(Entity entity) {
        Double measured = renderAnchors.get(entity);
        if (measured != null) return measured;

        // A Display has no hitbox, so use its origin as the display position
        if (entity instanceof Display) return DISPLAY_ANCHOR;

        if (entity instanceof ArmorStand stand && !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            // A marker armor stand has a hitbox of 0, so its size cannot be measured from the hitbox.
            // The visual size is set by the scale attribute, so use that as the basis
            double base = stand.isSmall() ? SMALL_HEAD_STAND_ANCHOR : HEAD_STAND_ANCHOR;
            return base * stand.getScale();
        }
        return entity.getBbHeight() / 2.0;
    }

    /**
     * Der Mob, der zu einem Namensschild gehört, sofern Hypixel ihn aus einem eigenen
     * Modell gebaut hat - einem Armor Stand mit Ausrüstung oder einem Display.
     */
    private static Entity nametagVisual(Minecraft client, Entity nameTag) {
        AABB box = nameTag.getBoundingBox().inflate(NAMETAG_SEARCH_RADIUS);

        // Which slot forms the visual differs by mob, so do not restrict the slot.
        // Glowing the hitbox mob would light up an invisible entity, so do not switch to it
        Entity stand = headStandUnderNameTag(client.level.getEntitiesOfClass(ArmorStand.class, box,
                EntityHighlightManager::hasAnyEquipment), nameTag);
        if (stand != null) return stand;

        Entity display = headStandUnderNameTag(client.level.getEntitiesOfClass(Display.class, box, e -> true), nameTag);
        if (display != null) return display;

        // The name tag itself may also serve as the visual
        return nameTag instanceof ArmorStand named && hasAnyEquipment(named) ? nameTag : null;
    }

    /**
     * Finds the body of a user-defined mob.
     *
     * nametagVisual returns only mobs Hypixel built with custom models (equipped armor stand / Display).
     * For targets built directly from an ordinary mob, like Graveyard Zombie,
     * it is null, in which case the nearby entity is looked up again.
     * Glowing an invisible hitbox entity is pointless, so invisible ones are excluded.
     */
    private static Entity customVisual(Minecraft client, Entity nameTag) {
        Entity modelled = nametagVisual(client, nameTag);
        if (modelled != null) return modelled;

        AABB box = nameTag.getBoundingBox().inflate(NAMETAG_SEARCH_RADIUS);
        List<LivingEntity> mobs = client.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> !(e instanceof ArmorStand) && e != client.player && !e.isInvisible());
        return getClosestEntity(mobs, nameTag);
    }

    // Whether the armor stand has anything equipped. Ones without are invisible stands for name tags
    private static boolean hasAnyEquipment(ArmorStand stand) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!stand.getItemBySlot(slot).isEmpty()) return true;
        }
        return false;
    }

    private static Entity headStandUnderNameTag(List<? extends Entity> candidates, Entity nameTag) {
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity candidate : candidates) {
            double dx = candidate.getX() - nameTag.getX();
            double dz = candidate.getZ() - nameTag.getZ();
            double horizontalSqr = dx * dx + dz * dz;
            double dy = Math.abs(nameTag.getY() - candidate.getY());

            // Weight horizontal offset heavily while also considering the height difference a little.
            // Picking the most plausible one instead of rejecting by conditions
            // avoids misses, e.g. when the head sits slightly higher
            double score = horizontalSqr * 100.0 + dy;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static Entity getClosestEntity(List<? extends Entity> entities, Entity center) {
        Entity closest = null;
        double minDistance = Double.MAX_VALUE;

        for (Entity e : entities) {
            double dist = e.distanceToSqr(center);
            if (dist < minDistance) {
                minDistance = dist;
                closest = e;
            }
        }
        return closest;
    }

    /**
     * Hypixels Name für einen Mob, den man sonst nur an der Farbe erkennt.
     *
     * Tropenfische sehen im Auswahlfenster alle gleich aus - Hypixel baut Timil, Ember und
     * Solar aus demselben Fisch und unterscheidet sie nur über die Farbe. Ohne das hier
     * stünde dort dreimal "Tropical Fish".
     */
    public static String describe(Entity entity) {
        if (!(entity instanceof TropicalFish fish)) return null;

        // Safari's Tepid is plain white. Ones with orange on the body are a different mob, so reject them first
        if (GameState.Server.isSafari()
                && (fish.getBaseColor() == DyeColor.ORANGE || fish.getPatternColor() == DyeColor.ORANGE)) {
            return null;
        }
        String byBase = fishName(fish.getBaseColor());
        return byBase != null ? byBase : fishName(fish.getPatternColor());
    }

    // Treat similar colors together so it is picked up whichever color Hypixel uses.
    // The same tropical fish has different names per area, so branch by area
    private static String fishName(DyeColor color) {
        if (color == null) return null;
        if (GameState.Server.isMoongladeMarsh()) {
            return switch (color) {
                case LIGHT_BLUE, CYAN, BLUE -> "Azure";
                case GREEN, LIME -> "Verdant";
                default -> null;
            };
        }
        if (GameState.Server.isSafari()) {
            return switch (color) {
                case BROWN, GRAY, LIGHT_GRAY -> "Cavernfish";
                case WHITE -> "Tepid";
                default -> null;
            };
        }
        return switch (color) {
            case ORANGE -> "Ember";
            case YELLOW -> "Solar";
            case PINK, MAGENTA -> "Timil";
            default -> null;
        };
    }

    /** Liegen Punkt und Standort im selben der vier Biome? */
    public static boolean inSameSafariBiome(BlockPos pos, double originX, double originZ) {
        return (pos.getX() > SAFARI_CENTER_X) == (originX > SAFARI_CENTER_X)
                && (pos.getZ() > SAFARI_CENTER_Z) == (originZ > SAFARI_CENTER_Z);
    }

    // Die vier Safari-Biome liegen kreuzförmig um den Mittelpunkt
    public static boolean inSafariCavern(BlockPos pos) {
        return pos.getX() < SAFARI_CENTER_X && pos.getZ() > SAFARI_CENTER_Z;
    }

    public static boolean inSafariIcy(BlockPos pos) {
        return pos.getX() < SAFARI_CENTER_X && pos.getZ() < SAFARI_CENTER_Z;
    }

    public static boolean inSafariForest(BlockPos pos) {
        return pos.getX() > SAFARI_CENTER_X && pos.getZ() > SAFARI_CENTER_Z;
    }
}
