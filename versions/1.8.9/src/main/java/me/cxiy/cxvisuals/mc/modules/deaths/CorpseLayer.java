package me.cxiy.cxvisuals.mc.modules.deaths;

import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch;
import me.cxiy.cxvisuals.modules.shaders.ScreenBounds;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws one corpse into its own target, then composites it over the scene with the fate shader. */
final class CorpseLayer {
  /** Everything the composite shader needs to know about one corpse. */
  static final class Look {
    final Matrix4f unproject = new Matrix4f();
    float originX;
    float originY;
    float originZ;
    float height;
    float floor;
    float width;
    float progress;
    int fate;
    float tall;
    int first;
    int second;
    float intensity;
    float clock;
    float focusX;
    float focusY;
    float horizon;
  }

  private static final Target BODY = new Target();
  private static final Target SCENE = new Target();
  private static final Uniforms BLOCK = new Uniforms(64 + 7 * 16);
  private static final int[] BOUND = new int[3];

  private static GlProgram program;

  private CorpseLayer() {}

  /** Compiles the composite shader once; false when it does not build on this driver. */
  static boolean compiles() {
    if (program != null) {
      return true;
    }
    try {
      program =
          GlProgram.load(
              new Identifier("minecraft", "core/screenquad"),
              new Identifier(CxVisualsClient.MOD_ID, "core/death_composite"));
      program.block("Death", GlProgram.CUSTOM);
      int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      GL20.glUseProgram(program.id());
      program.sampler("CorpseSampler", 0);
      program.sampler("CorpseDepthSampler", 1);
      program.sampler("SceneDepthSampler", 2);
      GL20.glUseProgram(previous);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Death composite shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  /** Copies the main target's depth once per frame so every corpse composites against it. */
  static void snapshot(int mainFramebuffer, int width, int height) {
    SCENE.size(width, height);
    BODY.size(width, height);
    int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainFramebuffer);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SCENE.framebuffer());
    GL30.glBlitFramebuffer(
        0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
  }

  /** Binds the cleared body target for the caller to draw the corpse into. */
  static void beginBody(ScreenBounds bounds, int width, int height) {
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, BODY.framebuffer());
    GL11.glViewport(0, 0, width, height);
    GL11.glEnable(GL11.GL_SCISSOR_TEST);
    GL11.glScissor(bounds.x(), bounds.y(), bounds.width(), bounds.height());
    GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
    GlStateManager.clearDepth(1.0);
    GlStateManager.depthMask(true);
    GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    GL11.glDisable(GL11.GL_SCISSOR_TEST);
  }

  /** Composites the body target over the scene inside {@code bounds}. */
  static void composite(
      int mainFramebuffer, int width, int height, ScreenBounds bounds, Look look) {
    BLOCK
        .reset()
        .mat4(look.unproject)
        .vec4(look.originX, look.originY, look.originZ, look.height)
        .vec4(look.floor, look.width, look.progress, look.fate)
        .vec4(2.0F, -1.0F, width, height)
        .vec4(
            QuadBatch.red(look.first),
            QuadBatch.green(look.first),
            QuadBatch.blue(look.first),
            look.intensity)
        .vec4(
            QuadBatch.red(look.second),
            QuadBatch.green(look.second),
            QuadBatch.blue(look.second),
            look.clock)
        .vec4(bounds.x(), look.tall, 0.0F, bounds.y())
        .vec4(look.focusX, look.focusY, look.horizon, 0.0F);
    GL11.glPushAttrib(
        GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_SCISSOR_BIT | GL11.GL_VIEWPORT_BIT);
    int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    for (int i = 0; i < BOUND.length; i++) {
      GlStateManager.activeTexture(GL13.GL_TEXTURE0 + i);
      BOUND[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    }
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainFramebuffer);
    GL11.glViewport(0, 0, width, height);
    GL11.glDisable(GL11.GL_DEPTH_TEST);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glEnable(GL11.GL_SCISSOR_TEST);
    GL11.glScissor(bounds.x(), bounds.y(), bounds.width(), bounds.height());
    GL20.glUseProgram(CorpseLayer.program.id());
    BLOCK.bind(GlProgram.CUSTOM);
    bind(0, BODY.color());
    bind(1, BODY.depth());
    bind(2, SCENE.depth());
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    for (int i = 0; i < BOUND.length; i++) {
      bind(i, BOUND[i]);
    }
    GlStateManager.activeTexture(unit);
    GL20.glUseProgram(program);
    GL11.glPopAttrib();
  }

  /** Binds through the game's state cache so its later binds are not skipped as redundant. */
  private static void bind(int unit, int texture) {
    GlStateManager.activeTexture(GL13.GL_TEXTURE0 + unit);
    GlStateManager.bindTexture(texture);
  }
}
