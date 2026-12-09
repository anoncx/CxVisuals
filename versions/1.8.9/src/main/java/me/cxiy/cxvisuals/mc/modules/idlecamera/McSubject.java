package me.cxiy.cxvisuals.mc.modules.idlecamera;

import me.cxiy.cxvisuals.core.math.Vec3d;
import me.cxiy.cxvisuals.modules.idlecamera.camera.Subject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;

final class McSubject {
  private static final double MOVING_SPEED = 0.5;
  private static final double TICKS_PER_SECOND = 20.0;

  private McSubject() {}

  /** Describes the entity the cinematic circles; 1.8.9 has no gliding or swimming poses. */
  static Subject of(Entity cameraEntity, float partialTicks) {
    Entity root = cameraEntity;
    while (root.vehicle != null) {
      root = root.vehicle;
    }
    double x = root.prevX + (root.x - root.prevX) * partialTicks;
    double y = root.prevY + (root.y - root.prevY) * partialTicks;
    double z = root.prevZ + (root.z - root.prevZ) * partialTicks;
    double vx = root.velocityX * TICKS_PER_SECOND;
    double vy = root.velocityY * TICKS_PER_SECOND;
    double vz = root.velocityZ * TICKS_PER_SECOND;
    Vec3d velocity = new Vec3d(vx, vy, vz);
    boolean moving = Math.hypot(vx, vz) > MOVING_SPEED;

    Box box = root.getBoundingBox();
    double width = Math.max(box.maxX - box.minX, box.maxZ - box.minZ);
    double yaw = moving ? Math.toDegrees(Math.atan2(-vx, vz)) : root.yaw;
    Vec3d base = new Vec3d(x, y, z);
    if (cameraEntity instanceof LivingEntity) {
      double eye = y + cameraEntity.getEyeHeight() + (cameraEntity.y - root.y);
      return Subject.upright(base, new Vec3d(x, eye, z), velocity, yaw, width);
    }
    double height = box.maxY - box.minY;
    return new Subject(base.add(0, height * 0.5, 0), velocity, yaw, width, height);
  }
}
