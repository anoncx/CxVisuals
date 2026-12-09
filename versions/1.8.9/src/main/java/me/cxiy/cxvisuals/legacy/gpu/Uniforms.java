package me.cxiy.cxvisuals.legacy.gpu;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

/** A std140 uniform block, filled in declaration order and uploaded on bind. */
public final class Uniforms {
  private static final int VEC4 = 16;

  private final ByteBuffer data;
  private int buffer;
  private int at;
  private boolean changed = true;

  public Uniforms(int capacity) {
    data = ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder());
  }

  /** Starts writing the block again from its first member. */
  public Uniforms reset() {
    at = 0;
    changed = true;
    return this;
  }

  private int claim(int alignment, int size) {
    int offset = (at + alignment - 1) / alignment * alignment;
    at = offset + size;
    return offset;
  }

  public Uniforms mat4(Matrix4fc matrix) {
    matrix.get(claim(VEC4, 64), data);
    return this;
  }

  public Uniforms vec4(float x, float y, float z, float w) {
    int offset = claim(VEC4, VEC4);
    data.putFloat(offset, x).putFloat(offset + 4, y).putFloat(offset + 8, z).putFloat(offset + 12, w);
    return this;
  }

  public Uniforms vec3(float x, float y, float z) {
    int offset = claim(VEC4, 12);
    data.putFloat(offset, x).putFloat(offset + 4, y).putFloat(offset + 8, z);
    return this;
  }

  public Uniforms ivec3(int x, int y, int z) {
    int offset = claim(VEC4, 12);
    data.putInt(offset, x).putInt(offset + 4, y).putInt(offset + 8, z);
    return this;
  }

  public Uniforms vec2(float x, float y) {
    int offset = claim(8, 8);
    data.putFloat(offset, x).putFloat(offset + 4, y);
    return this;
  }

  public Uniforms number(float value) {
    data.putFloat(claim(4, 4), value);
    return this;
  }

  public Uniforms integer(int value) {
    data.putInt(claim(4, 4), value);
    return this;
  }

  /** Uploads what changed and attaches the block to {@code binding}. */
  public void bind(int binding) {
    if (buffer == 0) {
      buffer = GL15.glGenBuffers();
    }
    if (changed) {
      changed = false;
      GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
      data.position(0).limit(data.capacity());
      GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL15.GL_STREAM_DRAW);
      data.clear();
      GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
    }
    GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, binding, buffer);
  }
}
