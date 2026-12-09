package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.gui.spatial.Warp;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import org.joml.Matrix4f;

/** Tilts everything drawn between {@code begin} or {@code place} and {@code end}. */
public final class GuiTilt {
  private static final Matrix4f MATRIX = new Matrix4f();
  private static final float OPAQUE = 1.0F;

  private static boolean open;
  private static boolean capture;
  private static float opacity = OPAQUE;

  private GuiTilt() {}

  /** Tilts by {@code warp}; {@code layered} draws flat offscreen first and tilts the result. */
  public static boolean begin(Gfx gfx, Warp warp, boolean layered) {
    if (open || warp.flat()) {
      return false;
    }
    open = true;
    capture = layered;
    opacity = OPAQUE;
    warp.matrix(MATRIX);
    if (capture) {
      ScreenLayer.open();
    } else {
      gfx.tilt(MATRIX);
    }
    return true;
  }

  /** Draws offscreen and places the result with the 3x3 homography {@code rows}. */
  public static boolean place(Gfx gfx, float[] rows, float alpha) {
    if (open) {
      return false;
    }
    open = true;
    capture = true;
    opacity = alpha;
    MATRIX.set(
        rows[0], rows[3], 0.0F, rows[6], rows[1], rows[4], 0.0F, rows[7], 0.0F, 0.0F, 0.0F, 0.0F,
        rows[2], rows[5], 0.0F, rows[8]);
    ScreenLayer.open();
    return true;
  }

  public static void end(Gfx gfx) {
    if (!open) {
      return;
    }
    open = false;
    if (capture) {
      ScreenLayer.close();
      gfx.tilt(MATRIX);
      gfx.submit(
          Dissolve.pending()
              ? Dissolve.element(gfx.guiWidth(), gfx.guiHeight())
              : ScreenLayer.element(gfx.guiWidth(), gfx.guiHeight(), opacity));
    }
    gfx.tilt(null);
    Dissolve.clear();
  }

  public static boolean active() {
    return open;
  }
}
