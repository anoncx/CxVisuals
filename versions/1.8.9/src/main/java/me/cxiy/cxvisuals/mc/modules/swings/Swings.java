package me.cxiy.cxvisuals.mc.modules.swings;

import java.nio.FloatBuffer;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.modules.shaders.EntityShaders;
import me.cxiy.cxvisuals.modules.swings.Blade;
import me.cxiy.cxvisuals.modules.swings.Ribbon;
import me.cxiy.cxvisuals.modules.swings.Ribbons;
import me.cxiy.cxvisuals.modules.swings.SwingMesh;
import me.cxiy.cxvisuals.modules.swings.SwingsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.SwordItem;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Ribbon trails behind swung weapons, measured from the held item's pose, drawn in the world. */
public final class Swings {
  private static final long CLOCK_WRAP = 3_600_000_000_000L;
  private static final long FLOOR_SPACING = 4_000_000L;
  private static final float LIFE_SLACK = 0.1F;
  private static final float FADE_FROM = 0.5F;
  private static final int HAND_OWNER = 0;
  private static final float ITEM_HALF = 0.5F;

  private static final Ribbons WORLD = new Ribbons();
  private static final Ribbons HAND = new Ribbons();
  private static final SwingMesh MESH = new SwingMesh();
  private static final SwingBatch BATCH = new SwingBatch();
  private static final Blade BLADE = new Blade();
  private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
  private static final Matrix4f VIEW = new Matrix4f();
  private static final Matrix4f VIEW_INVERSE = new Matrix4f();
  private static final Matrix4f MODEL_VIEW = new Matrix4f();
  private static final Matrix4f PROJECTION = new Matrix4f();
  private static final Matrix4f LENS = new Matrix4f();
  private static final Vector3f BASE = new Vector3f();
  private static final Vector3f TIP = new Vector3f();

  private static SwingsModule module;
  private static LivingEntity swinger;
  private static boolean firstPerson;
  private static float partialTick;
  private static double cameraX;
  private static double cameraY;
  private static double cameraZ;
  private static boolean compiled;
  private static boolean broken;
  private static int passes;

  static {
    BLADE.fallback();
  }

  private Swings() {}

  public static SwingsModule create(McKeyBinder keys) {
    module = new SwingsModule(keys);
    return module;
  }

  public static SwingsModule module() {
    return module;
  }

  public static int passes() {
    return passes;
  }

  public static int alive() {
    return WORLD.count() + HAND.count();
  }

  private static boolean live() {
    return !broken && module != null && module.trailsLive();
  }

  /** Drops every trail while there is no world or the module is off. */
  public static void tick(MinecraftClient mc) {
    if (mc.world == null || !live()) {
      WORLD.clear();
      HAND.clear();
      swinger = null;
    }
  }

  /** Stores the world camera's rotation and position once it is set up for the frame. */
  public static void view(float tickDelta) {
    Entity camera = MinecraftClient.getInstance().getCameraEntity();
    if (camera == null) {
      return;
    }
    partialTick = tickDelta;
    read(GL11.GL_MODELVIEW_MATRIX, VIEW);
    VIEW.invert(VIEW_INVERSE);
    cameraX = camera.prevX + (camera.x - camera.prevX) * tickDelta;
    cameraY = camera.prevY + (camera.y - camera.prevY) * tickDelta;
    cameraZ = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
  }

  /** Marks the item about to be drawn as a swung weapon of {@code owner}, when it qualifies. */
  public static void enter(LivingEntity owner, ItemStack stack, ModelTransformation.Mode mode) {
    swinger = null;
    if (EntityShaders.masking()
        || !live()
        || stack == null
        || owner == null
        || !owner.handSwinging
        || owner.isInvisible()) {
      return;
    }
    boolean first = mode == ModelTransformation.Mode.FIRST_PERSON;
    if (!first && mode != ModelTransformation.Mode.THIRD_PERSON) {
      return;
    }
    if (!eligible(stack) || (first ? !module.firstPerson.get() : !wanted(owner))) {
      return;
    }
    firstPerson = first;
    swinger = owner;
  }

  public static void exit() {
    swinger = null;
  }

  private static boolean wanted(LivingEntity living) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (living == mc.player) {
      return module.self.get();
    }
    if (mc.player != null) {
      float far = module.reach();
      if (living.squaredDistanceTo(mc.player) > far * far) {
        return false;
      }
    }
    return living instanceof PlayerEntity ? module.players.get() : module.mobs.get();
  }

  private static boolean eligible(ItemStack stack) {
    Object item = stack.getItem();
    if (item instanceof SwordItem) {
      return module.swords.get();
    }
    if (item instanceof AxeItem) {
      return module.axes.get();
    }
    if (item instanceof PickaxeItem || item instanceof ShovelItem || item instanceof HoeItem) {
      return module.tools.get();
    }
    return false;
  }

  /** Adds the blade's current base and tip to its ribbon; call with the item's pose loaded. */
  public static void layer() {
    LivingEntity owner = swinger;
    if (owner == null) {
      return;
    }
    swinger = null;
    read(GL11.GL_MODELVIEW_MATRIX, MODEL_VIEW);
    local(BLADE.baseX, BLADE.baseY, BLADE.baseZ, BASE);
    local(BLADE.tipX, BLADE.tipY, BLADE.tipZ, TIP);
    Ribbon ribbon = (firstPerson ? HAND : WORLD).of(firstPerson ? HAND_OWNER : owner.getEntityId());
    if (ribbon == null) {
      return;
    }
    long spacing =
        Math.max(FLOOR_SPACING, (long) (module.seconds() * 1.0e9F / (Ribbon.CAPACITY - 8)));
    ribbon.add(
        BASE.x + cameraX,
        BASE.y + cameraY,
        BASE.z + cameraZ,
        TIP.x + cameraX,
        TIP.y + cameraY,
        TIP.z + cameraZ,
        owner.getHandSwingProgress(partialTick),
        System.nanoTime(),
        spacing);
  }

  private static void local(float x, float y, float z, Vector3f out) {
    out.set(
        (x - ITEM_HALF) * ITEM_HALF, (y - ITEM_HALF) * ITEM_HALF, (z - ITEM_HALF) * ITEM_HALF);
    MODEL_VIEW.transformPosition(out);
    VIEW_INVERSE.transformPosition(out);
  }

  /** Draws every live trail into the world; call after the world is rendered and before the hand. */
  public static void render() {
    if (!live()) {
      return;
    }
    long now = System.nanoTime();
    WORLD.prune(now, module.seconds() + LIFE_SLACK);
    HAND.prune(now, module.seconds() + LIFE_SLACK);
    if (WORLD.empty() && HAND.empty()) {
      return;
    }
    try {
      draw(now);
    } catch (RuntimeException e) {
      broken = true;
      WORLD.clear();
      HAND.clear();
      CxVisualsClient.LOG.error("Swing trails failed to draw, they are off for this session", e);
    }
  }

  private static void draw(long now) {
    if (!compiled) {
      compiled = true;
      if (!SwingBatch.compiles()) {
        broken = true;
        return;
      }
    }
    float seconds = module.seconds();
    float widthScale = module.widthScale();
    float far = module.reach();
    BATCH.begin();
    for (Ribbons ribbons : new Ribbons[] {WORLD, HAND}) {
      for (int i = 0; i < ribbons.count(); i++) {
        Ribbon ribbon = ribbons.get(i);
        if (ribbon.empty()) {
          continue;
        }
        BATCH.added(
            MESH.emit(
                ribbon,
                cameraX,
                cameraY,
                cameraZ,
                widthScale,
                seconds,
                fade(ribbon, far),
                i * 977 + 1,
                now,
                SwingMesh.QUADS - BATCH.quads(),
                BATCH));
      }
    }
    read(GL11.GL_PROJECTION_MATRIX, PROJECTION);
    LENS.set(PROJECTION).mul(VIEW);
    Palette palette = module.palette.get();
    BATCH.draw(
        LENS,
        palette.first(),
        palette.second(),
        module.intensityScale(),
        (now % CLOCK_WRAP) / 1.0e9F,
        module.look.get().ordinal(),
        module.glowScale(),
        MESH.halo(widthScale),
        widthScale);
    passes++;
  }

  private static float fade(Ribbon ribbon, float far) {
    double dx = ribbon.at(0, 3) - cameraX;
    double dy = ribbon.at(0, 4) - cameraY;
    double dz = ribbon.at(0, 5) - cameraZ;
    float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    float start = far * FADE_FROM;
    float t = Math.max(0.0F, Math.min((distance - start) / (far - start), 1.0F));
    return 1.0F - t * t * (3.0F - 2.0F * t);
  }

  private static void read(int which, Matrix4f into) {
    MATRIX.clear();
    GL11.glGetFloat(which, MATRIX);
    into.set(MATRIX);
  }
}
