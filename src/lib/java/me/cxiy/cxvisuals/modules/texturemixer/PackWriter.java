package me.cxiy.cxvisuals.modules.texturemixer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

public final class PackWriter {
  private static final String TEXTURES = "assets/minecraft/textures/";
  private static final String MARKER = ".cxvisuals-mix";

  private PackWriter() {}

  public static int write(
      Path folder, Map<String, String> picks, Function<String, Pack> packs, String meta)
      throws IOException {
    return write(folder, picks, packs, meta, Function.identity());
  }

  /** Writes the picks; {@code place} maps a texture key to its path under textures/. */
  public static int write(
      Path folder,
      Map<String, String> picks,
      Function<String, Pack> packs,
      String meta,
      Function<String, String> place)
      throws IOException {
    clear(folder);
    Files.createDirectories(folder);
    Files.writeString(folder.resolve(MARKER), "", StandardCharsets.UTF_8);
    Files.writeString(folder.resolve("pack.mcmeta"), meta, StandardCharsets.UTF_8);
    int written = 0;
    for (Map.Entry<String, String> pick : picks.entrySet()) {
      Pack pack = packs.apply(pick.getValue());
      if (pack == null || !pack.has(pick.getKey())) {
        continue;
      }
      Path target = folder.resolve(TEXTURES + place.apply(pick.getKey()) + ".png").normalize();
      if (!target.startsWith(folder.normalize())) {
        throw new IOException("Texture key escapes the pack folder: " + pick.getKey());
      }
      Files.createDirectories(target.getParent());
      Files.write(target, pack.raw(pick.getKey()));
      byte[] animation = pack.meta(pick.getKey());
      if (animation != null) {
        Files.write(target.resolveSibling(target.getFileName() + ".mcmeta"), animation);
      }
      written++;
    }
    return written;
  }

  /** Tells whether the folder is empty, carries the marker, or has a CxVisuals pack.mcmeta. */
  private static boolean ours(Path folder) throws IOException {
    if (Files.exists(folder.resolve(MARKER))) {
      return true;
    }
    Path meta = folder.resolve("pack.mcmeta");
    if (Files.isRegularFile(meta)) {
      return Files.readString(meta, StandardCharsets.UTF_8).contains("CxVisuals");
    }
    try (Stream<Path> children = Files.list(folder)) {
      return children.findAny().isEmpty();
    }
  }

  /** Empties a folder this writer created; refuses one without the marker so user packs survive. */
  private static void clear(Path folder) throws IOException {
    if (!Files.isDirectory(folder)) {
      return;
    }
    if (!ours(folder)) {
      throw new IOException(
          "Resource pack folder " + folder + " was not created by CxVisuals, not overwriting it");
    }
    try (Stream<Path> walk = Files.walk(folder)) {
      List<Path> paths = walk.sorted(Comparator.reverseOrder()).toList();
      for (Path path : paths) {
        if (!path.equals(folder)) {
          Files.delete(path);
        }
      }
    }
  }
}
