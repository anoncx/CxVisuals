package me.cxiy.cxvisuals.legacy.gpu;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Vertices in the ENTITY layout, streamed to the GPU and drawn as quads. */
public final class Mesh implements VertexConsumer {
  private static final int STRIDE = 36;
  private static final int COLOR = 12;
  private static final int UV0 = 16;
  private static final int UV1 = 24;
  private static final int UV2 = 28;
  private static final int NORMAL = 32;
  private static final int INITIAL = STRIDE * 4096;

  private ByteBuffer data = allocate(INITIAL);
  private int start = -STRIDE;
  private int array;
  private int buffer;

  private static ByteBuffer allocate(int size) {
    return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
  }

  public boolean isEmpty() {
    return start < 0;
  }

  @Override
  public VertexConsumer addVertex(float x, float y, float z) {
    start += STRIDE;
    if (start + STRIDE > data.capacity()) {
      ByteBuffer bigger = allocate(data.capacity() * 2);
      data.position(0).limit(start);
      bigger.put(data);
      bigger.clear();
      data = bigger;
    }
    data.putFloat(start, x).putFloat(start + 4, y).putFloat(start + 8, z);
    data.putInt(start + COLOR, -1).putFloat(start + UV0, 0.0F).putFloat(start + UV0 + 4, 0.0F);
    data.putInt(start + UV1, 0).putInt(start + UV2, 0).putInt(start + NORMAL, 0);
    return this;
  }

  @Override
  public VertexConsumer setColor(int argb) {
    data.put(start + COLOR, (byte) (argb >> 16))
        .put(start + COLOR + 1, (byte) (argb >> 8))
        .put(start + COLOR + 2, (byte) argb)
        .put(start + COLOR + 3, (byte) (argb >>> 24));
    return this;
  }

  @Override
  public VertexConsumer setUv(float u, float v) {
    data.putFloat(start + UV0, u).putFloat(start + UV0 + 4, v);
    return this;
  }

  @Override
  public VertexConsumer setUv1(int u, int v) {
    data.putShort(start + UV1, (short) u).putShort(start + UV1 + 2, (short) v);
    return this;
  }

  @Override
  public VertexConsumer setUv2(int u, int v) {
    data.putShort(start + UV2, (short) u).putShort(start + UV2 + 2, (short) v);
    return this;
  }

  @Override
  public VertexConsumer setNormal(float x, float y, float z) {
    data.put(start + NORMAL, snorm(x))
        .put(start + NORMAL + 1, snorm(y))
        .put(start + NORMAL + 2, snorm(z));
    return this;
  }

  private static byte snorm(float value) {
    return (byte) ((int) (Math.max(-1.0F, Math.min(1.0F, value)) * 127.0F));
  }

  /** Draws what was collected with the bound program, then empties the mesh. */
  public void draw() {
    if (isEmpty()) {
      return;
    }
    bind();
    int bytes = start + STRIDE;
    data.position(0).limit(bytes);
    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
    data.clear();
    GL11.glDrawArrays(GL11.GL_QUADS, 0, bytes / STRIDE);
    GL30.glBindVertexArray(0);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    start = -STRIDE;
  }

  private void bind() {
    if (array != 0) {
      GL30.glBindVertexArray(array);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
      return;
    }
    array = GL30.glGenVertexArrays();
    buffer = GL15.glGenBuffers();
    GL30.glBindVertexArray(array);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
    for (int i = 0; i < 6; i++) {
      GL20.glEnableVertexAttribArray(i);
    }
    GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, STRIDE, 0);
    GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, STRIDE, COLOR);
    GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, STRIDE, UV0);
    GL30.glVertexAttribIPointer(3, 2, GL11.GL_SHORT, STRIDE, UV1);
    GL30.glVertexAttribIPointer(4, 2, GL11.GL_SHORT, STRIDE, UV2);
    GL20.glVertexAttribPointer(5, 3, GL11.GL_BYTE, true, STRIDE, NORMAL);
  }
}
