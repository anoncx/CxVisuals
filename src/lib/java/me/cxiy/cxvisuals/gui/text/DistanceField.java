package me.cxiy.cxvisuals.gui.text;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;

public final class DistanceField {
  static final int SPREAD = 6;

  private static final int SAMPLES = 3;
  private static final float FAR = 1.0e20F;

  private DistanceField() {}

  static GlyphAtlas.Glyph glyph(GlyphAtlas atlas, Shape outline, Rectangle bounds) {
    int width = bounds.width + SPREAD * 2;
    int height = bounds.height + SPREAD * 2;
    int fineWidth = width * SAMPLES;
    int fineHeight = height * SAMPLES;
    BufferedImage image = new BufferedImage(fineWidth, fineHeight, BufferedImage.TYPE_BYTE_GRAY);
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
    g.setColor(Color.WHITE);
    g.scale(SAMPLES, SAMPLES);
    g.translate(SPREAD - bounds.x, SPREAD - bounds.y);
    g.fill(outline);
    g.dispose();

    byte[] mask = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
    float[] toInside = new float[mask.length];
    float[] toOutside = new float[mask.length];
    for (int i = 0; i < mask.length; i++) {
      boolean inside = mask[i] != 0;
      toInside[i] = inside ? 0.0F : FAR;
      toOutside[i] = inside ? FAR : 0.0F;
    }
    transform(toInside, fineWidth, fineHeight);
    transform(toOutside, fineWidth, fineHeight);

    byte[] field = new byte[width * height];
    float unit = 1.0F / (SAMPLES * SAMPLES * SAMPLES * SPREAD * 2.0F);
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        float sum = 0.0F;
        for (int dy = 0; dy < SAMPLES; dy++) {
          int row = (y * SAMPLES + dy) * fineWidth + x * SAMPLES;
          for (int dx = 0; dx < SAMPLES; dx++) {
            int at = row + dx;
            sum +=
                mask[at] != 0
                    ? (float) Math.sqrt(toOutside[at]) - 0.5F
                    : 0.5F - (float) Math.sqrt(toInside[at]);
          }
        }
        field[y * width + x] = encode(0.5F + sum * unit);
      }
    }
    return atlas.place(field, width, height, bounds.x - SPREAD, bounds.y - SPREAD);
  }

  public static GlyphAtlas.Glyph disc(GlyphAtlas atlas, int diameter) {
    byte[] field = new byte[diameter * diameter];
    float centre = diameter * 0.5F;
    float radius = centre - 1.0F;
    for (int y = 0; y < diameter; y++) {
      for (int x = 0; x < diameter; x++) {
        float distance = (float) Math.hypot(x + 0.5F - centre, y + 0.5F - centre);
        field[y * diameter + x] = encode(0.5F + (radius - distance) / diameter);
      }
    }
    return atlas.place(field, diameter, diameter, 0.0F, 0.0F);
  }

  private static byte encode(float value) {
    return (byte) Math.round(Math.clamp(value, 0.0F, 1.0F) * 255.0F);
  }

  private static void transform(float[] grid, int width, int height) {
    int longest = Math.max(width, height);
    float[] line = new float[longest];
    float[] out = new float[longest];
    int[] hull = new int[longest];
    float[] bound = new float[longest + 1];
    for (int x = 0; x < width; x++) {
      for (int y = 0; y < height; y++) {
        line[y] = grid[y * width + x];
      }
      pass(line, out, hull, bound, height);
      for (int y = 0; y < height; y++) {
        grid[y * width + x] = out[y];
      }
    }
    for (int y = 0; y < height; y++) {
      System.arraycopy(grid, y * width, line, 0, width);
      pass(line, out, hull, bound, width);
      System.arraycopy(out, 0, grid, y * width, width);
    }
  }

  private static void pass(float[] f, float[] d, int[] hull, float[] bound, int n) {
    int k = 0;
    hull[0] = 0;
    bound[0] = -FAR;
    bound[1] = FAR;
    for (int q = 1; q < n; q++) {
      float s = meet(f, q, hull[k]);
      while (s <= bound[k]) {
        k--;
        s = meet(f, q, hull[k]);
      }
      k++;
      hull[k] = q;
      bound[k] = s;
      bound[k + 1] = FAR;
    }
    k = 0;
    for (int q = 0; q < n; q++) {
      while (bound[k + 1] < q) {
        k++;
      }
      float r = q - hull[k];
      d[q] = r * r + f[hull[k]];
    }
  }

  private static float meet(float[] f, int q, int p) {
    return ((f[q] + q * q) - (f[p] + p * p)) / (2.0F * (q - p));
  }
}
