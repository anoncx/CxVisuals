package me.cxiy.cxvisuals.mc.modules.nametags;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.gui.FontStyle;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.modules.nametags.NametagsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Replaces the game's name labels with the mod's plate and text, drawn over the finished frame. */
public final class Nametags {
  private static final FontStyle STYLE = FontStyle.LABEL;
  private static final int MAX_TAGS = 128;
  private static final float CAP = 6.7F;
  private static final float PAD_X = 4.5F;
  private static final float PLATE_TOP = -2.5F;
  private static final float PLATE_HEIGHT = 12.5F;
  private static final float WORLD_UNIT = 0.025F;
  private static final float DIM = 0.5F;
  private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
  private static final Matrix4f PROJECTION = new Matrix4f();
  private static final Matrix4f VIEW = new Matrix4f();
  private static final Vector4f POINT = new Vector4f();
  private static final McCanvas CANVAS = new McCanvas();
  private static final List<Tag> TAGS = new ArrayList<>();

  private static NametagsModule module;
  private static long tagFrame;

  private Nametags() {}

  private record Tag(String name, float x, float y, float scale, boolean hidden) {}

  public static NametagsModule create(McKeyBinder keys) {
    module = new NametagsModule(keys);
    return module;
  }

  public static NametagsModule module() {
    return module;
  }

  public static boolean showsSelf() {
    return module != null && module.showsSelf();
  }

  /**
   * Records a label for this frame from inside the world pass, where the camera matrices are
   * loaded; returns true when the game's own label should be skipped.
   */
  public static boolean capture(Entity entity, String name, double x, double y, double z) {
    if (module == null || !module.enabled.get()) {
      return false;
    }
    if (!(entity instanceof PlayerEntity) && !module.everything.get()) {
      return false;
    }
    if (tagFrame != WorldView.frame()) {
      tagFrame = WorldView.frame();
      TAGS.clear();
    }
    if (TAGS.size() >= MAX_TAGS) {
      return false;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    read(GL11.GL_PROJECTION_MATRIX, PROJECTION);
    read(GL11.GL_MODELVIEW_MATRIX, VIEW);
    POINT.set((float) x, (float) (y + entity.height + 0.5), (float) z, 1.0F);
    PROJECTION.mul(VIEW).transform(POINT);
    if (POINT.w <= 0.05F) {
      return true;
    }
    float scale = Math.max(1, mc.height) * 0.5F * PROJECTION.m11() * WORLD_UNIT / POINT.w;
    float ndcX = POINT.x / POINT.w;
    float ndcY = POINT.y / POINT.w;
    TAGS.add(new Tag(name, ndcX, ndcY, scale, blocked(mc, entity)));
    return true;
  }

  private static boolean blocked(MinecraftClient mc, Entity entity) {
    Entity camera = mc.getCameraEntity();
    if (camera == null || mc.world == null || camera == entity) {
      return false;
    }
    Vec3d eye = new Vec3d(camera.x, camera.y + camera.getEyeHeight(), camera.z);
    Vec3d target = new Vec3d(entity.x, entity.y + entity.height * 0.8, entity.z);
    BlockHitResult hit = mc.world.rayTrace(eye, target, false, true, false);
    return hit != null && hit.type != BlockHitResult.Type.MISS;
  }

  private static void read(int which, Matrix4f into) {
    MATRIX.clear();
    GL11.glGetFloat(which, MATRIX);
    into.set(MATRIX);
  }

  /** Draws the recorded labels and clears them; call once per frame inside Gfx begin/end. */
  public static void overlay(Gfx gfx) {
    if (TAGS.isEmpty() || tagFrame != WorldView.frame()) {
      TAGS.clear();
      return;
    }
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    float width = gfx.frameWidth() / interfaceScale;
    float height = gfx.frameHeight() / interfaceScale;
    float plate = module.plate();
    float fit = CAP / McCanvas.engine().face(STYLE).capHeight();
    CANVAS.begin(gfx, interfaceScale, gfx.guiScale());
    for (Tag tag : TAGS) {
      float anchorX = (tag.x * 0.5F + 0.5F) * width;
      float anchorY = (0.5F - tag.y * 0.5F) * height;
      CANVAS.pushTransform(tag.scale / interfaceScale, anchorX, anchorY);
      CANVAS.pushAlpha(tag.hidden ? DIM : 1.0F);
      float textWidth = CANVAS.textWidth(STYLE, name(tag)) * fit;
      float left = anchorX - textWidth * 0.5F;
      if (plate > 0.0F) {
        int argb = Math.round(plate * 255.0F) << 24;
        CANVAS.roundRect(
            left - PAD_X, anchorY + PLATE_TOP, textWidth + PAD_X * 2.0F, PLATE_HEIGHT,
            PLATE_HEIGHT * 0.5F, argb);
      }
      CANVAS.pushTransform(fit, left, anchorY);
      CANVAS.text(STYLE, tag.name, left, anchorY, 0xFFFFFFFF);
      CANVAS.popTransform();
      CANVAS.popAlpha();
      CANVAS.popTransform();
    }
    CANVAS.end();
    TAGS.clear();
  }

  private static String name(Tag tag) {
    return StyledText.of(tag.name).plain;
  }
}
