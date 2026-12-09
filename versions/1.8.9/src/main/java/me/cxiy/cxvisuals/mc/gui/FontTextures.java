package me.cxiy.cxvisuals.mc.gui;

import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.gui.text.GlyphAtlas;
import me.cxiy.cxvisuals.legacy.gpu.Texture2D;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;

final class FontTextures {
  private record Sheet(Texture2D texture, TextureSetup setup) {}

  private static final int WHITE = 0x00FFFFFF;

  private final List<Sheet> sheets = new ArrayList<>();
  private final List<TextureSetup> paired = new ArrayList<>();
  private final int[] pixels = new int[GlyphAtlas.PAGE_SIZE * GlyphAtlas.PAGE_SIZE];
  private int pairedWith;

  /** The glyph page together with the backdrop, for text that reads what is behind it. */
  TextureSetup paired(int page, int backdrop) {
    if (backdrop != pairedWith) {
      pairedWith = backdrop;
      paired.clear();
    }
    setup(page);
    while (paired.size() <= page) {
      Sheet sheet = sheets.get(paired.size());
      paired.add(TextureSetup.doubleTexture(sheet.texture().id(), true, backdrop, false));
    }
    return paired.get(page);
  }

  TextureSetup setup(int page) {
    while (sheets.size() <= page) {
      Texture2D texture = new Texture2D(GlyphAtlas.PAGE_SIZE, GlyphAtlas.PAGE_SIZE);
      sheets.add(new Sheet(texture, TextureSetup.singleTexture(texture.id(), true)));
    }
    return sheets.get(page).setup();
  }

  void sync(GlyphAtlas atlas) {
    for (int i = 0; i < atlas.pageCount(); i++) {
      GlyphAtlas.Page page = atlas.page(i);
      if (!page.dirty()) {
        continue;
      }
      setup(i);
      byte[] alpha = page.alpha();
      for (int at = 0; at < pixels.length; at++) {
        pixels[at] = ((alpha[at] & 0xFF) << 24) | WHITE;
      }
      sheets.get(i).texture().argb(pixels);
      page.clean();
    }
  }
}
