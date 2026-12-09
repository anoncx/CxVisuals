package me.cxiy.cxvisuals.legacy.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/** An RGBA texture filled from Java pixel arrays. */
public final class Texture2D {
  private final int id;
  private final int width;
  private final int height;
  private final IntBuffer staging;

  public Texture2D(int width, int height) {
    this.width = width;
    this.height = height;
    staging =
        ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
    id = GL11.glGenTextures();
    GlStateManager.bindTexture(id);
    GL11.glTexImage2D(
        GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA,
        GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
  }

  public int id() {
    return id;
  }

  /** Uploads pixels packed as 0xAARRGGBB, row by row from the top. */
  public void argb(int[] pixels) {
    upload(pixels, GL12.GL_BGRA);
  }

  /** Uploads pixels packed as 0xAABBGGRR, row by row from the top. */
  public void abgr(int[] pixels) {
    upload(pixels, GL11.GL_RGBA);
  }

  private void upload(int[] pixels, int format) {
    staging.clear();
    staging.put(pixels, 0, width * height);
    staging.flip();
    int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
    GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
    GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
    GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
    GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    GL11.glTexSubImage2D(
        GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, format, GL12.GL_UNSIGNED_INT_8_8_8_8_REV,
        staging);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
  }

  /** Uploads a rectangle of pixels packed as 0xAABBGGRR into the texture. */
  public void region(int x, int y, int w, int h, int[] pixels) {
    staging.clear();
    staging.put(pixels, 0, w * h);
    staging.flip();
    int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
    GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
    GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    GL11.glTexSubImage2D(
        GL11.GL_TEXTURE_2D, 0, x, y, w, h, GL11.GL_RGBA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, staging);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
  }

  public void release() {
    GlStateManager.deleteTexture(id);
  }
}
