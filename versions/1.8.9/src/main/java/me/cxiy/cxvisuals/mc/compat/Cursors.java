package me.cxiy.cxvisuals.mc.compat;

import org.lwjgl.input.Mouse;

public final class Cursors {
  private Cursors() {}

  /** Hides the pointer over screens by grabbing it; the screen keeps receiving movement. */
  public static void hidden(boolean hide) {
    Mouse.setGrabbed(hide);
  }
}
