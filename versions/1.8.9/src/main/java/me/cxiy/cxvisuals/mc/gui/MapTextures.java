package me.cxiy.cxvisuals.mc.gui;

import java.util.IdentityHashMap;
import java.util.Map;
import me.cxiy.cxvisuals.legacy.gpu.Texture2D;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup.Texture;
import me.cxiy.cxvisuals.modules.map.BlockPalette;
import me.cxiy.cxvisuals.modules.map.MapAtlas;
import me.cxiy.cxvisuals.modules.map.TileBaker;
import me.cxiy.cxvisuals.modules.map.TileKey;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.SpriteAtlasTexture;

/** Keeps each map atlas's colour and block-id textures current for the map shader. */
final class MapTextures {
  private static final int UPLOADS_PER_FRAME = 6;
  private static final int BULK_UPLOADS = 10;
  private static final long UPLOAD_NANOS = 1_500_000L;
  private static final int BACKLOG_UPLOADS = 12;

  private static final class Slot {
    final Texture2D colors = new Texture2D(MapAtlas.SIZE, MapAtlas.SIZE);
    final Texture2D ids = new Texture2D(MapAtlas.SIZE, MapAtlas.SIZE);
    final boolean[] detailed = new boolean[MapAtlas.SLOTS];
    int table = -1;
    int blocks = -1;
    TextureSetup setup;
  }

  private final Map<MapAtlas, Slot> slots = new IdentityHashMap<>(2);
  private final int[] sprites = new int[BlockPalette.TABLE];
  private final int[] zeros = new int[TileBaker.PIXELS];

  /** Uploads pending tiles, then returns the textures for Sampler0 to Sampler2. */
  TextureSetup setup(MapAtlas atlas) {
    Slot slot = slots.computeIfAbsent(atlas, key -> new Slot());
    BlockPalette palette = atlas.palette();
    if (palette != null && palette.revision() != slot.table) {
      slot.table = palette.revision();
      palette.table(sprites);
      write(slot.ids, MapAtlas.TABLE, sprites);
      for (int d = 0; d < BlockPalette.DIRECTIONS; d++) {
        palette.sides(d, sprites);
        write(slot.ids, MapAtlas.SIDES - d, sprites);
      }
      palette.overlays(sprites);
      write(slot.ids, MapAtlas.OVERLAYS, sprites);
    }
    if (atlas.busy()) {
      atlas.drain(
          (index, pixels, details, under) -> {
            write(slot.colors, index, pixels);
            if (details != null || slot.detailed[index]) {
              write(slot.ids, index, details);
              slot.detailed[index] = details != null;
            }
          },
          atlas.pending() > BACKLOG_UPLOADS ? BULK_UPLOADS : UPLOADS_PER_FRAME,
          UPLOAD_NANOS);
    }
    int blocks =
        MinecraftClient.getInstance()
            .getTextureManager()
            .getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX)
            .getGlId();
    if (slot.setup == null || slot.blocks != blocks) {
      slot.blocks = blocks;
      slot.setup =
          new TextureSetup(
              new Texture(slot.colors.id(), true),
              new Texture(slot.ids.id(), false),
              new Texture(blocks, false));
    }
    return slot.setup;
  }

  /** Deletes the atlas's GL textures and forgets it; call on the render thread. */
  void release(MapAtlas atlas) {
    Slot slot = slots.remove(atlas);
    if (slot != null) {
      slot.colors.release();
      slot.ids.release();
    }
  }

  private void write(Texture2D texture, int index, int[] values) {
    texture.region(
        (index % MapAtlas.GRID) * TileKey.EDGE,
        (index / MapAtlas.GRID) * TileKey.EDGE,
        TileKey.EDGE,
        TileKey.EDGE,
        values == null ? zeros : values);
  }
}
