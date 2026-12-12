package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;
import com.shokiteufel.shokimod.scanner.MiningState;

import java.util.List;

/**
 * When a mineshaft is worth the effort.
 *
 * One number and two check boxes, per layout: from how many corpses on the markers appear,
 * and whether Umber and Tungsten are counted. Zero means "I don't care" -
 * then the layout shows its spots as before.
 *
 * Up to 1.7.8 there were four minimum numbers here and next to them an "all or one" switch.
 * That was one question too many: what is asked is "from two Lapis on", not a matrix. The
 * old numbers remain as fields so that an existing config can be taken over
 * once - after that they are empty.
 *
 * Vanguard is no longer listed: it exists in only one layout, and there it is
 * not a criterion but the reason to go there at all.
 */
public class MineshaftRule {

    /**
     * From how many corpses on the markers appear.
     *
     * Zero means always, minus one means never: there are layouts in which you do not want
     * to mine out at all, and "never" is something different from "from a very high number on" -
     * that would be guesswork and would come on again with a full mineshaft after all.
     */
    @Expose
    public int min = 0;

    /** This value in {@link #min} means: never in this layout */
    public static final int NEVER = -1;
    /**
     * No mineshaft has more corpses than this.
     *
     * Four is the upper limit of the game, not of the mod - and it applies to all
     * corpses together. So whether Umber and Tungsten count only changes what counts
     * into the four, not how many there can be.
     */
    public static final int MAX = 4;

    /** Do Umber corpses count? */
    @Expose
    public boolean withUmber = false;

    /** Do Tungsten corpses count? */
    @Expose
    public boolean withTungsten = false;

    /**
     * The four numbers from 1.7.7/1.7.8.
     *
     * They are only read once more, when taking over the old config. Their
     * names and types stay unchanged - a number that suddenly is a check box
     * would break Gson while reading and take the whole config down with it.
     */
    @Expose
    public int lapis = 0;
    @Expose
    public int umber = 0;
    @Expose
    public int tungsten = 0;
    @Expose
    public int vanguard = 0;

    public MineshaftRule() {
    }

    public MineshaftRule(int min, boolean withUmber, boolean withTungsten) {
        this.min = min;
        this.withUmber = withUmber;
        this.withTungsten = withTungsten;
    }

    /** Is there any condition in it at all? An empty rule lets everything through */
    public boolean empty() {
        return min == 0;
    }

    /** Should this layout show nothing at all? */
    public boolean never() {
        return min == NEVER;
    }

    /**
     * Bring the old four numbers into the new form.
     *
     * The Lapis number was the intended threshold; if there was nothing there, the largest
     * of the others takes its place. Which kinds count is told by where there was a number
     * at all. Vanguard is dropped in the process - it was never meant that way.
     *
     * @return true if something was taken over
     */
    /**
     * Bring a too high number back to what is possible.
     *
     * Up to 1.9.5 it was possible to set up to eight with kinds checked - a number that no
     * mineshaft ever reaches, so the rule never showed anything. Whoever has it set
     * gets the highest sensible one.
     *
     * @return true if something was changed
     */
    public boolean clamp() {
        if (min <= MAX) return false;
        min = MAX;
        return true;
    }

    public boolean adopt() {
        if (min > 0 || (lapis <= 0 && umber <= 0 && tungsten <= 0 && vanguard <= 0)) return false;

        min = lapis > 0 ? lapis : Math.max(umber, Math.max(tungsten, vanguard));
        withUmber = umber > 0;
        withTungsten = tungsten > 0;
        lapis = umber = tungsten = vanguard = 0;
        return true;
    }

    /**
     * Does the mineshaft match this rule?
     *
     * What is counted is what the mineshaft has in total, not what is still open: the
     * question is whether it is worth it, not how far you already are.
     */
    public boolean matches(List<MiningState.Corpse> corpses) {
        if (never()) return false;
        if (empty()) return true;

        int sum = count(corpses, "Lapis");
        if (withUmber) sum += count(corpses, "Umber");
        if (withTungsten) sum += count(corpses, "Tungsten");
        return sum >= min;
    }

    private static int count(List<MiningState.Corpse> corpses, String type) {
        int sum = 0;
        for (int i = 0; i < corpses.size(); i++) {
            if (corpses.get(i).type().equalsIgnoreCase(type)) sum += corpses.get(i).total();
        }
        return sum;
    }

    /**
     * One line for menu and chat: "3 corpses (Lapis + Umber)" or "any".
     *
     * The number is a corpse count, not a Lapis count: if the check boxes are set, Umber
     * and Tungsten count into it. That is why what is counted is shown in parentheses -
     * otherwise you read "3 Lapis" and wonder why two Lapis and one Umber
     * are enough.
     */
    public String describe() {
        if (never()) return "nothing here";
        if (empty()) return "any";
        StringBuilder sorten = new StringBuilder("Lapis");
        if (withUmber) sorten.append(" + Umber");
        if (withTungsten) sorten.append(" + Tungsten");
        return min + " corpses (" + sorten + ")";
    }
}
