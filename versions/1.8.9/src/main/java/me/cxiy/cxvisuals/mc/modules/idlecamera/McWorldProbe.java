package me.cxiy.cxvisuals.mc.modules.idlecamera;

import me.cxiy.cxvisuals.modules.idlecamera.camera.WorldProbe;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

final class McWorldProbe implements WorldProbe {
  private static final double SPREAD = 0.1;
  private static final int RAYS = 8;

  private World level;

  void aim(World level) {
    this.level = level;
  }

  void release() {
    level = null;
  }

  @Override
  public double clearDistance(
      me.cxiy.cxvisuals.core.math.Vec3d from, me.cxiy.cxvisuals.core.math.Vec3d to) {
    double full = from.distance(to);
    if (level == null || full < 1e-6) {
      return full;
    }
    double clear = full;
    for (int i = 0; i < RAYS; i++) {
      double ox = ((i & 1) * 2 - 1) * SPREAD;
      double oy = ((i >> 1 & 1) * 2 - 1) * SPREAD;
      double oz = ((i >> 2 & 1) * 2 - 1) * SPREAD;
      Vec3d start = new Vec3d(from.x() + ox, from.y() + oy, from.z() + oz);
      Vec3d end = new Vec3d(to.x() + ox, to.y() + oy, to.z() + oz);
      BlockHitResult hit = level.rayTrace(start, end, false, true, false);
      if (hit != null && hit.type != BlockHitResult.Type.MISS) {
        clear = Math.min(clear, hit.pos.distanceTo(start));
      }
    }
    return clear;
  }
}
