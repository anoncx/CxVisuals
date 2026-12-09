package me.cxiy.cxvisuals.mc.modules.download;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.download.DownloadModule;
import me.cxiy.cxvisuals.modules.download.Recording;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.Chunk;

/** Records the loaded world into a new save: chunks, tile entities, and chests you opened. */
public final class Downloads {
  private static final int NAME_LIMIT = 48;
  private static final int CHEST = 27;
  private static final int SCAN_TICKS = 10;
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm");

  private static DownloadModule module;
  private static Recording recording;
  private static KeyBinding recordKey;
  private static WorldWriter writer;
  private static BlockPos looked;
  private static Area area;
  private static int ticks;

  private record Area(int minX, int minZ, int maxX, int maxZ) {
    boolean contains(Chunk chunk) {
      return chunk.chunkX >= minX && chunk.chunkX <= maxX && chunk.chunkZ >= minZ
          && chunk.chunkZ <= maxZ;
    }
  }

  private Downloads() {}

  /** Creates the module and wires the panel buttons to the recorder. */
  public static DownloadModule create(McKeyBinder keys) {
    module = new DownloadModule(keys);
    recording = module.recording;
    recordKey = keys.mapping(DownloadModule.RECORD_KEY);
    recording.actions(
        new Recording.Actions() {
          @Override
          public void snapshot() {
            Downloads.snapshot(null);
          }

          @Override
          public void start() {
            Downloads.start();
          }

          @Override
          public void finish() {
            Downloads.finish();
          }

          @Override
          public void discard() {
            Downloads.discard();
          }
        });
    return module;
  }

  public static DownloadModule module() {
    return module;
  }

  /** Saves the loaded chunks inside the area in one go; false when nothing could start. */
  public static boolean area(int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ) {
    if (module == null || !module.live() || writer != null) {
      return false;
    }
    snapshot(new Area(minChunkX, minChunkZ, maxChunkX, maxChunkZ));
    return true;
  }

  /** Called when the server drops a chunk, so a recording keeps its last state. */
  public static void unloading(ClientWorld world, int x, int z) {
    Chunk chunk = world.getChunk(x, z);
    if (!chunk.isEmpty()) {
      capture(world, chunk);
    }
  }

  /** Handles the record key, scans for new chunks and watches opened containers. */
  public static void tick(MinecraftClient mc) {
    if (module == null) {
      return;
    }
    while (recordKey.wasPressed()) {
      if (recording.recording()) {
        finish();
      } else {
        start();
      }
    }
    BlockHitResult hit = mc.result;
    if (mc.currentScreen == null && hit != null && hit.type == BlockHitResult.Type.BLOCK) {
      looked = hit.getBlockPos();
    }
    if (writer == null) {
      return;
    }
    recording.chunks(writer.written());
    recording.bytes(writer.bytes());
    if (recording.recording() && (mc.world == null || !module.live())) {
      close(mc);
      return;
    }
    if (recording.recording() && module.containers.get()) {
      watchContainer(mc);
    }
    if (recording.recording() && ++ticks % SCAN_TICKS == 0 && mc.world != null) {
      scan(mc, false);
    }
  }

  private static void start() {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (!module.live() || mc.world == null || writer != null) {
      return;
    }
    open(mc);
    area = null;
    recording.state(Recording.State.RECORDING);
    scan(mc, true);
  }

  private static void snapshot(Area only) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (!module.live() || mc.world == null || writer != null) {
      return;
    }
    open(mc);
    area = only;
    recording.state(Recording.State.RECORDING);
    scan(mc, true);
    close(mc);
  }

  private static void finish() {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (writer == null) {
      return;
    }
    if (mc.world != null) {
      scan(mc, true);
    }
    close(mc);
  }

  private static void discard() {
    if (writer == null) {
      return;
    }
    WorldWriter doomed = writer;
    writer = null;
    recording.state(Recording.State.IDLE);
    recording.chunks(0);
    recording.bytes(0L);
    doomed.discard(() -> {});
  }

  private static void open(MinecraftClient mc) {
    File saves = new File(mc.runDirectory, "saves");
    String title = Lang.format("{0} {1}", title(mc), LocalDateTime.now().format(STAMP));
    String base = clean(title);
    String folder = base;
    for (int i = 2; new File(saves, folder).exists(); i++) {
      folder = base + " (" + i + ")";
    }
    writer = new WorldWriter(saves, folder, title, CxVisualsClient.LOG::warn);
    ticks = 0;
    recording.world(title);
    recording.notice("");
    recording.chunks(0);
    recording.bytes(0L);
  }

  private static void close(MinecraftClient mc) {
    WorldWriter done = writer;
    writer = null;
    area = null;
    if (done == null) {
      return;
    }
    recording.state(Recording.State.SAVING);
    BlockPos spawn = mc.player != null ? new BlockPos(mc.player) : BlockPos.ORIGIN;
    done.finish(
        spawn,
        module.mode.get() == DownloadModule.Mode.CREATIVE,
        module.outside.get() == DownloadModule.Outside.EMPTY,
        done.name().hashCode(),
        ok -> mc.execute(() -> finished(done, ok)));
  }

  /** Publishes the save result; returns Void because the 1.8.9 client queues Callables. */
  private static Void finished(WorldWriter done, boolean ok) {
    recording.chunks(done.written());
    recording.bytes(done.bytes());
    recording.state(ok ? Recording.State.SAVED : Recording.State.FAILED);
    recording.notice(ok ? "" : Lang.tr("Nothing was loaded to save."));
    return null;
  }

  private static void scan(MinecraftClient mc, boolean everything) {
    if (mc.player == null) {
      return;
    }
    int radius = mc.options.viewDistance + 1;
    int centreX = MathHelper.floor(mc.player.x) >> 4;
    int centreZ = MathHelper.floor(mc.player.z) >> 4;
    for (int dz = -radius; dz <= radius; dz++) {
      for (int dx = -radius; dx <= radius; dx++) {
        Chunk chunk = mc.world.getChunk(centreX + dx, centreZ + dz);
        if (!chunk.isEmpty() && (everything || !writer.has(mc.world, chunk))) {
          capture(mc.world, chunk);
        }
      }
    }
  }

  private static void capture(ClientWorld world, Chunk chunk) {
    WorldWriter target = writer;
    if (target == null || !recording.recording()) {
      return;
    }
    if (area != null && !area.contains(chunk)) {
      return;
    }
    target.submit(world, chunk);
  }

  private static void watchContainer(MinecraftClient mc) {
    if (!(mc.currentScreen instanceof HandledScreen screen) || looked == null || mc.world == null) {
      return;
    }
    BlockEntity block = mc.world.getBlockEntity(looked);
    if (!(block instanceof Inventory inventory)) {
      return;
    }
    Inventory first = inventory;
    Inventory second = null;
    ChestBlockEntity other = block instanceof ChestBlockEntity chest ? neighbour(chest) : null;
    if (other != null) {
      ChestBlockEntity chest = (ChestBlockEntity) block;
      boolean otherFirst = other == chest.neighborChestWest || other == chest.neighborChestNorth;
      first = otherFirst ? other : chest;
      second = otherFirst ? chest : other;
    }
    int index = 0;
    for (Slot slot : screen.screenHandler.slots) {
      if (slot.inventory instanceof PlayerInventory) {
        continue;
      }
      int at = index++;
      if (second != null && at >= CHEST) {
        second.setInvStack(at - CHEST, copy(slot));
      } else if (at < first.getInvSize()) {
        first.setInvStack(at, copy(slot));
      }
    }
  }

  private static ChestBlockEntity neighbour(ChestBlockEntity chest) {
    chest.checkNeighborChests();
    if (chest.neighborChestWest != null) {
      return chest.neighborChestWest;
    }
    if (chest.neighborChestNorth != null) {
      return chest.neighborChestNorth;
    }
    if (chest.neighborChestEast != null) {
      return chest.neighborChestEast;
    }
    return chest.neighborChestSouth;
  }

  private static ItemStack copy(Slot slot) {
    return slot.hasStack() ? slot.getStack().copy() : null;
  }

  private static String title(MinecraftClient mc) {
    if (mc.isInSingleplayer() && mc.getServer() != null) {
      return mc.getServer().getLevelName();
    }
    ServerInfo server = mc.getCurrentServerEntry();
    if (server == null) {
      return Lang.tr("Download");
    }
    return server.name == null || server.name.trim().isEmpty() ? server.address : server.name;
  }

  private static String clean(String name) {
    StringBuilder out = new StringBuilder(Math.min(name.length(), NAME_LIMIT));
    for (int i = 0; i < name.length() && out.length() < NAME_LIMIT; i++) {
      char c = name.charAt(i);
      boolean bad = c < 0x20 || "\\/:*?\"<>|.".indexOf(c) >= 0;
      out.append(bad ? '_' : c);
    }
    String result = out.toString().trim();
    return result.isEmpty() ? "Download" : result;
  }
}
