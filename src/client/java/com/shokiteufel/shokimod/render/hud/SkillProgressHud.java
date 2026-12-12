package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory.SkillInfo;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SkillProgress;
import com.shokiteufel.shokimod.util.SkillLevels.Skill;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The line for the skill's progress: "[35] +12.4 Mining (12,345/40,000)", with the skill's icon in front.
 *
 * Origin of the idea: SkyHanni ("Skill Progress Display"). It is shown for three seconds after every gain (with "Always show" all the time) and only if
 * the skill's current value has been read; in the HUD editor ({@code /shoki hud}) always, with an example, so that it can be placed. The bar below it
 * is a box of its own ({@link SkillBarHud}).
 */
public final class SkillProgressHud {

    private SkillProgressHud() {
    }

    /** Does the display have something to say now? Without the editor: a skill with a read value, fresh or with "Always show" */
    static boolean hasContent(long now) {
        SkillProgressCategory c = ModConfig.INSTANCE.skillProgress;
        Skill skill = SkillProgress.activeSkill();
        if (skill == null || SkillProgress.infoOf(skill) == null) return false;
        return c.alwaysShow || now - SkillProgress.lastUpdateAt() <= SkillProgress.SHOW_MILLIS;
    }

    /** Should the box be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.skillProgress.enabled) return false;
        return hasContent(System.currentTimeMillis()) || HudEditorScreen.isOpen();
    }

    /** The skill's icon: the same one SkyHanni uses */
    static ItemStack iconOf(Skill skill) {
        return new ItemStack(switch (skill) {
            case COMBAT -> Items.GOLDEN_SWORD;
            case FARMING -> Items.GOLDEN_HOE;
            case FISHING -> Items.FISHING_ROD;
            case MINING -> Items.GOLDEN_PICKAXE;
            case FORAGING -> Items.GOLDEN_AXE;
            case ENCHANTING -> Items.ENCHANTING_TABLE;
            case ALCHEMY -> Items.BREWING_STAND;
            case CARPENTRY -> Items.CRAFTING_TABLE;
            case TAMING -> Items.POLAR_BEAR_SPAWN_EGG;
            case HUNTING -> Items.LEAD;
        });
    }

    /** The example in the editor as long as nothing has been read yet */
    static SkillInfo sample() {
        SkillInfo info = new SkillInfo();
        info.level = 35;
        info.currentXp = 12_345L;
        info.currentXpMax = 40_000L;
        info.overflowLevel = 35;
        info.overflowCurrentXp = 12_345L;
        info.overflowCurrentXpMax = 40_000L;
        info.lastGain = "12.4";
        return info;
    }

    public static HudPanel build() {
        SkillProgressCategory c = ModConfig.INSTANCE.skillProgress;
        Skill skill = SkillProgress.activeSkill();
        SkillInfo info = skill == null ? null : SkillProgress.infoOf(skill);
        if (info == null) {
            skill = Skill.MINING;
            info = sample();
        }
        String text = SkillProgress.displayText(skill, info, c);
        HudPanel panel = new HudPanel();
        if (c.useIcon) {
            panel.icon(iconOf(skill), text, "", HudColours.WHITE, HudColours.WHITE);
        } else {
            panel.line(text, HudColours.WHITE);
        }
        return panel;
    }
}
