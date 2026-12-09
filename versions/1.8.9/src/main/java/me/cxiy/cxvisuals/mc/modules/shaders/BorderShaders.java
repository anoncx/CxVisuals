package me.cxiy.cxvisuals.mc.modules.shaders;

import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.blue;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.green;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.red;

import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.shaders.Border;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.border.WorldBorderStage;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws the world border as a styled wall, replacing the vanilla one while it is on. */
public final class BorderShaders {
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final float FADE_SECONDS = 0.12F;
  private static final float SWAP_SECONDS = 0.1F;
  private static final float TINT_SECONDS = 0.2F;
  private static final float SETTLED = 0.002F;
  private static final double PERIOD = 64.0;
  private static final float SLACK = 1.0F;
  private static final Matrix4f UNPROJECT = new Matrix4f();
  private static final Target SCRATCH = new Target();
  private static final Uniforms BLOCK = new Uniforms(64 + 16 * 8);

  private static GlProgram program;
  private static int passes;
  private static boolean broken;
  private static float clock;
  private static long lastNanos;
  private static float presence;
  private static float blend = 1.0F;
  private static float tint;
  private static int tintColor;
  private static Border shown = Border.DOTS;
  private static Border faded = Border.HIDDEN;

  private BorderShaders() {}

  public static int passes() {
    return passes;
  }

  /** The share of the vanilla border still wanted: 1 when the shader is off or broken. */
  public static double vanillaShare() {
    return broken ? 1.0 : 1.0 - presence;
  }

  /** Draws the border; call after the world, with the world camera matrices captured. */
  public static void render() {
    ShadersModule module = Shaders.module();
    boolean live = !broken && module != null && module.borderLive();
    if (!live && presence <= SETTLED) {
      presence = 0.0F;
      lastNanos = 0L;
      return;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.world == null || !WorldView.ready()) {
      return;
    }
    float frame = advance(mc, module);
    presence = ease(presence, live ? 1.0F : 0.0F, frame, FADE_SECONDS);
    restyle(module.borderStyle.get(), frame);
    retint(mc, module.borderTint.get(), frame);
    if (shown == Border.HIDDEN && (faded == Border.HIDDEN || blend == 1.0F)) {
      return;
    }
    try {
      draw(mc, module);
    } catch (RuntimeException e) {
      broken = true;
      presence = 0.0F;
      CxVisualsClient.LOG.error(
          "Border shader failed, the vanilla border is back for this session", e);
    }
  }

  private static float advance(MinecraftClient mc, ShadersModule module) {
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, LONGEST_FRAME);
    lastNanos = now;
    if (!mc.isPaused()) {
      clock = (clock + frame * module.borderSpeedScale()) % CLOCK_WRAP;
    }
    return frame;
  }

  private static void restyle(Border chosen, float frame) {
    if (presence <= SETTLED) {
      shown = chosen;
      faded = chosen;
      blend = 1.0F;
    } else if (chosen != shown) {
      if (chosen == faded) {
        faded = shown;
        blend = 1.0F - blend;
      } else {
        faded = blend < 0.5F ? faded : shown;
        blend = 0.0F;
      }
      shown = chosen;
    }
    blend = ease(blend, 1.0F, frame, SWAP_SECONDS);
  }

  private static void retint(MinecraftClient mc, boolean wanted, float frame) {
    WorldBorderStage status =
        mc.world == null
            ? WorldBorderStage.STATIONARY
            : mc.world.getWorldBorder().getWorldBorderStage();
    boolean moving = status != WorldBorderStage.STATIONARY;
    if (moving) {
      tintColor = status.getColor();
    }
    tint = ease(tint, wanted && moving ? 1.0F : 0.0F, frame, TINT_SECONDS);
  }

  private static float ease(float value, float target, float frame, float seconds) {
    float next = value + (target - value) * (1.0F - (float) Math.exp(-frame / seconds));
    return Math.abs(target - next) < SETTLED ? target : next;
  }

  private static double wallDistance(WorldBorder border, double x, double z) {
    double outX = Math.max(border.getBoundWest() - x, x - border.getBoundEast());
    double outZ = Math.max(border.getBoundNorth() - z, z - border.getBoundSouth());
    if (outX <= 0.0 && outZ <= 0.0) {
      return -Math.max(outX, outZ);
    }
    return Math.hypot(Math.max(outX, 0.0), Math.max(outZ, 0.0));
  }

  private static void draw(MinecraftClient mc, ShadersModule module) {
    Framebuffer main = mc.getFramebuffer();
    int width = main.textureWidth;
    int height = main.textureHeight;
    WorldBorder border = mc.world.getWorldBorder();
    double eyeX = WorldView.x();
    double eyeY = WorldView.y();
    double eyeZ = WorldView.z();
    float reach = module.borderReach();
    if (width <= 0 || height <= 0 || wallDistance(border, eyeX, eyeZ) > reach + SLACK) {
      return;
    }
    if (program == null) {
      program =
          GlProgram.load(
              new Identifier("minecraft", "core/screenquad"),
              new Identifier(CxVisualsClient.MOD_ID, "core/world_border"));
      program.block("Border", GlProgram.CUSTOM);
    }
    SCRATCH.size(width, height);
    int previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SCRATCH.framebuffer());
    GL30.glBlitFramebuffer(
        0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebuffer);

    Matrix4f projection = WorldView.projection();
    UNPROJECT.set(projection).mul(WorldView.modelView()).invert();
    Entity viewer = mc.getCameraEntity();
    float partial = WorldView.tickDelta();
    double feetX = viewer.prevX + (viewer.x - viewer.prevX) * partial;
    double feetY = viewer.prevY + (viewer.y - viewer.prevY) * partial;
    double feetZ = viewer.prevZ + (viewer.z - viewer.prevZ) * partial;
    Palette palette = module.borderPalette.get();
    int first = palette.first();
    int second = palette.second();
    BLOCK
        .reset()
        .mat4(UNPROJECT)
        .vec4(
            (float) (border.getBoundWest() - eyeX),
            (float) (border.getBoundNorth() - eyeZ),
            (float) (border.getBoundEast() - eyeX),
            (float) (border.getBoundSouth() - eyeZ))
        .vec4(2.0F, -1.0F, 2.0F / (Math.abs(projection.m11()) * height), clock)
        .vec4((float) (feetX - eyeX), (float) (feetY - eyeY), (float) (feetZ - eyeZ), reach)
        .vec4(
            (float) wrap(eyeX),
            (float) wrap(eyeY),
            (float) wrap(eyeZ),
            presence * module.borderIntensityScale())
        .vec4(shown.ordinal(), faded.ordinal(), blend, 0.0F)
        .vec4(red(first), green(first), blue(first), 1.0F)
        .vec4(red(second), green(second), blue(second), 1.0F)
        .vec4(red(tintColor), green(tintColor), blue(tintColor), tint);
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glDisable(GL11.GL_DEPTH_TEST);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL20.glUseProgram(program.id());
    BLOCK.bind(GlProgram.CUSTOM);
    program.sampler("DepthSampler", 0);
    int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    GL13.glActiveTexture(GL13.GL_TEXTURE0);
    int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, SCRATCH.depth());
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
    GL13.glActiveTexture(previousUnit);
    GL20.glUseProgram(previousProgram);
    GL11.glPopAttrib();
    passes++;
  }

  private static double wrap(double coordinate) {
    return coordinate - Math.floor(coordinate / PERIOD) * PERIOD;
  }
}
