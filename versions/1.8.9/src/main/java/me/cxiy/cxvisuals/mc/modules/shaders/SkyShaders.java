package me.cxiy.cxvisuals.mc.modules.shaders;

import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.blue;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.green;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.red;

import java.util.EnumMap;
import java.util.Map;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Texture2D;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import me.cxiy.cxvisuals.modules.shaders.Sky;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;

/** Paints the chosen sky scene over every pixel the world left at the far plane. */
public final class SkyShaders {
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final float FULL_TURN = (float) (Math.PI * 2.0);
  private static final float TILT = (float) Math.toRadians(24.0);
  private static final float STORM = 0.35F;
  private static final Map<Sky, GlProgram> PROGRAMS = new EnumMap<>(Sky.class);
  private static final Matrix4f RAYS = new Matrix4f();
  private static final Matrix4f TURN = new Matrix4f();
  private static final Uniforms BLOCK = new Uniforms(64 + 64 + 16 * 4);

  private static Texture2D zeros;
  private static int zerosWidth;
  private static int zerosHeight;
  private static long drawnFrame = -1L;
  private static int passes;
  private static float clock;
  private static float angle;
  private static long lastNanos;
  private static boolean broken;

  private SkyShaders() {}

  public static int passes() {
    return passes;
  }

  /** Draws the sky scene; call after the world, with the world camera matrices captured. */
  public static void render() {
    if (WorldView.frame() == drawnFrame) {
      return;
    }
    ShadersModule module = Shaders.module();
    MinecraftClient mc = MinecraftClient.getInstance();
    if (broken || module == null || !module.skyLive() || mc.world == null || !WorldView.ready()) {
      lastNanos = 0L;
      return;
    }
    drawnFrame = WorldView.frame();
    advance(module, mc);
    int type = mc.world.dimension.getType();
    if (type == -1) {
      return;
    }
    boolean end = type == 1;
    float rain = mc.world.getRainGradient(1.0F);
    float shown = end ? 1.0F : module.skyShown(starBrightness(mc.world));
    if (shown <= 0.0F) {
      return;
    }
    float clear = end ? 1.0F : STORM + (1.0F - STORM) * (1.0F - rain);
    try {
      draw(module, mc, shown, clear);
    } catch (RuntimeException e) {
      broken = true;
      CxVisualsClient.LOG.error("Sky shaders failed and do nothing for this session", e);
    }
  }

  private static void advance(ShadersModule module, MinecraftClient mc) {
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, LONGEST_FRAME);
    lastNanos = now;
    if (!mc.isPaused()) {
      clock = (clock + frame * module.skySpeedScale()) % CLOCK_WRAP;
      angle = (angle + frame * module.skyDriftRate()) % FULL_TURN;
    }
  }

  private static float starBrightness(ClientWorld world) {
    float dim = 1.0F - (float) (Math.cos(world.getSkyAngle(1.0F) * FULL_TURN) * 2.0 + 0.25);
    float clamped = Math.max(0.0F, Math.min(1.0F, dim));
    return clamped * clamped * 0.5F;
  }

  private static void draw(ShadersModule module, MinecraftClient mc, float shown, float clear) {
    Sky sky = module.scene.get();
    GlProgram program = program(sky);
    if (program == null) {
      return;
    }
    int width = mc.getFramebuffer().textureWidth;
    int height = mc.getFramebuffer().textureHeight;
    if (width <= 0 || height <= 0) {
      return;
    }
    emptyDepth(width, height);
    Matrix4f projection = WorldView.projection();
    RAYS.set(projection).mul(WorldView.modelView()).invert();
    TURN.rotationY(angle).rotateZ(TILT);
    Palette palette = module.skyPalette.get();
    int first = palette.first();
    int second = palette.second();
    Vec3d fog = mc.world.getFogColor(1.0F);
    BLOCK
        .reset()
        .mat4(RAYS)
        .mat4(TURN)
        .vec4(
            2.0F / (Math.abs(projection.m11()) * height),
            clock,
            module.skyBrightnessScale() * clear,
            shown)
        .vec4((float) fog.x, (float) fog.y, (float) fog.z, 1.0F)
        .vec4(red(first), green(first), blue(first), 1.0F)
        .vec4(red(second), green(second), blue(second), 1.0F);
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glEnable(GL11.GL_DEPTH_TEST);
    GL11.glDepthFunc(GL11.GL_EQUAL);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL20.glUseProgram(program.id());
    BLOCK.bind(GlProgram.CUSTOM);
    program.sampler("DepthSampler", 0);
    int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    GL13.glActiveTexture(GL13.GL_TEXTURE0);
    int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, zeros.id());
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
    GL13.glActiveTexture(previousUnit);
    GL20.glUseProgram(previousProgram);
    GL11.glPopAttrib();
    passes++;
  }

  private static GlProgram program(Sky sky) {
    GlProgram program = PROGRAMS.get(sky);
    if (program != null) {
      return program;
    }
    try {
      program =
          GlProgram.load(
              new Identifier("minecraft", "core/sky_quad"),
              new Identifier(CxVisualsClient.MOD_ID, "core/" + sky.shader()));
      program.block("Sky", GlProgram.CUSTOM);
      PROGRAMS.put(sky, program);
      return program;
    } catch (IllegalStateException e) {
      broken = true;
      CxVisualsClient.LOG.warn("Sky shader {} failed to compile: {}", sky.shader(), e.getMessage());
      return null;
    }
  }

  /** Keeps a zero-filled screen-sized texture; the shared shader reads it as "no geometry". */
  private static void emptyDepth(int width, int height) {
    if (zeros != null && zerosWidth == width && zerosHeight == height) {
      return;
    }
    if (zeros != null) {
      zeros.release();
    }
    zeros = new Texture2D(width, height);
    zeros.argb(new int[width * height]);
    zerosWidth = width;
    zerosHeight = height;
  }
}
