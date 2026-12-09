package me.cxiy.cxvisuals.mc.modules.shaders;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import me.cxiy.cxvisuals.modules.shaders.GlowField;
import me.cxiy.cxvisuals.modules.shaders.ScreenBounds;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** The half-float mip chain the glow field is blurred through, one texture per level. */
final class FieldTextures {
  private static final int LEVELS = GlowField.LEVELS;

  private final int[] downTexture = new int[LEVELS + 1];
  private final int[] downFramebuffer = new int[LEVELS + 1];
  private final int[] upTexture = new int[LEVELS];
  private final int[] upFramebuffer = new int[LEVELS];
  private int width;
  private int height;

  /** Recreates every level when the screen size changed; contents are lost then. */
  void size(int w, int h) {
    if (downTexture[1] != 0 && w == width && h == height) {
      return;
    }
    release();
    width = w;
    height = h;
    int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    for (int level = 1; level <= LEVELS; level++) {
      int levelWidth = ScreenBounds.size(w, level);
      int levelHeight = ScreenBounds.size(h, level);
      downTexture[level] = texture(levelWidth, levelHeight);
      downFramebuffer[level] = attach(downTexture[level]);
      if (level < LEVELS) {
        upTexture[level] = texture(levelWidth, levelHeight);
        upFramebuffer[level] = attach(upTexture[level]);
      }
    }
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
  }

  int down(int level) {
    return downTexture[level];
  }

  int downFramebuffer(int level) {
    return downFramebuffer[level];
  }

  int up(int level) {
    return upTexture[level];
  }

  int upFramebuffer(int level) {
    return upFramebuffer[level];
  }

  private static int texture(int w, int h) {
    int id = GL11.glGenTextures();
    GlStateManager.bindTexture(id);
    GL11.glTexImage2D(
        GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
        (ByteBuffer) null);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    return id;
  }

  private static int attach(int texture) {
    int framebuffer = GL30.glGenFramebuffers();
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
    GL30.glFramebufferTexture2D(
        GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
    int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
    if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
      throw new IllegalStateException("Glow field target incomplete: " + status);
    }
    return framebuffer;
  }

  private void release() {
    for (int level = 1; level <= LEVELS; level++) {
      free(downTexture, downFramebuffer, level);
      if (level < LEVELS) {
        free(upTexture, upFramebuffer, level);
      }
    }
  }

  private static void free(int[] textures, int[] framebuffers, int level) {
    if (framebuffers[level] != 0) {
      GL30.glDeleteFramebuffers(framebuffers[level]);
      GlStateManager.deleteTexture(textures[level]);
      framebuffers[level] = 0;
      textures[level] = 0;
    }
  }
}
