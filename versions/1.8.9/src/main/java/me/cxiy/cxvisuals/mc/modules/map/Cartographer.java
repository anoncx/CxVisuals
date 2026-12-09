package me.cxiy.cxvisuals.mc.modules.map;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import me.cxiy.cxvisuals.mc.modules.social.RoomLink;
import me.cxiy.cxvisuals.modules.map.BlockPalette;
import me.cxiy.cxvisuals.modules.map.MapWorld;
import me.cxiy.cxvisuals.modules.map.Region;
import me.cxiy.cxvisuals.modules.map.TileKey;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.material.Material;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;

/** Scans loaded chunks into map regions using each block's vanilla map colour. */
final class Cartographer {
  private static final float BUSY_SHARE = 0.11F;
  private static final float CALM_SHARE = 0.06F;
  private static final long MIN_NANOS = 250_000L;
  private static final long MAX_NANOS = 1_400_000L;
  private static final long SLOW_FRAME = 28_000_000L;
  private static final int BACKLOG = 48;
  private static final int NEAREST_LOOK = 512;
  private static final int WATER_LIMIT = 96;
  private static final int SEARCH_LIMIT = 80;
  private static final float WATER_MIN = 0.42F;
  private static final float WATER_STEP = 0.06F;
  private static final float WATER_MAX = 0.9F;
  private static final int VOID = 0x0B0B0D;
  private static final int REFRESH_TICKS = 40;
  private static final int NEAR_RADIUS = 4;

  private final MapWorld world;
  private final LinkedHashSet<Long> queue = new LinkedHashSet<>();
  private final Region.Column column = new Region.Column();
  private final Map<Block, Integer> ids = new IdentityHashMap<>();
  private int ticks;

  Cartographer(MapWorld world) {
    this.world = world;
  }

  int backlog() {
    return queue.size();
  }

  void reset() {
    queue.clear();
  }

  /** Queues every loaded chunk within {@code radius} of the player. */
  void everything(ClientWorld level, ClientPlayerEntity player, int radius) {
    int centreX = (int) Math.floor(player.x) >> 4;
    int centreZ = (int) Math.floor(player.z) >> 4;
    for (int dz = -radius; dz <= radius; dz++) {
      for (int dx = -radius; dx <= radius; dx++) {
        if (level.getChunkProvider().chunkExists(centreX + dx, centreZ + dz)) {
          queue.add(pack(centreX + dx, centreZ + dz));
        }
      }
    }
  }

  void changed(BlockPos pos) {
    queue.add(pack(pos.getX() >> 4, pos.getZ() >> 4));
  }

  /** Rescans nearby chunks now and then, since 1.8.9 has no chunk-load event. */
  void tick(ClientWorld level, ClientPlayerEntity player, int radius) {
    if (++ticks % REFRESH_TICKS == 0) {
      everything(level, player, Math.min(radius, NEAR_RADIUS));
    }
  }

  void frame(ClientWorld level, ClientPlayerEntity player, long frameNanos) {
    if (queue.isEmpty()) {
      return;
    }
    float share = queue.size() > BACKLOG ? BUSY_SHARE : CALM_SHARE;
    long budget = Math.max(MIN_NANOS, Math.min(MAX_NANOS, (long) (frameNanos * share)));
    if (frameNanos > SLOW_FRAME) {
      budget = MIN_NANOS;
    }
    int centreX = (int) Math.floor(player.x) >> 4;
    int centreZ = (int) Math.floor(player.z) >> 4;
    long start = System.nanoTime();
    while (!queue.isEmpty() && System.nanoTime() - start < budget) {
      long next = nearest(centreX, centreZ);
      queue.remove(next);
      scan(level, next);
    }
  }

  private long nearest(int centreX, int centreZ) {
    long best = queue.iterator().next();
    long bestDistance = Long.MAX_VALUE;
    int looked = 0;
    Iterator<Long> it = queue.iterator();
    while (it.hasNext() && looked++ < NEAREST_LOOK) {
      long chunk = it.next();
      long dx = x(chunk) - centreX;
      long dz = z(chunk) - centreZ;
      long distance = dx * dx + dz * dz;
      if (distance < bestDistance) {
        bestDistance = distance;
        best = chunk;
      }
    }
    return best;
  }

  private static long pack(int x, int z) {
    return (x & 0xFFFFFFFFL) | ((long) z << 32);
  }

  private static int x(long packed) {
    return (int) packed;
  }

  private static int z(long packed) {
    return (int) (packed >> 32);
  }

  private void scan(ClientWorld level, long packed) {
    int chunkX = x(packed);
    int chunkZ = z(packed);
    if (!level.getChunkProvider().chunkExists(chunkX, chunkZ)) {
      return;
    }
    Chunk chunk = level.getChunk(chunkX, chunkZ);
    if (chunk.isEmpty()) {
      return;
    }
    Region region = world.writable(TileKey.SURFACE, chunkX >> 5, chunkZ >> 5);
    if (region == null) {
      queue.add(packed);
      return;
    }
    BlockPos.Mutable cursor = new BlockPos.Mutable();
    for (int lz = 0; lz < 16; lz++) {
      for (int lx = 0; lx < 16; lx++) {
        column(level, chunk.getHighestBlockY(lx, lz), (chunkX << 4) + lx, (chunkZ << 4) + lz,
            (lz << 4) | lx, cursor);
      }
    }
    if (region.matches(chunkX & 31, chunkZ & 31, column)) {
      return;
    }
    long now = System.currentTimeMillis();
    region.write(chunkX & 31, chunkZ & 31, column, now);
    world.written(TileKey.SURFACE, chunkX, chunkZ);
    RoomLink.changed(world.dimension(), chunkX, chunkZ, now);
  }

  private void column(ClientWorld level, int top, int x, int z, int i, BlockPos.Mutable cursor) {
    column.depth[i] = 0;
    column.floor[i] = 0;
    column.ground[i] = (char) BlockPalette.NONE;
    int y = Math.min(top, 255);
    BlockState state = null;
    for (int steps = 0; y >= 0 && steps < SEARCH_LIMIT; steps++, y--) {
      BlockState candidate = level.getBlockState(cursor.setPosition(x, y, z));
      Block block = candidate.getBlock();
      if (block.getMaterial() != Material.AIR && color(candidate) != 0) {
        state = candidate;
        break;
      }
    }
    if (state == null) {
      column.color[i] = VOID;
      column.block[i] = (char) BlockPalette.NONE;
      column.height[i] = 0;
      column.water[i] = 0;
      return;
    }
    Block block = state.getBlock();
    column.block[i] = (char) paletteId(block);
    column.height[i] = (short) y;
    if (block.getMaterial() != Material.WATER) {
      column.color[i] = color(state);
      column.water[i] = 0;
      return;
    }
    int depth = 0;
    BlockState floor = state;
    int floorY = y;
    while (depth < WATER_LIMIT && floorY > 0) {
      floorY--;
      depth++;
      floor = level.getBlockState(cursor.setPosition(x, floorY, z));
      if (floor.getBlock().getMaterial() != Material.WATER) {
        break;
      }
    }
    float cover = Math.min(WATER_MAX, WATER_MIN + depth * WATER_STEP);
    column.color[i] = mix(color(floor), color(state), cover);
    column.water[i] = (byte) Math.min(255, depth);
  }

  private int paletteId(Block block) {
    Integer known = ids.get(block);
    if (known != null) {
      return known;
    }
    int id = world.palette().id(Block.REGISTRY.getIdentifier(block).toString());
    ids.put(block, id);
    return id;
  }

  private static int color(BlockState state) {
    return state.getBlock().getMaterialColor(state).color;
  }

  private static int mix(int from, int to, float amount) {
    int r = Math.round(((from >> 16) & 0xFF) * (1 - amount) + ((to >> 16) & 0xFF) * amount);
    int g = Math.round(((from >> 8) & 0xFF) * (1 - amount) + ((to >> 8) & 0xFF) * amount);
    int b = Math.round((from & 0xFF) * (1 - amount) + (to & 0xFF) * amount);
    return (r << 16) | (g << 8) | b;
  }
}
