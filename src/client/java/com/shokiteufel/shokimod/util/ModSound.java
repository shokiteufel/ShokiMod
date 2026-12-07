package com.shokiteufel.shokimod.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Jeder Ton, den die Mod über Minecrafts Tonsystem spielt, geht hier durch - und ist damit als "von ShokiMod" gekennzeichnet.
 *
 * Anlass (28.11.2026): Das Fishing log zeigte, dass Hypixels Biss-Ton ein Notenblock-Pling ist ({@code minecraft:block.note_block.pling}, Tonhöhe 1.00, Lautstärke
 * 1.00). Die Mod spielt selbst Notenblock-Plings (Cocoon-Warnungen mit genau diesen Werten, Erinnerungen mit anderen), und alle Töne - auch die der Mod - laufen durch
 * dieselbe Stelle ({@code SoundManager.play}). Eine Funktion, die Töne erkennt oder leiser stellt, muss die eigenen auseinanderhalten können: Der Alarm aus dem
 * Biss-Ton darf nicht von einem eigenen Pling ausgelöst werden, und die Lautstärke-Einstellung darf die eigenen Töne nie verändern ("die Sounds, die von
 * ShokiMod kommen, sollen weiterhin abgespielt werden").
 *
 * Die Kennzeichnung ist eine Marke am Faden, die nur während des Abspielens gilt - der Ton wird in demselben Aufruf gestartet, also sieht der Einsprung in
 * {@code SoundManager.play} sie ({@link #active()}). Die eigenen Audiodateien ({@link CustomSoundPlayer}) laufen über Javas Audio und nicht durch Minecrafts Tonsystem;
 * sie brauchen keine Marke.
 *
 * Wer einen neuen Ton spielen will, nimmt {@link #play} oder {@link #playUi}; ein Test ({@code ModSoundSourceTest}) schlägt an, wenn irgendwo im Quelltext direkt
 * gespielt wird.
 */
public final class ModSound {

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private ModSound() {
    }

    /** Spielt gerade die Mod einen Ton (auf diesem Faden)? Für den Einsprung in {@code SoundManager.play} */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /** Führt die Aktion aus, während alles, was dabei klingt, als Ton der Mod gilt. Verschachtelt, und die Marke fällt auch bei einem Fehler wieder */
    public static void run(Runnable action) {
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            action.run();
        } finally {
            depth[0]--;
        }
    }

    /** Ein Ton beim Spieler, wie {@code player.playSound(event, volume, pitch)} */
    public static void play(LocalPlayer player, SoundEvent event, float volume, float pitch) {
        run(() -> player.playSound(event, volume, pitch));
    }

    /** Ein Ton der Oberfläche (ohne Ort), wie {@code SimpleSoundInstance.forUI(event, pitch, volume)} */
    public static void playUi(SoundEvent event, float pitch, float volume) {
        run(() -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume)));
    }

    /**
     * Zusätzliche Kopien eines Tons, im selben Augenblick und am selben Ort, mit derselben Tonhöhe - um ihn lauter zu machen (Fishing > Pling louder by). Minecraft
     * begrenzt einen einzelnen Ton auf 100 % (in {@code SoundEngine.calculateVolume} wird die Lautstärke des Tons vor der Kategorie auf 0 bis 1 geklemmt), eine
     * höhere Zahl im Ton bringt also nichts; mehrere gleichzeitige Töne addieren sich dagegen.
     *
     * @param original  der Ton, der gerade abgespielt wird (Ort, Quelle und Dämpfung werden von ihm übernommen)
     * @param volume    seine Lautstärke
     * @param pitch     seine Tonhöhe
     * @param fractions je Kopie der Anteil der Lautstärke (1.0 = ganz so laut wie das Original)
     */
    public static void playCopies(SoundInstance original, float volume, float pitch, float[] fractions) {
        if (original == null || fractions == null || fractions.length == 0) return;
        Identifier id = original.getIdentifier();
        if (id == null) return;
        Minecraft client = Minecraft.getInstance();
        run(() -> {
            for (float fraction : fractions) {
                if (!(fraction > 0.0f)) continue;
                client.getSoundManager().play(new SimpleSoundInstance(id, original.getSource(), volume * fraction, pitch, SoundInstance.createUnseededRandom(), false, 0,
                        original.getAttenuation(), original.getX(), original.getY(), original.getZ(), original.isRelative()));
            }
        });
    }
}
