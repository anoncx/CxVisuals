package me.cxiy.cxvisuals.mc.modules.hud;

import java.lang.management.ManagementFactory;
import java.time.LocalTime;
import java.util.List;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.HudEditorScreen;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.modules.hud.HudData;
import me.cxiy.cxvisuals.modules.hud.HudModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.GameOptions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/** Gathers the numbers the HUD elements display, once per frame or tick. */
public final class Probe {
  private static final ItemStack[] GEAR = new ItemStack[HudData.SLOTS];
  private static final int CLICK_RING = 64;
  private static final long CLICK_WINDOW = 1_000_000_000L;
  private static final long[][] CLICKS = new long[2][CLICK_RING];
  private static final int[] CLICK_HEAD = new int[2];
  private static final int SLOW_TICKS = 20;
  private static final int SCAN_TICKS = 4;
  private static final int TARGET_HOLD = 30;
  private static final String SINGLEPLAYER = Lang.key("Singleplayer");
  private static final String LOCAL = Lang.key("Local");
  private static final String DEFAULT_NAME = "Minecraft Server";
  private static final double VIEW_MARGIN = 1.05;
  private static final float TICKS_PER_SECOND = 20.0F;
  private static final float SPEED_BLEND = 0.35F;
  private static final float TPS_BLEND = 0.3F;
  private static final double SHORTEST_SPAN = 0.5;
  private static final long SAMPLER_SLEEP = 1000L;
  private static final long START = System.nanoTime();

  private static volatile float cpu = HudData.UNKNOWN;
  private static volatile boolean cpuWanted;
  private static boolean samplerStarted;
  private static int slow = SLOW_TICKS;
  private static int scan = SCAN_TICKS;
  private static double lastX;
  private static double lastY;
  private static double lastZ;
  private static boolean moved;
  private static int targetHold;
  private static boolean serverActive;
  private static long serverGame;
  private static long serverNanos;
  private static float tps = HudData.UNKNOWN;
  private static double forwardX;
  private static double forwardY;
  private static double forwardZ;
  private static double rightX;
  private static double rightZ;
  private static double upX;
  private static double upY;
  private static double upZ;
  private static double tanX;
  private static double tanY;

  private Probe() {}

  /** Records one click of the given button (0 left, 1 right) for the CPS counters. */
  public static void click(int button) {
    if (button < 0 || button > 1) {
      return;
    }
    CLICKS[button][CLICK_HEAD[button]] = System.nanoTime();
    CLICK_HEAD[button] = (CLICK_HEAD[button] + 1) % CLICK_RING;
  }

  /** Feeds a server time packet into the TPS estimate. */
  public static void serverTime(long gameTime) {
    long now = System.nanoTime();
    if (serverNanos != 0L) {
      double span = (now - serverNanos) / 1.0e9;
      long ticks = gameTime - serverGame;
      if (span >= SHORTEST_SPAN && ticks > 0L) {
        float rate = (float) Math.min(TICKS_PER_SECOND, ticks / span);
        tps = tps < 0.0F ? rate : tps + (rate - tps) * TPS_BLEND;
      }
    }
    serverGame = gameTime;
    serverNanos = now;
  }

  static void frame(MinecraftClient mc, HudModule module) {
    HudData data = module.data;
    GameOptions options = mc.options;
    data.fps = MinecraftClient.getCurrentFps();
    data.chatOpen = mc.currentScreen instanceof ChatScreen;
    Media.frame(module, data, data.chatOpen || mc.currentScreen instanceof HudEditorScreen);
    data.forward = options.forwardKey.isPressed();
    data.back = options.backKey.isPressed();
    data.left = options.leftKey.isPressed();
    data.right = options.rightKey.isPressed();
    data.jump = options.jumpKey.isPressed();
    data.attack = options.attackKey.isPressed();
    data.use = options.useKey.isPressed();
    ClientPlayerEntity player = mc.player;
    if (player != null) {
      float delta = Hud.partialTick();
      data.x = player.prevX + (player.x - player.prevX) * delta;
      data.y = player.prevY + (player.y - player.prevY) * delta;
      data.z = player.prevZ + (player.z - player.prevZ) * delta;
      data.yaw = player.yaw;
      data.pitch = player.pitch;
    }
  }

  static void tick(MinecraftClient mc, HudModule module) {
    HudData data = module.data;
    ClientPlayerEntity player = mc.player;
    boolean running = module.enabled.get() && player != null && mc.world != null;
    boolean serverWanted = running && (module.server.shown.get() || module.network.shown.get());
    if (serverWanted && !serverActive) {
      slow = SLOW_TICKS;
    }
    serverActive = serverWanted;
    cpuWanted = running && module.cpu.shown.get();
    if (!running) {
      moved = false;
      if (mc.world == null) {
        serverNanos = 0L;
        tps = HudData.UNKNOWN;
        targetHold = 0;
        data.targetId = HudData.NONE;
        data.chat.clear();
      }
      return;
    }

    double x = player.x;
    double y = player.y;
    double z = player.z;
    if (moved) {
      double dx = x - lastX;
      double dy = y - lastY;
      double dz = z - lastZ;
      float now = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * TICKS_PER_SECOND;
      data.speed += (now - data.speed) * SPEED_BLEND;
    } else {
      data.speed = 0.0F;
    }
    lastX = x;
    lastY = y;
    lastZ = z;
    moved = true;

    long nanos = System.nanoTime();
    data.clicksLeft = clicks(0, nanos);
    data.clicksRight = clicks(1, nanos);
    data.tps = tps;
    data.gpu = HudData.UNKNOWN;

    for (int i = 0; i < 4; i++) {
      gear(data, 3 - i, player.getArmorSlot(i));
    }
    gear(data, HudData.FIRST_HAND, player.getStackInHand());
    gear(data, HudData.FIRST_HAND + 1, null);
    if (module.target.shown.get()) {
      target(mc, data, player);
    } else {
      data.targetId = HudData.NONE;
      targetHold = 0;
    }
    McCanvas.items(GEAR);

    if (module.players.shown.get()) {
      if (++scan >= SCAN_TICKS) {
        scan = 0;
        players(mc, module, player);
      }
    } else {
      data.playerCount = 0;
    }

    if (++slow >= SLOW_TICKS) {
      slow = 0;
      slow(mc, module, player, nanos);
    }
  }

  private static void slow(
      MinecraftClient mc, HudModule module, ClientPlayerEntity player, long nanos) {
    HudData data = module.data;
    ClientPlayNetworkHandler connection = mc.getNetworkHandler();
    PlayerListEntry info =
        connection == null ? null : connection.getPlayerListEntry(player.getUuid());
    float listed = info == null ? 0.0F : Math.max(0, info.getLatency());
    HudModule.PingSource source = module.pingSource.get();
    boolean wanted =
        module.ping.shown.get() || module.server.shown.get() || module.network.shown.get();
    boolean local = mc.isIntegratedServerRunning();
    float measured =
        source == HudModule.PingSource.TAB_LIST || !wanted || local
            ? HudData.UNKNOWN
            : PingProbe.measure(connection);
    data.ping =
        source == HudModule.PingSource.MEASURED && wanted && !local
            ? Math.max(0.0F, measured)
            : measured >= 0.0F ? measured : listed;

    if (serverActive) {
      server(mc, data, connection);
    }

    Runtime runtime = Runtime.getRuntime();
    data.ram = (runtime.totalMemory() - runtime.freeMemory()) * 100.0F / runtime.maxMemory();
    if (cpuWanted && !samplerStarted) {
      samplerStarted = true;
      startSampler();
    }
    data.cpu = cpuWanted ? cpu : HudData.UNKNOWN;

    LocalTime time = LocalTime.now();
    data.clockMinutes = time.getHour() * 60 + time.getMinute();
    data.sessionSeconds = (nanos - START) / 1_000_000_000L;
    data.dayTime = mc.world.getTimeOfDay();
    data.biome = mc.world.getBiome(new BlockPos(player.x, player.y, player.z)).name;
  }

  private static void server(
      MinecraftClient mc, HudData data, ClientPlayNetworkHandler connection) {
    ServerInfo server = mc.getCurrentServerEntry();
    boolean named = server != null && !server.name.isEmpty() && !server.name.equals(DEFAULT_NAME);
    data.serverName =
        server == null ? Lang.tr(SINGLEPLAYER) : named ? server.name : server.address;
    data.serverAddress = server == null ? Lang.tr(LOCAL) : named ? server.address : "";
    data.serverIcon = null;
    data.maxPlayers = 0;
    String brand = mc.player.getServerBrand();
    data.serverBrand = brand == null ? "" : brand;
    data.onlinePlayers = connection == null ? 1 : connection.getPlayerList().size();
    data.dimension = title(mc.world.dimension.getName());
  }

  private static void target(MinecraftClient mc, HudData data, ClientPlayerEntity self) {
    if (mc.targetedEntity instanceof LivingEntity living
        && !living.isInvisibleTo(self)
        && !(living instanceof PlayerEntity spectator && spectator.isSpectator())) {
      targetHold = TARGET_HOLD;
      if (data.targetId != living.getEntityId()) {
        data.targetId = living.getEntityId();
        data.targetPlayer = living instanceof PlayerEntity;
        data.targetName =
            living instanceof PlayerEntity other
                ? other.getGameProfile().getName()
                : living.getName().asUnformattedString();
      }
      data.targetDistance = self.distanceTo(living);
      data.targetHealth = living.getHealth();
      data.targetMax = living.getMaxHealth();
      data.targetAbsorb = living.getAbsorption();
      data.targetArmor = living.getArmorProtectionValue();
      for (int i = 0; i < 4; i++) {
        gear(data, HudData.TARGET_FIRST + 3 - i, living.getArmorSlot(i));
      }
      gear(data, HudData.TARGET_FIRST + HudData.FIRST_HAND, living.getStackInHand());
      gear(data, HudData.TARGET_FIRST + HudData.FIRST_HAND + 1, null);
    } else if (targetHold > 0 && --targetHold == 0) {
      data.targetId = HudData.NONE;
    }
  }

  private static void players(MinecraftClient mc, HudModule module, ClientPlayerEntity self) {
    HudData data = module.data;
    boolean sight = module.players.sight.get();
    List<PlayerEntity> all = mc.world.playerEntities;
    if (sight) {
      aim(mc, self);
    }
    int count = 0;
    for (int i = 0; i < all.size(); i++) {
      PlayerEntity other = all.get(i);
      if (other == self
          || other.isInvisible()
          || other.isSpectator()
          || (sight && !(onScreen(self, other) && self.canSee(other)))) {
        continue;
      }
      float distance = self.distanceTo(other);
      int slot = count;
      if (count == HudData.PLAYER_SLOTS) {
        if (distance >= data.playerDistance[count - 1]) {
          continue;
        }
        slot = count - 1;
      } else {
        count++;
      }
      while (slot > 0 && data.playerDistance[slot - 1] > distance) {
        data.playerIds[slot] = data.playerIds[slot - 1];
        data.playerNames[slot] = data.playerNames[slot - 1];
        data.playerTracks[slot] = data.playerTracks[slot - 1];
        data.playerDistance[slot] = data.playerDistance[slot - 1];
        slot--;
      }
      data.playerIds[slot] = other.getEntityId();
      data.playerNames[slot] = other.getGameProfile().getName();
      data.playerTracks[slot] = "";
      data.playerDistance[slot] = distance;
    }
    data.playerCount = count;
  }

  private static void aim(MinecraftClient mc, ClientPlayerEntity self) {
    double yaw = Math.toRadians(self.yaw);
    double pitch = Math.toRadians(self.pitch);
    double level = Math.cos(pitch);
    forwardX = -Math.sin(yaw) * level;
    forwardY = -Math.sin(pitch);
    forwardZ = Math.cos(yaw) * level;
    rightX = -Math.cos(yaw);
    rightZ = -Math.sin(yaw);
    upX = -rightZ * forwardY;
    upY = rightZ * forwardX - rightX * forwardZ;
    upZ = rightX * forwardY;
    tanY = Math.tan(Math.toRadians(mc.options.fov * 0.5)) * VIEW_MARGIN;
    tanX = tanY * mc.width / Math.max(1, mc.height);
  }

  private static boolean onScreen(ClientPlayerEntity self, PlayerEntity other) {
    double dx = other.x - self.x;
    double dy = other.y + other.height * 0.5 - (self.y + self.getEyeHeight());
    double dz = other.z - self.z;
    double depth = dx * forwardX + dy * forwardY + dz * forwardZ;
    if (depth <= 0.0) {
      return false;
    }
    double across = Math.abs(dx * rightX + dz * rightZ);
    double along = Math.abs(dx * upX + dy * upY + dz * upZ);
    double body = other.height * 0.5;
    return across <= depth * tanX + other.width && along <= depth * tanY + body;
  }

  private static void gear(HudData data, int slot, ItemStack stack) {
    boolean present = stack != null;
    GEAR[slot] = stack;
    data.gear[slot] = present;
    if (!present) {
      return;
    }
    data.count[slot] = stack.count;
    data.durability[slot] =
        stack.isDamageable()
            ? 1.0F - (float) stack.getDamage() / Math.max(1, stack.getMaxDamage())
            : HudData.UNKNOWN;
  }

  private static float clicks(int button, long now) {
    long[] ring = CLICKS[button];
    int count = 0;
    for (int i = 0; i < CLICK_RING; i++) {
      if (ring[i] != 0L && now - ring[i] <= CLICK_WINDOW) {
        count++;
      }
    }
    return count;
  }

  private static String title(String path) {
    StringBuilder text = new StringBuilder(path.length());
    boolean start = true;
    for (int i = 0; i < path.length(); i++) {
      char ch = path.charAt(i);
      if (ch == '_' || ch == '/') {
        text.append(' ');
        start = true;
      } else {
        text.append(start ? Character.toUpperCase(ch) : ch);
        start = false;
      }
    }
    return text.toString();
  }

  private static void startSampler() {
    Thread thread =
        new Thread(
            () -> {
              try {
                com.sun.management.OperatingSystemMXBean system =
                    (com.sun.management.OperatingSystemMXBean)
                        ManagementFactory.getOperatingSystemMXBean();
                while (true) {
                  if (cpuWanted) {
                    double load = system.getCpuLoad();
                    cpu = load < 0.0 ? HudData.UNKNOWN : (float) Math.min(100.0, load * 100.0);
                  }
                  Thread.sleep(SAMPLER_SLEEP);
                }
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              } catch (RuntimeException | LinkageError e) {
                cpu = HudData.UNKNOWN;
                CxVisualsClient.LOG.warn(
                    "CPU load is not available on this runtime: {}", e.toString());
              }
            },
            "CxVisuals system sampler");
    thread.setDaemon(true);
    thread.start();
  }
}
