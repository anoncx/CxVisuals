package me.cxiy.cxvisuals.mc.modules.deaths;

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
import me.cxiy.cxvisuals.modules.deaths.Corpses;
import me.cxiy.cxvisuals.modules.deaths.DeathMesh;
import me.cxiy.cxvisuals.modules.deaths.FxSink;
import me.cxiy.cxvisuals.modules.environment.View;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;

/** Collects the particle quads around corpses and draws them with the death effect shader. */
final class DeathBatch implements FxSink {
  private static final float SIZE_UNITS = 1000.0F;

  private static GlProgram program;

  private final DeathMesh mesh = new DeathMesh();
  private final Uniforms block = new Uniforms(64 + 32);
  private final QuadBatch batch = new QuadBatch(DeathMesh.QUADS);
  private final ByteBuffer data = batch.data();
  private int quads;

  /** Compiles the particle shader once; false when it does not build on this driver. */
  static boolean compiles() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/death_fx");
      program = GlProgram.load(shader, shader);
      program.block("DeathFx", GlProgram.CUSTOM);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Death particle shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  int build(Corpses corpses, View view, float seconds, long nanos) {
    data.clear();
    quads = mesh.emit(corpses, view, seconds, nanos, this);
    data.flip();
    return quads;
  }

  /** Draws the built quads, depth tested against the scene but not written. */
  void draw(Matrix4fc viewProjection, int first, int second, float intensity, float clock) {
    block
        .reset()
        .mat4(viewProjection)
        .vec4(red(first), green(first), blue(first), intensity)
        .vec4(red(second), green(second), blue(second), clock);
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
      int seed,
      float size) {
    data.putFloat(x).putFloat(y).putFloat(z);
    data.put(unit(progress)).put(unit(alpha)).put((byte) 0).put((byte) -1);
    data.putFloat(u).putFloat(v);
    data.putShort((short) (kind << 12 | seed & 0xFFF))
        .putShort((short) Math.min(Short.MAX_VALUE, Math.round(size * SIZE_UNITS)));
  }
}
