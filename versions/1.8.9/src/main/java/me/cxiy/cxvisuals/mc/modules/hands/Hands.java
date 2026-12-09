package me.cxiy.cxvisuals.mc.modules.hands;

import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.hands.HandView;
import me.cxiy.cxvisuals.modules.hands.HandsModule;
import me.cxiy.cxvisuals.modules.hands.PoseSink;
import me.cxiy.cxvisuals.modules.hands.SwingAnimation;

public final class Hands {
  private static final long START = System.nanoTime();

  private static final class GlSink implements PoseSink {
    @Override
    public void translate(float x, float y, float z) {
      GlStateManager.translate(x, y, z);
    }

    @Override
    public void rotateX(float degrees) {
      GlStateManager.rotate(degrees, 1.0F, 0.0F, 0.0F);
    }

    @Override
    public void rotateY(float degrees) {
      GlStateManager.rotate(degrees, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public void rotateZ(float degrees) {
      GlStateManager.rotate(degrees, 0.0F, 0.0F, 1.0F);
    }

    @Override
    public void scale(float factor) {
      GlStateManager.scale(factor, factor, factor);
    }
  }

  private static final GlSink SINK = new GlSink();
  private static HandsModule module;

  private Hands() {}

  public static HandsModule create(McKeyBinder keys) {
    module = new HandsModule(keys);
    return module;
  }

  public static HandsModule module() {
    return module;
  }

  private static boolean active() {
    return module != null && module.enabled.get();
  }

  /** Moves the held item to the view's resting place; call before the vanilla offsets. */
  public static void position() {
    if (active()) {
      module.main.position(SINK, 1);
    }
  }

  /** Orients the held item and applies the idle spin; call just before it is drawn. */
  public static void item() {
    if (!active()) {
      return;
    }
    module.main.orient(SINK, 1);
    float spin = module.idleAngle((System.nanoTime() - START) / 1.0e9);
    if (spin != 0.0F) {
      SINK.rotateY(spin);
    }
  }

  /** Whether the chosen swing animation replaces the vanilla swing motion. */
  public static boolean replacesSwing() {
    return active() && module.animation.get().replacesVanilla();
  }

  /** Applies the chosen swing animation for the given swing progress. */
  public static void swing(float attack) {
    module.animation.get().apply(SINK, attack, 1, module.intensity.get().floatValue());
  }

  public static float equipHeight(float vanilla) {
    return active() ? module.equipHeight(vanilla) : vanilla;
  }

  public static int swingDuration(int vanilla) {
    return active() ? module.swingDuration(vanilla) : vanilla;
  }
}
