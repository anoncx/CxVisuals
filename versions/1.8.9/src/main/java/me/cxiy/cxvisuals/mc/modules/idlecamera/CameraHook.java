package me.cxiy.cxvisuals.mc.modules.idlecamera;

import me.cxiy.cxvisuals.core.math.Angles;
import me.cxiy.cxvisuals.core.math.Vec3d;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.modules.idlecamera.camera.Avoidance;
import me.cxiy.cxvisuals.modules.idlecamera.camera.CameraPose;
import me.cxiy.cxvisuals.modules.idlecamera.camera.Director;
import me.cxiy.cxvisuals.modules.idlecamera.camera.ShotType;
import me.cxiy.cxvisuals.modules.idlecamera.idle.CinematicController;
import me.cxiy.cxvisuals.modules.idlecamera.idle.CinematicController.Conditions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/** Runs the cinematic each frame and steers a detached camera entity along its path. */
public final class CameraHook {
  private static final double MAX_FRAME_SECONDS = 0.25;
  private static final int MAX_FAILURES = 3;
  private static final Conditions[] CONDITIONS = new Conditions[32];
  private static final McWorldProbe PROBE = new McWorldProbe();

  public static float roll;

  private static long lastNanos;
  private static float targetFov;
  private static boolean fovActive;
  private static int failures;
  private static Camera camera;

  static {
    for (int bits = 0; bits < CONDITIONS.length; bits++) {
      CONDITIONS[bits] =
          new Conditions(
              (bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0, (bits & 8) != 0, (bits & 16) != 0);
    }
  }

  private CameraHook() {}

  /** An entity with no body that only exists to carry the render viewpoint. */
  private static final class Camera extends Entity {
    Camera(World world) {
      super(world);
      noClip = true;
    }

    @Override
    protected void initDataTracker() {}

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {}

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {}
  }

  /** Hands the viewpoint back to the player once the cinematic stops. */
  static void tick(MinecraftClient mc) {
    if (camera != null && (mc.player == null || IdleCamera.weight <= 0.0F)) {
      release(mc);
    }
  }

  private static void release(MinecraftClient mc) {
    if (mc.getCameraEntity() == camera && mc.player != null) {
      mc.setCameraEntity(mc.player);
    }
    camera = null;
    roll = 0.0F;
  }

  /** Called at the start of every rendered frame, before the camera is set up. */
  public static void frame(MinecraftClient mc, float partialTicks) {
    long now = System.nanoTime();
    double dt = lastNanos == 0L ? 0.0 : Math.min((now - lastNanos) / 1.0e9, MAX_FRAME_SECONDS);
    lastNanos = now;
    fovActive = false;
    IdleCamera.weight = 0.0F;

    CinematicController controller = IdleCamera.controller();
    Entity player = mc.player;
    if (controller == null || player == null || failures >= MAX_FAILURES) {
      release(mc);
      return;
    }
    try {
      boolean alive = !(player instanceof LivingEntity living) || living.isAlive();
      int bits =
          (mc.world != null ? 1 : 0)
              | (alive ? 2 : 0)
              | (mc.currentScreen != null ? 4 : 0)
              | (mc.isPaused() ? 8 : 0)
              | (mc.currentScreen instanceof GameMenuScreen ? 16 : 0);
      controller.frame(dt, CONDITIONS[bits]);
      if (!controller.active()) {
        release(mc);
        return;
      }
      PROBE.aim(mc.world);
      Director.Output out =
          controller.director().update(dt, McSubject.of(player, partialTicks), PROBE);
      CameraPose pose = out.pose();
      double w = out.weight();
      if (pose == null || w <= 0.0 || !pose.isFinite()) {
        release(mc);
        return;
      }
      double px = player.prevX + (player.x - player.prevX) * partialTicks;
      double py = player.prevY + (player.y - player.prevY) * partialTicks + player.getEyeHeight();
      double pz = player.prevZ + (player.z - player.prevZ) * partialTicks;
      float vanillaYaw = player.prevYaw + (player.yaw - player.prevYaw) * partialTicks;
      float vanillaPitch = player.prevPitch + (player.pitch - player.prevPitch) * partialTicks;
      double travel = w;
      if (w < 1.0 && IdleCamera.module().avoidBlocks.get()) {
        travel = Math.min(w, Avoidance.reach(new Vec3d(px, py, pz), pose.pos(), PROBE));
      }
      if (camera == null || camera.world != mc.world) {
        camera = new Camera(mc.world);
      }
      double x = px + (pose.pos().x() - px) * travel;
      double y = py + (pose.pos().y() - py) * travel;
      double z = pz + (pose.pos().z() - pz) * travel;
      float yaw = (float) (vanillaYaw + Angles.delta(vanillaYaw, pose.yaw()) * w);
      float pitch =
          (float) Math.max(-90.0, Math.min(90.0, vanillaPitch + (pose.pitch() - vanillaPitch) * w));
      camera.refreshPositionAndAngles(x, y, z, yaw, pitch);
      camera.prevX = x;
      camera.prevY = y;
      camera.prevZ = z;
      camera.prevYaw = yaw;
      camera.prevPitch = pitch;
      camera.prevTickX = x;
      camera.prevTickY = y;
      camera.prevTickZ = z;
      mc.setCameraEntity(camera);
      roll = (float) (pose.roll() * w);
      targetFov = (float) pose.fov();
      fovActive = true;
      IdleCamera.weight = (float) w;
    } catch (RuntimeException e) {
      fail(controller, e);
      release(mc);
    } finally {
      PROBE.release();
    }
  }

  public static float fov(float vanillaFov) {
    return fovActive ? vanillaFov + (targetFov - vanillaFov) * IdleCamera.weight : vanillaFov;
  }

  private static void fail(CinematicController controller, RuntimeException e) {
    failures++;
    Director director = controller.director();
    ShotType type = director.currentType();
    if (type != null) {
      director.disableForSession(type);
    }
    director.abort();
    CxVisualsClient.LOG.error(
        "Cinematic stopped after an error{}", type == null ? "" : " in shot " + type.id(), e);
  }
}
