package me.cxiy.cxvisuals.mc.compat;

import me.cxiy.cxvisuals.legacy.gpu.RenderPipeline;

public final class Gpu {
  private Gpu() {}

  /** Whether shaders may be compiled; the interface only draws once the game is up. */
  public static boolean ready() {
    return true;
  }

  /** Compiles the pipeline if needed; throws IllegalStateException when its shaders fail. */
  public static boolean usable(RenderPipeline pipeline) {
    return pipeline.program() != null;
  }
}
