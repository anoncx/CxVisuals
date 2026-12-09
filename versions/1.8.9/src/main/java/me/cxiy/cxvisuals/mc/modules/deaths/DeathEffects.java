package me.cxiy.cxvisuals.mc.modules.deaths;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.deaths.Corpses;
import me.cxiy.cxvisuals.modules.deaths.DeathsModule;
import me.cxiy.cxvisuals.modules.deaths.Fate;
import me.cxiy.cxvisuals.modules.deaths.Posture;
import me.cxiy.cxvisuals.modules.environment.View;
import me.cxiy.cxvisuals.modules.shaders.ScreenBounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Replaces the vanilla death animation with a styled corpse and particles around it. */
public final class DeathEffects {
  private static final long CLOCK_WRAP = 3_600_000_000_000L;
  private static final int MARGIN = 6;
  private static final float GLITCH_REACH = 0.4F;
  private static final float DOT_FALL = 0.45F;
  private static final Corpses CORPSES = new Corpses();
  private static final ScreenBounds BOUNDS = new ScreenBounds();
  private static final Posture POSTURE = new Posture();
  private static final CorpseLayer.Look LOOK = new CorpseLayer.Look();
  private static final DeathBatch BATCH = new DeathBatch();
  private static final View VIEW = new View();
  private static final Matrix4f LENS = new Matrix4f();
  private static final Vector3f AXIS = new Vector3f();

  private static DeathsModule module;
  private static boolean compiled;
  private static boolean broken;
  private static boolean drawing;
  private static int passes;

  private DeathEffects() {}

  public static DeathsModule create(McKeyBinder keys) {
    module = new DeathsModule(keys);
    List<String> names = new ArrayList<>(EntityType.getEntityNames());
    Collections.sort(names);
    module.only.options(names, names);
    return module;
  }

  public static DeathsModule module() {
    return module;
  }

  public static int passes() {
    return passes;
  }

  public static int corpses() {
    return CORPSES.count();
  }

  private static boolean live() {
    return !broken && module != null && module.effectsLive();
  }

  /** Starts a corpse for every newly dying living entity and drops the finished ones. */
  public static void tick(MinecraftClient mc) {
    if (mc.world == null || !live()) {
      CORPSES.clear();
      return;
    }
    CORPSES.prune(System.nanoTime(), module.seconds());
    for (Entity entity : mc.world.loadedEntities) {
      if (entity instanceof LivingEntity living
          && living.getHealth() <= 0.0F
          && !(entity instanceof ArmorStandEntity)
          && wanted(mc, entity)) {
        begin(living);
      }
    }
  }

  private static void begin(LivingEntity entity) {
    Corpses.Corpse corpse =
        CORPSES.begin(entity.getEntityId(), module.fate.get(), System.nanoTime());
    if (corpse == null || corpse.body != null) {
      return;
    }
    corpse.body = entity;
    corpse.x = entity.x;
    corpse.y = entity.y;
    corpse.z = entity.z;
    corpse.width = entity.width;
    corpse.height = entity.height;
  }

  /** True while the corpse of this entity is drawn by the effect, so vanilla must skip it. */
  public static boolean quiet(LivingEntity entity) {
    return live() && !drawing && CORPSES.find(entity.getEntityId()) != null;
  }

  private static boolean wanted(MinecraftClient mc, Entity entity) {
    if (entity == mc.player) {
      return module.self.get();
    }
    if (entity instanceof PlayerEntity) {
      return module.players.get();
    }
    return module.mobs.get()
        && (module.only.get().isEmpty()
            || module.only.get().contains(EntityType.getEntityName(entity)));
  }

  /** Draws the corpses and their particles; call after the world with matrices captured. */
  public static void render() {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (!live() || CORPSES.empty() || mc.world == null || !WorldView.ready()) {
      return;
    }
    try {
      draw(mc);
    } catch (RuntimeException e) {
      broken = true;
      CORPSES.clear();
      CxVisualsClient.LOG.error("Death effects failed to draw, they are off for this session", e);
    }
  }

  private static void draw(MinecraftClient mc) {
    if (!compiled) {
      compiled = true;
      if (!CorpseLayer.compiles() || !DeathBatch.compiles()) {
        broken = true;
        CxVisualsClient.LOG.warn("Death effect shaders failed to compile, deaths look vanilla");
        return;
      }
    }
    Framebuffer main = mc.getFramebuffer();
    long now = System.nanoTime();
    float seconds = module.seconds();
    float clock = (now % CLOCK_WRAP) / 1.0e9F;
    Palette palette = module.palette.get();
    LENS.set(WorldView.lens());
    CorpseLayer.snapshot(main.fbo, main.textureWidth, main.textureHeight);
    LENS.invert(LOOK.unproject);
    LOOK.first = palette.first();
    LOOK.second = palette.second();
    LOOK.intensity = module.intensityScale();
    LOOK.clock = clock;
    float pixels = Math.abs(WorldView.projection().m11()) * main.textureHeight * 0.5F;
    for (int i = 0; i < CORPSES.count(); i++) {
      Corpses.Corpse corpse = CORPSES.get(i);
      if (corpse.body instanceof LivingEntity body) {
        corpse(mc, main, body, corpse, now, seconds, pixels);
      }
    }
    look();
    LENS.set(WorldView.lens());
    if (BATCH.build(CORPSES, VIEW, seconds, now) > 0) {
      BATCH.draw(LENS, palette.first(), palette.second(), module.intensityScale(), clock);
    }
  }

  private static void corpse(
      MinecraftClient mc,
      Framebuffer main,
      LivingEntity body,
      Corpses.Corpse corpse,
      long now,
      float seconds,
      float pixels) {
    float x = (float) (corpse.x - WorldView.x());
    float y = (float) (corpse.y - WorldView.y());
    float z = (float) (corpse.z - WorldView.z());
    float distance = (float) Math.sqrt(x * x + y * y + z * z);
    if (distance > module.range()) {
      return;
    }
    float progress = Math.min(1.0F, corpse.progress(now, seconds));
    corpse.fate.pose(progress, corpse.height, corpse.seed, POSTURE);
    float px = x + POSTURE.jitterX;
    float py = y + POSTURE.rise;
    float pz = z + POSTURE.jitterZ;
    float reach =
        Math.max(corpse.width, corpse.height) * 0.5F
            + (corpse.fate == Fate.GLITCH ? GLITCH_REACH : 0.0F);
    float fall = corpse.fate == Fate.MATRIX ? corpse.height * DOT_FALL : 0.0F;
    BOUNDS.reset(main.textureWidth, main.textureHeight);
    BOUNDS.add(
        LENS, px, Math.min(py, y) - fall, pz, reach, corpse.height + Math.abs(POSTURE.rise) + fall);
    BOUNDS.finish(MARGIN);
    if (BOUNDS.empty()) {
      return;
    }
    drawBody(mc, main, body, corpse);
    LOOK.originX = px;
    LOOK.originY = py + corpse.height * POSTURE.pivot * (1.0F - POSTURE.scale * POSTURE.squash);
    LOOK.originZ = pz;
    LOOK.height = corpse.height * POSTURE.scale * POSTURE.squash;
    LOOK.floor = y;
    LOOK.width = corpse.width;
    LOOK.progress = progress;
    LOOK.fate = corpse.fate.ordinal();
    float range = Math.max(distance, 0.5F);
    LOOK.tall = corpse.height * pixels / range;
    focus(main, LOOK.originX, LOOK.originY + LOOK.height * 0.5F, LOOK.originZ);
    LOOK.horizon =
        Fate.holeRadius(corpse.height, corpse.width) * Fate.horizon(progress) * pixels / range;
    CorpseLayer.composite(main.fbo, main.textureWidth, main.textureHeight, BOUNDS, LOOK);
    passes++;
  }

  private static void drawBody(
      MinecraftClient mc, Framebuffer main, LivingEntity body, Corpses.Corpse corpse) {
    EntityRenderDispatcher dispatcher = mc.getEntityRenderManager();
    int deathTime = body.deathTime;
    int hurtTime = body.hurtTime;
    boolean shadows = dispatcher.shouldRenderShadows();
    int framebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
    boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
    CorpseLayer.beginBody(BOUNDS, main.textureWidth, main.textureHeight);
    GlStateManager.enableDepthTest();
    GlStateManager.disableBlend();
    GlStateManager.disableFog();
    dispatcher.setRenderShadows(false);
    mc.gameRenderer.enableLightmap();
    DiffuseLighting.enable();
    body.deathTime = 0;
    body.hurtTime = 0;
    drawing = true;
    GlStateManager.pushMatrix();
    try {
      float pivotY = (float) (corpse.y - dispatcher.cameraY) + corpse.height * POSTURE.pivot;
      float pivotX = (float) (corpse.x - dispatcher.cameraX);
      float pivotZ = (float) (corpse.z - dispatcher.cameraZ);
      GlStateManager.translate(POSTURE.jitterX, POSTURE.rise, POSTURE.jitterZ);
      if (!POSTURE.still()) {
        GlStateManager.translate(pivotX, pivotY, pivotZ);
        GlStateManager.scale(POSTURE.scale, POSTURE.scale * POSTURE.squash, POSTURE.scale);
        GlStateManager.translate(-pivotX, -pivotY, -pivotZ);
      }
      dispatcher.renderEntity(body, WorldView.tickDelta());
    } finally {
      GlStateManager.popMatrix();
      drawing = false;
      body.deathTime = deathTime;
      body.hurtTime = hurtTime;
      dispatcher.setRenderShadows(shadows);
      DiffuseLighting.disable();
      mc.gameRenderer.disableLightmap();
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
      GL11.glViewport(0, 0, main.textureWidth, main.textureHeight);
      restore(blend, depth, lighting, fog);
    }
  }

  private static void restore(boolean blend, boolean depth, boolean lighting, boolean fog) {
    if (blend) {
      GlStateManager.enableBlend();
    } else {
      GlStateManager.disableBlend();
    }
    if (depth) {
      GlStateManager.enableDepthTest();
    } else {
      GlStateManager.disableDepthTest();
    }
    if (lighting) {
      GlStateManager.enableLighting();
    } else {
      GlStateManager.disableLighting();
    }
    if (fog) {
      GlStateManager.enableFog();
    } else {
      GlStateManager.disableFog();
    }
  }

  private static void focus(Framebuffer main, float x, float y, float z) {
    float w = LENS.m03() * x + LENS.m13() * y + LENS.m23() * z + LENS.m33();
    if (w <= 1.0e-3F) {
      LOOK.focusX = -1.0e4F;
      LOOK.focusY = -1.0e4F;
      return;
    }
    LOOK.focusX =
        ((LENS.m00() * x + LENS.m10() * y + LENS.m20() * z + LENS.m30()) / w * 0.5F + 0.5F)
            * main.textureWidth;
    LOOK.focusY =
        ((LENS.m01() * x + LENS.m11() * y + LENS.m21() * z + LENS.m31()) / w * 0.5F + 0.5F)
            * main.textureHeight;
  }

  private static void look() {
    VIEW.x = WorldView.x();
    VIEW.y = WorldView.y();
    VIEW.z = WorldView.z();
    AXIS.set(WorldView.direction(0.0F, 0.0F, -1.0F));
    VIEW.fx = AXIS.x;
    VIEW.fy = AXIS.y;
    VIEW.fz = AXIS.z;
    AXIS.set(WorldView.direction(1.0F, 0.0F, 0.0F));
    VIEW.rx = AXIS.x;
    VIEW.ry = AXIS.y;
    VIEW.rz = AXIS.z;
    AXIS.set(WorldView.direction(0.0F, 1.0F, 0.0F));
    VIEW.ux = AXIS.x;
    VIEW.uy = AXIS.y;
    VIEW.uz = AXIS.z;
  }
}
