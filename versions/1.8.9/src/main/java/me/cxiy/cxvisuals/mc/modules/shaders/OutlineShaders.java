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
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws the targeted block's outline with a styled shader instead of the vanilla lines. */
public final class OutlineShaders {
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final float NEAREST = 0.05F;
  private static final int MARGIN = 3;
  private static final Matrix4f LENS = new Matrix4f();
  private static final Matrix4f UNPROJECT = new Matrix4f();
  private static final Matrix4f IDENTITY = new Matrix4f();
  private static final Vector4f CORNER = new Vector4f();
  private static final Target SCRATCH = new Target();
  private static final Uniforms BLOCK = new Uniforms(64 + 16 * 7 + 64 + 16);

  private static GlProgram program;
  private static int passes;
  private static float clock;
  private static long lastNanos;
  private static boolean broken;
  private static int left;
  private static int bottom;
  private static int right;
  private static int top;

  private OutlineShaders() {}

  public static int passes() {
    return passes;
  }

  /** True while this outline stands in for the vanilla block selection lines. */
  public static boolean replaces() {
    ShadersModule module = Shaders.module();
    return !broken && module != null && module.outlineLive();
  }

  /** Draws the outline; call after the world, with the world camera matrices captured. */
  public static void render() {
    if (!replaces()) {
      lastNanos = 0L;
      return;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    ShadersModule module = Shaders.module();
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, LONGEST_FRAME);
    lastNanos = now;
    if (!mc.isPaused()) {
      clock = (clock + frame * module.outlineSpeedScale()) % CLOCK_WRAP;
    }
    BlockHitResult hit = mc.result;
    if (mc.world == null
        || hit == null
        || hit.type != BlockHitResult.Type.BLOCK
        || !WorldView.ready()) {
      return;
    }
    try {
      draw(mc, module, hit.getBlockPos());
    } catch (RuntimeException e) {
      broken = true;
      CxVisualsClient.LOG.error(
          "Outline shader failed, the vanilla outline is back for this session", e);
    }
  }

  private static boolean frame(
      Framebuffer main,
      float lowX,
      float lowY,
      float lowZ,
      float highX,
      float highY,
      float highZ) {
    float minX = Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int corner = 0; corner < 8; corner++) {
      CORNER.set(
          (corner & 1) == 0 ? lowX : highX,
          (corner & 2) == 0 ? lowY : highY,
          (corner & 4) == 0 ? lowZ : highZ,
          1.0F);
      LENS.transform(CORNER);
      if (CORNER.w < NEAREST) {
        left = 0;
        bottom = 0;
        right = main.textureWidth;
        top = main.textureHeight;
        return true;
      }
      float x = CORNER.x / CORNER.w;
      float y = CORNER.y / CORNER.w;
      minX = Math.min(minX, x);
      minY = Math.min(minY, y);
      maxX = Math.max(maxX, x);
      maxY = Math.max(maxY, y);
    }
    left = Math.max(0, (int) Math.floor((minX * 0.5F + 0.5F) * main.textureWidth) - MARGIN);
    bottom = Math.max(0, (int) Math.floor((minY * 0.5F + 0.5F) * main.textureHeight) - MARGIN);
    int highestX = (int) Math.ceil((maxX * 0.5F + 0.5F) * main.textureWidth) + MARGIN;
    int highestY = (int) Math.ceil((maxY * 0.5F + 0.5F) * main.textureHeight) + MARGIN;
    right = Math.min(main.textureWidth, highestX);
    top = Math.min(main.textureHeight, highestY);
    return right > left && top > bottom;
  }

  private static void draw(MinecraftClient mc, ShadersModule module, BlockPos pos) {
    Framebuffer main = mc.getFramebuffer();
    int width = main.textureWidth;
    int height = main.textureHeight;
    BlockState state = mc.world.getBlockState(pos);
    state.getBlock().setBoundingBox(mc.world, pos);
    Box box = state.getBlock().getSelectionBox(mc.world, pos);
    if (width <= 0 || height <= 0 || box == null) {
      return;
    }
    if (program == null) {
      program =
          GlProgram.load(
              new Identifier("minecraft", "core/screenquad"),
              new Identifier(CxVisualsClient.MOD_ID, "core/block_outline"));
      program.block("Outline", GlProgram.CUSTOM);
    }
    float lowX = (float) (box.minX - WorldView.x());
    float lowY = (float) (box.minY - WorldView.y());
    float lowZ = (float) (box.minZ - WorldView.z());
    float highX = (float) (box.maxX - WorldView.x());
    float highY = (float) (box.maxY - WorldView.y());
    float highZ = (float) (box.maxZ - WorldView.z());
    Matrix4f projection = WorldView.projection();
    LENS.set(WorldView.lens());
    if (!frame(main, lowX, lowY, lowZ, highX, highY, highZ)) {
      return;
    }
    UNPROJECT.set(LENS).invert();
    SCRATCH.size(width, height);
    int previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SCRATCH.framebuffer());
    GL30.glBlitFramebuffer(
        0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebuffer);
    Palette palette = module.outlinePalette.get();
    int first = palette.first();
    int second = palette.second();
    BLOCK
        .reset()
        .mat4(UNPROJECT)
        .vec4(lowX, lowY, lowZ, 2.0F / (Math.abs(projection.m11()) * height))
        .vec4(highX, highY, highZ, clock)
        .vec4(
            module.outlineWidthBlocks(),
            module.outlineGlowScale(),
            module.outlineFillShare(),
            module.outlineStyle.get().ordinal())
        .vec4(2.0F, -1.0F, 0.0F, 0.0F)
        .vec4(red(first), green(first), blue(first), 1.0F)
        .vec4(red(second), green(second), blue(second), 1.0F)
        .mat4(IDENTITY)
        .vec4(1.0F, 0.0F, 0.0F, 0.0F);
    GL11.glPushAttrib(
        GL11.GL_ENABLE_BIT
            | GL11.GL_COLOR_BUFFER_BIT
            | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_SCISSOR_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glDisable(GL11.GL_DEPTH_TEST);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL11.glEnable(GL11.GL_SCISSOR_TEST);
    GL11.glScissor(left, bottom, right - left, top - bottom);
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
}
