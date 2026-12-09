package me.cxiy.cxvisuals.mc.compat;

import org.lwjgl.input.Mouse;

public final class Cursors {
  private Cursors() {}

  public static void hidden(boolean hide) {
    Mouse.setGrabbed(hide);
  }
}
