package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.Texture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;

final class FaceTextures {
  private static final int SLOTS = 32;
  private static final int EMPTY = Integer.MIN_VALUE;
  private static final int LABEL_FRAMES = 40;

  private final int[] ids = new int[SLOTS];
  private final int[] textures = new int[SLOTS];
  private final TextureSetup[] setups = new TextureSetup[SLOTS];
  private final Text[] labels = new Text[SLOTS];
  private final int[] labelAge = new int[SLOTS];
  private int next;

  FaceTextures() {
    for (int i = 0; i < SLOTS; i++) {
      ids[i] = EMPTY;
    }
  }

  Text label(int entityId) {
    int slot = find(entityId);
    if (slot >= 0 && labels[slot] != null && ++labelAge[slot] < LABEL_FRAMES) {
      return labels[slot];
    }
    AbstractClientPlayerEntity player = player(entityId);
    if (player == null) {
      return slot < 0 ? null : labels[slot];
    }
    if (slot < 0) {
      slot = claim(entityId);
    }
    labels[slot] = player.getName();
    labelAge[slot] = 0;
    return labels[slot];
  }

  TextureSetup setup(int entityId) {
    int slot = find(entityId);
    AbstractClientPlayerEntity player = player(entityId);
    if (player == null) {
      return slot < 0 ? null : setups[slot];
    }
    TextureManager manager = MinecraftClient.getInstance().getTextureManager();
    Identifier skin =
        player.hasSkinTexture()
            ? player.getSkinId()
            : DefaultSkinHelper.getTexture(player.getUuid());
    manager.bindTexture(skin);
    Texture texture = manager.getTexture(skin);
    if (texture == null) {
      return slot < 0 ? null : setups[slot];
    }
    if (slot < 0) {
      slot = claim(entityId);
    }
    if (setups[slot] == null || textures[slot] != texture.getGlId()) {
      textures[slot] = texture.getGlId();
      setups[slot] = TextureSetup.singleTexture(textures[slot], false);
    }
    return setups[slot];
  }

  private int find(int entityId) {
    for (int i = 0; i < SLOTS; i++) {
      if (ids[i] == entityId) {
        return i;
      }
    }
    return -1;
  }

  private static AbstractClientPlayerEntity player(int entityId) {
    MinecraftClient client = MinecraftClient.getInstance();
    Entity entity = client.world == null ? null : client.world.getEntityById(entityId);
    return entity instanceof AbstractClientPlayerEntity found ? found : null;
  }

  private int claim(int entityId) {
    int slot = next;
    next = (next + 1) % SLOTS;
    ids[slot] = entityId;
    setups[slot] = null;
    labels[slot] = null;
    return slot;
  }
}
