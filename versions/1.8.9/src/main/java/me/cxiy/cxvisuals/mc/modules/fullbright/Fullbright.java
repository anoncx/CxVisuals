package me.cxiy.cxvisuals.mc.modules.fullbright;

import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.fullbright.FullbrightModule;

public final class Fullbright {
  private static final int CHANNELS = 3;
  private static final int MAX = 255;

  private static FullbrightModule module;

  private Fullbright() {}

  public static FullbrightModule create(McKeyBinder keys) {
    module = new FullbrightModule(keys);
    return module;
  }

  public static FullbrightModule module() {
    return module;
  }

  /** Brightens the freshly computed lightmap in place according to the active mode. */
  public static void apply(int[] pixels) {
    if (module == null || !module.live()) {
      return;
    }
    boolean tinted = module.tinted();
    float[] tint = {module.tintRed(), module.tintGreen(), module.tintBlue()};
    float floor;
    float lift;
    switch (module.mode.get()) {
      case LUMINANCE -> {
        floor = module.floor();
        lift = 0.0F;
      }
      case GAMMA -> {
        floor = FullbrightModule.DARKEST;
        lift = module.gammaBoost();
      }
      default -> {
        floor = 0.0F;
        lift = module.nightVision();
      }
    }
    lift = Math.min(1.0F, Math.max(0.0F, lift));
    for (int i = 0; i < pixels.length; i++) {
      int argb = pixels[i];
      int out = 0xFF000000;
      for (int channel = 0; channel < CHANNELS; channel++) {
        int shift = 16 - channel * 8;
        float scale = tinted ? tint[channel] : 1.0F;
        float value = ((argb >> shift) & MAX) * scale;
        value = value + (MAX - value) * lift;
        value = Math.max(value, floor * MAX * scale);
        out |= Math.min(MAX, Math.round(value)) << shift;
      }
      pixels[i] = out;
    }
  }
}
