package me.cxiy.cxvisuals.mc.modules.swings;

import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.blue;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.green;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.red;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.unit;

import java.nio.ByteBuffer;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch;
import me.cxiy.cxvisuals.modules.swings.SwingMesh;
import me.cxiy.cxvisuals.modules.swings.SwingSink;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;

/** Collects trail quads and draws them with the shared swing shader. */
final class SwingBatch implements SwingSink {
  private static final float CLOCK_WRAP = 3600.0F;
  private static GlProgram program;

  private final QuadBatch batch = new QuadBatch(SwingMesh.QUADS);
  private final ByteBuffer data = batch.data();
  private final Uniforms block = new Uniforms(64 + 16 * 3);
  private int quads;

  /** Compiles the shader once; false when it does not build on this driver. */
  static boolean compiles() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/swing_trail");
      program = GlProgram.load(shader, shader);
      program.block("Swing", GlProgram.CUSTOM);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Swing trail shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  void begin() {
    data.clear();
    quads = 0;
  }

  void added(int count) {
    quads += count;
  }

  int quads() {
    return quads;
  }

  /** Draws the collected quads into the current framebuffer, depth tested without depth writes. */
  void draw(
      Matrix4fc viewProjection,
      int first,
      int second,
      float intensity,
      float clock,
      float style,
      float glow,
      float halo,
      float width) {
    if (quads == 0) {
      return;
    }
    block
        .reset()
        .mat4(viewProjection)
        .vec4(red(first), green(first), blue(first), intensity)
        .vec4(red(second), green(second), blue(second), clock % CLOCK_WRAP)
        .vec4(style, glow, halo, width);
    data.flip();
    batch.draw(program, block, quads, GL11.GL_LEQUAL);
    data.clear();
  }

  @Override
  public void vertex(
      float x,
      float y,
      float z,
      float across,
      float arc,
      float along,
      float alpha,
      float ends,
      float tip,
      int seed) {
    data.putFloat(x).putFloat(y).putFloat(z);
    data.put(unit(along)).put(unit(alpha)).put(unit(ends)).put(unit(tip));
    data.putFloat(across).putFloat(arc);
    data.putShort((short) (seed & 0xFFF)).putShort((short) 0);
  }
}
