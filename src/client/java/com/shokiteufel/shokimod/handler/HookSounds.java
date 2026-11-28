package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractSoundInstanceAccessor;
import com.shokiteufel.shokimod.util.ModSound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

/**
 * Andere Toene leiser stellen - zwei voneinander unabhaengige Einstellungen, jede mit eigenem Anteil:
 * <ul>
 *   <li><b>Fishing > Hook display > Quiet other sounds</b>: solange der eigene Haken draussen ist (Angel in der Haupthand).</li>
 *   <li><b>Fishing > Frozen Blaze > Quiet other sounds</b> (seit 2.7.2): solange die Blazing Aura wirkt ({@link FrozenBlaze#auraActive()}) - mit dem ganzen Set, die 30
 *       Sekunden nach der letzten Bewegung, auch zwischen den Wuerfen und ohne Haken. Wunsch des Users (28.11.): "in der Frozen-Blaze-Kategorie und unabhaengig von der
 *       anderen".</li>
 * </ul>
 * Treffen beide zu, gilt der staerkere Anteil.
 *
 * <p>Wunsch des Users (28.11.): "genau diesen Sound lauter machen um 100 % und alles andere um 50-100 % leiser". Minecraft begrenzt die Lautstaerke eines Tons auf
 * 100 %; der Biss-Ton kommt schon mit 1.00 (Fishing log), also bleibt er, wie er ist, und alles andere wird um den eingestellten Anteil leiser. Das Ergebnis ist
 * dasselbe: der Biss-Ton ist der laute.
 *
 * <p><b>Pling louder by</b> (seit 2.7.10, Wunsch des Users, 28.11.: "ein Fishing-Pling-Sound lauter einstellbar, +100 bis +400 %", in beiden Kategorien, je mit eigenem
 * Wert): Der Biss-Ton selbst wird nie leiser, aber auf Wunsch lauter. Eine hoehere Lautstaerke im Ton bringt nichts - {@code SoundEngine.calculateVolume} klemmt sie
 * vor der Kategorie auf 0 bis 1 (am Bytecode von 26.3 nachgesehen: {@code Mth.clamp(volume, 0, 1) * clamp(Kategorie, 0, 1) * gainBySource}). Mehrere gleichzeitige
 * Toene addieren sich dagegen: +100 % ist eine zusaetzliche Kopie in voller Lautstaerke, +400 % sind vier, dazwischen die letzte Kopie nur zum Teil ({@link #extraCopies}).
 * Die Kopien spielt {@link ModSound#playCopies} (als Ton der Mod gekennzeichnet: sie loesen weder den Alarm aus dem Biss-Ton noch eine weitere Runde Kopien aus). Gilt
 * unter denselben Bedingungen wie das Leiserstellen - die Einstellung "Quiet other sounds" der jeweiligen Kategorie an, und der Haken draussen bzw. die Aura wirkt.
 * Eine Stummschaltung ({@link SoundMute#wouldCancel}) hat Vorrang: was sie verschluckt, wird nicht verdoppelt.
 *
 * <p>Nie angefasst werden: der Biss-Ton selbst, jeder Ton, den die Mod selbst spielt ({@link ModSound}; Vorgabe des Users: "die Sounds, die von ShokiMod kommen,
 * sollen weiterhin abgespielt werden"), und jeder Ton, den die Stummschaltung ohnehin verschluckt ({@link SoundMute#wouldCancel}; sie erkennt das Geschenk an der
 * unveraenderten Lautstaerke). Die eigenen Audiodateien der Mod laufen nicht durch Minecrafts Tonsystem und sind davon nicht betroffen.
 *
 * <p>Der Einsprung ist {@code SoundEngine.play} ({@code HookSoundMixin}; jeder Ton genau einmal, auch die zeitverzoegerten weit entfernten), vor dem Abspielen; die
 * Lautstaerke wird im Feld des Tons gesetzt.
 */
public final class HookSounds {

    private HookSounds() {
    }

    /**
     * Wird dieser Ton leiser gestellt? Rein - jede Bedingung ein Ausschluss.
     *
     * @param featureOn   ob irgendeine der beiden Einstellungen jetzt zutrifft (Haken draussen, oder die Aura wirkt)
     * @param own         ob die Mod den Ton selbst spielt
     * @param quietTime   ob jetzt eine Zeit ist, in der leiser gestellt wird (siehe {@link #percentFor})
     * @param bite        ob es der Biss-Ton ist
     * @param wouldCancel ob die Stummschaltung ihn ohnehin verschluckt
     */
    static boolean shouldQuiet(boolean featureOn, boolean own, boolean quietTime, boolean bite, boolean wouldCancel) {
        return featureOn && quietTime && !own && !bite && !wouldCancel;
    }

    /**
     * Um wie viel Prozent jetzt leiser gestellt wird - der staerkere Anteil der Einstellungen, die gerade zutreffen; eine Zahl unter null, wenn keine zutrifft.
     *
     * @param hookQuiet   ob "Quiet other sounds" bei der Hook display an ist UND der eigene Haken draussen ist
     * @param hookPercent sein Anteil
     * @param auraQuiet   ob "Quiet other sounds" bei Frozen Blaze an ist UND die Blazing Aura wirkt
     * @param auraPercent sein Anteil
     */
    static float percentFor(boolean hookQuiet, float hookPercent, boolean auraQuiet, float auraPercent) {
        float best = -1.0f;
        if (hookQuiet && !Float.isNaN(hookPercent)) best = Math.max(best, clamp(hookPercent));
        if (auraQuiet && !Float.isNaN(auraPercent)) best = Math.max(best, clamp(auraPercent));
        return best;
    }

    private static float clamp(float percent) {
        return Math.max(0.0f, Math.min(100.0f, percent));
    }

    /** Hoechstwert von "Pling louder by": 400 % = fuenffache Lautstaerke, also vier zusaetzliche Kopien */
    static final float MAX_LOUDER = 400.0f;
    /** Mehr Kopien als vier braucht es nie (MAX_LOUDER / 100) */
    private static final int MAX_COPIES = 4;
    private static final float[] NO_COPIES = new float[0];

    /**
     * Um wie viel Prozent jetzt der Biss-Ton lauter gemacht wird - der groessere Wert der Einstellungen, die gerade zutreffen; 0, wenn keine zutrifft oder keine etwas
     * will. Ein Unsinn ({@code NaN}) zaehlt nicht, ein Wert ausserhalb von 0 bis 400 wird zurechtgerueckt.
     *
     * @param hookActive   ob "Quiet other sounds" bei der Hook display an ist UND der eigene Haken draussen ist
     * @param hookPercent  sein "Pling louder by"
     * @param auraActive   ob "Quiet other sounds" bei Frozen Blaze an ist UND die Blazing Aura wirkt
     * @param auraPercent  sein "Pling louder by"
     */
    static float louderFor(boolean hookActive, float hookPercent, boolean auraActive, float auraPercent) {
        float best = 0.0f;
        if (hookActive && !Float.isNaN(hookPercent)) best = Math.max(best, clampLouder(hookPercent));
        if (auraActive && !Float.isNaN(auraPercent)) best = Math.max(best, clampLouder(auraPercent));
        return best;
    }

    private static float clampLouder(float percent) {
        return Math.max(0.0f, Math.min(MAX_LOUDER, percent));
    }

    /**
     * Wird zum Biss-Ton jetzt etwas dazugespielt? Rein - jede Bedingung ein Ausschluss. Ein Ton der Mod selbst kommt hier nie an ({@link ModSound#active()} schliesst ihn vorher aus).
     *
     * @param louder      "Pling louder by" in Prozent, wie {@link #louderFor} es nennt
     * @param bite        ob es der Biss-Ton ist
     * @param wouldCancel ob die Stummschaltung ihn ohnehin verschluckt
     */
    static boolean shouldBoost(float louder, boolean bite, boolean wouldCancel) {
        return louder > 0.0f && bite && !wouldCancel;
    }

    /**
     * Die zusaetzlichen Kopien fuer "Pling louder by": je Kopie der Anteil der Lautstaerke des Originals. Gleichzeitige Toene addieren sich, also ergeben das Original
     * und die Kopien zusammen {@code 1 + percent / 100} mal die Lautstaerke: 100 gibt eine volle Kopie (doppelt so laut), 250 zwei volle und eine halbe, 400 vier volle.
     *
     * @param percent um wie viel Prozent lauter; 0, ein negativer Wert und {@code NaN} geben keine Kopie, ueber 400 wird auf 400 zurechtgerueckt
     */
    static float[] extraCopies(float percent) {
        if (Float.isNaN(percent) || percent <= 0.0f) return NO_COPIES;
        float remaining = Math.min(MAX_LOUDER, percent) / 100.0f;
        float[] copies = new float[MAX_COPIES];
        int n = 0;
        while (remaining > 1.0e-4f && n < MAX_COPIES) {
            float take = Math.min(1.0f, remaining);
            copies[n++] = take;
            remaining -= take;
        }
        return n == MAX_COPIES ? copies : java.util.Arrays.copyOf(copies, n);
    }

    /**
     * Die Lautstaerke, um den Anteil leiser.
     *
     * @param percent um wie viel Prozent leiser (0 aendert nichts, 100 macht stumm); ausserhalb davon wird auf 0 bis 100 zurechtgerueckt, ein Unsinn ({@code NaN})
     *                aendert nichts
     */
    static float quieter(float volume, float percent) {
        if (Float.isNaN(percent)) return volume;
        return volume * (1.0f - clamp(percent) / 100.0f);
    }

    /** Vom Mixin an {@code SoundEngine.play}: laeuft bei jedem Ton, also zuerst der billigste Ausschluss (beide Einstellungen aus) */
    public static void onPlay(SoundInstance sound) {
        boolean hookFeature = FeatureGate.hookSounds();
        boolean auraFeature = FeatureGate.auraSounds();
        if (sound == null || (!hookFeature && !auraFeature)) return;
        // Ein Werkzeug darf das Spiel nie selbst zum Absturz bringen: Im Zweifel bleibt der Ton, wie er ist
        try {
            if (ModSound.active()) return;
            if (!(sound instanceof AbstractSoundInstance) || !(sound instanceof AbstractSoundInstanceAccessor accessor)) return;
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (player == null || !GameState.Server.isSkyblock()) return;

            boolean hookOut = false;
            if (hookFeature) {
                // OwnHook: auch ein Haken, den player.fishing nach schnellem Wiederauswerfen nicht mehr nennt
                FishingHook hook = OwnHook.of(player);
                hookOut = hook != null && !hook.isRemoved() && player.getMainHandItem().is(Items.FISHING_ROD);
            }
            boolean auraOn = auraFeature && FrozenBlaze.auraActive();
            ModConfig.HookDisplayCategory hookCfg = ModConfig.INSTANCE.fishing.hookDisplay;
            ModConfig.FrozenBlazeCategory auraCfg = ModConfig.INSTANCE.fishing.frozenBlaze;
            float percent = percentFor(hookOut, hookCfg.quietOthersBy, auraOn, auraCfg.quietSoundsBy);
            float louder = louderFor(hookOut, hookCfg.plingLouderBy, auraOn, auraCfg.plingLouderBy);
            if (percent < 0.0f && louder <= 0.0f) return;

            Identifier id = sound.getIdentifier();
            float volume = accessor.shokimod$volume();
            float pitch = accessor.shokimod$pitch();
            boolean bite = id != null && FishingHookDisplay.isBiteSound(id.getNamespace(), id.getPath(), pitch, volume);
            boolean mute = SoundMute.wouldCancel(id, volume);
            if (bite) {
                // Der Biss-Ton selbst wird nie leiser; auf Wunsch lauter, mit zusaetzlichen Kopien (eine hoehere Lautstaerke klemmt Minecraft ab)
                if (shouldBoost(louder, true, mute)) ModSound.playCopies(sound, volume, pitch, extraCopies(louder));
                return;
            }
            if (percent < 0.0f || !shouldQuiet(true, false, true, false, mute)) return;
            accessor.shokimod$setVolume(quieter(volume, percent));
        } catch (RuntimeException | LinkageError e) {
            // Dann bleibt der Ton, wie er ist
        }
    }
}
