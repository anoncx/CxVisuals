package me.cxiy.cxvisuals.mc.modules.shaders;

import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.blue;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.green;
import static me.cxiy.cxvisuals.mc.modules.shaders.QuadBatch.red;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.shaders.Effect;
import me.cxiy.cxvisuals.modules.shaders.GlowField;
import me.cxiy.cxvisuals.modules.shaders.ScreenBounds;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws the animated entity effects: a silhouette mask, a blurred glow field, then the effect. */
public final class EntityShaders {
  private static final int LEVELS = GlowField.LEVELS;
  private static final int CENTRES = 32;
  private static final int UNIFORM_BYTES = 2 * 64 + 7 * 16 + CENTRES * 16;
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final float NEAREST_CENTRE = 0.6F;
  private static final float HAND_REACH = 0.4F;
  private static final int MARGIN = 4;
  private static final String BLOCK = "EntityFx";

  private static final Target MASK = new Target();
  private static final Target SCENE = new Target();
  private static final FieldTextures FIELD = new FieldTextures();
  private static final ScreenBounds BOUNDS = new ScreenBounds();
  private static final Uniforms UNIFORMS = new Uniforms(UNIFORM_BYTES);
  private static final Matrix4f UNPROJECT = new Matrix4f();
  private static final Matrix4f ANCHOR = new Matrix4f();
  private static final Matrix4f HAND_PROJECTION = new Matrix4f();
  private static final FloatBuffer PROJECTION_BUFFER = BufferUtils.createFloatBuffer(16);
  private static final float[] CENTRE = new float[CENTRES * 4];
  private static final List<Entity> PICKED = new ArrayList<>();
  private static final GlProgram[] EFFECTS = new GlProgram[Effect.values().length];
  private static final boolean[] BROKEN_EFFECT = new boolean[EFFECTS.length];
  private static final int[] BOUND = new int[5];

  private static GlProgram first;
  private static GlProgram down;
  private static GlProgram up;
  private static int passes;
  private static int centres;
  private static float clock;
  private static long lastNanos;
  private static boolean broken;
  private static boolean masking;

  private EntityShaders() {}

  public static int passes() {
    return passes;
  }

  /** True while entities are drawn into the mask, so overlays such as name tags stay out of it. */
  public static boolean masking() {
    return masking;
  }

  /** Draws the effect over the picked entities; call after the world with its matrices captured. */
  public static void render() {
    ShadersModule module = Shaders.module();
    MinecraftClient mc = MinecraftClient.getInstance();
    if (broken
        || module == null
        || !module.entitiesLive()
        || mc.world == null
        || !WorldView.ready()) {
      return;
    }
    Framebuffer main = mc.getFramebuffer();
    if (main.textureWidth <= 0 || main.textureHeight <= 0 || !gather(mc, module, main)) {
      return;
    }
    float pixelsPerBlock = main.textureHeight * WorldView.projection().m11() * 0.5F;
    int reach = ScreenBounds.reach(module.reachBlocks(), pixelsPerBlock, BOUNDS.nearest());
    BOUNDS.finish(reach + MARGIN);
    if (BOUNDS.empty()) {
      return;
    }
    advance(mc, module);
    UNPROJECT.set(WorldView.projection()).invert();
    ANCHOR.identity().set3x3(WorldView.modelView()).transpose();
    run(mc, module, main, pixelsPerBlock, EntityShaders::maskEntities, centres,
        module.reachBlocks(), !module.throughWalls.get());
  }

  /**
   * Draws the effect over the first-person hand. Call right after the hand was drawn, with the
   * hand's projection still current; {@code drawHand} must repeat the hand draw without side
   * effects.
   */
  public static void hand(Runnable drawHand) {
    ShadersModule module = Shaders.module();
    MinecraftClient mc = MinecraftClient.getInstance();
    if (broken
        || module == null
        || !module.entitiesLive()
        || !module.hand.get()
        || mc.world == null
        || mc.options.perspective != 0) {
      return;
    }
    Framebuffer main = mc.getFramebuffer();
    if (main.textureWidth <= 0 || main.textureHeight <= 0) {
      return;
    }
    PROJECTION_BUFFER.clear();
    GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION_BUFFER);
    HAND_PROJECTION.set(PROJECTION_BUFFER);
    UNPROJECT.set(HAND_PROJECTION).invert();
    ANCHOR.identity();
    float pixelsPerBlock = main.textureHeight * HAND_PROJECTION.m11() * 0.5F;
    BOUNDS.reset(main.textureWidth, main.textureHeight);
    BOUNDS.add(ANCHOR, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F);
    BOUNDS.finish(0);
    float reachBlocks = module.reachBlocks() * HAND_REACH;
    advance(mc, module);
    run(mc, module, main, pixelsPerBlock, drawHand, 0, reachBlocks, false);
  }

  private static void run(
      MinecraftClient mc,
      ShadersModule module,
      Framebuffer main,
      float pixelsPerBlock,
      Runnable maskPass,
      int anchors,
      float reachBlocks,
      boolean occlude) {
    try {
      draw(mc, module, main, pixelsPerBlock, maskPass, anchors, reachBlocks, occlude);
    } catch (RuntimeException e) {
      broken = true;
      CxVisualsClient.LOG.error("Entity shaders failed and do nothing for this session", e);
    }
  }

  private static boolean gather(MinecraftClient mc, ShadersModule module, Framebuffer main) {
    boolean self = module.self.get();
    boolean players = module.players.get();
    boolean others = !module.others.get().isEmpty();
    PICKED.clear();
    if (!self && !players && !others) {
      return false;
    }
    float far = module.fadeEnd() + 2.0F;
    double farSquared = far * far;
    float partial = WorldView.tickDelta();
    Matrix4f lens = WorldView.lens();
    BOUNDS.reset(main.textureWidth, main.textureHeight);
    centres = 0;
    for (Entity entity : mc.world.loadedEntities) {
      if (!wanted(mc, module, entity, self, players)) {
        continue;
      }
      double x = entity.prevX + (entity.x - entity.prevX) * partial - WorldView.x();
      double y = entity.prevY + (entity.y - entity.prevY) * partial - WorldView.y();
      double z = entity.prevZ + (entity.z - entity.prevZ) * partial - WorldView.z();
      if (x * x + y * y + z * z > farSquared) {
        continue;
      }
      PICKED.add(entity);
      BOUNDS.add(lens, (float) x, (float) y, (float) z, entity.width * 0.5F, entity.height);
      place(entity, lens, (float) x, (float) y, (float) z, main);
    }
    return !PICKED.isEmpty();
  }

  private static boolean wanted(
      MinecraftClient mc, ShadersModule module, Entity entity, boolean self, boolean players) {
    if (entity.isInvisible() || entity.removed) {
      return false;
    }
    if (entity instanceof PlayerEntity player) {
      if (player.isSpectator()) {
        return false;
      }
      if (player == mc.player) {
        return self && mc.options.perspective != 0;
      }
      return players;
    }
    return module.others.get().contains(EntityType.getEntityName(entity));
  }

  private static void place(
      Entity entity, Matrix4f lens, float x, float y, float z, Framebuffer main) {
    float cy = y + entity.height * 0.5F;
    float depth =
        Math.max(lens.m03() * x + lens.m13() * cy + lens.m23() * z + lens.m33(), NEAREST_CENTRE);
    int slot = centres < CENTRES ? centres++ : farthest(depth);
    if (slot < 0) {
      return;
    }
    CENTRE[slot * 4] =
        ((lens.m00() * x + lens.m10() * cy + lens.m20() * z + lens.m30()) / depth * 0.5F + 0.5F)
            * main.textureWidth;
    CENTRE[slot * 4 + 1] =
        ((lens.m01() * x + lens.m11() * cy + lens.m21() * z + lens.m31()) / depth * 0.5F + 0.5F)
            * main.textureHeight;
    CENTRE[slot * 4 + 2] = depth;
    CENTRE[slot * 4 + 3] = Math.max(entity.width, entity.height) * 1.5F + 2.0F;
  }

  private static int farthest(float depth) {
    int slot = -1;
    float far = depth;
    for (int i = 0; i < CENTRES; i++) {
      if (CENTRE[i * 4 + 2] > far) {
        far = CENTRE[i * 4 + 2];
        slot = i;
      }
    }
    return slot;
  }

  private static void advance(MinecraftClient mc, ShadersModule module) {
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, LONGEST_FRAME);
    lastNanos = now;
    if (!mc.isPaused()) {
      clock = (clock + frame * module.speedScale()) % CLOCK_WRAP;
    }
  }

  private static void draw(
      MinecraftClient mc,
      ShadersModule module,
      Framebuffer main,
      float pixelsPerBlock,
      Runnable maskPass,
      int anchors,
      float reachBlocks,
      boolean occlude) {
    Effect effect = module.effect.get();
    if (!compile(effect)) {
      return;
    }
    int width = main.textureWidth;
    int height = main.textureHeight;
    MASK.size(width, height);
    SCENE.size(width, height);
    FIELD.size(width, height);
    int framebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SCENE.framebuffer());
    GL30.glBlitFramebuffer(
        0, 0, width, height, 0, 0, width, height,
        GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    drawMask(width, height, maskPass);
    writeUniforms(module, width, height, pixelsPerBlock, anchors, reachBlocks, occlude);

    GL11.glPushAttrib(
        GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_SCISSOR_BIT | GL11.GL_VIEWPORT_BIT);
    int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    GL11.glDisable(GL11.GL_DEPTH_TEST);
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL11.glDisable(GL11.GL_BLEND);
    GL11.glEnable(GL11.GL_SCISSOR_TEST);
    UNIFORMS.bind(GlProgram.CUSTOM);
    for (int i = 0; i < BOUND.length; i++) {
      GlStateManager.activeTexture(GL13.GL_TEXTURE0 + i);
      BOUND[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    }
    int field = blurField();
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
    GL11.glViewport(0, 0, width, height);
    GL11.glScissor(BOUNDS.x(), BOUNDS.y(), BOUNDS.width(), BOUNDS.height());
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    GlProgram pass = EFFECTS[effect.ordinal()];
    GL20.glUseProgram(pass.id());
    bind(0, MASK.color());
    bind(1, MASK.depth());
    bind(2, SCENE.depth());
    bind(3, field);
    bind(4, SCENE.color());
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    for (int i = 0; i < BOUND.length; i++) {
      bind(i, BOUND[i]);
    }
    GlStateManager.activeTexture(unit);
    GL20.glUseProgram(program);
    GL11.glPopAttrib();
    passes++;
  }

  private static void maskEntities() {
    EntityRenderDispatcher dispatcher = MinecraftClient.getInstance().getEntityRenderManager();
    boolean shadows = dispatcher.shouldRenderShadows();
    dispatcher.setRenderShadows(false);
    try {
      for (int i = 0; i < PICKED.size(); i++) {
        dispatcher.renderEntity(PICKED.get(i), WorldView.tickDelta());
      }
    } finally {
      dispatcher.setRenderShadows(shadows);
    }
  }

  private static void drawMask(int width, int height, Runnable maskPass) {
    boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
    boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, MASK.framebuffer());
    GL11.glViewport(0, 0, width, height);
    GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
    GlStateManager.clearDepth(1.0);
    GlStateManager.depthMask(true);
    GlStateManager.colorMask(true, true, true, true);
    GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    GlStateManager.enableDepthTest();
    GlStateManager.disableBlend();
    GlStateManager.disableFog();
    masking = true;
    try {
      maskPass.run();
    } finally {
      masking = false;
    }
    restore(blend, depth, lighting, fog);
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

  private static void writeUniforms(
      ShadersModule module,
      int width,
      int height,
      float pixelsPerBlock,
      int anchors,
      float reachBlocks,
      boolean occlude) {
    Palette palette = module.palette.get();
    int one = palette.first();
    int two = palette.second();
    UNIFORMS
        .reset()
        .mat4(UNPROJECT)
        .mat4(ANCHOR)
        .vec4(width, height, 1.0F / width, 1.0F / height)
        .vec4(2.0F, -1.0F, pixelsPerBlock, clock)
        .vec4(module.fadeStart(), module.fadeEnd(), 0.0F, reachBlocks)
        .vec4(module.intensityScale(), module.bodyScale(), occlude ? 1.0F : 0.0F, anchors)
        .vec4(red(one), green(one), blue(one), 1.0F)
        .vec4(red(two), green(two), blue(two), 1.0F)
        .vec4(BOUNDS.x(), BOUNDS.y(), BOUNDS.width(), BOUNDS.height());
    for (int i = 0; i < CENTRES; i++) {
      UNIFORMS.vec4(CENTRE[i * 4], CENTRE[i * 4 + 1], CENTRE[i * 4 + 2], CENTRE[i * 4 + 3]);
    }
  }

  private static int blurField() {
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, FIELD.downFramebuffer(1));
    GL11.glViewport(0, 0, ScreenBounds.size(MASK.width(), 1), ScreenBounds.size(MASK.height(), 1));
    scissor(1);
    GL20.glUseProgram(first.id());
    bind(0, MASK.color());
    bind(1, MASK.depth());
    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    GL20.glUseProgram(down.id());
    for (int level = 2; level <= LEVELS; level++) {
      target(FIELD.downFramebuffer(level), level);
      bind(0, FIELD.down(level - 1));
      GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }
    GL20.glUseProgram(up.id());
    int from = FIELD.down(LEVELS);
    for (int level = LEVELS - 1; level >= 1; level--) {
      target(FIELD.upFramebuffer(level), level);
      bind(0, from);
      bind(1, FIELD.down(level));
      GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
      from = FIELD.up(level);
    }
    return from;
  }

  private static void target(int framebuffer, int level) {
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
    GL11.glViewport(
        0, 0, ScreenBounds.size(MASK.width(), level), ScreenBounds.size(MASK.height(), level));
    scissor(level);
  }

  private static void scissor(int level) {
    GL11.glScissor(BOUNDS.x(level), BOUNDS.y(level), BOUNDS.width(level), BOUNDS.height(level));
  }

  /** Binds through the game's state cache so its later binds are not skipped as redundant. */
  private static void bind(int unit, int texture) {
    GlStateManager.activeTexture(GL13.GL_TEXTURE0 + unit);
    GlStateManager.bindTexture(texture);
  }

  private static boolean compile(Effect effect) {
    int index = effect.ordinal();
    if (BROKEN_EFFECT[index]) {
      return false;
    }
    try {
      if (first == null) {
        first = field("entity_field_first", "MaskSampler", "MaskDepthSampler");
        down = field("entity_field_down", "FieldSampler", null);
        up = field("entity_field_up", "FieldSampler", "LevelSampler");
      }
      if (EFFECTS[index] == null) {
        EFFECTS[index] = field(effect.shader(), "MaskSampler", "MaskDepthSampler");
        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(EFFECTS[index].id());
        EFFECTS[index].sampler("SceneDepthSampler", 2);
        EFFECTS[index].sampler("FieldSampler", 3);
        EFFECTS[index].sampler("SceneSampler", 4);
        GL20.glUseProgram(previous);
      }
      return true;
    } catch (RuntimeException e) {
      BROKEN_EFFECT[index] = true;
      CxVisualsClient.LOG.warn("Entity shader {} failed to compile and does nothing", effect, e);
      return false;
    }
  }

  private static GlProgram field(String shader, String sampler, String second) {
    GlProgram program =
        GlProgram.load(
            new Identifier("minecraft", "core/screenquad"),
            new Identifier(CxVisualsClient.MOD_ID, "core/" + shader));
    program.block(BLOCK, GlProgram.CUSTOM);
    int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL20.glUseProgram(program.id());
    program.sampler(sampler, 0);
    if (second != null) {
      program.sampler(second, 1);
    }
    GL20.glUseProgram(previous);
    return program;
  }
}
