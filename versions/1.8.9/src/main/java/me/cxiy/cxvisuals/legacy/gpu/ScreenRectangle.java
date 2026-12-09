package me.cxiy.cxvisuals.legacy.gpu;

import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

/** A whole-unit rectangle on the interface, used for clipping. */
public record ScreenRectangle(int left, int top, int width, int height) {
  public static ScreenRectangle empty() {
    return new ScreenRectangle(0, 0, 0, 0);
  }

  public int right() {
    return left + width;
  }

  public int bottom() {
    return top + height;
  }

  /** The overlap with {@code other}, or null when they do not touch. */
  public ScreenRectangle intersection(ScreenRectangle other) {
    int x0 = Math.max(left, other.left);
    int y0 = Math.max(top, other.top);
    int x1 = Math.min(right(), other.right());
    int y1 = Math.min(bottom(), other.bottom());
    return x0 < x1 && y0 < y1 ? new ScreenRectangle(x0, y0, x1 - x0, y1 - y0) : null;
  }

  /** This rectangle moved by a pose that only scales and translates. */
  public ScreenRectangle transformAxisAligned(Matrix3x2fc pose) {
    Vector2f from = pose.transformPosition(left, top, new Vector2f());
    Vector2f to = pose.transformPosition(right(), bottom(), new Vector2f());
    int x = Math.round(from.x);
    int y = Math.round(from.y);
    return new ScreenRectangle(x, y, Math.round(to.x) - x, Math.round(to.y) - y);
  }

  /** The smallest rectangle around this one after {@code pose}. */
  public ScreenRectangle transformMaxBounds(Matrix3x2fc pose) {
    Vector2f corner = new Vector2f();
    float minX = Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int i = 0; i < 4; i++) {
      pose.transformPosition((i & 1) == 0 ? left : right(), i < 2 ? top : bottom(), corner);
      minX = Math.min(minX, corner.x);
      minY = Math.min(minY, corner.y);
      maxX = Math.max(maxX, corner.x);
      maxY = Math.max(maxY, corner.y);
    }
    int x = (int) Math.floor(minX);
    int y = (int) Math.floor(minY);
    return new ScreenRectangle(x, y, (int) Math.ceil(maxX) - x, (int) Math.ceil(maxY) - y);
  }
}
