package me.cxiy.cxvisuals.mc.modules.texturemixer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import me.cxiy.cxvisuals.modules.texturemixer.Assets;

/**
 * Shows a 1.8 pack under the folder names the studio expects: textures/blocks and textures/items
 * appear as textures/block and textures/item, and blockstates and models are rewritten to match.
 */
final class LegacyAssets implements Assets {
  private static final String[][] FOLDERS = {
    {"textures/blocks/", "textures/block/"}, {"textures/items/", "textures/item/"}
  };

  private final Assets source;
  private final Map<String, String> original = new HashMap<>(2048);

  LegacyAssets(Assets source) {
    this.source = source;
    for (String path : source.paths()) {
      original.put(modern(path), path);
    }
  }

  /** Maps a studio texture key such as block/stone back to the folder 1.8 packs use. */
  static String legacyKey(String key) {
    if (key.startsWith("block/")) {
      return "blocks/" + key.substring("block/".length());
    }
    return key.startsWith("item/") ? "items/" + key.substring("item/".length()) : key;
  }

  private static String modern(String path) {
    for (String[] folder : FOLDERS) {
      if (path.startsWith(folder[0])) {
        return folder[1] + path.substring(folder[0].length());
      }
    }
    return path;
  }

  @Override
  public Collection<String> paths() {
    return original.keySet();
  }

  @Override
  public boolean has(String path) {
    return original.containsKey(path);
  }

  @Override
  public byte[] read(String path) throws IOException {
    String from = original.get(path);
    if (from == null) {
      throw new IOException("missing " + path);
    }
    byte[] bytes = source.read(from);
    if (path.startsWith("blockstates/") && path.endsWith(".json")) {
      return blockstate(bytes);
    }
    if (path.startsWith("models/") && path.endsWith(".json")) {
      String text = new String(bytes, StandardCharsets.UTF_8);
      return text.replace("\"blocks/", "\"block/")
          .replace("\"items/", "\"item/")
          .getBytes(StandardCharsets.UTF_8);
    }
    return bytes;
  }

  private static byte[] blockstate(byte[] bytes) {
    JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
    qualify(root);
    return root.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static void qualify(JsonElement element) {
    if (element.isJsonArray()) {
      JsonArray array = element.getAsJsonArray();
      for (JsonElement child : array) {
        qualify(child);
      }
    } else if (element.isJsonObject()) {
      JsonObject object = element.getAsJsonObject();
      JsonElement model = object.get("model");
      if (model != null && model.isJsonPrimitive() && model.getAsString().indexOf('/') < 0) {
        object.addProperty("model", "block/" + model.getAsString());
      }
      for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
        qualify(entry.getValue());
      }
    }
  }

  @Override
  public byte[] icon() {
    return source.icon();
  }

  @Override
  public void close() {
    source.close();
  }
}
