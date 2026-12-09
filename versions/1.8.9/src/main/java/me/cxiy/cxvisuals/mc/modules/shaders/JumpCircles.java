package me.cxiy.cxvisuals.mc.modules.shaders;

import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import me.cxiy.cxvisuals.modules.shaders.circles.Circles;
import me.cxiy.cxvisuals.modules.shaders.circles.Hops;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Vector3f;

/** Spawns rings where players jump or land and draws them in the world. */
public final class JumpCircles {
  private static final double REACH = 48.0;
  private static final double GROUND_LIFT = 0.02;
  private static final float RADIANS = (float) (Math.PI / 180.0);
  private static final long CLOCK_WRAP = 3_600_000_000_000L;
  private static final Circles CIRCLES = new Circles();
  private static final Hops HOPS = new Hops();
  private static final CircleBatch BATCH = new CircleBatch();
  private static final View VIEW = new View();
  private static final Hops.Listener SPAWN =
      (x, y, z, yaw, strength) -> CIRCLES.spawn(x, y, z, yaw, strength, System.nanoTime());

  private static boolean compiled;
  private static boolean broken;
  private static int passes;

  private JumpCircles() {}

  public static int passes() {
    return passes;
  }

  public static int alive() {
    return CIRCLES.count();
  }

  /** Watches every nearby player's feet once per tick. */
  public static void tick(MinecraftClient mc) {
    ShadersModule module = Shaders.module();
    if (broken
        || module == null
        || !module.circlesLive()
        || mc.world == null
        || mc.player == null) {
      HOPS.clear();
      CIRCLES.clear();
      return;
    }
    boolean jumps = module.onJump.get();
    boolean lands = module.onLand.get();
    boolean self = module.ringSelf.get();
    boolean others = module.ringPlayers.get();
    HOPS.begin();
    for (PlayerEntity player : mc.world.playerEntities) {
      boolean mine = player == mc.player;
      if ((mine ? !self : !others)
          || player.isSpectator()
          || player.isInvisible()
          || player.hasVehicle()
          || (!mine && player.squaredDistanceTo(mc.player) > REACH * REACH)) {
        continue;
      }
      HOPS.step(
          player.getEntityId(),
          player.x,
          player.y + GROUND_LIFT,
          player.z,
          player.yaw * RADIANS,
          player.onGround,
          mine,
          jumps,
          lands,
          SPAWN);
    }
    HOPS.end();
  }

  /** Draws live rings; call after the world is rendered and before the hand. */
  public static void render(float tickDelta) {
    ShadersModule module = Shaders.module();
    MinecraftClient mc = MinecraftClient.getInstance();
    if (broken || module == null || CIRCLES.empty() || mc.getCameraEntity() == null) {
      return;
    }
    long now = System.nanoTime();
    CIRCLES.prune(now, module.ringLife());
    if (CIRCLES.empty()) {
      return;
    }
    try {
      draw(module, now);
    } catch (RuntimeException e) {
      broken = true;
      CIRCLES.clear();
      CxVisualsClient.LOG.error("Jump circles failed to draw, they are off for this session", e);
    }
  }

  private static void draw(ShadersModule module, long now) {
    if (!compiled) {
      compiled = true;
      if (!CircleBatch.compiles()) {
        broken = true;
        return;
      }
    }
    look();
    if (BATCH.build(CIRCLES, VIEW, module, now) == 0) {
      return;
    }
    BATCH.draw(
        WorldView.lens(), module, (now % CLOCK_WRAP) / 1.0e9F, module.ringThroughWalls.get());
    passes++;
  }

  private static void look() {
    VIEW.x = WorldView.x();
    VIEW.y = WorldView.y();
    VIEW.z = WorldView.z();
    Vector3f forward = WorldView.direction(0.0F, 0.0F, -1.0F);
    VIEW.fx = forward.x;
    VIEW.fy = forward.y;
    VIEW.fz = forward.z;
    Vector3f right = WorldView.direction(1.0F, 0.0F, 0.0F);
    VIEW.rx = right.x;
    VIEW.ry = right.y;
    VIEW.rz = right.z;
    Vector3f up = WorldView.direction(0.0F, 1.0F, 0.0F);
    VIEW.ux = up.x;
    VIEW.uy = up.y;
    VIEW.uz = up.z;
  }
}
