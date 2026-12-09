package me.cxiy.cxvisuals.mc.menu;

import java.util.List;

public final class Captions {
  public record Line(String text, int x, int y, boolean centered) {}

  private static List<Line> target;
  private static boolean paused;

  private Captions() {}

  static void record(List<Line> lines, Runnable render) {
    lines.clear();
    target = lines;
    try {
      render.run();
    } finally {
      target = null;
      paused = false;
    }
  }

  public static void pause(boolean paused) {
    Captions.paused = paused;
  }

  public static void add(String text, int x, int y, boolean centered) {
    if (target != null && !paused && text != null) {
      target.add(new Line(text, x, y, centered));
    }
  }
}
