package me.cxiy.cxvisuals.mc.gui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import me.cxiy.cxvisuals.legacy.gpu.Texture2D;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import me.cxiy.cxvisuals.mc.CxVisualsClient;

final class IconTextures {
  private static final int SLOTS = 32;

  private final byte[][] sources = new byte[SLOTS][];
  private final Texture2D[] textures = new Texture2D[SLOTS];
  private final TextureSetup[] setups = new TextureSetup[SLOTS];
  private final long[] used = new long[SLOTS];
  private long clock;

  TextureSetup setup(byte[] png) {
    int oldest = 0;
    for (int i = 0; i < SLOTS; i++) {
      if (sources[i] == png) {
        used[i] = ++clock;
        return setups[i];
      }
      if (used[i] < used[oldest]) {
        oldest = i;
      }
    }
    release(oldest);
    sources[oldest] = png;
    used[oldest] = ++clock;
    try {
      BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
      if (image == null) {
        throw new IOException("not an image");
      }
      int width = image.getWidth();
      int height = image.getHeight();
      Texture2D texture = new Texture2D(width, height);
      texture.argb(image.getRGB(0, 0, width, height, null, 0, width));
      textures[oldest] = texture;
      setups[oldest] = TextureSetup.singleTexture(texture.id(), true);
    } catch (IOException e) {
      CxVisualsClient.LOG.warn("HUD image could not be loaded: {}", e.toString());
    }
    return setups[oldest];
  }

  /** Frees every uploaded image; later requests upload again. Call on the render thread. */
  void clear() {
    for (int i = 0; i < SLOTS; i++) {
      release(i);
    }
  }

  private void release(int slot) {
    if (textures[slot] != null) {
      textures[slot].release();
      textures[slot] = null;
    }
    setups[slot] = null;
    sources[slot] = null;
  }
}
