package me.cxiy.cxvisuals.mc.modules.environment;

import java.util.Locale;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.modules.environment.particles.Climate;
import me.cxiy.cxvisuals.modules.environment.particles.Ground;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.Biome;

/** Reads the block world around the camera for the particle code. */
final class Surroundings implements Ground {
  private static final int DEPTH = 40;
  private static final long BIOME_NANOS = 250_000_000L;
  private static final float COLD = 0.15F;
  private static final long DAY = 24000L;
  private static final float DUSK_FROM = 12000.0F;
  private static final float DUSK_SPAN = 1500.0F;
  private static final float DAWN_FROM = 22500.0F;

  private ClientWorld world;
  private boolean ceiling;
  private long biomeAt;

  /** Fills {@code climate} from the world at the camera block. */
  void read(ClientWorld world, Climate climate, long now) {
    this.world = world;
    MinecraftClient mc = MinecraftClient.getInstance();
    int type = world.dimension.getType();
    ceiling = type == -1;
    BlockPos pos = new BlockPos(WorldView.x(), WorldView.y(), WorldView.z());
    climate.realm =
        type == -1 ? Climate.Realm.NETHER : type == 1 ? Climate.Realm.END : Climate.Realm.OVERWORLD;
    if (now - biomeAt > BIOME_NANOS) {
      biomeAt = now;
      Biome biome = world.getBiome(pos);
      climate.biome = modern(biome.name);
      climate.cold = biome.getTemperature(pos) < COLD;
    }
    climate.rain = world.getRainGradient(1.0F);
    float clock = world.getTimeOfDay() % DAY;
    float dusk = smooth((clock - DUSK_FROM) / DUSK_SPAN);
    float dawn = 1.0F - smooth((clock - DAWN_FROM) / DUSK_SPAN);
    climate.night = clock < DAWN_FROM ? dusk : dawn;
    climate.open = world.getLightAtPos(LightType.SKY, pos) / Climate.LEVELS;
    climate.light =
        climate.lit(climate.open, world.getLightAtPos(LightType.BLOCK, pos) / Climate.LEVELS);
    float far = mc.options.viewDistance * 16.0F;
    climate.far = far;
    climate.fogStart = far * 0.5F;
    climate.fogEnd = far;
  }

  /** Maps a 1.8 biome display name to the modern biome id the particle code keys on. */
  private static String modern(String legacy) {
    String id = legacy.toLowerCase(Locale.ROOT).replace(' ', '_');
    return switch (id) {
      case "roofed_forest" -> "dark_forest";
      case "ice_plains", "ice_mountains", "cold_taiga" -> "snowy_plains";
      case "extreme_hills" -> "windswept_hills";
      case "mushroom_island" -> "mushroom_fields";
      case "hell" -> "nether_wastes";
      case "the_end", "sky" -> "the_end";
      default -> id;
    };
  }

  /** Smoothstep of {@code t} clamped to 0..1. */
  private static float smooth(float t) {
    float clamped = Math.max(0.0F, Math.min(1.0F, t));
    return clamped * clamped * (3.0F - 2.0F * clamped);
  }

  @Override
  public float floor(double x, double top, double z) {
    int column = (int) Math.floor(x);
    int row = (int) Math.floor(z);
    int from = (int) Math.floor(top);
    if (!ceiling) {
      int surface = world.getHighestBlock(new BlockPos(column, 0, row)).getY();
      if (surface <= from + 1) {
        return surface;
      }
    }
    for (int y = from; y > from - DEPTH; y--) {
      BlockPos below = new BlockPos(column, y - 1, row);
      Block block = world.getBlockState(below).getBlock();
      if (block.getMaterial().isSolid() || block.getMaterial().isFluid()) {
        return y;
      }
    }
    return from - DEPTH;
  }

  @Override
  public float top(int x, int y, int z) {
    BlockPos pos = new BlockPos(x, y, z);
    BlockState state = world.getBlockState(pos);
    Block block = state.getBlock();
    if (block.getMaterial().isFluid()) {
      return 0.9F;
    }
    Box box = block.getCollisionBox(world, pos, state);
    return box == null ? AIR : (float) (box.maxY - y);
  }

  @Override
  public int light(int x, int y, int z) {
    BlockPos pos = new BlockPos(x, y, z);
    return world.getLightAtPos(LightType.SKY, pos) << 4 | world.getLightAtPos(LightType.BLOCK, pos);
  }
}
