package me.cxiy.cxvisuals.mc.modules.environment;

import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.hud.Media;
import me.cxiy.cxvisuals.modules.environment.EnvironmentModule;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.environment.lyrics.Glyphs;
import me.cxiy.cxvisuals.modules.environment.lyrics.Reach;
import me.cxiy.cxvisuals.modules.environment.lyrics.WorldLyrics;
import me.cxiy.cxvisuals.modules.environment.particles.Atmosphere;
import me.cxiy.cxvisuals.modules.environment.particles.Climate;
import me.cxiy.cxvisuals.modules.hud.media.MediaHub;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/** Draws weather, drifting air particles and lyrics in the world. */
public final class Environment {
  private static final long SEED = 0x5EED_A1E5L;
  private static final float LONGEST_FRAME = 0.1F;
  private static final View VIEW = new View();
  private static final Climate CLIMATE = new Climate();
  private static final Surroundings SURROUNDINGS = new Surroundings();
  private static final ParticleRenderer PARTICLES = new ParticleRenderer();
  private static final long PROBE_NANOS = 100_000_000L;
  private static final Glyphs GLYPHS =
      text -> McCanvas.engine().face(WorldTextRenderer.STYLE).width(text);
  private static final Reach REACH = Environment::clear;

  private static EnvironmentModule module;
  private static WorldLyrics world;
  private static Atmosphere atmosphere;
  private static int user = -1;
  private static boolean wanting;
  private static boolean broken;
  private static boolean airBroken;
  private static boolean compiled;
  private static int airDraws;
  private static int draws;
  private static long lastNanos;
  private static float lastYaw;
  private static long probedAt;
  private static double probed;
  private static double probedFor;
  private static float probedX;
  private static float probedY;
  private static float probedZ;
  private static float faceX;
  private static float faceY;
  private static float faceZ;

  private Environment() {}

  /** Creates the module with its lyric and particle state. */
  public static EnvironmentModule create(McKeyBinder keys) {
    module = new EnvironmentModule(keys);
    world = new WorldLyrics(module);
    atmosphere = new Atmosphere(module, SEED);
    return module;
  }

  public static WorldLyrics world() {
    return world;
  }

  public static int draws() {
    return draws;
  }

  public static EnvironmentModule module() {
    return module;
  }

  public static int airDraws() {
    return airDraws;
  }

  /** True while our rain stands in for the vanilla weather pass. */
  public static boolean replacesRain() {
    return module != null && module.enabled.get() && module.rain.get() && !airBroken && compiled;
  }

  /** Clears particles and lyrics when no world is loaded. */
  public static void tick(MinecraftClient mc) {
    if (mc.world == null) {
      idle();
      if (atmosphere != null) {
        atmosphere.clear();
      }
    }
  }

  /** Drops the stanzas and stops asking the media hub for lyrics. */
  private static void idle() {
    if (world != null) {
      world.clear();
    }
    if (wanting) {
      wanting = false;
      MediaHub hub = Media.hub();
      hub.want(user, false, false, false);
      hub.poll();
    }
  }

  /** Draws the particles; call after the world is rendered, with the world matrices current. */
  public static void render(float tickDelta) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (module == null
        || !module.enabled.get()
        || mc.world == null
        || mc.getCameraEntity() == null) {
      idle();
      if (atmosphere != null && mc.world == null) {
        atmosphere.clear();
      }
      return;
    }
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min(LONGEST_FRAME, (now - lastNanos) / 1.0e9F);
    lastNanos = now;
    look(mc.getCameraEntity(), frame);
    air(mc, frame, now);
    lyrics(mc, now);
  }

  /** Updates and draws the air particles; turns them off for the session if drawing throws. */
  private static void air(MinecraftClient mc, float frame, long now) {
    if (airBroken) {
      return;
    }
    if (!compiled) {
      compiled = true;
      if (!ParticleRenderer.usable()) {
        airBroken = true;
        return;
      }
    }
    try {
      SURROUNDINGS.read(mc.world, CLIMATE, now);
      atmosphere.update(VIEW, CLIMATE, SURROUNDINGS, mc.isPaused() ? 0.0F : frame);
      if (!atmosphere.empty()
          && PARTICLES.draw(
                  WorldView.modelView(), WorldView.projection(), atmosphere, VIEW, CLIMATE)
              > 0) {
        airDraws++;
      }
    } catch (RuntimeException e) {
      airBroken = true;
      atmosphere.clear();
      CxVisualsClient.LOG.error(
          "Environment particles failed to draw, they are off for this session", e);
    }
  }

  /** Updates and draws the lyric stanzas; turns them off for the session if drawing throws. */
  private static void lyrics(MinecraftClient mc, long now) {
    MediaHub hub = Media.hub();
    if (hub == null
        || broken
        || !module.lyrics.get()
        || mc.options.hudHidden
        || !WorldTextRenderer.usable()) {
      idle();
      return;
    }
    if (user < 0) {
      user = hub.user();
    }
    wanting = true;
    try {
      hub.want(user, true, false, true);
      hub.poll(Hud.module().online.get());
      world.update(VIEW, hub.snapshot(), hub.lyrics(), now, GLYPHS, REACH);
      if (world.alive() > 0
          && WorldTextRenderer.draw(
                  WorldView.modelView(),
                  WorldView.projection(),
                  new Vec3d(WorldView.x(), WorldView.y(), WorldView.z()),
                  world,
                  module,
                  now)
              > 0) {
        draws++;
      }
    } catch (RuntimeException e) {
      broken = true;
      WorldTextRenderer.release();
      CxVisualsClient.LOG.error(
          "World text failed to draw, lyrics in the world are off for this session", e);
    }
  }

  /** Returns how far the view ray travels before a block stops it, and that block face's normal. */
  private static double clear(
      View view, float dx, float dy, float dz, double distance, float[] normal) {
    long now = System.nanoTime();
    if (now - probedAt >= PROBE_NANOS
        || distance != probedFor
        || dx != probedX
        || dy != probedY
        || dz != probedZ) {
      probe(view, dx, dy, dz, distance, now);
    }
    normal[0] = faceX;
    normal[1] = faceY;
    normal[2] = faceZ;
    return probed;
  }

  /** Casts the view ray and caches where it stops and the face it hits. */
  private static void probe(View view, float dx, float dy, float dz, double distance, long now) {
    faceX = 0.0F;
    faceY = 0.0F;
    faceZ = 0.0F;
    probedAt = now;
    probedFor = distance;
    probedX = dx;
    probedY = dy;
    probedZ = dz;
    probed = distance;
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.world == null) {
      return;
    }
    Vec3d start = new Vec3d(view.x, view.y, view.z);
    Vec3d end = new Vec3d(view.x + dx * distance, view.y + dy * distance, view.z + dz * distance);
    BlockHitResult hit = mc.world.rayTrace(start, end, false, true, false);
    if (hit == null || hit.type != BlockHitResult.Type.BLOCK) {
      return;
    }
    probed = start.distanceTo(hit.pos);
    faceX = hit.direction.getOffsetX();
    faceY = hit.direction.getOffsetY();
    faceZ = hit.direction.getOffsetZ();
  }

  /** Copies the camera position, axes and turn rate into the shared view. */
  private static void look(Entity camera, float frame) {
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
    float yaw = camera.yaw;
    float delta = ((yaw - lastYaw + 540.0F) % 360.0F) - 180.0F;
    VIEW.yawRate = frame <= 0.0F ? 0.0F : (float) Math.toRadians(delta) / frame;
    lastYaw = yaw;
  }
}
