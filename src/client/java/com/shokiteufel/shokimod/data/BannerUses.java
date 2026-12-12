package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.handler.RareCatchAlert;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Which messages show a banner - and which design each of them currently uses.
 *
 * The design used to be in each message's own settings, except for four tiers of the find alert in the
 * sandbox. The sandbox now keeps a list of all messages with checkboxes: anyone who picks a design
 * ticks which messages it applies to. This class is the one place that knows where every message
 * stores its design.
 *
 * The accessors read {@code ModConfig.INSTANCE} only when called: the settings are replaced on loading,
 * and a list that held on to the old one would write into the void.
 */
public final class BannerUses {

    /**
     * A message with a banner.
     *
     * @param label     how it appears in the list
     * @param tag       the short mark after the name of a design in the list on the left
     * @param stored    what is in the settings (may be empty)
     * @param store     writes the name there
     * @param fallback  the name that "no longer this design" falls back to; empty means: the message's default
     * @param effective the design the message really uses
     */
    public record Use(String label, String tag, String hint, Supplier<String> stored, Consumer<String> store,
                      String fallback, Supplier<String> effective) {

        /** Does this message use the design with this name? */
        public boolean uses(String design) {
            return design != null && design.trim().equalsIgnoreCase(effective.get());
        }

        /** Does the message already use this design on its own when nothing is entered? */
        public boolean isDefault(String design) {
            String saved = stored.get();
            store.accept(fallback);
            boolean same = uses(design);
            store.accept(saved);
            return same;
        }

        /** Tick: use this design. Untick: back to the message's default */
        public void toggle(String design) {
            if (uses(design)) store.accept(fallback);
            else store.accept(design);
        }
    }

    private BannerUses() {
    }

    private static ModConfig.BannerCategory banner() {
        return ModConfig.INSTANCE.chat.banner;
    }

    /** The name of the design that an entered name really means - an unknown name falls to the first */
    private static String resolved(String name) {
        return banner().designOrDefault(name).name.trim().toLowerCase(Locale.ROOT);
    }

    /** All messages with a banner, in the order of the list */
    public static List<Use> all() {
        List<Use> out = new ArrayList<>();
        for (int tier = 1; tier <= ModConfig.RareLootCategory.TIERS; tier++) {
            int n = tier;
            out.add(new Use("Rare loot T" + n, "T" + n, "Rare loot, tier " + n,
                    () -> ModConfig.INSTANCE.chat.rareLoot.designFor(n),
                    name -> ModConfig.INSTANCE.chat.rareLoot.setDesign(n, name),
                    "Classic band",
                    () -> resolved(ModConfig.INSTANCE.chat.rareLoot.designFor(n))));
        }
        out.add(new Use("Dye alert", "Dye", "The dye alert in Rare loot",
                () -> ModConfig.INSTANCE.chat.rareLoot.dyeDesign,
                name -> ModConfig.INSTANCE.chat.rareLoot.dyeDesign = name,
                "Dye alert",
                () -> resolved(ModConfig.INSTANCE.chat.rareLoot.dyeDesign)));
        out.add(new Use("Rare catch", "Catch", "Rare sea creature catches",
                () -> ModConfig.INSTANCE.fishing.rareCatch.bannerDesign,
                name -> ModConfig.INSTANCE.fishing.rareCatch.bannerDesign = name,
                "",
                () -> RareCatchAlert.design().name.trim().toLowerCase(Locale.ROOT)));
        out.add(new Use("Out of air", "Air", "The warning when you are about to drown",
                () -> ModConfig.INSTANCE.fishing.air.bannerDesign,
                name -> ModConfig.INSTANCE.fishing.air.bannerDesign = name,
                "Feesh",
                () -> resolved(ModConfig.INSTANCE.fishing.air.bannerDesign)));
        // Both cocoon messages belong to 26.3: with the switch off they are not in the list (the setting stays saved)
        if (FeatureGate.update263()) {
            out.add(new Use("Cocoon", "Cocoon", "A sea creature of yours was cocooned",
                    () -> ModConfig.INSTANCE.fishing.cocoon.bannerDesign,
                    name -> ModConfig.INSTANCE.fishing.cocoon.bannerDesign = name,
                    BannerDesign.ALERT_BAND,
                    () -> resolved(ModConfig.INSTANCE.fishing.cocoon.bannerDesign)));
        }
        out.add(new Use("Hotspot gone", "Spot", "The warning when your hotspot despawns",
                () -> ModConfig.INSTANCE.fishing.hotspot.warningDesign,
                name -> ModConfig.INSTANCE.fishing.hotspot.warningDesign = name,
                "Classic band",
                () -> resolved(ModConfig.INSTANCE.fishing.hotspot.warningDesign)));
        out.add(new Use("Pet maxed", "Pet", "A pet reaches its top level",
                () -> ModConfig.INSTANCE.inventory.pets.petMax.bannerDesign,
                name -> ModConfig.INSTANCE.inventory.pets.petMax.bannerDesign = name,
                "",
                () -> resolved(ModConfig.INSTANCE.inventory.pets.petMax.bannerDesign)));
        out.add(new Use("Guild events", "Guild", "The guild event start and end banners",
                () -> ModConfig.INSTANCE.guild.events.bannerDesign,
                name -> ModConfig.INSTANCE.guild.events.bannerDesign = name,
                "Classic band",
                () -> resolved(ModConfig.INSTANCE.guild.events.bannerDesign)));

        // The messages that showed a fixed band up to 1.16.19
        out.add(new Use("Deployables", "Dep", "Warnings about power orbs, flares, lanterns, totems and black holes",
                () -> ModConfig.INSTANCE.deployables.bannerDesign,
                name -> ModConfig.INSTANCE.deployables.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.deployables.bannerDesign)));
        out.add(new Use("Umberella", "Umb", "The Umberella warnings",
                () -> ModConfig.INSTANCE.deployables.umberellaAlert.bannerDesign,
                name -> ModConfig.INSTANCE.deployables.umberellaAlert.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.deployables.umberellaAlert.bannerDesign)));
        out.add(new Use("Deployable replaced", "Repl", "A deployable removed because you put a new one down",
                () -> ModConfig.INSTANCE.deployables.endings.bannerDesign,
                name -> ModConfig.INSTANCE.deployables.endings.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.deployables.endings.bannerDesign)));
        out.add(new Use("Effects", "Eff", "Effect warnings: about to end, ran out, still off",
                () -> ModConfig.INSTANCE.effects.bannerDesign,
                name -> ModConfig.INSTANCE.effects.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.effects.bannerDesign)));
        out.add(new Use("Chat rules", "Chat", "The banners of your chat rules",
                () -> ModConfig.INSTANCE.chat.announcementDesign,
                name -> ModConfig.INSTANCE.chat.announcementDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.chat.announcementDesign)));
        out.add(new Use("Shiny critter", "Shiny", "A Sparkling critter shows up in the Safari",
                () -> ModConfig.INSTANCE.mobVisuals.safari.shinyBannerDesign,
                name -> ModConfig.INSTANCE.mobVisuals.safari.shinyBannerDesign = name,
                BannerDesign.ALERT_BAND_LONG,
                () -> resolved(ModConfig.INSTANCE.mobVisuals.safari.shinyBannerDesign)));
        out.add(new Use("Mining ability", "Ability", "The pickaxe ability is ready again",
                () -> ModConfig.INSTANCE.mining.hud.readyBannerDesign,
                name -> ModConfig.INSTANCE.mining.hud.readyBannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.mining.hud.readyBannerDesign)));
        out.add(new Use("Mineshaft", "Shaft", "Which Glacite Mineshaft you entered",
                () -> ModConfig.INSTANCE.mining.mineshaft.announceBannerDesign,
                name -> ModConfig.INSTANCE.mining.mineshaft.announceBannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.mining.mineshaft.announceBannerDesign)));
        out.add(new Use("Slayer boss", "Slayer", "Your Slayer boss has spawned",
                () -> ModConfig.INSTANCE.slayer.spawnBannerDesign,
                name -> ModConfig.INSTANCE.slayer.spawnBannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.slayer.spawnBannerDesign)));
        if (FeatureGate.update263()) {
            out.add(new Use("Slayer cocoon", "SCocoon", "Your Slayer boss was cocooned",
                    () -> ModConfig.INSTANCE.slayer.cocoonBannerDesign,
                    name -> ModConfig.INSTANCE.slayer.cocoonBannerDesign = name,
                    BannerDesign.ALERT_BAND,
                    () -> resolved(ModConfig.INSTANCE.slayer.cocoonBannerDesign)));
        }
        out.add(new Use("Cold", "Cold", "The warning when your cold gets close to freezing",
                () -> ModConfig.INSTANCE.mining.cold.bannerDesign,
                name -> ModConfig.INSTANCE.mining.cold.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.mining.cold.bannerDesign)));
        out.add(new Use("Forge", "Forge", "A forge slot is almost done or ready",
                () -> ModConfig.INSTANCE.mining.forge.bannerDesign,
                name -> ModConfig.INSTANCE.mining.forge.bannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.mining.forge.bannerDesign)));
        out.add(new Use("Dark Auction", "DA", "The warning shortly before the Dark Auction opens",
                () -> ModConfig.INSTANCE.chat.reminder.darkAuctionBannerDesign,
                name -> ModConfig.INSTANCE.chat.reminder.darkAuctionBannerDesign = name,
                BannerDesign.ALERT_BAND,
                () -> resolved(ModConfig.INSTANCE.chat.reminder.darkAuctionBannerDesign)));
        return out;
    }

    /**
     * The short marks of the messages that use this design: "T1, 2, 3, 4, Catch".
     * Empty if none uses it.
     */
    public static String tags(String design) {
        StringBuilder tiers = new StringBuilder();
        StringBuilder others = new StringBuilder();
        for (Use use : all()) {
            if (!use.uses(design)) continue;
            if (use.tag().length() == 2 && use.tag().charAt(0) == 'T' && Character.isDigit(use.tag().charAt(1))) {
                tiers.append(tiers.length() == 0 ? "T" : ", ").append(use.tag().charAt(1));
            } else {
                others.append(others.length() == 0 ? "" : ", ").append(use.tag());
            }
        }
        if (tiers.length() == 0) return others.toString();
        return others.length() == 0 ? tiers.toString() : tiers + ", " + others;
    }

    /**
     * A design is renamed: the messages that use it under the old name use it under the
     * new one afterwards. Otherwise they would silently fall back to the first design as soon as you change one character in the name.
     */
    public static void rename(String oldName, String newName) {
        if (oldName == null || newName == null || oldName.equalsIgnoreCase(newName)) return;
        for (Use use : all()) {
            String saved = use.stored().get();
            if (saved != null && saved.trim().equalsIgnoreCase(oldName.trim())) use.store().accept(newName);
        }
    }
}
