package me.cxiy.cxvisuals.mc.modules.shaders;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Vertex storage and draw call shared by the world quad batches, plus colour channel helpers. */
public final class QuadBatch {
  private static final int VERTEX = 28;
  private static final int QUAD = VERTEX * 6;
  private static final float CHANNEL = 1.0F / 255.0F;

  private final ByteBuffer data;
  private int array;
  private int buffer;

  /** Allocates room for {@code quads} quads of six vertices. */
  public QuadBatch(int quads) {
    data = ByteBuffer.allocateDirect(quads * QUAD).order(ByteOrder.nativeOrder());
  }

  /** Returns the vertex buffer; callers write vertices and flip it before {@link #draw}. */
  public ByteBuffer data() {
    return data;
  }

  /**
   * Uploads the flipped vertex data and draws {@code quads} quads with {@code program}. The
   * caller has filled {@code block}; GL state is restored afterwards.
   */
  public void draw(GlProgram program, Uniforms block, int quads, int depthFunc) {
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GL11.glEnable(GL11.GL_DEPTH_TEST);
    GL11.glDepthFunc(depthFunc);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL20.glUseProgram(program.id());
    block.bind(GlProgram.CUSTOM);
    upload();
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, quads * 6);
    GL30.glBindVertexArray(0);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    GL20.glUseProgram(previousProgram);
    GL11.glPopAttrib();
  }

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
    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
  }

  /** Packs a 0..1 value, clamped, into an unsigned byte. */
  public static byte unit(float value) {
    return (byte) Math.round(Math.clamp(value, 0.0F, 1.0F) * 255.0F);
  }

  /** Returns the red channel of an ARGB colour as 0..1. */
  public static float red(int argb) {
    return (argb >> 16 & 0xFF) * CHANNEL;
  }

  /** Returns the green channel of an ARGB colour as 0..1. */
  public static float green(int argb) {
    return (argb >> 8 & 0xFF) * CHANNEL;
  }

  /** Returns the blue channel of an ARGB colour as 0..1. */
  public static float blue(int argb) {
    return (argb & 0xFF) * CHANNEL;
  }
}
