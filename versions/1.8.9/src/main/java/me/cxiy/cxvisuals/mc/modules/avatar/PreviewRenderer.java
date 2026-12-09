package me.cxiy.cxvisuals.mc.modules.avatar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Target;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.ModelPreviews;
import me.cxiy.cxvisuals.modules.avatar.anim.Animator;
import me.cxiy.cxvisuals.modules.avatar.bake.BakedAvatar;
import me.cxiy.cxvisuals.modules.avatar.library.AvatarEntry;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

/** Renders each avatar into a small texture the gallery and editor show as a live preview. */
final class PreviewRenderer implements ModelPreviews {
  private static final int JOINTS = 128;
  private static final long TARGET_LIFE = 300L;
  private static final long MESH_LIFE = 900L;
  private static final float FOV = (float) Math.toRadians(26.0);
  private static final float ELEVATION = (float) Math.toRadians(10.0);
  private static final long EVICT_EVERY = 63L;
  private static final float CUTOUT = 0.1F;
  private static final float FILL = 0.8F;
  private static final Uniforms BLOCK = new Uniforms(2 * 64 + 4 * 16 + JOINTS * 64);

  private static final class Slot {
    final int handle;
    final int width;
    final int height;
    final Target target = new Target();
    final TextureSetup setup;
    int revision = -1;
    long used;
    float yaw;
    int audition = -1;
    boolean queued;

    Slot(int handle, int width, int height) {
      this.handle = handle;
      this.width = width;
      this.height = height;
      target.size(width, height);
      setup = TextureSetup.singleTexture(target.color(), true);
    }
  }

  private final IntFunction<AvatarEntry> lookup;
  private final Map<Long, Slot> slots = new HashMap<>();
  private final Map<Integer, PreviewMesh> meshes = new HashMap<>();
  private final List<Slot> queue = new ArrayList<>();
  private final Matrix4f projection = new Matrix4f();
  private final Matrix4f view = new Matrix4f();
  private final Matrix4f model = new Matrix4f();
  private final Matrix4f scratch = new Matrix4f();
  private final Matrix4f mvp = new Matrix4f();
  private final Matrix4f normal = new Matrix4f();
  private final Matrix4f joint = new Matrix4f();
  private GlProgram program;
  private long frame;
  private boolean broken;

  PreviewRenderer(IntFunction<AvatarEntry> lookup) {
    this.lookup = lookup;
  }

  @Override
  public TextureSetup request(
      int handle, int width, int height, float yaw, boolean live, int audition) {
    if (broken) {
      return null;
    }
    AvatarEntry entry = lookup.apply(handle);
    if (entry == null || entry.state() != AvatarEntry.State.READY || entry.preview() == null) {
      return null;
    }
    try {
      PreviewMesh mesh = meshes.get(handle);
      if (mesh == null || mesh.revision != entry.revision()) {
        if (mesh != null) {
          mesh.close();
        }
        mesh = new PreviewMesh(entry.preview(), entry.revision());
        meshes.put(handle, mesh);
      }
      mesh.used = frame;
      if (mesh.clipRevision != entry.clipRevision()) {
        mesh.clips(entry.clipMap(), entry.clipRevision());
      }
      long key =
          (long) handle << 33 | (audition >= 0 ? 1L << 32 : 0L) | (long) width << 16 | height;
      Slot slot = slots.get(key);
      if (slot == null) {
        slot = new Slot(handle, width, height);
        slots.put(key, slot);
      }
      slot.used = frame;
      boolean stale =
          live
              || slot.revision != entry.revision()
              || slot.yaw != yaw
              || slot.audition != audition;
      if (stale && !slot.queued) {
        slot.queued = true;
        slot.yaw = yaw;
        slot.audition = audition;
        slot.revision = entry.revision();
        queue.add(slot);
      }
      return slot.setup;
    } catch (RuntimeException e) {
      fail(e);
      return null;
    }
  }

  /** Draws every requested preview; call outside any other framebuffer, once per frame. */
  void flush() {
    if (broken) {
      queue.clear();
      return;
    }
    try {
      if (!queue.isEmpty() && compile()) {
        drawAll();
      }
    } catch (RuntimeException e) {
      fail(e);
    } finally {
      for (Slot slot : queue) {
        slot.queued = false;
      }
      queue.clear();
    }
    frame++;
    if ((frame & EVICT_EVERY) == 0L) {
      evict();
    }
  }

  private boolean compile() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/avatar_preview");
      program = GlProgram.load(shader, shader);
      program.block("AvatarPreview", GlProgram.CUSTOM);
      int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      GL20.glUseProgram(program.id());
      program.sampler("Albedo", 0);
      GL20.glUseProgram(previous);
      return true;
    } catch (IllegalStateException e) {
      broken = true;
      CxVisualsClient.LOG.warn(
          "Avatar preview shader failed to compile, the gallery shows no previews: {}",
          e.getMessage());
      return false;
    }
  }

  private void drawAll() {
    int framebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    int shader = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    GL13.glActiveTexture(GL13.GL_TEXTURE0);
    int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glPushAttrib(
        GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_VIEWPORT_BIT | GL11.GL_SCISSOR_BIT);
    GL11.glDisable(GL11.GL_SCISSOR_TEST);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL11.glDisable(GL11.GL_LIGHTING);
    GL20.glUseProgram(program.id());
    for (Slot slot : queue) {
      PreviewMesh mesh = meshes.get(slot.handle);
      AvatarEntry entry = lookup.apply(slot.handle);
      if (mesh != null && entry != null) {
        draw(slot, mesh, entry.tune().clips());
      }
    }
    GL30.glBindVertexArray(0);
    GL11.glPopAttrib();
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    GL13.glActiveTexture(unit);
    GL20.glUseProgram(shader);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
  }

  private void draw(Slot slot, PreviewMesh mesh, boolean clips) {
    Animator pose = mesh.animate(frame, clips, slot.audition);
    float[] palette = pose.palette();
    BakedAvatar avatar = mesh.avatar;
    float footprint =
        0.5F * (float) Math.sqrt(avatar.width * avatar.width + avatar.depth * avatar.depth);
    float radius = (float) Math.sqrt(footprint * footprint + avatar.height * avatar.height * 0.25F);
    float aspect = (float) slot.width / slot.height;
    float tanV = (float) Math.tan(FOV * 0.5F);
    float tanH = tanV * aspect;
    float distance =
        Math.max(avatar.height * 0.5F / (FILL * tanV), footprint / (FILL * tanH)) + footprint;
    projection.setPerspective(
        FOV, aspect, Math.max(0.01F, distance - radius * 1.5F), distance + radius * 2.0F, false);
    view.translation(0.0F, 0.0F, -distance).rotateX(ELEVATION);
    model.rotationY(slot.yaw).translate(0.0F, -avatar.height * 0.5F, 0.0F);
    scratch.set(pose.root());
    model.mul(scratch);
    scratch.set(avatar.fit);
    model.mul(scratch);
    view.mul(model, normal);
    projection.mul(normal, mvp);
    BLOCK
        .reset()
        .mat4(mvp)
        .mat4(normal)
        .vec4(-0.45F, 0.75F, 0.55F, 0.0F)
        .vec4(0.62F, 0.6F, 0.57F, 0.62F)
        .vec4(0.75F, 0.8F, 0.92F, 0.22F)
        .vec4(mesh.skinned ? 1.0F : 0.0F, CUTOUT, 0.0F, 0.0F);
    int joints = Math.min(JOINTS, palette.length / 16);
    for (int i = 0; i < JOINTS; i++) {
      if (i < joints) {
        joint.set(palette, i * 16);
      } else {
        joint.identity();
      }
      BLOCK.mat4(joint);
    }
    BLOCK.bind(GlProgram.CUSTOM);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slot.target.framebuffer());
    GL11.glViewport(0, 0, slot.width, slot.height);
    GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
    GL11.glClearDepth(1.0);
    GL11.glDepthMask(true);
    GL11.glColorMask(true, true, true, true);
    GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    GL11.glEnable(GL11.GL_DEPTH_TEST);
    GL11.glDepthFunc(GL11.GL_LEQUAL);
    GL30.glBindVertexArray(mesh.array);
    parts(mesh, false);
    parts(mesh, true);
  }

  private static void parts(PreviewMesh mesh, boolean blend) {
    if (blend) {
      GL11.glEnable(GL11.GL_BLEND);
      GL14.glBlendFuncSeparate(
          GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    } else {
      GL11.glDisable(GL11.GL_BLEND);
    }
    for (int p = 0; p < mesh.indexCount.length; p++) {
      BakedAvatar.Part part = mesh.avatar.parts[p];
      if (mesh.indexCount[p] == 0 || part.blend != blend) {
        continue;
      }
      if (blend || part.doubleSided) {
        GL11.glDisable(GL11.GL_CULL_FACE);
      } else {
        GL11.glEnable(GL11.GL_CULL_FACE);
      }
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, mesh.textures[p]);
      int filter = mesh.nearest[p] ? GL11.GL_NEAREST : GL11.GL_LINEAR;
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
      GL32.glDrawElementsBaseVertex(
          GL11.GL_TRIANGLES,
          mesh.indexCount[p],
          GL11.GL_UNSIGNED_INT,
          (long) mesh.firstIndex[p] * 4L,
          mesh.baseVertex[p]);
    }
  }

  private void evict() {
    Iterator<Slot> slotIterator = slots.values().iterator();
    while (slotIterator.hasNext()) {
      Slot slot = slotIterator.next();
      if (frame - slot.used > TARGET_LIFE) {
        slot.target.release();
        slotIterator.remove();
      }
    }
    Iterator<PreviewMesh> meshIterator = meshes.values().iterator();
    while (meshIterator.hasNext()) {
      PreviewMesh mesh = meshIterator.next();
      if (frame - mesh.used > MESH_LIFE) {
        mesh.close();
        meshIterator.remove();
      }
    }
  }

  private void fail(RuntimeException e) {
    broken = true;
    CxVisualsClient.LOG.error("Avatar previews failed, the gallery shows no previews", e);
    for (Slot slot : slots.values()) {
      slot.target.release();
    }
    slots.clear();
    for (PreviewMesh mesh : meshes.values()) {
      mesh.close();
    }
    meshes.clear();
    queue.clear();
  }
}
