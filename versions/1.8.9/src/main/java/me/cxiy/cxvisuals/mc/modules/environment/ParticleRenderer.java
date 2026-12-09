package me.cxiy.cxvisuals.mc.modules.environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.environment.particles.Atmosphere;
import me.cxiy.cxvisuals.modules.environment.particles.Climate;
import me.cxiy.cxvisuals.modules.environment.particles.Downpour;
import me.cxiy.cxvisuals.modules.environment.particles.Field;
import me.cxiy.cxvisuals.modules.environment.particles.Fireworks;
import me.cxiy.cxvisuals.modules.environment.particles.Lanterns;
import me.cxiy.cxvisuals.modules.environment.particles.Meteors;
import me.cxiy.cxvisuals.modules.environment.particles.Ripples;
import me.cxiy.cxvisuals.modules.environment.particles.Shape;
import me.cxiy.cxvisuals.modules.environment.particles.Sink;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Collects the air particles as quads and draws them into the world with the shared shader. */
final class ParticleRenderer implements Sink {
  private static final int MAX_QUADS =
      Field.CAPACITY
          + Lanterns.QUADS
          + Meteors.QUADS
          + Fireworks.QUADS
          + Ripples.CAPACITY
          + Downpour.CAPACITY;
  private static final int VERTEX = 28;
  private static final int QUAD = VERTEX * 6;
  private static final int SEEDS = 0x7FFF;

  private static final Matrix4f IDENTITY = new Matrix4f();

  private static GlProgram program;

  private final ByteBuffer data =
      ByteBuffer.allocateDirect(MAX_QUADS * QUAD).order(ByteOrder.nativeOrder());
  private final Uniforms projection = new Uniforms(64);
  private final Uniforms transforms = new Uniforms(64 + 64 + 16 + 16);
  private int array;
  private int buffer;
  private int quads;

  /** Compiles the shader once; false when it does not build on this driver. */
  static boolean usable() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/environment_particles");
      program = GlProgram.load(shader, shader);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("Environment particle shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  /** Emits and draws the particles into the current framebuffer; returns the quad count. */
  int draw(
      Matrix4fc viewRotation,
      Matrix4fc projectionMatrix,
      Atmosphere atmosphere,
      View view,
      Climate climate) {
    data.clear();
    quads = 0;
    atmosphere.emit(view, climate, this);
    if (quads == 0) {
      return 0;
    }
    projection.reset().mat4(projectionMatrix);
    transforms
        .reset()
        .mat4(viewRotation)
        .mat4(IDENTITY)
        .vec4(1.0F, 1.0F, 1.0F, 1.0F)
        .vec3(0.0F, 0.0F, 0.0F);
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glEnable(GL11.GL_DEPTH_TEST);
    GL11.glDepthFunc(GL11.GL_LEQUAL);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL20.glUseProgram(program.id());
    projection.bind(GlProgram.PROJECTION);
    transforms.bind(GlProgram.TRANSFORMS);
    upload();
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, quads * 6);
    GL30.glBindVertexArray(0);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    GL20.glUseProgram(previousProgram);
    GL11.glPopAttrib();
    return quads;
  }

  /** Creates the vertex array on first use and streams the collected quads into it. */
  private void upload() {
    if (array == 0) {
      array = GL30.glGenVertexArrays();
      buffer = GL15.glGenBuffers();
      GL30.glBindVertexArray(array);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
      for (int i = 0; i < 4; i++) {
        GL20.glEnableVertexAttribArray(i);
      }
      GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, VERTEX, 0);
      GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, VERTEX, 12);
      GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, VERTEX, 16);
      GL30.glVertexAttribIPointer(3, 2, GL11.GL_SHORT, VERTEX, 24);
    } else {
      GL30.glBindVertexArray(array);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
    }
    data.flip();
    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
    data.clear();
  }

  @Override
  public void quad(
      float x,
      float y,
      float z,
      float ax,
      float ay,
      float az,
      float bx,
      float by,
      float bz,
      int argb,
      Shape shape,
      float detail,
      int seed) {
    if (quads >= MAX_QUADS) {
      return;
    }
    short look = (short) (shape.ordinal() << 8 | Math.clamp(Math.round(detail * 255.0F), 0, 255));
    short grain = (short) (seed & SEEDS);
    byte r = (byte) (argb >> 16);
    byte g = (byte) (argb >> 8);
    byte b = (byte) argb;
    byte a = (byte) (argb >>> 24);
    vertex(x - ax - bx, y - ay - by, z - az - bz, r, g, b, a, -1.0F, -1.0F, look, grain);
    vertex(x + ax - bx, y + ay - by, z + az - bz, r, g, b, a, 1.0F, -1.0F, look, grain);
    vertex(x + ax + bx, y + ay + by, z + az + bz, r, g, b, a, 1.0F, 1.0F, look, grain);
    vertex(x - ax - bx, y - ay - by, z - az - bz, r, g, b, a, -1.0F, -1.0F, look, grain);
    vertex(x + ax + bx, y + ay + by, z + az + bz, r, g, b, a, 1.0F, 1.0F, look, grain);
    vertex(x - ax + bx, y - ay + by, z - az + bz, r, g, b, a, -1.0F, 1.0F, look, grain);
    quads++;
  }

  /** Writes one vertex: position, colour, quad corner and look/seed shorts. */
  private void vertex(
      float x,
      float y,
      float z,
      byte r,
      byte g,
      byte b,
      byte a,
      float u,
      float v,
      short look,
      short grain) {
    data.putFloat(x).putFloat(y).putFloat(z);
    data.put(r).put(g).put(b).put(a);
    data.putFloat(u).putFloat(v);
    data.putShort(look).putShort(grain);
  }
}
