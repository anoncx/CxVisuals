package me.cxiy.cxvisuals.mc.modules.shaders;

import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import me.cxiy.cxvisuals.modules.shaders.trails.Wakes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.AbstractArrowEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.thrown.ThrowableEntity;
import org.joml.Vector3f;

/** Leaves a glowing wake behind entities that move fast enough. */
public final class EntityTrails {
  private static final long CLOCK_WRAP = 3_600_000_000_000L;
  private static final float LIFE_SLACK = 0.1F;
  private static final Wakes WAKES = new Wakes();
  private static final TrailBatch BATCH = new TrailBatch();
  private static final View VIEW = new View();

  private static boolean compiled;
  private static boolean broken;
  private static int passes;

  private EntityTrails() {}

  public static int passes() {
    return passes;
  }

  public static int alive() {
    return WAKES.count();
  }

  /** Records each wanted entity's interpolated position and draws every live wake. */
  public static void render(float tickDelta) {
    ShadersModule module = Shaders.module();
    MinecraftClient mc = MinecraftClient.getInstance();
    if (broken
        || module == null
        || !module.trailsLive()
        || mc.world == null
        || !WorldView.ready()) {
      WAKES.clear();
      return;
    }
    long now = System.nanoTime();
    for (Object each : mc.world.loadedEntities) {
      Entity entity = (Entity) each;
      if (wanted(entity, mc, module)) {
        WAKES.step(
            entity.getEntityId(),
            entity.prevX + (entity.x - entity.prevX) * tickDelta,
            entity.prevY + (entity.y - entity.prevY) * tickDelta,
            entity.prevZ + (entity.z - entity.prevZ) * tickDelta,
            entity.width,
            entity.height,
            now,
            module.trailMinimum());
      }
    }
    WAKES.prune(now, module.trailSeconds() + LIFE_SLACK);
    if (WAKES.empty()) {
      return;
    }
    try {
      draw(module, now);
    } catch (RuntimeException e) {
      broken = true;
      WAKES.clear();
      CxVisualsClient.LOG.error("Entity trails failed to draw, they are off for this session", e);
    }
  }

  private static boolean wanted(Entity entity, MinecraftClient mc, ShadersModule module) {
    if (entity.removed || entity.isInvisible() || entity.hasVehicle()) {
      return false;
    }
    if (entity == mc.player) {
      return module.trailSelf.get();
    }
    if (entity instanceof PlayerEntity player) {
      return !player.isSpectator() && module.trailPlayers.get();
    }
    if (entity instanceof AbstractArrowEntity
        || entity instanceof ThrowableEntity
        || entity instanceof ExplosiveProjectileEntity
        || entity instanceof FishingBobberEntity) {
      return module.trailProjectiles.get();
    }
    return entity instanceof LivingEntity living && living.isAlive() && module.trailMobs.get();
  }

  private static void draw(ShadersModule module, long now) {
    if (!compiled) {
      compiled = true;
      if (!TrailBatch.compiles()) {
        broken = true;
        return;
      }
    }
    look();
    if (BATCH.build(WAKES, VIEW, module, now) == 0) {
      return;
    }
    BATCH.draw(WorldView.lens(), module, (now % CLOCK_WRAP) / 1.0e9F);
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
