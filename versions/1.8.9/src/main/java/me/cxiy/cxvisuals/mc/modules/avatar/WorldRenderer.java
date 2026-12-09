package me.cxiy.cxvisuals.mc.modules.avatar;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import me.cxiy.cxvisuals.modules.avatar.anim.Animator;
import me.cxiy.cxvisuals.modules.avatar.anim.ClipMap;
import me.cxiy.cxvisuals.modules.avatar.anim.ClipSet;
import me.cxiy.cxvisuals.modules.avatar.anim.Motion;
import me.cxiy.cxvisuals.modules.avatar.bake.BakedAvatar;
import me.cxiy.cxvisuals.modules.avatar.bake.Tune;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Poses a baked avatar and draws it where the vanilla player model would be. */
final class WorldRenderer {
  private static final float SAME_FRAME = 0.002F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final int GHOST = 0x26FFFFFF;
  private static final int BATCH_VERTICES = 60_000;
  private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

  private final class Part {
    final BakedAvatar.Part source;
    final Identifier texture;
    final int[] colors;
    final float[] positions;
    final float[] normals;

    Part(BakedAvatar.Part source, AvatarTextures textures) {
      this.source = source;
      this.texture = textures.texture(source.texture);
      int count = source.vertexCount();
      colors = new int[count];
      for (int v = 0; v < count; v++) {
        colors[v] = multiply(source.color, source.colors == null ? 0xFFFFFFFF : source.colors[v]);
      }
      boolean skinned = source.joints != null;
      positions = skinned ? new float[source.positions.length] : source.positions;
      normals = skinned ? new float[source.normals.length] : source.normals;
    }

    void draw(int tint) {
      MinecraftClient.getInstance().getTextureManager().bindTexture(texture);
      if (source.doubleSided || source.blend) {
        GlStateManager.disableCull();
      } else {
        GlStateManager.enableCull();
      }
      Tessellator tessellator = Tessellator.getInstance();
      BufferBuilder builder = tessellator.getBuffer();
      int[] indices = source.indices;
      for (int start = 0; start < indices.length; start += BATCH_VERTICES) {
        int end = Math.min(indices.length, start + BATCH_VERTICES);
        builder.begin(GL11.GL_TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
        for (int i = start; i < end; i++) {
          vertex(builder, indices[i], tint);
        }
        tessellator.draw();
      }
    }

    private void vertex(BufferBuilder builder, int v, int tint) {
      int i3 = v * 3;
      int color = tint == -1 ? colors[v] : multiply(colors[v], tint);
      builder
          .vertex(positions[i3], positions[i3 + 1], positions[i3 + 2])
          .texture(source.uvs[v * 2], source.uvs[v * 2 + 1])
          .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24)
          .normal(normals[i3], normals[i3 + 1], normals[i3 + 2])
          .next();
    }

    void skin(float[] palette) {
      if (source.joints == null) {
        return;
      }
      float[] sp = source.positions;
      float[] sn = source.normals;
      byte[] joints = source.joints;
      float[] weights = source.weights;
      int count = source.vertexCount();
      for (int v = 0; v < count; v++) {
        int i3 = v * 3;
        int i4 = v * 4;
        float x = sp[i3];
        float y = sp[i3 + 1];
        float z = sp[i3 + 2];
        float nx = sn[i3];
        float ny = sn[i3 + 1];
        float nz = sn[i3 + 2];
        float total = 0.0F;
        float ox = 0.0F;
        float oy = 0.0F;
        float oz = 0.0F;
        float px = 0.0F;
        float py = 0.0F;
        float pz = 0.0F;
        for (int k = 0; k < 4; k++) {
          float w = weights[i4 + k];
          if (w <= 0.0F) {
            continue;
          }
          int o = (joints[i4 + k] & 0xFF) * 16;
          total += w;
          ox += w * (palette[o] * x + palette[o + 4] * y + palette[o + 8] * z + palette[o + 12]);
          oy +=
              w * (palette[o + 1] * x + palette[o + 5] * y + palette[o + 9] * z + palette[o + 13]);
          oz +=
              w * (palette[o + 2] * x + palette[o + 6] * y + palette[o + 10] * z + palette[o + 14]);
          px += w * (palette[o] * nx + palette[o + 4] * ny + palette[o + 8] * nz);
          py += w * (palette[o + 1] * nx + palette[o + 5] * ny + palette[o + 9] * nz);
          pz += w * (palette[o + 2] * nx + palette[o + 6] * ny + palette[o + 10] * nz);
        }
        float rest = 1.0F - total;
        if (rest > 0.0F) {
          ox += rest * x;
          oy += rest * y;
          oz += rest * z;
          px += rest * nx;
          py += rest * ny;
          pz += rest * nz;
        }
        positions[i3] = ox;
        positions[i3 + 1] = oy;
        positions[i3 + 2] = oz;
        normals[i3] = px;
        normals[i3 + 1] = py;
        normals[i3 + 2] = pz;
      }
    }
  }

  private final BakedAvatar avatar;
  private final Animator animator;
  private final Part[] parts;
  private final Motion motion = new Motion();
  private final Matrix4f root = new Matrix4f();
  private long lastNanos;

  WorldRenderer(BakedAvatar avatar, AvatarTextures textures) {
    this.avatar = avatar;
    this.animator = new Animator(avatar);
    this.parts = new Part[avatar.parts.length];
    for (int i = 0; i < parts.length; i++) {
      parts[i] = new Part(avatar.parts[i], textures);
    }
  }

  /** Switches the animation clips the avatar plays. */
  void clips(ClipMap map) {
    animator.clips(ClipSet.of(avatar.clips, map));
  }

  /**
   * Draws the avatar at the current matrix, which must stand at the player's feet facing along the
   * body yaw. Changes GL state the vanilla renderer sets up again for the next entity.
   */
  void draw(
      PlayerEntity player, float tickDelta, Tune tune, double motionScale, boolean squash) {
    long now = System.nanoTime();
    float dt = lastNanos == 0L ? 0.0F : (now - lastNanos) / 1.0e9F;
    if (dt >= SAME_FRAME || lastNanos == 0L) {
      lastNanos = now;
      fill(player, tickDelta);
      animator.update(motion, Math.min(dt, LONGEST_FRAME), motionScale, squash, tune.clips());
      float[] palette = animator.palette();
      if (palette.length > 0) {
        for (Part part : parts) {
          part.skin(palette);
        }
      }
    }
    float scale = (float) (tune.size() / 100.0);
    GlStateManager.pushMatrix();
    GlStateManager.translate(0.0F, (float) tune.lift(), 0.0F);
    GlStateManager.scale(scale, scale, scale);
    multiply(root.set(animator.root()));
    multiply(root.set(avatar.fit));
    GlStateManager.enableRescaleNormal();
    GL11.glEnable(GL11.GL_NORMALIZE);
    GlStateManager.enableBlend();
    GlStateManager.blendFunc(770, 771);
    GlStateManager.enableAlphaTest();
    int tint = player.isInvisible() ? GHOST : -1;
    for (Part part : parts) {
      part.draw(tint);
    }
    GL11.glDisable(GL11.GL_NORMALIZE);
    GlStateManager.disableBlend();
    GlStateManager.enableCull();
    GlStateManager.popMatrix();
  }

  private static void multiply(Matrix4f matrix) {
    MATRIX.clear();
    matrix.get(MATRIX);
    GL11.glMultMatrix(MATRIX);
  }

  private static int multiply(int a, int b) {
    int alpha = (a >>> 24) * (b >>> 24) / 255;
    int red = (a >> 16 & 0xFF) * (b >> 16 & 0xFF) / 255;
    int green = (a >> 8 & 0xFF) * (b >> 8 & 0xFF) / 255;
    int blue = (a & 0xFF) * (b & 0xFF) / 255;
    return alpha << 24 | red << 16 | green << 8 | blue;
  }

  /** Copies the player's animation inputs; remote players have no velocity, so it is derived. */
  private void fill(PlayerEntity player, float tickDelta) {
    boolean own = player == MinecraftClient.getInstance().player;
    double vx = own ? player.velocityX : player.x - player.prevX;
    double vy = own ? player.velocityY : player.y - player.prevY;
    double vz = own ? player.velocityZ : player.z - player.prevZ;
    float walkSpeed = player.field_6748 + (player.field_6749 - player.field_6748) * tickDelta;
    motion.walkPos = player.field_6750 - player.field_6749 * (1.0F - tickDelta);
    motion.walkSpeed = walkSpeed;
    motion.speed = (float) Math.sqrt(vx * vx + vz * vz);
    motion.verticalSpeed = (float) vy;
    motion.yawRate = (player.bodyYaw - player.prevBodyYaw) * 20.0F;
    motion.pitch = player.pitch;
    motion.swim = 0.0F;
    motion.attack = player.getHandSwingProgress(tickDelta);
    motion.deathTime = player.deathTime;
    motion.hurt = player.hurtTime > 0 && player.deathTime <= 0;
    motion.onGround = player.onGround;
    motion.crouching = player.isSneaking();
    motion.flying = false;
    motion.sleeping = player.isSleeping();
    motion.passenger = player.hasVehicle();
  }
}
