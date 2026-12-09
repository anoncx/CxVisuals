package me.cxiy.cxvisuals.mc.menu;

import java.util.List;

/** Collects the strings a vanilla screen draws itself, so the themed page can show them. */
public final class Captions {
  /** A string the screen drew; {@code x} is the centre if {@code centered}, else the left edge. */
  public record Line(String text, int x, int y, boolean centered) {}

  private static List<Line> target;
  private static boolean paused;

  private Captions() {}

  /** Records into {@code lines} while {@code render} runs. */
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

  /** Stops or resumes recording, so strings drawn by list entries are not taken as captions. */
  public static void pause(boolean paused) {
    Captions.paused = paused;
  }

  /** Called by the draw hooks; ignored outside {@link #record} and while paused. */
  public static void add(String text, int x, int y, boolean centered) {
    if (target != null && !paused && text != null) {
      target.add(new Line(text, x, y, centered));
    }
  }
}
