package me.cxiy.cxvisuals.legacy.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** An offscreen colour texture with a depth texture, resized on demand. */
public final class Target {
  private int framebuffer;
  private int color;
  private int depth;
  private int width;
  private int height;

  public int color() {
    return color;
  }

  public int depth() {
    return depth;
  }

  public int framebuffer() {
    return framebuffer;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  /** Makes the textures {@code w} by {@code h}; their contents are lost when the size changes. */
  public void size(int w, int h) {
    if (framebuffer != 0 && w == width && h == height) {
      return;
    }
    release();
    width = w;
    height = h;
    color = texture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
    depth = texture(GL14.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
    int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    framebuffer = GL30.glGenFramebuffers();
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
    GL30.glFramebufferTexture2D(
        GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
    GL30.glFramebufferTexture2D(
        GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
    int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
    if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
      throw new IllegalStateException("Offscreen target incomplete: " + status);
    }
  }

  private int texture(int internal, int format, int type) {
    int id = GL11.glGenTextures();
    GlStateManager.bindTexture(id);
    GL11.glTexImage2D(
        GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, (ByteBuffer) null);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    return id;
  }

  public void release() {
    if (framebuffer == 0) {
      return;
    }
    GL30.glDeleteFramebuffers(framebuffer);
    GlStateManager.deleteTexture(color);
    GlStateManager.deleteTexture(depth);
    framebuffer = 0;
  }
}
