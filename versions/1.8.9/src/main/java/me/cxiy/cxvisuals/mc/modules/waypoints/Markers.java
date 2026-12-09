package me.cxiy.cxvisuals.mc.modules.waypoints;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.gui.hud.WorldPins;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.social.FriendsLink;
import me.cxiy.cxvisuals.mc.modules.social.RoomLink;
import me.cxiy.cxvisuals.modules.friends.Friends;
import me.cxiy.cxvisuals.modules.hud.HudData;
import me.cxiy.cxvisuals.modules.waypoints.Waypoints;
import me.cxiy.cxvisuals.modules.waypoints.WaypointsModule;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import org.joml.Vector4f;

/** Waypoint storage and the pins drawn over the world for them. */
public final class Markers {
  private static final String FILE = "waypoints.json";
  private static final long MAX_FILE = 1L << 20;
  private static final double ABOVE = 1.2;
  private static final int FRIEND = 0xFFFFFFFF;
  private static final double HEAD = 2.3;
  private static final McCanvas CANVAS = new McCanvas();
  private static final Vector4f POINT = new Vector4f();

  private static WaypointsModule module;
  private static Waypoints waypoints;
  private static KeyBinding addKey;
  private static Path file;
  private static int saved;
  private static boolean wasDead;

  private Markers() {}

  public static WaypointsModule create(McKeyBinder keys) {
    module = new WaypointsModule(keys);
    waypoints = module.waypoints;
    addKey = keys.mapping(WaypointsModule.ADD_KEY);
    file = FabricLoader.getInstance().getConfigDir().resolve(CxVisualsClient.MOD_ID).resolve(FILE);
    try {
      if (Files.isRegularFile(file) && Files.size(file) < MAX_FILE) {
        waypoints.fromJson(Files.readString(file, StandardCharsets.UTF_8));
      }
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Couldn't read waypoints: {}", e.getMessage());
    }
    saved = waypoints.revision();
    waypoints.actions(
        new Waypoints.Actions() {
          @Override
          public void addHere(String name) {
            Markers.addHere(name);
          }

          @Override
          public List<Waypoints.Target> targets() {
            return FriendsLink.targets();
          }

          @Override
          public boolean share(Waypoints.Waypoint waypoint, String uuid) {
            return FriendsLink.shareWaypoint(waypoint, uuid);
          }
        });
    return module;
  }

  public static WaypointsModule module() {
    return module;
  }

  /** Names the world or server the player is in, or empty when there is none. */
  public static String scope(MinecraftClient mc) {
    if (mc.world == null) {
      return "";
    }
    if (mc.getCurrentServerEntry() != null) {
      return "server:" + mc.getCurrentServerEntry().address.strip().toLowerCase(Locale.ROOT);
    }
    return mc.getServer() == null ? "" : "local:" + mc.getServer().getLevelName();
  }

  public static String dimension(MinecraftClient mc) {
    if (mc.world == null) {
      return "";
    }
    return switch (mc.world.dimension.getType()) {
      case -1 -> "minecraft:the_nether";
      case 1 -> "minecraft:the_end";
      default -> "minecraft:overworld";
    };
  }

  private static void addHere(String name) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.player == null) {
      waypoints.notice(Lang.tr("Join a world first."));
      return;
    }
    String label = name == null || name.isBlank() ? unique(Lang.tr("Waypoint")) : name;
    waypoints.add(
        label,
        (int) Math.floor(mc.player.x),
        (int) Math.floor(mc.player.y),
        (int) Math.floor(mc.player.z),
        dimension(mc),
        null);
  }

  private static String unique(String base) {
    List<Waypoints.Waypoint> list = waypoints.list();
    String candidate = base;
    for (int n = 2; n < Waypoints.LIMIT + 2; n++) {
      boolean taken = false;
      for (int i = 0; i < list.size(); i++) {
        taken |= list.get(i).name().equalsIgnoreCase(candidate);
      }
      if (!taken) {
        return candidate;
      }
      candidate = base + " " + n;
    }
    return candidate;
  }

  /** Adds a waypoint another player sent; false when the name or spot is refused. */
  public static boolean adopt(String name, int x, int y, int z, String dimension) {
    return waypoints.add(name, x, y, z, dimension) != null;
  }

  public static void tick(MinecraftClient mc) {
    if (module == null) {
      return;
    }
    waypoints.place(scope(mc), dimension(mc));
    boolean dead = mc.player != null && !mc.player.isAlive();
    if (dead && !wasDead && module.enabled.get() && module.deaths.get()) {
      waypoints.death(
          (int) Math.floor(mc.player.x),
          (int) Math.floor(mc.player.y),
          (int) Math.floor(mc.player.z),
          dimension(mc),
          System.currentTimeMillis());
    }
    wasDead = dead;
    while (addKey.wasPressed()) {
      if (module.enabled.get() && mc.currentScreen == null) {
        addHere("");
      }
    }
    if (waypoints.revision() != saved) {
      saved = waypoints.revision();
      String json = waypoints.toJson();
      CompletableFuture.runAsync(() -> write(json));
    }
    if (Hud.module() != null) {
      fill(mc, Hud.module().data);
    }
  }

  /** Projects each marker onto the screen and draws the pins; call inside Gfx begin and end. */
  public static void overlay(Gfx gfx) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (module == null || Hud.module() == null || mc.world == null || !WorldView.ready()) {
      return;
    }
    HudData data = Hud.module().data;
    boolean places = module.enabled.get() && module.world.get();
    boolean people = module.enabled.get() && module.friends.get();
    if (data.markCount == 0 || (!places && !people)) {
      return;
    }
    float partial = WorldView.tickDelta();
    float uiScale = McCanvas.interfaceScale(gfx.frameHeight());
    float width = gfx.frameWidth() / uiScale;
    float height = gfx.frameHeight() / uiScale;
    boolean any = false;
    for (int i = 0; i < data.markCount; i++) {
      data.pinOn[i] = false;
      if (data.markFriend[i] ? !people : !places) {
        continue;
      }
      Entity entity =
          data.markEntity[i] == HudData.NONE ? null : mc.world.getEntityById(data.markEntity[i]);
      if (entity != null) {
        data.markX[i] = entity.prevX + (entity.x - entity.prevX) * partial;
        data.markY[i] = entity.prevY + (entity.y - entity.prevY) * partial + HEAD;
        data.markZ[i] = entity.prevZ + (entity.z - entity.prevZ) * partial;
      }
      float dx = (float) (data.markX[i] - WorldView.x());
      float dy = (float) (data.markY[i] - WorldView.y());
      float dz = (float) (data.markZ[i] - WorldView.z());
      POINT.set(dx, dy, dz, 1.0F);
      WorldView.lens().transform(POINT);
      if (POINT.w <= 0.05F) {
        continue;
      }
      float nx = POINT.x / POINT.w;
      float ny = POINT.y / POINT.w;
      if (nx < -1.0F || nx > 1.0F || ny < -1.0F || ny > 1.0F) {
        continue;
      }
      data.pinOn[i] = true;
      data.pinX[i] = (nx * 0.5F + 0.5F) * width;
      data.pinY[i] = (0.5F - ny * 0.5F) * height;
      data.pinDistance[i] = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
      any = true;
    }
    if (!any) {
      return;
    }
    CANVAS.begin(gfx, uiScale, gfx.guiScale());
    WorldPins.draw(CANVAS, Hud.theme(), data, width, height);
    CANVAS.end();
  }

  private static synchronized void write(String json) {
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(tmp, json, StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Couldn't save waypoints: {}", e.getMessage());
    }
  }

  private static void fill(MinecraftClient mc, HudData data) {
    data.markCount = 0;
    if (mc.world == null) {
      return;
    }
    String here = waypoints.dimension();
    Set<String> placed = new HashSet<>();
    addFriends(mc, data, here, placed);
    addRoomSpots(mc, data, here, placed);
    if (!module.enabled.get()) {
      return;
    }
    long now = System.currentTimeMillis();
    List<Waypoints.Waypoint> list = waypoints.list();
    for (int i = 0; i < list.size(); i++) {
      Waypoints.Waypoint waypoint = list.get(i);
      if (waypoint.dimension().equals(here)) {
        data.mark(
            waypoint.name(),
            waypoints.ago(waypoint, now),
            waypoint.x() + 0.5,
            waypoint.y() + ABOVE,
            waypoint.z() + 0.5,
            waypoint.color(),
            false,
            HudData.NONE,
            waypoint.icon());
      }
    }
  }

  /** Marks the online friends who share their location in this dimension. */
  private static void addFriends(
      MinecraftClient mc, HudData data, String here, Set<String> placed) {
    if (FriendsLink.module() == null || !FriendsLink.module().active()) {
      return;
    }
    List<Friends.Friend> friends = FriendsLink.module().friends.friends();
    for (int i = 0; i < friends.size(); i++) {
      Friends.Friend friend = friends.get(i);
      if (!friend.online || !friend.located || !friend.dimension.equals(here)) {
        continue;
      }
      placed.add(friend.uuid);
      Entity entity =
          friend.entityId == Friends.NO_ENTITY ? null : mc.world.getEntityById(friend.entityId);
      data.mark(
          friend.name,
          friend.x,
          friend.y + HEAD,
          friend.z,
          FRIEND,
          true,
          entity == null ? HudData.NONE : entity.getEntityId());
    }
  }

  /** Marks the members of the shared room who are in this dimension and not already marked. */
  private static void addRoomSpots(
      MinecraftClient mc, HudData data, String here, Set<String> placed) {
    for (RoomLink.Spot spot : RoomLink.spots(here)) {
      if (placed.contains(spot.uuid())) {
        continue;
      }
      Entity entity = mc.world.getPlayerByUuid(UUID.fromString(spot.uuid()));
      int alpha = Math.round(spot.alpha() * 255.0F);
      data.mark(
          spot.name(),
          spot.x(),
          spot.y() + HEAD,
          spot.z(),
          (alpha << 24) | (FRIEND & 0xFFFFFF),
          true,
          entity == null ? HudData.NONE : entity.getEntityId());
    }
  }
}
