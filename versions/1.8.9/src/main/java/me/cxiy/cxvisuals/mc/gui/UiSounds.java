package me.cxiy.cxvisuals.mc.gui;

import java.util.Locale;
import me.cxiy.cxvisuals.gui.Sound;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.util.Identifier;

/** Plays the shared interface cues and vanilla sounds as UI feedback. */
public final class UiSounds {
  private static final float FULL = 100.0F;
  private static final float STEP_SHARE = 0.55F;
  private static final long STEP_GAP_NANOS = 40_000_000L;
  private static final float[] STEP_PITCH = {1.0F, 0.94F, 1.06F, 0.97F, 1.03F, 0.91F};

  private static long lastStep;
  private static int stepIndex;

  private UiSounds() {}

  public static void init() {
    Sound.sink(UiSounds::play);
  }

  private static void play(Sound.Cue cue) {
    float volume = CxVisuals.registry().client().menuVolume.get().floatValue() / FULL;
    if (volume <= 0.0F) {
      return;
    }
    if (cue == Sound.Cue.STEP) {
      long now = System.nanoTime();
      if (now - lastStep < STEP_GAP_NANOS) {
        return;
      }
      lastStep = now;
      volume *= STEP_SHARE;
    }
    float pitch = cue == Sound.Cue.STEP ? STEP_PITCH[stepIndex++ % STEP_PITCH.length] : 1.0F;
    Identifier sound =
        new Identifier(CxVisualsClient.MOD_ID, "ui." + cue.name().toLowerCase(Locale.ROOT));
    play(sound, volume, pitch);
  }

  /** Plays a non-positional UI sound at the given volume and pitch. */
  public static void play(Identifier sound, float volume, float pitch) {
    MinecraftClient.getInstance().getSoundManager().play(new UiSound(sound, volume, pitch));
  }

  /** Plays a vanilla sound event as UI feedback. */
  public static void vanilla(String event, float pitch) {
    play(new Identifier(event), 1.0F, pitch);
  }

  private static final class UiSound extends AbstractSoundInstance {
    UiSound(Identifier id, float volume, float pitch) {
      super(id);
      this.volume = volume;
      this.pitch = pitch;
      this.attenuationType = SoundInstance.AttenuationType.NONE;
    }
  }
}
