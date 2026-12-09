package me.cxiy.cxvisuals.mc.modules.avatar;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.modules.avatar.bake.BakedAvatar;
import me.cxiy.cxvisuals.mc.mixin.TextureManagerAccessor;
import me.cxiy.cxvisuals.modules.avatar.bake.Texture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

/** Uploads an avatar's baked textures as dynamic textures and frees them again. */
final class AvatarTextures {
  static final Identifier WHITE = new Identifier(CxVisualsClient.MOD_ID, "avatar/white");

  private static boolean whiteReady;

  private final List<Identifier> owned = new ArrayList<>();
  private Identifier[] ids = new Identifier[0];

  /** Replaces the held textures with the avatar's, registered under {@code key}. */
  Identifier[] bind(String key, BakedAvatar avatar) {
    release();
    TextureManager manager = MinecraftClient.getInstance().getTextureManager();
    ensureWhite(manager);
    ids = new Identifier[avatar.textures.length];
    for (int i = 0; i < avatar.textures.length; i++) {
      Identifier id = new Identifier(CxVisualsClient.MOD_ID, "avatar/" + key + "/" + i);
      manager.loadTexture(id, upload(avatar.textures[i]));
      owned.add(id);
      ids[i] = id;
    }
    return ids;
  }

  Identifier texture(int index) {
    return index >= 0 && index < ids.length ? ids[index] : WHITE;
  }

  /** Deletes the GL textures and drops their TextureManager entries, which has no remove. */
  void release() {
    if (owned.isEmpty()) {
      return;
    }
    TextureManager manager = MinecraftClient.getInstance().getTextureManager();
    for (Identifier id : owned) {
      manager.close(id);
      ((TextureManagerAccessor) manager).cxvisuals$textures().remove(id);
    }
    owned.clear();
    ids = new Identifier[0];
  }

  static NativeImageBackedTexture upload(Texture texture) {
    BufferedImage image =
        new BufferedImage(texture.width(), texture.height(), BufferedImage.TYPE_INT_ARGB);
    image.setRGB(0, 0, texture.width(), texture.height(), texture.argb(), 0, texture.width());
    return new NativeImageBackedTexture(image);
  }

  private static void ensureWhite(TextureManager manager) {
    if (whiteReady) {
      return;
    }
    whiteReady = true;
    manager.loadTexture(WHITE, upload(new Texture(1, 1, new int[] {0xFFFFFFFF})));
  }
}
