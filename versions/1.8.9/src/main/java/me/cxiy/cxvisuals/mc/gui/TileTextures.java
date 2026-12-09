package me.cxiy.cxvisuals.mc.gui;

import java.util.HashMap;
import java.util.Map;
import me.cxiy.cxvisuals.gui.TileSheet;
import me.cxiy.cxvisuals.legacy.gpu.Texture2D;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;

final class TileTextures {
  private static final class Slot {
    final Texture2D texture;
    final TextureSetup setup;
    int revision = -1;

    Slot(Texture2D texture) {
      this.texture = texture;
      this.setup = TextureSetup.singleTexture(texture.id(), true);
    }
  }

  private final Map<Integer, Slot> slots = new HashMap<>(4);

  TextureSetup setup(TileSheet sheet) {
    Slot slot =
        slots.computeIfAbsent(
            sheet.id(), id -> new Slot(new Texture2D(sheet.width(), sheet.height())));
    if (slot.revision != sheet.revision()) {
      slot.revision = sheet.revision();
      slot.texture.abgr(sheet.pixels());
    }
    return slot.setup;
  }
}
