package me.cxiy.cxvisuals.mc.modules.download;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.AnvilWorldSaveHandler;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.RegionIo;
import net.minecraft.world.chunk.ThreadedAnvilChunkStorage;
import net.minecraft.world.level.LevelGeneratorType;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.LevelProperties;
import net.minecraft.world.level.storage.WorldSaveException;

/** Writes captured client chunks into a new 1.8.9 save folder on a background thread. */
final class WorldWriter {
  private static final String VOID_PRESET = "3;minecraft:air;127";
  private static final int MEASURE_EVERY = 32;

  private record Key(int dimension, int x, int z) {}

  private final Path folder;
  private final String name;
  private final Consumer<String> warn;
  private final AnvilWorldSaveHandler handler;
  private final ExecutorService worker;
  private final Map<Integer, ThreadedAnvilChunkStorage> storages = new HashMap<>();
  private final Set<Key> keys = new HashSet<>();
  private volatile long bytes;
  private volatile boolean failed;

  WorldWriter(File saves, String folderName, String name, Consumer<String> warn) {
    this.folder = new File(saves, folderName).toPath();
    this.name = name;
    this.warn = warn;
    this.handler = new AnvilWorldSaveHandler(saves, folderName, false);
    this.worker =
        Executors.newSingleThreadExecutor(
            run -> {
              Thread thread = new Thread(run, "CxVisuals World Download");
              thread.setDaemon(true);
              thread.setPriority(Thread.MIN_PRIORITY + 1);
              return thread;
            });
  }

  String name() {
    return name;
  }

  int written() {
    return keys.size();
  }

  long bytes() {
    return bytes;
  }

  /** True when this chunk was already written; call on the client thread. */
  boolean has(World world, Chunk chunk) {
    return keys.contains(new Key(world.dimension.getType(), chunk.chunkX, chunk.chunkZ));
  }

  /** Serialises the chunk on the calling thread and queues the disk write. */
  void submit(World world, Chunk chunk) {
    ThreadedAnvilChunkStorage storage =
        storages.computeIfAbsent(
            world.dimension.getType(),
            type -> (ThreadedAnvilChunkStorage) handler.getChunkWriter(world.dimension));
    try {
      storage.writeChunk(world, chunk);
    } catch (IOException | WorldSaveException | RuntimeException e) {
      failed = true;
      warn.accept("Couldn't save a chunk: " + e.getMessage());
      return;
    }
    keys.add(new Key(world.dimension.getType(), chunk.chunkX, chunk.chunkZ));
    int count = keys.size();
    worker.execute(
        () -> {
          while (storage.saveNextChunk()) {
            continue;
          }
          if (count % MEASURE_EVERY == 1) {
            bytes = measure();
          }
        });
  }

  /** Flushes every queued chunk, writes level.dat and reports success; ends this writer. */
  void finish(
      BlockPos spawn, boolean creative, boolean empty, long seed, Consumer<Boolean> done) {
    int count = keys.size();
    worker.execute(
        () -> {
          boolean ok = !failed;
          try {
            flush();
            handler.saveWorld(properties(spawn, creative, empty, seed));
            bytes = measure();
          } catch (RuntimeException e) {
            ok = false;
            warn.accept("Couldn't finish the world: " + e.getMessage());
          }
          done.accept(ok && count > 0);
        });
    worker.shutdown();
  }

  /** Flushes what is queued, then deletes the half-written folder. */
  void discard(Runnable done) {
    worker.execute(
        () -> {
          try {
            flush();
            delete(folder);
          } catch (IOException | RuntimeException e) {
            warn.accept("Couldn't remove the download: " + e.getMessage());
          }
          done.run();
        });
    worker.shutdown();
  }

  private void flush() {
    for (ThreadedAnvilChunkStorage storage : storages.values()) {
      storage.save();
    }
    RegionIo.clearRegionFormats();
  }

  private LevelProperties properties(BlockPos spawn, boolean creative, boolean empty, long seed) {
    LevelInfo info =
        new LevelInfo(
            seed,
            creative ? LevelInfo.GameMode.CREATIVE : LevelInfo.GameMode.SURVIVAL,
            false,
            false,
            empty ? LevelGeneratorType.FLAT : LevelGeneratorType.DEFAULT);
    if (empty) {
      info.setGeneratorOptions(VOID_PRESET);
    }
    LevelProperties properties = new LevelProperties(info, name);
    properties.setSpawnPos(spawn);
    properties.setInitialized(true);
    return properties;
  }

  private long measure() {
    if (!Files.isDirectory(folder)) {
      return 0L;
    }
    try (Stream<Path> files = Files.walk(folder)) {
      return files.filter(Files::isRegularFile).mapToLong(WorldWriter::size).sum();
    } catch (IOException | RuntimeException e) {
      return bytes;
    }
  }

  private static long size(Path file) {
    try {
      return Files.size(file);
    } catch (IOException e) {
      return 0L;
    }
  }

  private static void delete(Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    try (Stream<Path> files = Files.walk(root)) {
      for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(file);
      }
    }
  }
}
