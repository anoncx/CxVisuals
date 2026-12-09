package me.cxiy.cxvisuals.mc.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** The dotted menu backdrop, drawn as one full-screen shader pass. */
public final class DotField {
  private static final int UNIFORM_SIZE = 16 * 5;
  private static final float CHANNEL = 1.0F / 255.0F;
  private static final Uniforms BLOCK = new Uniforms(UNIFORM_SIZE);

  private static GlProgram program;
  private static boolean broken;

  private DotField() {}

  /** Returns false when the shader is unavailable, so the caller fills the screen itself. */
  public static boolean usable() {
    return !broken;
  }

  private static float red(int argb) {
    return (argb >> 16 & 0xFF) * CHANNEL;
  }

  private static float green(int argb) {
    return (argb >> 8 & 0xFF) * CHANNEL;
  }

  private static float blue(int argb) {
    return (argb & 0xFF) * CHANNEL;
  }

  /**
   * Draws the field over the whole frame; cursor is in frame pixels from the top left. Returns
   * false, and keeps returning false, once the shader fails to compile or draw.
   */
  public static boolean draw(
      Gfx gfx, Theme t, float cursorX, float cursorY, float seconds, float pixelsPerUnit) {
    if (broken) {
      return false;
    }
    try {
      if (program == null) {
        program =
            GlProgram.load(
                new Identifier("minecraft", "core/screenquad"),
                new Identifier(CxVisualsClient.MOD_ID, "core/menu_dots"));
        program.block("Dots", GlProgram.CUSTOM);
      }
      BLOCK
          .reset()
          .vec4(red(t.paper()), green(t.paper()), blue(t.paper()), 1.0F)
          .vec4(red(t.ink()), green(t.ink()), blue(t.ink()), 1.0F)
          .vec4(red(t.red()), green(t.red()), blue(t.red()), 1.0F)
          .vec4(gfx.frameWidth(), gfx.frameHeight(), seconds, pixelsPerUnit)
          .vec4(cursorX, cursorY, 0.0F, 0.0F);
      gfx.flush();
      int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
      GlStateManager.disableDepthTest();
      GlStateManager.disableBlend();
      GlStateManager.disableCull();
      GL20.glUseProgram(program.id());
      BLOCK.bind(GlProgram.CUSTOM);
      GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
      GL20.glUseProgram(previous);
      if (depthTest) {
        GlStateManager.enableDepthTest();
      }
      if (blend) {
        GlStateManager.enableBlend();
      }
      if (cull) {
        GlStateManager.enableCull();
      }
      return true;
    } catch (RuntimeException e) {
      broken = true;
      CxVisualsClient.LOG.error("Menu backdrop failed, the menu falls back to a flat fill", e);
      return false;
    }
  }
}
