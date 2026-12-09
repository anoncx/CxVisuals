package me.cxiy.cxvisuals.mc.compat;

import me.cxiy.cxvisuals.legacy.gpu.RenderPipeline;

public final class Gpu {
  private Gpu() {}

  public static boolean ready() {
    return true;
  }

  public static boolean usable(RenderPipeline pipeline) {
    return pipeline.program() != null;
  }
}
