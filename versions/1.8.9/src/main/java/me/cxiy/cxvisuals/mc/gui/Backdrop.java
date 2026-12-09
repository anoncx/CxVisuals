package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import org.lwjgl.opengl.GL11;

/** A copy of the world as it was before the interface, for glass and adaptive text. */
public final class Backdrop {
  private static final int RELAXED_INTERVAL = 3;

  private static final Target TARGET = new Target();
  private static TextureSetup setup;
  private static boolean requested;
  private static boolean relaxed;
  private static boolean captured;
  private static int skipped = RELAXED_INTERVAL;

  private Backdrop() {}

  static TextureSetup request() {
    return request(true);
  }

  static TextureSetup request(boolean exact) {
    if (exact) {
      requested = true;
    } else {
      relaxed = true;
    }
    Gfx gfx = Gfx.INSTANCE;
    if (!captured
        && (setup == null
            || TARGET.width() != gfx.frameWidth()
            || TARGET.height() != gfx.frameHeight())) {
      gfx.flush();
      capture();
    }
    return setup;
  }

  static int texture() {
    return TARGET.color();
  }

  /** Called once per frame before any interface is drawn. */
  public static void captureIfRequested() {
    boolean due = requested;
    if (relaxed && !due) {
      due = ++skipped >= RELAXED_INTERVAL;
    }
    requested = false;
    relaxed = false;
    captured = false;
    if (due) {
      skipped = 0;
      Gfx.INSTANCE.begin();
      capture();
      Gfx.INSTANCE.end();
    }
  }

  private static void capture() {
    Gfx gfx = Gfx.INSTANCE;
    int width = gfx.frameWidth();
    int height = gfx.frameHeight();
    if (width <= 0 || height <= 0) {
      return;
    }
    int color = TARGET.color();
    TARGET.size(width, height);
    if (setup == null || TARGET.color() != color) {
      setup = TextureSetup.singleTexture(TARGET.color(), true);
    }
    int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, TARGET.color());
    GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
    captured = true;
  }
}
