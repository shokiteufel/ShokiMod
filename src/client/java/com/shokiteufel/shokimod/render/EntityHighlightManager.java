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
 * Picks out the mobs to be highlighted every tick and stores the result
 * for the three displays: Glow (via the mixins), Tracer and nameplate.
 *
 * Two things are searched for: self-added mobs - by name or by entity type -
 * and rare critters by the prefix "Sparkling".
 */
public class EntityHighlightManager {

    /** Boundary between the four Safari biomes. They lie in a cross shape around this point */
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

    /** Everything that should currently glow. The mixins query exactly this set */
    public static final Set<Entity> highlightedEntities = new HashSet<>();

    /** Glow color per mob. The same species can have a different color per entry */
    public static final Map<Entity, Integer> customGlowColors = new HashMap<>();

    /** Nameplate text per mob */
    public static final Map<Entity, String> nameplateEntities = new LinkedHashMap<>();

    /** Tracer targets with their line color */
    public static final Map<Entity, Integer> tracerEntities = new LinkedHashMap<>();

    /** Box targets with their line color - the second kind of highlight */
    public static final Map<Entity, Integer> boxedEntities = new LinkedHashMap<>();

    /** Attachment height when the hitbox does not match the appearance */
    public static final Map<Entity, Double> renderAnchors = new HashMap<>();

    /**
     * Armor Stands whose outline should be limited to the head.
     * Without this the Glow also outlines arms, torso and legs that cannot be seen at all.
     */
    public static final Set<Entity> headOnlyGlowEntities = new HashSet<>();

    // Per species only the nearest line, unless "All" is set
    private static final Map<Object, Entity> tracerNearest = new HashMap<>();

    /**
     * Visible mobs are determined anew every tick.
     * Armor Stands and Displays cannot be recognized by type, hence this memo list.
     */
    private static final Set<Entity> rebuiltVisuals = new HashSet<>();

    /** So that a mob is not picked up a second time via its type as well */
    private static final Set<Entity> nametagClaimedEntities = new HashSet<>();
    /** The bodies that already belong to a pest in this pass - two name tags close together do not share one */
    private static final Set<Entity> pestClaimed = new HashSet<>();
    /** The models (Armor Stands with a head, Displays) that already carry a pest in this pass - close together, two pests do not share one */
    private static final Set<Entity> pestModelClaimed = new HashSet<>();
    private static final Set<Integer> pestLogged = new HashSet<>();
    /** The pests that were outside your own plot and therefore not highlighted - once per pest in the log */
    private static final Set<Integer> pestSkipped = new HashSet<>();
    private static final int PEST_LOG_MAX = 60;
    /** This far (blocks, in every direction) around the name tag the pest's body is searched for */
    private static final double PEST_SEARCH_RADIUS = 3.0;

    private static int debugNamedCount = 0;
    /** The check "are you in the dungeon?" runs twice per second, not every tick */
    private static int starTicks = 0;
    private static int debugMatchCount = 0;

    /**
     * The mob for a "Spawned by" line or a name tag: how many IDs before it the mob may have been created.
     *
     * Hypixel creates the mob and right after it its name tags. SkyHanni counts with the second
     * line behind the first name tag; whether it is always exactly that many is not certain, and with
     * the Tarantula there is also a cave spider in between. That is why it searches a bit further back.
     */
    private static final int SLAYER_ID_SPAN = 6;
    private static final double SLAYER_NEAR_SQR = 16.0;
    private static final double SLAYER_NEAR_Y = 5.0;
    /**
     * The mob created shortly before the tag may stand farther away: stand and mob drift apart when the
     * boss jumps (in the log the tag once stood four blocks next to its mob).
     */
    private static final double SLAYER_FAR_SQR = 100.0;
    private static final double SLAYER_FAR_Y = 8.0;
    /** Set by slayerBody: the mob for this tag has just died - "no mob" is then to be expected, not an error */
    private static boolean bodyDied = false;
    /**
     * How a candidate for the mob is scored - the smaller, the better. The penalties come before proximity:
     * a wrong species is the strongest sign against a mob (a chicken next to the Revenant), then comes an
     * ID far before the tag, then a mob that counts as invisible. Invisible counts only a little: Hypixel
     * builds some mobs invisible and with armor, SkyHanni and Skyblocker take them anyway.
     */
    private static final double SLAYER_WRONG_KIND = 10_000.0;
    private static final double SLAYER_NOT_ADJACENT = 5_000.0;
    private static final double SLAYER_INVISIBLE = 2_500.0;
    /** How often at most the log lists what stands around a tag; after that the single line is enough */
    private static final int SLAYER_DUMP_MAX = 12;
    private static final int SLAYER_DUMP_LINES = 24;
    private static int slayerDumps = 0;
    /* The names of the slayer bosses are in SlayerBossTarget.isBossName (testable there without the game) */
    /**
     * What has already been written to the log: once per line and mob, not every tick.
     * Two of your own lines at the same time do happen; with only the last pair in memory
     * the log would then fill up on every tick. The set stays small and gets cleared.
     */
    private static final Set<Long> slayerLogged = new HashSet<>();
    private static final int SLAYER_LOGGED_MAX = 64;
    /** The same for the minibosses: once per name tag and mob */
    private static final Set<Long> minibossLogged = new HashSet<>();

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(EntityHighlightManager::updateHighlights);
    }

    /** Is there still something left over from an earlier tick that has to be cleaned up? */
    private static boolean nothingHeld() {
        return highlightedEntities.isEmpty() && customGlowColors.isEmpty()
                && nameplateEntities.isEmpty() && tracerEntities.isEmpty()
                && renderAnchors.isEmpty() && headOnlyGlowEntities.isEmpty()
                && rebuiltVisuals.isEmpty() && nametagClaimedEntities.isEmpty()
                && tracerNearest.isEmpty() && boxedEntities.isEmpty();
    }

    private static void updateHighlights(Minecraft client) {
        // If nothing is set and nothing is left over either, the tick ends here -
        // without touching any collection. Only when something is to be highlighted again
        // is there any work at all
        // Debugging is a feature itself: if it is on, it may report that
        // nothing is currently set - otherwise exactly the case you are looking for would stay silent
        // Dojo > Discipline helper: only runs in the test, but writes into the same sets - so it is asked here too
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
            // The rules belong to the overview above them and are only written
            // with it. Otherwise they appear in every pass - with six rules
            // and several passes per second the log is unreadable afterwards, and
            // exactly that happened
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

        // Dojo: the zombies matching the sword in hand (before all early exits below)
        com.shokiteufel.shokimod.handler.DojoDiscipline.mark(client);
        com.shokiteufel.shokimod.handler.DojoForce.mark(client);
        // Dojo > Control helper: every three ticks measure where the skeleton is walking
        com.shokiteufel.shokimod.handler.DojoControl.tick(client);
        // Dojo > Tenacity helper: recalculate the paths of the fireballs every tick
        com.shokiteufel.shokimod.handler.DojoTenacity.tick(client);
        // Dojo > Stamina helper: every three ticks search for the walls and their holes
        com.shokiteufel.shokimod.handler.DojoStamina.tick(client);

        // The starred mobs in the dungeon: whether you are there comes from the tab list and the sidebar and is read twice per second
        if (StarMobTarget.enabled() && ++starTicks >= 10) {
            starTicks = 0;
            StarMobTarget.setInDungeon(com.shokiteufel.shokimod.handler.HidePlayers.detectDungeon(
                    com.shokiteufel.shokimod.scanner.TabListScanner.lastLines(),
                    com.shokiteufel.shokimod.util.ScoreboardUtils.getSidebarLines(client)));
        } else if (!StarMobTarget.enabled()) {
            StarMobTarget.setInDungeon(false);
        }

        // One pass for both questions, without a stream and without a lambda: this loop
        // runs every tick, and every allocation in it would be one per tick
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
        // The pests in the Garden: only there, with their own switches
        boolean scanPests = PestTarget.scanning();
        boolean scanStars = StarMobTarget.scanning();
        if (scanStars) {
            com.shokiteufel.shokimod.util.DungeonLog.zaehlen(com.shokiteufel.shokimod.util.DungeonLog.Zaehler.STERN_MOBS);
            starClaimed.clear();
        }
        // "Only in my room": the room you are standing in, once per pass; null (not known) means: show all starred mobs
        boolean nurRaum = scanStars && StarMobTarget.onlyCurrentRoom();
        java.util.List<Integer> meinRaum = nurRaum
                ? com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.raumPlaetzeAn(client.player.getX(), client.player.getZ()) : null;
        // The Runic Ghosts of the Mist: creepers without a name, recognized by health (no name tag to search for)
        boolean scanRunic = RunicGhostTarget.scanning();
        if (!scanRunic && !runicSeen.isEmpty()) runicSeen.clear();
        // Your own slayer boss: only in SkyBlock and only with the switch. Your own name once per tick
        boolean skyblock = GameState.Server.isSkyblock();
        boolean scanSlayer = SlayerBossTarget.scanning() && skyblock;
        boolean scanMiniboss = SlayerMinibossTarget.scanning() && skyblock;
        String ownName = scanSlayer && client.getUser() != null ? client.getUser().getName() : null;
        // Sven tier V: what is remembered about its visibility only applies to the current fight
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

        // The pest names of this pass: which body belongs to which name can only be said once all are there
        List<PestName> pestNames = null;
        // Likewise the tags of the slayer bosses: which one is your own can only be said once all are there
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
            // The slayer minibosses: the name tag names them, the mob stands next to it - it belongs to nobody
            if (scanMiniboss && entity instanceof ArmorStand
                    && (SlayerMinibossTarget.matches(nameStr) || SlayerMinibossTarget.isLabel(nameStr))) {
                markSlayerMiniboss(client, entity, nameStr);
            }

            // The pests in the Garden: each gets an outline and a line
            if (scanPests && PestTarget.isPest(nameStr)) {
                if (PestTarget.inRange(client.player.getX(), client.player.getZ(), entity.getX(), entity.getZ())) {
                    if (pestNames == null) pestNames = new ArrayList<>();
                    pestNames.add(new PestName(entity, nameStr));
                } else if (pestSkipped.size() < PEST_LOG_MAX && pestSkipped.add(entity.getId())) {
                    // Once per pest: otherwise you wonder on Hypixel why one is missing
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
                // One-time popup. The debouncing is in ShinyAlert
                ShinyAlert.onSighting(entity, SparklingTarget.displayName(nameStr), visualTarget);
            }

            // The Hideyho finder: outline and line to the nearest one, nothing else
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

            // The starred mobs in the dungeon: the tag with the little star, the mob stands below it. Outline through walls, line and box if desired
            if (scanStars && entity instanceof ArmorStand && StarMobTarget.isStarTag(nameStr)) {
                long sternMessung = com.shokiteufel.shokimod.util.DungeonLog.beginn();
                Entity visualTarget = starBody(client, entity, nameStr);
                com.shokiteufel.shokimod.util.DungeonLog.ende(com.shokiteufel.shokimod.util.DungeonLog.Zeit.STERN_ARBEIT, sternMessung);
                Entity visual = visualTarget != null ? visualTarget : entity;
                // An Enderman under the tag is a Fel: its own color (pink with Noamm)
                MobVisual target = visualTarget != null && visualTarget.getType().getDescriptionId().equals("entity.minecraft.enderman")
                        ? StarMobTarget.FEL : StarMobTarget.INSTANCE;
                if (visualTarget != null) {
                    nametagClaimedEntities.add(visualTarget);
                }
                // With the room rule only the mobs in the room you are standing in (ask the mob's body, not the tag)
                if (!nurRaum || com.shokiteufel.shokimod.dungeonkarte.RaumRegel.erlaubt(meinRaum, visual.getX(), visual.getZ())) {
                    if (visualTarget != null && target.highlight()) registerHighlight(visualTarget, target);
                    registerTracer(visual, target);
                    registerBox(visual, target);
                }
            }

            // Mobs the user added via Customize. Not limited to an area, so checked every time.
            // The health display keeps changing, so match by partial match on the name normalized at save time
            // The name is prepared once for all rules (and only if any name rule asks at all), not anew per rule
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
     * The body of a starred mob. Hypixel creates it immediately before its name tag: entity ID of the tag minus 1, for the
     * Withermancer minus 3 (in between are the wither skulls it shoots). In the recording of 09.11. that was correct for all
     * 46 tags (27 zombies, 9 skeletons, 8 player NPCs, 1 Enderman, 1 Withermancer). If nothing usable is found there, it searches
     * nearby as with the other highlights.
     */
    private static Entity starBody(Minecraft client, Entity nameTag, String name) {
        Entity byId = client.level.getEntity(nameTag.getId() - StarMobTarget.bodyIdOffset(name));
        if (byId != null && !(byId instanceof ArmorStand) && byId != client.player && starClaimed.add(byId.getId())) return byId;
        // As with Noamm (checkStarMob): otherwise, in the tag's box shifted one block down, the first body that no tag has yet -
        // no armor stand, no experience orb; a player only if it is visible and has an NPC ID (version 2); no wither, no arrow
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

    /** The bodies that have already received a star tag in this pass (Noamm: {@code starMobs}) - two tags do not share a mob */
    private static final Set<Integer> starClaimed = new HashSet<>();

    /**
     * Starred mobs without a tag and the bats (NoammAddons, {@code StarMobESP}): player figures whose name in the player list is Shadow
     * Assassin, Lost Adventurer, Diamond Guy or King Midas are always starred mobs - they carry no star tag; outline even when
     * they are invisible (the Shadow Assassin is). Exception: the rooms in which these names are only figures on the side. Plus, if desired, the
     * bats of the dungeon (health 100, 200, 400, 800). With "Only in my room" only the figures of your own room.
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
     * The Ghosts of the Mist that count as Runic: creepers without a name that have shown more health than an ordinary one. The mob
     * itself is remembered (not its ID, which gets reassigned in another world): whoever once had that much health stays highlighted, even if you
     * then hit it below the limit.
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
                // Once per mob: on Hypixel the interpretation (health above 1.5M = Runic) has not yet been confirmed on a real one
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Mist] Runic ghost? {} #{} at {} {} {} with health {}",
                        entity.getType().getDescriptionId(), entity.getId(), (int) entity.getX(), (int) entity.getY(), (int) entity.getZ(),
                        living.getHealth());
            }
            // Invisible Ghosts also get the outline: Hypixel makes them invisible (flag + effect), and the vanilla outline draws a
            // glowing creature even when its body is not drawn - that is exactly why they are otherwise hard to find
            if (target.highlight()) registerHighlight(entity, target);
            registerTracer(entity, target);
            registerBox(entity, target);
        }
    }

    /** Is this a silverfish or a bat - the two bodies that pests in the Garden have (that is how SkyHanni lists them) */
    private static boolean isInsect(Entity entity) {
        String type = entity.getType().getDescriptionId();
        return type.equals("entity.minecraft.silverfish") || type.equals("entity.minecraft.bat");
    }

    /**
     * The outline of a pest - on what you see.
     *
     * Hypixel often builds the appearance of a mob from a model of its own (an Armor Stand with a head, or a Display) and leaves the actual mob,
     * here the silverfish or the bat, standing invisibly underneath as a hit area. An outline on this hit area shows the
     * silverfish in the middle of the model - that is not what you want to see (the mob list does it this way too: nametagVisual). So if the body
     * is invisible, the model gets the outline; if none is found, there is no outline, line and box remain. A visible body
     * carries its outline itself.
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
     * The visible model for an invisible pest body: the nearest Armor Stand with an item on its head (the pests are
     * head models), otherwise a Display. The name Armor Stand is not carried by any head - it is not a candidate. Neither is a model that already
     * belongs to another pest.
     */
    private static Entity pestModel(Minecraft client, Entity body) {
        AABB box = body.getBoundingBox().inflate(PEST_SEARCH_RADIUS);
        Entity stand = headStandUnderNameTag(client.level.getEntitiesOfClass(ArmorStand.class, box,
                s -> !s.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && !pestModelClaimed.contains(s)), body);
        if (stand != null) return stand;
        return headStandUnderNameTag(client.level.getEntitiesOfClass(Display.class, box, d -> !pestModelClaimed.contains(d)), body);
    }

    /** A name from the Garden that could belong to a pest: the entity that carries it, and its text */
    private record PestName(Entity named, String rawName) {
    }

    /** A possible body for a name, with the distance between the two (squared) */
    private record PestPairing(PestName name, LivingEntity body, double distanceSq) {
    }

    /**
     * Highlights the pests in the Garden: outline on their body, a line to each - to each one, not only to the nearest.
     *
     * A pest always has a body, a silverfish or a bat (that is how SkyHanni lists them). This distinguishes it from everything
     * else that carries the same name: your own pet "Mosquito" is an Armor Stand with a head and a tag of the same name, but without a
     * silverfish underneath. Until 2.1.3 a name without a body counted as "better a line than none" - and the pet got a line and a nameplate.
     * Now nothing is highlighted without a body nearby (and it is written to the log once per tag).
     *
     * The name is either on the body itself or on an Armor Stand above it (Hypixel's usual way of writing a name). With the
     * Armor Stands each name gets the nearest free body, closest pairs first: if a pet stands next to a real pest, the
     * silverfish belongs to the tag closest to it, and not to the one that happens to come first.
     */
    private static void markPests(Minecraft client, List<PestName> names) {
        Set<Entity> marked = new HashSet<>();
        List<PestPairing> pairs = new ArrayList<>();
        for (PestName pest : names) {
            Entity named = pest.named();
            if (named instanceof LivingEntity && !(named instanceof ArmorStand) && !(named instanceof Player)) {
                // The mob carries the name itself: it is the body - if it is a silverfish or a bat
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
            // Once per tag: otherwise you wonder on Hypixel why one is missing - and whether it was a pet
            if (pestSkipped.size() < PEST_LOG_MAX && pestSkipped.add(-named.getId() - 1)) {
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Pests] {} ({} #{}) at {} {} not marked: no free silverfish or bat within {} blocks"
                        + " (a pet or a decoration with a pest's name?)", PestTarget.displayName(pest.rawName()),
                        named.getType().getDescriptionId(), named.getId(), (int) named.getX(), (int) named.getZ(), (int) PEST_SEARCH_RADIUS);
            }
        }
    }

    /** Highlights a pest: outline and box on its body, a line to it, the nameplate on it */
    private static void markPest(Minecraft client, Entity named, Entity body, String rawName) {
        PestTarget target = PestTarget.INSTANCE;
        pestClaimed.add(body);
        highlightPest(client, body, target);
        // The key is the pest itself, not the species: this way each gets its line. Only to the nearest: a shared key,
        // then addTracer keeps the line to the pest closest to the player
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

    /** This many IDs after a boss's tag come the lines above it: Hypixel creates the stack in one go */
    private static final int BOSS_STACK_SPAN = 4;

    /** The lines at a boss tag, without color codes: those of its stack; if none of them names an owner, all closely above it */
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
     * Outlines your own boss among the tags with the name of a slayer boss.
     *
     * Who a boss belongs to is written above it ("Name's SLAYER BOSS", formerly "Spawned by: <Name>"). Which one it is, is decided by {@link SlayerOwnBoss}: at most one. The line
     * "Spawned by" is also carried by ordinary mobs of the quest (1.19.0 drew a line to a Crypt Ghoul this way); that is why it only counts next to the tag of a boss. The mob is not
     * in the tag, it is searched for nearby, with the species the name states. Every decision is written to the log once, with the lines read; if no mob is found,
     * the listing of the surroundings follows.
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
            // Tag, mob and decision in one number; without a mob the ID is -1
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

    /** Outline and line for the mob of your own boss */
    private static void markOwnBossBody(Minecraft client, Entity tag, String tagText, Entity body) {
        if (SvenT5.isBoss(tagText, tagText.contains("Packmaster") ? SlayerBossSpawn.bossQuest(client) : null)) {
            markSvenT5(client, tag, tagText, body);
            return;
        }
        if (SlayerBossTarget.INSTANCE.highlight()) registerHighlight(body, SlayerBossTarget.INSTANCE);
        registerTracer(body, SlayerBossTarget.INSTANCE);
    }

    /** What was last in the log for the tier V Sven, and how many lines and surroundings lists there already are */
    private static SvenT5.View svenT5Logged = null;
    private static int svenT5LogLines = 0;
    private static int svenT5Dumps = 0;

    /**
     * Outline and line for the tier V Sven (see {@link SvenT5}). The mob with the ID before the tag also counts: if it is invisible and the one found is a different one (because it stands too
     * far from the tag), it is the real hitbox, not the other one. The Sven T5 Helper (ikohS) always highlights the real hitbox, independent of the switches in the Slayer tab.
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

        // Log every change once, with the tag (it shows the health), plus a few times what stands around the hitbox: this can be used to check whether the wolf is right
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

    /** The wolf that the invisible hitbox is in: first whoever sits on whom, otherwise the one wolf at its position ({@link SvenT5#hostOf}); null if that is not unambiguous */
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
     * Outlines the slayer miniboss that this name tag belongs to.
     *
     * The mob is searched for as with your own boss, with the species the miniboss's name states. The line
     * "SLAYER MINIBOSS" above it also triggers the search (without a name, so without a species). There is no counter-check here -
     * name and line are the sign itself.
     * Outline and line can be switched separately; searching happens if either of the two is on.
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
        // The line only while your own quest still needs kills (request 08.12.): not without a quest and not while your own boss is alive.
        // Per species only the nearest line: otherwise a pack of minibosses fills the screen
        if (SlayerBossSpawn.killsOpen(client)) registerTracer(body, SlayerMinibossTarget.INSTANCE);
    }

    /**
     * The mob for a name tag.
     *
     * First by ID: on Hypixel the mob comes immediately before its tag (as in the log: mob #53464, tag
     * #53465, line "SLAYER MINIBOSS" #53466; for the boss mob #53501, tag #53502, time left and "SLAYER BOSS" after it).
     * That is more reliable than proximity, because in the slayer area mobs of the same kind walk around, and a boss jumps. The search goes
     * backward through the IDs before it, a foreign creature of a different species in between is skipped. If the mob
     * has just died (its tag stays a moment longer), there is none: another zombie must not step in.
     *
     * Only if nothing can be found this way (the tags were created before the mob, or the mob stands too far away) is there a search
     * nearby with scoring: by species (see SlayerMobKind), ID shortly before the tag, visibility and proximity,
     * in that order. A mob marked as invisible is not excluded, nor is an NPC player.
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
     * The Tarantula: its cave spider is created after the spider and belongs to it, the body is the spider - that is how
     * SkyHanni does it (there the cave spider belongs to the Tarantula before it). Only this case: with zombies, for instance, there are often mobs of the same
     * species with the ID before, and those do not belong to it.
     */
    private static Entity lowestOfRun(Minecraft client, Entity best, Entity line, SlayerMobKind kind) {
        if (kind != SlayerMobKind.SPIDER || !isMobType(best, "cave_spider")) return best;
        Entity before = client.level.getEntity(best.getId() - 1);
        if (before != null && isMobType(before, "spider") && isSlayerBodyCandidate(before, line)) return before;
        return best;
    }

    /** Is the creature of this species? By the name of the species instead of the constant: it is named differently depending on the game version */
    private static boolean isMobType(Entity entity, String name) {
        return ("entity.minecraft." + name).equals(entity.getType().getDescriptionId());
    }

    /**
     * A real player (version 4 ID) or yourself. Hypixel's NPCs do not carry version 4: Hypixel builds
     * many mobs from them - presumably also the slayer bosses and minibosses (human bodies with their own appearance).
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
        // The horizontal deviation counts a lot, the height only a little - the mob stands below its tag
        double score = (dx * dx + dz * dz) * 100.0 + Math.abs(mob.getY() - line.getY());
        int back = line.getId() - mob.getId();
        if (back < 1 || back > SLAYER_ID_SPAN) score += SLAYER_NOT_ADJACENT;
        if (!kindMatches(kind, mob)) score += SLAYER_WRONG_KIND;
        if (mob.isInvisible()) score += SLAYER_INVISIBLE;
        return score;
    }

    /** Does the mob match the species the tag states? Without a statement, every one matches */
    private static boolean kindMatches(SlayerMobKind kind, Entity mob) {
        // An NPC player (real players do not even make it into the selection) is a model for any species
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

    /** Does the text name a slayer boss? The skull alone says nothing: it is on every undead */
    private static boolean isBossName(String text) {
        return SlayerBossTarget.isBossName(text);
    }

    private static String describeMob(Entity mob) {
        return mob.getType().getDescriptionId() + " #" + mob.getId() + (mob instanceof Player ? " (NPC player)" : "")
                + (mob.isInvisible() ? " (flagged invisible)" : "");
    }

    /**
     * For the log: what is around a line or a tag when no mob could be found for it.
     *
     * With ID (and its distance to the line), species, state, distance and, for tags, the text, those with the
     * next ID first. Real players, items and experience orbs are not included: they would fill
     * the log, and the mob for the tag depends on the IDs closely before it. Only a few times per session.
     */
    private static void logAround(Minecraft client, String what, Entity centre) {
        if (slayerDumps >= SLAYER_DUMP_MAX) return;
        slayerDumps++;
        dumpAround(client, what, centre);
    }

    /** The listing itself; whoever calls it limits how often */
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

    /** An outline for this tick in a color (0xRRGGBB), without a target of its own - for the Dojo helpers. Like registerHighlight it is set anew every tick */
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
     * The mob that belongs to a name tag, provided Hypixel built it from a model of its
     * own - an Armor Stand with equipment or a Display.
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
     * Hypixel's name for a mob that can otherwise only be recognized by its color.
     *
     * Tropical fish all look the same in the selection window - Hypixel builds Timil, Ember and
     * Solar from the same fish and distinguishes them only by color. Without this,
     * it would say "Tropical Fish" three times there.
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

    /** Are the point and the location in the same one of the four biomes? */
    public static boolean inSameSafariBiome(BlockPos pos, double originX, double originZ) {
        return (pos.getX() > SAFARI_CENTER_X) == (originX > SAFARI_CENTER_X)
                && (pos.getZ() > SAFARI_CENTER_Z) == (originZ > SAFARI_CENTER_Z);
    }

    // The four Safari biomes lie in a cross shape around the center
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
