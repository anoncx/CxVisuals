package me.cxiy.cxvisuals.mc.modules.motionblur;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.motionblur.MotionBlurModule;
import me.cxiy.cxvisuals.modules.motionblur.Reprojection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Smears the world along the camera's motion since the last frame, before the hand is drawn. */
public final class MotionBlur {
  private static final int UNIFORM_SIZE = 64 + 16 * 3;
  private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
  private static final Reprojection REPROJECTION = new Reprojection();
  private static final Matrix4f PREVIOUS_VIEW = new Matrix4f();
  private static final Matrix4f PROJECTION = new Matrix4f();
  private static final Matrix4f VIEW = new Matrix4f();
  private static final Target SCRATCH = new Target();
  private static final Uniforms BLOCK = new Uniforms(UNIFORM_SIZE);

  private static MotionBlurModule module;
  private static GlProgram program;
  private static double previousX;
  private static double previousY;
  private static double previousZ;
  private static int previousLevel;
  private static long previousNanos;
  private static boolean primed;
  private static boolean broken;
  private static int passes;

  private MotionBlur() {}

  public static MotionBlurModule create(McKeyBinder keys) {
    module = new MotionBlurModule(keys);
    return module;
  }

  public static MotionBlurModule module() {
    return module;
  }

  public static int passes() {
    return passes;
  }

  /** Runs the blur for the frame; call while the world's camera matrices are still loaded. */
  public static void apply(float tickDelta) {
    if (module == null || broken || !module.enabled.get()) {
      primed = false;
      return;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    Entity camera = mc.getCameraEntity();
    if (camera == null) {
      primed = false;
      return;
    }
    double x = camera.prevX + (camera.x - camera.prevX) * tickDelta;
    double y = camera.prevY + (camera.y - camera.prevY) * tickDelta;
    double z = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
    long nanos = System.nanoTime();
    float frame = (nanos - previousNanos) / 1.0e9F;
    int level = System.identityHashCode(mc.world);
    double dx = x - previousX;
    double dy = y - previousY;
    double dz = z - previousZ;
    read(GL11.GL_PROJECTION_MATRIX, PROJECTION);
    read(GL11.GL_MODELVIEW_MATRIX, VIEW);
    VIEW.m30(0.0F).m31(0.0F).m32(0.0F);

    boolean moving =
        primed
            && level == previousLevel
            && module.steady(frame, Math.sqrt(dx * dx + dy * dy + dz * dz))
            && REPROJECTION.compute(
                PROJECTION,
                VIEW,
                PREVIOUS_VIEW,
                (float) dx,
                (float) dy,
                (float) dz,
                module.turnScale(frame),
                module.moveScale(frame));

    PREVIOUS_VIEW.set(VIEW);
    previousX = x;
    previousY = y;
    previousZ = z;
    previousLevel = level;
    previousNanos = nanos;
    primed = true;

    if (moving) {
      try {
        draw(mc.getFramebuffer());
      } catch (RuntimeException e) {
        broken = true;
        SCRATCH.release();
        CxVisualsClient.LOG.error("Motion blur failed, the module does nothing", e);
      }
    }
  }

  private static void read(int which, Matrix4f into) {
    MATRIX.clear();
    GL11.glGetFloat(which, MATRIX);
    into.set(MATRIX);
  }

  private static void draw(Framebuffer main) {
    int width = main.textureWidth;
    int height = main.textureHeight;
    if (width <= 0 || height <= 0) {
      return;
    }
    if (program == null) {
      program =
          GlProgram.load(
              new Identifier("minecraft", "core/screenquad"),
              new Identifier(CxVisualsClient.MOD_ID, "core/motion_blur"));
      program.block("MotionBlur", GlProgram.CUSTOM);
    }
    SCRATCH.size(width, height);
    int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SCRATCH.framebuffer());
    GL30.glBlitFramebuffer(
        0, 0, width, height, 0, 0, width, height,
        GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);

    BLOCK
        .reset()
        .mat4(REPROJECTION.matrix())
        .vec4(
            module.samples(),
            module.centreInner(),
            module.centreOuter(),
            MotionBlurModule.MAX_STREAK)
        .vec4(2.0F, -1.0F, (float) width / height, 0.0F)
        .vec4(0.0F, 0.0F, 0.0F, 0.0F);

    Gfx gfx = Gfx.INSTANCE;
    gfx.begin();
    int program0 = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    GlStateManager.disableDepthTest();
    GlStateManager.disableBlend();
    GlStateManager.disableCull();
    GL20.glUseProgram(program.id());
    gfx.bindGlobals();
    BLOCK.bind(GlProgram.CUSTOM);
    program.sampler("InSampler", 0);
    program.sampler("DepthSampler", 1);
    GlStateManager.activeTexture(GL13.GL_TEXTURE1);
    GlStateManager.bindTexture(SCRATCH.depth());
    GlStateManager.activeTexture(GL13.GL_TEXTURE0);
    GlStateManager.bindTexture(SCRATCH.color());
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    GL20.glUseProgram(program0);
    GlStateManager.enableDepthTest();
    if (blend) {
      GlStateManager.enableBlend();
    }
    if (cull) {
      GlStateManager.enableCull();
    }
    gfx.end();
    passes++;
  }
}
