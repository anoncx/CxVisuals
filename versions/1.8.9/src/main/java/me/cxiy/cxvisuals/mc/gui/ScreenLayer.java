package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.legacy.gpu.GuiElementRenderState;
import me.cxiy.cxvisuals.legacy.gpu.ScreenRectangle;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import org.joml.Matrix3x2f;

/** The offscreen layer a tilted or dissolving window is drawn into before it is composited. */
public final class ScreenLayer {
  private static final Matrix3x2f IDENTITY = new Matrix3x2f();
  private static final int OPAQUE = 0xFFFFFFFF;

  private static final Target TARGET = new Target();
  private static TextureSetup setup;
  private static int color;
  private static int previous;

  private ScreenLayer() {}

  static void open() {
    previous = Gfx.INSTANCE.redirect(TARGET);
    if (color != TARGET.color()) {
      color = TARGET.color();
      setup = TextureSetup.singleTexture(color, true);
    }
  }

  static void close() {
    Gfx.INSTANCE.restore(previous);
  }

  static GuiElementRenderState element(int guiWidth, int guiHeight, float alpha) {
    int a = Math.round(255.0F * Math.max(0.0F, Math.min(1.0F, alpha)));
    int tint = a >= 255 ? OPAQUE : a << 24 | a << 16 | a << 8 | a;
    return new ModelRenderState(
        IDENTITY,
        0.0F,
        0.0F,
        guiWidth,
        guiHeight,
        tint,
        setup,
        null,
        new ScreenRectangle(0, 0, guiWidth, guiHeight),
        0.0F,
        Cut.NONE);
  }

  static TextureSetup setup() {
    return setup;
  }
}
