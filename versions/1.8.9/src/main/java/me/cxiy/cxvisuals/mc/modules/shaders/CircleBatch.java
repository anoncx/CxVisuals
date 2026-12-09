package me.cxiy.cxvisuals.mc.modules.shaders;

import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.blue;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.green;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.red;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.unit;

import java.nio.ByteBuffer;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import me.cxiy.cxvisuals.modules.shaders.circles.CircleMesh;
import me.cxiy.cxvisuals.modules.shaders.circles.CircleSink;
import me.cxiy.cxvisuals.modules.shaders.circles.Circles;
import me.cxiy.cxvisuals.modules.shaders.circles.Contour;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;

/** Collects the jump circle quads and draws them with the shared circle shader. */
final class CircleBatch implements CircleSink {
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float RADIUS_UNITS = 1000.0F;
  private static final int RIM_POINTS = 128;
  private static final double TURN = Math.PI * 2.0;
  private static GlProgram program;

  private final CircleMesh mesh = new CircleMesh();
  private final float[] rim = new float[RIM_POINTS * 2];
  private final Uniforms block = new Uniforms(64 + 16 * (RIM_POINTS / 2 + 4));
  private final QuadBatch batch = new QuadBatch(CircleMesh.QUADS);
  private final ByteBuffer data = batch.data();
  private Contour traced;
  private int quads;

  /** Compiles the shader once; false when it does not build on this driver. */
  static boolean compiles() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/jump_circle");
      program = GlProgram.load(shader, shader);
      program.block("Circle", GlProgram.CUSTOM);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Jump circle shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  int build(Circles circles, View view, ShadersModule module, long nanos) {
    data.clear();
    quads = mesh.emit(circles, view, module, nanos, this);
    data.flip();
    return quads;
  }

  /** Draws the built quads into the current framebuffer, optionally ignoring depth. */
  void draw(Matrix4fc viewProjection, ShadersModule module, float clock, boolean throughWalls) {
    trace(module.ringContour());
    Palette palette = module.ringPalette.get();
    int first = palette.first();
    int second = palette.second();
    block.reset().mat4(viewProjection);
    for (int k = 0; k < rim.length; k += 4) {
      block.vec4(rim[k], rim[k + 1], rim[k + 2], rim[k + 3]);
    }
    block
        .vec4(
            module.ring.get().ordinal(),
            module.ringLineBlocks(),
            module.ringGlowScale(),
            module.ringIntensityScale())
        .vec4(red(first), green(first), blue(first), module.floorGlowShare())
        .vec4(red(second), green(second), blue(second), clock % CLOCK_WRAP)
        .vec4(0.0F, 0.0F, 0.0F, -1.0F);
    batch.draw(program, block, quads, throughWalls ? GL11.GL_ALWAYS : GL11.GL_LEQUAL);
  }

  private void trace(Contour contour) {
    if (contour == traced) {
      return;
    }
    traced = contour;
    for (int i = 0; i < RIM_POINTS; i++) {
      float turn = (float) i / RIM_POINTS;
      float radius = contour.at(turn);
      rim[i * 2] = (float) Math.cos(turn * TURN) * radius;
      rim[i * 2 + 1] = (float) Math.sin(turn * TURN) * radius;
    }
  }

  @Override
  public void vertex(
      float x,
      float y,
      float z,
      float u,
      float v,
      int kind,
      float progress,
      float alpha,
      int seed,
      float radius) {
    data.putFloat(x).putFloat(y).putFloat(z);
    data.put(unit(progress)).put(unit(alpha)).put((byte) 0).put((byte) -1);
    data.putFloat(u).putFloat(v);
    data.putShort((short) (kind << 12 | seed & 0xFFF))
        .putShort((short) Math.min(Short.MAX_VALUE, Math.round(radius * RADIUS_UNITS)));
  }
}
