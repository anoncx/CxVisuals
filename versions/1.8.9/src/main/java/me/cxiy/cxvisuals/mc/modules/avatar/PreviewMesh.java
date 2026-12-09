package me.cxiy.cxvisuals.mc.modules.avatar;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import me.cxiy.cxvisuals.gui.Canvas;
import me.cxiy.cxvisuals.modules.avatar.anim.Animator;
import me.cxiy.cxvisuals.modules.avatar.anim.ClipMap;
import me.cxiy.cxvisuals.modules.avatar.anim.ClipSet;
import me.cxiy.cxvisuals.modules.avatar.anim.Motion;
import me.cxiy.cxvisuals.modules.avatar.bake.BakedAvatar;
import me.cxiy.cxvisuals.modules.avatar.bake.Texture;
import net.minecraft.client.texture.NativeImageBackedTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** An avatar's geometry and textures on the GPU, with the idle animation that previews play. */
final class PreviewMesh implements AutoCloseable {
  private static final int STRIDE = 44;
  private static final int PIXEL_ART = 128;
  private static final float LONGEST_FRAME = 0.1F;

  final int revision;
  final BakedAvatar avatar;
  final int[] firstIndex;
  final int[] indexCount;
  final int[] baseVertex;
  final int[] textures;
  final boolean[] nearest;
  final boolean skinned;
  final int array;
  private final int vertexBuffer;
  private final int indexBuffer;
  private final NativeImageBackedTexture[] owned;
  private final NativeImageBackedTexture white;
  private final Animator animator;
  private final Motion idle = new Motion();
  private long animatedFrame = -1L;
  private long lastNanos;
  int clipRevision = -1;
  long used;
  private ClipSet set;
  private Animator audition;
  private long auditionFrame = -1L;
  private long auditionNanos;

  PreviewMesh(BakedAvatar avatar, int revision) {
    this.revision = revision;
    this.avatar = avatar;
    this.skinned = avatar.skinned();
    this.animator = new Animator(avatar);
    idle.onGround = true;
    int parts = avatar.parts.length;
    firstIndex = new int[parts];
    indexCount = new int[parts];
    baseVertex = new int[parts];
    int vertexTotal = 0;
    int indexTotal = 0;
    for (int p = 0; p < parts; p++) {
      BakedAvatar.Part part = avatar.parts[p];
      baseVertex[p] = vertexTotal;
      firstIndex[p] = indexTotal;
      indexCount[p] = part.indices.length;
      vertexTotal += part.vertexCount();
      indexTotal += part.indices.length;
    }
    ByteBuffer vertexData =
        ByteBuffer.allocateDirect(Math.max(STRIDE, vertexTotal * STRIDE))
            .order(ByteOrder.nativeOrder());
    ByteBuffer indexData =
        ByteBuffer.allocateDirect(Math.max(4, indexTotal * 4)).order(ByteOrder.nativeOrder());
    for (BakedAvatar.Part part : avatar.parts) {
      pack(part, vertexData);
      for (int index : part.indices) {
        indexData.putInt(index);
      }
    }
    vertexData.flip();
    indexData.flip();
    array = GL30.glGenVertexArrays();
    vertexBuffer = GL15.glGenBuffers();
    indexBuffer = GL15.glGenBuffers();
    GL30.glBindVertexArray(array);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertexData, GL15.GL_STATIC_DRAW);
    GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
    GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indexData, GL15.GL_STATIC_DRAW);
    for (int i = 0; i < 6; i++) {
      GL20.glEnableVertexAttribArray(i);
    }
    GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, STRIDE, 0);
    GL20.glVertexAttribPointer(1, 3, GL11.GL_BYTE, true, STRIDE, 12);
    GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, STRIDE, 16);
    GL20.glVertexAttribPointer(3, 4, GL11.GL_UNSIGNED_BYTE, true, STRIDE, 24);
    GL30.glVertexAttribIPointer(4, 4, GL11.GL_UNSIGNED_BYTE, STRIDE, 28);
    GL20.glVertexAttribPointer(5, 4, GL11.GL_UNSIGNED_BYTE, true, STRIDE, 32);
    GL30.glBindVertexArray(0);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

    white = AvatarTextures.upload(new Texture(1, 1, new int[] {0xFFFFFFFF}));
    owned = new NativeImageBackedTexture[avatar.textures.length];
    for (int i = 0; i < owned.length; i++) {
      owned[i] = AvatarTextures.upload(avatar.textures[i]);
    }
    textures = new int[parts];
    nearest = new boolean[parts];
    for (int p = 0; p < parts; p++) {
      int texture = avatar.parts[p].texture;
      boolean textured = texture >= 0 && texture < owned.length;
      textures[p] = textured ? owned[texture].getGlId() : white.getGlId();
      nearest[p] =
          !textured
              || Math.max(avatar.textures[texture].width(), avatar.textures[texture].height())
                  <= PIXEL_ART;
    }
  }

  void clips(ClipMap map, int revision) {
    clipRevision = revision;
    set = ClipSet.of(avatar.clips, map);
    animator.clips(set);
    if (audition != null) {
      audition.clips(set);
    }
  }

  /** Steps and returns the idle pose, or the audition pose when one was asked for. */
  Animator animate(long frame, boolean clips, int request) {
    if (request < 0) {
      if (frame != animatedFrame) {
        animatedFrame = frame;
        long now = System.nanoTime();
        float dt =
            lastNanos == 0L ? 1.0F / 60.0F : Math.min(LONGEST_FRAME, (now - lastNanos) / 1.0e9F);
        lastNanos = now;
        animator.update(idle, dt, 1.0, false, clips);
      }
      return animator;
    }
    if (audition == null) {
      audition = new Animator(avatar);
      if (set != null) {
        audition.clips(set);
      }
    }
    audition.audition(
        request < Canvas.AUDITION_CLIP ? request : -1,
        request < Canvas.AUDITION_CLIP ? -1 : request - Canvas.AUDITION_CLIP);
    if (frame != auditionFrame) {
      auditionFrame = frame;
      long now = System.nanoTime();
      float dt =
          auditionNanos == 0L
              ? 1.0F / 60.0F
              : Math.min(LONGEST_FRAME, (now - auditionNanos) / 1.0e9F);
      auditionNanos = now;
      audition.update(idle, dt, 1.0, false, true);
    }
    return audition;
  }

  private static void pack(BakedAvatar.Part part, ByteBuffer out) {
    int count = part.vertexCount();
    for (int v = 0; v < count; v++) {
      out.putFloat(part.positions[v * 3]);
      out.putFloat(part.positions[v * 3 + 1]);
      out.putFloat(part.positions[v * 3 + 2]);
      out.put(snorm(part.normals[v * 3]));
      out.put(snorm(part.normals[v * 3 + 1]));
      out.put(snorm(part.normals[v * 3 + 2]));
      out.put((byte) 0);
      out.putFloat(part.uvs[v * 2]);
      out.putFloat(part.uvs[v * 2 + 1]);
      int vertex = part.colors == null ? 0xFFFFFFFF : part.colors[v];
      int color = tint(part.color, vertex);
      out.put((byte) (color >> 16));
      out.put((byte) (color >> 8));
      out.put((byte) color);
      out.put((byte) (color >>> 24));
      for (int k = 0; k < 4; k++) {
        out.put(part.joints == null ? 0 : part.joints[v * 4 + k]);
      }
      for (int k = 0; k < 4; k++) {
        float weight = part.weights == null ? 0.0F : part.weights[v * 4 + k];
        out.put((byte) Math.round(Math.max(0.0F, Math.min(1.0F, weight)) * 255.0F));
      }
    }
  }

  private static int tint(int a, int b) {
    int alpha = (a >>> 24) * (b >>> 24) / 255;
    int red = (a >> 16 & 0xFF) * (b >> 16 & 0xFF) / 255;
    int green = (a >> 8 & 0xFF) * (b >> 8 & 0xFF) / 255;
    int blue = (a & 0xFF) * (b & 0xFF) / 255;
    return alpha << 24 | red << 16 | green << 8 | blue;
  }

  private static byte snorm(float value) {
    return (byte) Math.round(Math.max(-1.0F, Math.min(1.0F, value)) * 127.0F);
  }

  @Override
  public void close() {
    GL30.glDeleteVertexArrays(array);
    GL15.glDeleteBuffers(vertexBuffer);
    GL15.glDeleteBuffers(indexBuffer);
    white.clearGlId();
    for (NativeImageBackedTexture texture : owned) {
      texture.clearGlId();
    }
  }
}
