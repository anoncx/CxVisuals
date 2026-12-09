package me.cxiy.cxvisuals.mc.menu;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.menu.model.Item;
import me.cxiy.cxvisuals.menu.model.QuickPlay;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.ClientException;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.world.level.storage.LevelSummary;

/** Lists the latest worlds and saved servers for the home page, with pings and thumbnails. */
final class QuickPlayBridge implements QuickPlay {
  private static final int MOST_WORLDS = 3;
  private static final int MOST_SERVERS = 6;
  private static final int LARGEST_ICON = 1 << 20;
  private static final int CURRENT_PROTOCOL = 47;
  private static final long FRESH_NANOS = 10_000_000_000L;
  private static final long PING_TIMEOUT_NANOS = 15_000_000_000L;
  private static final long DAY_MILLIS = 86_400_000L;
  private static final String SEPARATOR = "  ·  ";
  private static final String JOINED_FILE = "last_joined.json";
  private static final Gson GSON = new Gson();
  private static final TypeToken<Map<String, Long>> JOINED_TYPE = new TypeToken<>() {};
  private static final ExecutorService WORK =
      Executors.newFixedThreadPool(
          3,
          task -> {
            Thread thread = new Thread(task, "CxVisuals quick play");
            thread.setDaemon(true);
            return thread;
          });

  private final List<Item> worlds = new ArrayList<>();
  private final List<LevelSummary> levels = new ArrayList<>();
  private final List<Item> servers = new ArrayList<>();
  private final List<Host> hosts = new ArrayList<>();
  private final MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();
  private long refreshed;
  private boolean ever;

  /** A saved server with its ping state; the pinger threads write the info, the menu reads it. */
  private static final class Host {
    final ServerInfo info;
    final long started = System.nanoTime();
    volatile boolean failed;
    String favicon;
    byte[] icon;

    Host(ServerInfo info) {
      this.info = info;
    }
  }

  /** Rereads worlds and servers unless they were read in the last few seconds. */
  void refresh() {
    long now = System.nanoTime();
    if (ever && now - refreshed < FRESH_NANOS) {
      return;
    }
    ever = true;
    refreshed = now;
    MinecraftClient mc = MinecraftClient.getInstance();
    readServers(mc);
    readWorlds(mc);
  }

  /** Delivers ping replies to the server entries; call every frame while the menu is open. */
  void tick() {
    pinger.tick();
  }

  /** Drops the open ping connections when the menu closes. */
  void rest() {
    pinger.cancel();
  }

  private void readServers(MinecraftClient mc) {
    servers.clear();
    hosts.clear();
    pinger.cancel();
    boolean live = CxVisuals.registry().client().menuStatus.get();
    ServerList list = new ServerList(mc);
    list.loadFile();
    Map<String, Long> joined = readJoined();
    List<ServerInfo> all = new ArrayList<>();
    for (int i = 0; i < list.size(); i++) {
      all.add(list.get(i));
    }
    all.sort(
        Comparator.comparingLong((ServerInfo info) -> joined.getOrDefault(info.address, 0L))
            .reversed());
    for (int i = 0; i < all.size() && i < MOST_SERVERS; i++) {
      ServerInfo info = all.get(i);
      Item item = new Item();
      item.title = info.name == null || info.name.isBlank() ? info.address : info.name;
      item.first = StyledText.of(info.address);
      item.signal = live ? Item.BUSY : Item.NO_SIGNAL;
      Host host = new Host(info);
      hosts.add(host);
      servers.add(item);
      if (live) {
        ping(host);
      }
    }
  }

  private void ping(Host host) {
    host.info.ping = -1L;
    WORK.submit(
        () -> {
          try {
            pinger.add(host.info);
          } catch (Exception e) {
            host.failed = true;
          }
        });
  }

  private static Path joinedFile() {
    return FabricLoader.getInstance()
        .getConfigDir()
        .resolve(CxVisualsClient.MOD_ID)
        .resolve(JOINED_FILE);
  }

  private static Map<String, Long> readJoined() {
    Path file = joinedFile();
    if (!Files.isRegularFile(file)) {
      return new HashMap<>();
    }
    try (Reader in = Files.newBufferedReader(file)) {
      Map<String, Long> read = GSON.fromJson(in, JOINED_TYPE.getType());
      return read == null ? new HashMap<>() : read;
    } catch (IOException | JsonParseException e) {
      CxVisualsClient.LOG.warn("Could not read {}: {}", file, e.toString());
      return new HashMap<>();
    }
  }

  private static void markJoined(String address) {
    Map<String, Long> joined = readJoined();
    joined.put(address, System.currentTimeMillis());
    Path file = joinedFile();
    try {
      Files.createDirectories(file.getParent());
      try (Writer out = Files.newBufferedWriter(file)) {
        GSON.toJson(joined, out);
      }
    } catch (IOException e) {
      CxVisualsClient.LOG.warn("Could not write {}: {}", file, e.toString());
    }
  }

  /** Reads a world's icon.png, or null when it is missing, too large or unreadable. */
  static byte[] worldIcon(MinecraftClient mc, LevelSummary level) {
    Path file =
        mc.runDirectory.toPath().resolve("saves").resolve(level.getFileName()).resolve("icon.png");
    if (!Files.isRegularFile(file)) {
      return null;
    }
    try {
      return Files.size(file) > LARGEST_ICON ? null : Files.readAllBytes(file);
    } catch (IOException e) {
      return null;
    }
  }

  private void readWorlds(MinecraftClient mc) {
    worlds.clear();
    levels.clear();
    List<LevelSummary> all;
    try {
      all = new ArrayList<>(mc.getCurrentSave().getLevelList());
    } catch (ClientException e) {
      CxVisualsClient.LOG.warn("Could not list worlds for the menu home page", e);
      return;
    }
    all.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
    long now = System.currentTimeMillis();
    for (int i = 0; i < all.size() && i < MOST_WORLDS; i++) {
      LevelSummary level = all.get(i);
      Item item = new Item();
      item.title = level.getDisplayName();
      String mode = level.isHardcore() ? Lang.tr("Hardcore") : title(level.getGameMode().getName());
      item.first = StyledText.of(mode + SEPARATOR + age(now - level.getLastPlayed()));
      item.icon = worldIcon(mc, level);
      levels.add(level);
      worlds.add(item);
    }
  }

  private static String title(String word) {
    return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
  }

  private static String age(long millis) {
    long days = Math.max(0L, millis) / DAY_MILLIS;
    if (days <= 1L) {
      return Lang.tr(days == 0L ? "Today" : "Yesterday");
    }
    return Lang.count((int) days, "{0} day ago", "{0} days ago")
        .replace("{0}", Long.toString(days));
  }

  @Override
  public int count(int group) {
    return group == WORLDS ? worlds.size() : servers.size();
  }

  @Override
  public Item item(int group, int index) {
    if (group == WORLDS) {
      return worlds.get(index);
    }
    Item item = servers.get(index);
    Host host = hosts.get(index);
    ServerInfo info = host.info;
    String favicon = info.getIcon();
    if (favicon != host.favicon) {
      host.favicon = favicon;
      host.icon = ServerItems.decode(favicon);
    }
    item.icon = host.icon;
    if (item.signal == Item.NO_SIGNAL) {
      return item;
    }
    boolean silent = host.failed || System.nanoTime() - host.started > PING_TIMEOUT_NANOS;
    if (info.ping < 0L && !silent) {
      item.signal = Item.BUSY;
      return item;
    }
    boolean reached = info.ping >= 0L && !host.failed;
    item.signal = reached ? ServerItems.bars(info.ping) : 0;
    item.flagged = !reached || info.protocolVersion != CURRENT_PROTOCOL;
    item.trailing =
        reached && info.playerCountLabel != null ? StyledText.strip(info.playerCountLabel) : "";
    return item;
  }

  @Override
  public void open(int group, int index) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (group == WORLDS && index < levels.size()) {
      LevelSummary level = levels.get(index);
      mc.startIntegratedServer(level.getFileName(), level.getDisplayName(), null);
    } else if (group == SERVERS && index < hosts.size()) {
      ServerInfo info = hosts.get(index).info;
      markJoined(info.address);
      mc.setScreen(new ConnectScreen(mc.currentScreen, mc, info));
    }
  }

  @Override
  public byte[] shot() {
    return null;
  }

  @Override
  public String shotLabel() {
    return "";
  }

  @Override
  public void openShots() {}
}
