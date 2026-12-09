package me.cxiy.cxvisuals.mc.gui;

import java.util.HashMap;
import java.util.Map;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import me.cxiy.cxvisuals.mc.mixin.EntityRendererAccessor;
import me.cxiy.cxvisuals.mc.mixin.ModelBoxAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.ModelBox;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.texture.Texture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.client.util.TexturedQuad;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;

/** Finds the front of a mob's head on its entity texture, for the map heads. */
final class MobFaces {
  private static final int LIMIT = 256;
  private static final long FRESH_NANOS = 1_000_000_000L;
  private static final String HEAD = "head";
  private static final float FLAT = 1.0E-3F;

  record Face(TextureSetup setup, float u0, float v0, float u1, float v1) {}

  private record Known(Face face, long at) {}

  private final Map<Integer, Known> byEntity = new HashMap<>(64);
  private final Map<EntityModel, float[]> heads = new HashMap<>(64);

  /** Returns the head face of the mob with this entity id, or null when it has none. */
  Face face(int entityId) {
    long now = System.nanoTime();
    Known known = byEntity.get(entityId);
    if (known != null && now - known.at < FRESH_NANOS) {
      return known.face;
    }
    Face face = build(entityId);
    if (byEntity.size() > LIMIT) {
      byEntity.clear();
    }
    byEntity.put(entityId, new Known(face, now));
    return face;
  }

  private Face build(int entityId) {
    MinecraftClient client = MinecraftClient.getInstance();
    Entity entity = client.world == null ? null : client.world.getEntityById(entityId);
    if (!(entity instanceof LivingEntity living)) {
      return null;
    }
    EntityRenderer<?> renderer = client.getEntityRenderManager().getRenderer(living);
    if (!(renderer instanceof LivingEntityRenderer<?> model)) {
      return null;
    }
    Identifier texture = ((EntityRendererAccessor) renderer).cxvisuals$texture(living);
    float[] uv = heads.computeIfAbsent(model.getModel(), MobFaces::head);
    if (texture == null || uv == null) {
      return null;
    }
    TextureManager manager = client.getTextureManager();
    manager.bindTexture(texture);
    Texture bound = manager.getTexture(texture);
    if (bound == null) {
      return null;
    }
    return new Face(TextureSetup.singleTexture(bound.getGlId(), false), uv[0], uv[1], uv[2], uv[3]);
  }

  /** Returns the u0, v0, u1, v1 of the head's front, preferring a part named head. */
  private static float[] head(EntityModel model) {
    ModelPart first = null;
    for (ModelPart part : model.parts) {
      if (part.cuboids.isEmpty()) {
        continue;
      }
      if (HEAD.equals(part.name)) {
        return front(part);
      }
      if (first == null) {
        first = part;
      }
    }
    return first == null ? null : front(first);
  }

  private static float[] front(ModelPart part) {
    ModelBox best = null;
    float volume = 0.0F;
    for (ModelBox box : part.cuboids) {
      float size = (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
      if (size > volume) {
        volume = size;
        best = box;
      }
    }
    if (best == null) {
      return null;
    }
    float[] uv = null;
    double depth = Double.MAX_VALUE;
    for (TexturedQuad quad : ((ModelBoxAccessor) best).cxvisuals$quads()) {
      double z = quad.positions[0].position.z;
      boolean flat = true;
      for (int i = 1; i < quad.positions.length; i++) {
        flat &= Math.abs(quad.positions[i].position.z - z) < FLAT;
      }
      if (flat && z < depth) {
        depth = z;
        uv = bounds(quad);
      }
    }
    return uv;
  }

  private static float[] bounds(TexturedQuad quad) {
    float u0 = Float.MAX_VALUE;
    float v0 = Float.MAX_VALUE;
    float u1 = -Float.MAX_VALUE;
    float v1 = -Float.MAX_VALUE;
    for (var position : quad.positions) {
      u0 = Math.min(u0, position.u);
      v0 = Math.min(v0, position.v);
      u1 = Math.max(u1, position.u);
      v1 = Math.max(v1, position.v);
    }
    return u1 > u0 && v1 > v0 ? new float[] {u0, v0, u1, v1} : null;
  }
}
