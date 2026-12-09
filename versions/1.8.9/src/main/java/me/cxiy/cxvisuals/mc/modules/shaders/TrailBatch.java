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
import me.cxiy.cxvisuals.modules.shaders.trails.TrailMesh;
import me.cxiy.cxvisuals.modules.shaders.trails.TrailSink;
import me.cxiy.cxvisuals.modules.shaders.trails.Wakes;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;

/** Collects entity trail quads and draws them with the shared trail shader. */
final class TrailBatch implements TrailSink {
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float EXTRA_UNITS = 1000.0F;
  private static GlProgram program;

  private final TrailMesh mesh = new TrailMesh();
  private final Uniforms block = new Uniforms(64 + 16 * 4);
  private final QuadBatch batch = new QuadBatch(TrailMesh.QUADS);
  private final ByteBuffer data = batch.data();
  private int quads;

  /** Compiles the shader once; false when it does not build on this driver. */
  static boolean compiles() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/trail");
      program = GlProgram.load(shader, shader);
      program.block("Trail", GlProgram.CUSTOM);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Entity trail shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  int build(Wakes wakes, View view, ShadersModule module, long nanos) {
    data.clear();
    quads = mesh.emit(wakes, view, module, nanos, this);
    data.flip();
    return quads;
  }

  /** Draws the built quads into the current framebuffer with depth testing and no depth writes. */
  void draw(Matrix4fc viewProjection, ShadersModule module, float clock) {
    Palette palette = module.trailPalette.get();
    int first = palette.first();
    int second = palette.second();
    block
        .reset()
        .mat4(viewProjection)
        .vec4(red(first), green(first), blue(first), module.trailIntensityScale())
        .vec4(red(second), green(second), blue(second), clock % CLOCK_WRAP)
        .vec4(module.trailGlowScale(), module.trailSpeedScale(), module.trailSizeScale(), 0.0F)
        .vec4(0.0F, 0.0F, 0.0F, -1.0F);
    batch.draw(program, block, quads, GL11.GL_LEQUAL);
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
      float aux,
      float tone,
      int seed,
      float extra) {
    data.putFloat(x).putFloat(y).putFloat(z);
    data.put(unit(progress)).put(unit(alpha)).put(unit(aux)).put(unit(tone));
    data.putFloat(u).putFloat(v);
    data.putShort((short) (kind << 12 | seed & 0xFFF))
        .putShort((short) Math.min(Short.MAX_VALUE, Math.round(extra * EXTRA_UNITS)));
  }
}
