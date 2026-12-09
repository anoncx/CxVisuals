package me.cxiy.cxvisuals.mc.modules.map;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.core.module.ClientSettings;
import me.cxiy.cxvisuals.gui.Themes;
import me.cxiy.cxvisuals.gui.map.MapPlayer;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.inventory.Stacks;
import me.cxiy.cxvisuals.mc.modules.social.FriendsLink;
import me.cxiy.cxvisuals.mc.modules.social.RoomLink;
import me.cxiy.cxvisuals.mc.modules.waypoints.Markers;
import me.cxiy.cxvisuals.modules.map.AreaPreview;
import me.cxiy.cxvisuals.modules.map.BlockPalette;
import me.cxiy.cxvisuals.modules.map.MapAtlas;
import me.cxiy.cxvisuals.modules.map.MapModule;
import me.cxiy.cxvisuals.modules.map.MapShare;
import me.cxiy.cxvisuals.modules.map.MapSource;
import me.cxiy.cxvisuals.modules.map.MapWorld;
import me.cxiy.cxvisuals.modules.map.Region;
import me.cxiy.cxvisuals.modules.map.TileKey;
import me.cxiy.cxvisuals.modules.waypoints.Waypoints;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/** The minimap: scans chunks into the shared map world and feeds the HUD element. */
public final class Maps {
  private static final String FOLDER = "maps";
  private static final long MAX_FRAME_NANOS = 100_000_000L;
  private static final int BUSY_BACKLOG = 24;
  private static final int WARM_DELAY = 60;
  private static final int WARM_BATCH = 6;
  private static final int WARM_FLIGHT = 24;
  private static final int[] WARM_RADIUS = {3, 2, 1, 1};

  private static String notice = "";
  private static Themes themes;
  private static MapModule module;
  private static MapWorld world;
  private static Cartographer cartographer;
  private static KeyBinding openKey;
  private static KeyBinding zoomInKey;
  private static KeyBinding zoomOutKey;
  private static Path root;
  private static String placed = "";
  private static long lastFrame;
  private static long[] warmQueue;
  private static int warmNext;
  private static int warmWait;

  private static final MapSource SOURCE =
      new MapSource() {
        @Override
        public MapAtlas atlas() {
          return module.atlas;
        }

        @Override
        public boolean active() {
          return live();
        }

        @Override
        public int layer() {
          return TileKey.SURFACE;
        }

        @Override
        public boolean clouds() {
          return module.clouds.get();
        }

        @Override
        public boolean solid() {
          return module.solid.get();
        }

        @Override
        public int terrain() {
          return module.terrain.get().ordinal();
        }

        @Override
        public boolean waypoints() {
          return module.waypoints.get();
        }

        @Override
        public boolean friends() {
          return module.friends.get();
        }

        @Override
        public int players(double[] x, double[] z, int[] ids, String[] names, int max) {
          MinecraftClient mc = MinecraftClient.getInstance();
          if (mc.world == null || !module.players.get()) {
            return 0;
          }
          int count = 0;
          List<PlayerEntity> players = mc.world.playerEntities;
          for (int i = 0; i < players.size() && count < max; i++) {
            PlayerEntity player = players.get(i);
            if (player != mc.player && !player.isInvisible()) {
              x[count] = player.x;
              z[count] = player.z;
              ids[count] = player.getEntityId();
              names[count] = player.getGameProfile().getName();
              count++;
            }
          }
          return count;
        }

        @Override
        public boolean mobHeads() {
          return module.mobIcons.get() == MapModule.MobIcons.HEADS;
        }

        @Override
        public int mobs(double[] x, double[] z, boolean[] hostile, int[] ids, int max) {
          MinecraftClient mc = MinecraftClient.getInstance();
          if (mc.world == null || mc.player == null || !module.mobs.get()) {
            return 0;
          }
          int count = 0;
          for (Object each : mc.world.loadedEntities) {
            if (count >= max) {
              break;
            }
            if (each instanceof MobEntity mob && !mob.isInvisible() && mob.isAlive()) {
              x[count] = mob.x;
              z[count] = mob.z;
              hostile[count] = mob instanceof Monster;
              ids[count] = mob.getEntityId();
              count++;
            }
          }
          return count;
        }
      };

  private Maps() {}

  public static MapModule create(McKeyBinder keys, ClientSettings client) {
    module = new MapModule(keys, Maps::open);
    themes = new Themes(client);
    world = new MapWorld(module.atlas, CxVisualsClient.LOG::warn);
    cartographer = new Cartographer(world);
    root =
        FabricLoader.getInstance().getConfigDir().resolve(CxVisualsClient.MOD_ID).resolve(FOLDER);
    openKey = keys.mapping(MapModule.OPEN_KEY);
    zoomInKey = keys.mapping(MapModule.ZOOM_IN_KEY);
    zoomOutKey = keys.mapping(MapModule.ZOOM_OUT_KEY);
    return module;
  }

  public static MapWorld world() {
    return world;
  }

  public static MapSource source() {
    return SOURCE;
  }

  public static Path root() {
    return root;
  }

  /** Takes and clears the one-line status the map module shows after a share. */
  public static String notice() {
    String out = notice;
    notice = "";
    return out;
  }

  public static MapModule module() {
    return module;
  }

  public static boolean live() {
    return module != null && module.live() && world.active();
  }

  static boolean closes(int keyCode) {
    return openKey.getCode() == keyCode;
  }

  /** Opens the full-screen map when the minimap is live and a world is loaded. */
  public static void open() {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (live() && mc.world != null) {
      MapScreen.open(mc.currentScreen, themes);
    }
  }

  public static void changed(BlockPos pos) {
    if (live()) {
      cartographer.changed(pos);
    }
  }

  public static void tick(MinecraftClient mc) {
    if (module == null) {
      return;
    }
    Hud.module().minimap.source(SOURCE);
    while (openKey.wasPressed()) {
      if (mc.currentScreen == null) {
        open();
      }
    }
    while (zoomInKey.wasPressed()) {
      Hud.module().minimap.zoomBy(true);
    }
    while (zoomOutKey.wasPressed()) {
      Hud.module().minimap.zoomBy(false);
    }
    if (!module.live() || mc.world == null || mc.player == null) {
      if (world.active()) {
        world.leave();
        cartographer.reset();
        McCanvas.releaseMap(module.atlas);
      }
      placed = "";
      RoomLink.leaveWorld();
      world.tick(System.nanoTime(), Long.MIN_VALUE);
      return;
    }
    String scope = Markers.scope(mc);
    if (scope.isEmpty()) {
      return;
    }
    String dimension = Markers.dimension(mc);
    String key = scope + "|" + dimension;
    int radius = Math.max(2, mc.options.viewDistance);
    world.terrain(module.terrain.get());
    if (!key.equals(placed)) {
      placed = key;
      warmQueue = null;
      warmNext = 0;
      warmWait = 0;
      cartographer.reset();
      world.place(root, scope, dimension);
      cartographer.everything(mc.world, mc.player, radius);
    }
    module.atlas.frame();
    cartographer.tick(mc.world, mc.player, radius);
    warm(mc);
    world.tick(
        System.nanoTime(),
        Region.key(
            (int) Math.floor(mc.player.x) >> Region.SHIFT,
            (int) Math.floor(mc.player.z) >> Region.SHIFT));
    RoomLink.tick(mc);
  }

  private static void warm(MinecraftClient mc) {
    if (warmQueue != null && warmNext >= warmQueue.length && !module.atlas.busy()) {
      return;
    }
    if (warmWait++ < WARM_DELAY) {
      return;
    }
    McCanvas.prepareMap(module.atlas);
    if (warmQueue == null) {
      warmQueue = warmTiles((int) Math.floor(mc.player.x), (int) Math.floor(mc.player.z));
    }
    int sent = 0;
    while (warmNext < warmQueue.length
        && sent < WARM_BATCH
        && module.atlas.flying() < WARM_FLIGHT) {
      module.atlas.warm(warmQueue[warmNext++]);
      sent++;
    }
  }

  private static long[] warmTiles(int blockX, int blockZ) {
    List<Long> keys = new ArrayList<>(128);
    int most = 0;
    for (int radius : WARM_RADIUS) {
      most = Math.max(most, radius);
    }
    for (int ring = 0; ring <= most; ring++) {
      for (int level = 0; level < WARM_RADIUS.length; level++) {
        if (ring > WARM_RADIUS[level]) {
          continue;
        }
        int shift = TileKey.EDGE_SHIFT + level;
        int centreX = blockX >> shift;
        int centreZ = blockZ >> shift;
        for (int dz = -ring; dz <= ring; dz++) {
          for (int dx = -ring; dx <= ring; dx++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) == ring) {
              keys.add(TileKey.of(TileKey.SURFACE, level, centreX + dx, centreZ + dz));
            }
          }
        }
      }
    }
    long[] out = new long[keys.size()];
    for (int i = 0; i < out.length; i++) {
      out[i] = keys.get(i);
    }
    return out;
  }

  public static final int PUBLISH_RADIUS = 63;

  public static void collectForPublish(
      boolean whole, int[] selection, Consumer<List<MapShare.Chunk>> done) {
    MinecraftClient mc = MinecraftClient.getInstance();
    int[] box = whole || selection == null ? null : selection;
    if (box == null && world != null && mc.player != null) {
      int[] bounds = world.exploredBounds();
      int centreX = (int) Math.floor(mc.player.x) >> 4;
      int centreZ = (int) Math.floor(mc.player.z) >> 4;
      if (bounds != null) {
        box =
            new int[] {
              Math.max(bounds[0], centreX - PUBLISH_RADIUS),
              Math.max(bounds[1], centreZ - PUBLISH_RADIUS),
              Math.min(bounds[2], centreX + PUBLISH_RADIUS),
              Math.min(bounds[3], centreZ + PUBLISH_RADIUS)
            };
      }
    }
    if (box == null || world == null) {
      done.accept(List.of());
      return;
    }
    world.collect(box[0], box[1], box[2], box[3], MapShare.MAX_CHUNKS, done);
  }

  public static void say(String text) {
    notice = text;
  }

  public static List<MapShare.Chunk> readChunks(
      String dimension, int regionX, int regionZ, List<long[]> coords) {
    return world == null ? List.of() : world.readChunks(dimension, regionX, regionZ, coords);
  }

  public static List<MapShare.Chunk> readRegion(String dimension, int regionX, int regionZ) {
    return world == null ? List.of() : world.readRegion(dimension, regionX, regionZ);
  }

  public static void importRemote(String dimension, List<MapShare.Chunk> chunks) {
    String scope = Markers.scope(MinecraftClient.getInstance());
    if (world != null && !scope.isEmpty()) {
      world.importChunks(root, scope, dimension, chunks);
    }
  }

  public static BlockPalette palette() {
    return world.palette();
  }

  public static int height(int x, int z) {
    return world.height(x, z);
  }

  public static boolean importArea(MapShare.Area area) {
    if (world == null || area.chunks().isEmpty()) {
      return false;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    String scope = area.scope().isEmpty() ? Markers.scope(mc) : area.scope();
    if (scope.isEmpty()) {
      return false;
    }
    world.importChunks(root, scope, area.dimension(), area.chunks());
    return true;
  }

  public static void shareArea(
      int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, Waypoints.Target to) {
    MinecraftClient mc = MinecraftClient.getInstance();
    String scope = Markers.scope(mc);
    String dimension = Markers.dimension(mc);
    int centreX = ((minChunkX + maxChunkX + 1) << 4) / 2;
    int centreZ = ((minChunkZ + maxChunkZ + 1) << 4) / 2;
    String name = Lang.format("Around {0} {1}", centreX, centreZ);
    notice = Lang.format("Packing the map for {0}", to.name());
    world.collect(
        minChunkX,
        minChunkZ,
        maxChunkX,
        maxChunkZ,
        MapShare.MAX_CHUNKS,
        chunks -> {
          if (chunks.isEmpty()) {
            notice = Lang.tr("Nothing explored there yet.");
            return;
          }
          world.execute(
              () -> {
                byte[] blob;
                try {
                  blob = MapShare.encode(scope, dimension, chunks, world.palette());
                } catch (IOException e) {
                  blob = new byte[0];
                }
                byte[] packed = blob;
                byte[] preview = AreaPreview.render(chunks, world.terrain());
                world.later(
                    () ->
                        notice =
                            FriendsLink.shareMap(to.uuid(), name, packed, chunks.size(), preview)
                                ? Lang.format("Map sent to {0}", to.name())
                                : Lang.tr("Couldn't share the map."));
              });
        });
  }

  /** Describes the player behind an entity id for the map's hover card, or null if not loaded. */
  public static MapPlayer player(int entityId) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.world == null || !(mc.world.getEntityById(entityId) instanceof PlayerEntity who)) {
      return null;
    }
    PlayerListEntry info =
        mc.getNetworkHandler() == null
            ? null
            : mc.getNetworkHandler().getPlayerListEntry(who.getUuid());
    List<String> states = new ArrayList<>(4);
    if (who.isSneaking()) {
      states.add(Lang.tr("Sneaking"));
    }
    if (who.isSprinting()) {
      states.add(Lang.tr("Sprinting"));
    }
    if (who.isTouchingWater()) {
      states.add(Lang.tr("Swimming"));
    }
    if (who.isOnFire()) {
      states.add(Lang.tr("Burning"));
    }
    if (who.isUsingItem()) {
      states.add(Lang.tr("Using an item"));
    }
    ItemStack[] armor = who.getArmorStacks();
    ItemStack[] worn = {who.getStackInHand(), null, armor[3], armor[2], armor[1], armor[0]};
    int[] gear = new int[worn.length];
    String[] gearNames = new String[worn.length];
    for (int i = 0; i < worn.length; i++) {
      gear[i] = Stacks.of(worn[i]);
      gearNames[i] = worn[i] == null ? "" : worn[i].getItem().getDisplayName(worn[i]);
    }
    String mode = info == null || info.getGameMode() == null ? "" : info.getGameMode().getName();
    return new MapPlayer(
        entityId,
        who.getGameProfile().getName(),
        who.getUuid().toString(),
        mode,
        info == null ? -1 : info.getLatency(),
        who.getHealth(),
        who.getMaxHealth(),
        who.getAbsorption(),
        who.getArmorProtectionValue(),
        who.getHungerManager().getFoodLevel(),
        who.experienceLevel,
        gear,
        gearNames,
        who.getScoreboardTeam() == null ? "" : who.getScoreboardTeam().getName(),
        who.x,
        who.y,
        who.z,
        states);
  }

  /** Scans queued chunks within this frame's time budget; call once per rendered frame. */
  public static void frame() {
    long now = System.nanoTime();
    long elapsed = lastFrame == 0L ? 0L : Math.min(now - lastFrame, MAX_FRAME_NANOS);
    lastFrame = now;
    MinecraftClient mc = MinecraftClient.getInstance();
    if (live() && mc.world != null && mc.player != null) {
      module.atlas.pace(cartographer.backlog() > BUSY_BACKLOG);
      cartographer.frame(mc.world, mc.player, elapsed);
    }
  }

  /** Wipes the stored map of this world and dimension and scans the view again. */
  public static void erase() {
    MinecraftClient mc = MinecraftClient.getInstance();
    world.erase(root);
    cartographer.reset();
    if (mc.world != null && mc.player != null) {
      cartographer.everything(mc.world, mc.player, Math.max(2, mc.options.viewDistance));
    }
  }

  public static void shutdown() {
    RoomLink.shutdown();
    if (world != null) {
      world.shutdown();
    }
  }
}
