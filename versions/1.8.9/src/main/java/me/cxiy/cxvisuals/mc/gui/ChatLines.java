package me.cxiy.cxvisuals.mc.gui;

import java.util.List;
import me.cxiy.cxvisuals.modules.hud.ChatLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

final class ChatLines {
  private static final int SLOTS = ChatLog.CAPACITY;

  private final int[] ids = new int[SLOTS];
  private final Text[] messages = new Text[SLOTS];
  private final List<String>[] wrapped = newLists();

  @SuppressWarnings("unchecked")
  private static List<String>[] newLists() {
    return new List[SLOTS];
  }

  void put(int id, Text message) {
    int slot = Math.floorMod(id, SLOTS);
    ids[slot] = id;
    messages[slot] = message;
    wrapped[slot] = null;
  }

  int split(int id, int units) {
    int slot = Math.floorMod(id, SLOTS);
    if (messages[slot] == null || ids[slot] != id) {
      return -1;
    }
    wrapped[slot] =
        MinecraftClient.getInstance()
            .textRenderer
            .wrapLines(messages[slot].asFormattedString(), units);
    return wrapped[slot].size();
  }

  String line(int id, int index) {
    int slot = Math.floorMod(id, SLOTS);
    List<String> lines = wrapped[slot];
    return lines == null || ids[slot] != id || index >= lines.size() ? null : lines.get(index);
  }
}
