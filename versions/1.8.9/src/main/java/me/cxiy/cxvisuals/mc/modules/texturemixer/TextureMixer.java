package me.cxiy.cxvisuals.mc.modules.texturemixer;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.core.module.ClientSettings;
import me.cxiy.cxvisuals.gui.TextureMixerView;
import me.cxiy.cxvisuals.gui.Themes;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.gui.TextureMixerScreen;
import me.cxiy.cxvisuals.modules.texturemixer.Assets;
import me.cxiy.cxvisuals.modules.texturemixer.Live;
import me.cxiy.cxvisuals.modules.texturemixer.PackWriter;
import me.cxiy.cxvisuals.modules.texturemixer.Studio;
import me.cxiy.cxvisuals.modules.texturemixer.TextureMixerModule;
import me.cxiy.cxvisuals.modules.texturemixer.ZipAssets;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.ResourcePackLoader;

/** Mixes textures from several packs into one folder pack and reloads the game's resources. */
public final class TextureMixer implements Studio.Host, Live {
  private static final String MIX_FOLDER = "CxVisuals Mix";
  private static final String GAME_VERSION = "1.8.9";
  private static final String FOLDER = "texturemixer";
  private static final String PACKS = "packs";
  private static final String PROBE = "/assets/minecraft/textures/blocks/stone.png";
  private static final String META =
      "{\"pack\":{\"pack_format\":1,\"description\":\"CxVisuals Texture Mixer\"}}";
  private static final long APPLY_NANOS = 700_000_000L;
  private static final long SAVE_NANOS = 450_000_000L;
  private static final String DIALOG_TITLE = Lang.key("Add texture packs");

  private static TextureMixer self;

  private final TextureMixerModule module;
  private final KeyBinding openKey;
  private final ClientSettings client;
  private final Themes themes;
  private final Path packs;
  private final AtomicBoolean dialog = new AtomicBoolean();
  private Studio studio;
  private TextureMixerView view;
  private State state;
  private int count;
  private boolean dirty;
  private boolean saved = true;
  private long dirtyAt;

  private TextureMixer(TextureMixerModule module, KeyBinding openKey, ClientSettings client) {
    this.module = module;
    this.openKey = openKey;
    this.client = client;
    this.themes = new Themes(client);
    this.packs =
        FabricLoader.getInstance()
            .getConfigDir()
            .resolve(CxVisualsClient.MOD_ID)
            .resolve(FOLDER)
            .resolve(PACKS);
    this.state = module.live.get() ? State.APPLIED : State.OFF;
  }

  /** Creates the module; the studio itself is built the first time it is opened. */
  public static TextureMixerModule create(McKeyBinder keys, ClientSettings client) {
    TextureMixerModule module =
        new TextureMixerModule(keys, TextureMixer::open, TextureMixer::reset);
    self = new TextureMixer(module, keys.mapping(TextureMixerModule.OPEN_KEY), client);
    return module;
  }

  /** Opens the studio screen over the current one. */
  public static void open() {
    if (self != null) {
      self.show();
    }
  }

  /** Clears every picked texture. */
  public static void reset() {
    if (self != null) {
      self.ensure().mix().clear();
    }
  }

  /** Handles the open key, saves the picks and applies pending changes. */
  public static void tick(MinecraftClient mc) {
    if (self != null) {
      self.update(mc);
    }
  }

  /** Writes unapplied picks to the pack folder when the game closes. */
  public static void shutdown() {
    if (self != null) {
      self.flush();
    }
  }

  private Studio ensure() {
    if (studio == null) {
      studio = new Studio(this);
      studio.mix().read(module.selection.get());
      count = studio.mix().size();
      studio
          .mix()
          .onChange(
              () -> {
                dirty = true;
                saved = false;
                dirtyAt = System.nanoTime();
                if (module.live.get()) {
                  state = State.WAITING;
                }
              });
      view = new TextureMixerView(studio, this, client.motion::get);
    }
    return studio;
  }

  private void show() {
    ensure();
    MinecraftClient mc = MinecraftClient.getInstance();
    mc.setScreen(new TextureMixerScreen(mc.currentScreen, view, themes));
  }

  private void update(MinecraftClient mc) {
    while (openKey.wasPressed()) {
      if (mc.currentScreen == null) {
        show();
      }
    }
    if (studio == null) {
      return;
    }
    long now = System.nanoTime();
    if (!saved && now - dirtyAt > SAVE_NANOS) {
      saved = true;
      String json = studio.mix().write();
      if (!json.equals(module.selection.get())) {
        module.selection.set(json);
      }
    }
    if (!module.live.get()) {
      state = State.OFF;
      return;
    }
    if (state == State.OFF) {
      state = dirty ? State.WAITING : State.APPLIED;
    }
    if (dirty && now - dirtyAt > APPLY_NANOS) {
      apply(mc);
    }
  }

  private void flush() {
    if (studio == null || !dirty) {
      return;
    }
    try {
      select(MinecraftClient.getInstance(), write());
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Texture mix could not be saved: {}", e.toString());
    }
  }

  /** Writes the mix pack and reloads resources; the reload blocks the client thread. */
  private void apply(MinecraftClient mc) {
    dirty = false;
    state = State.APPLYING;
    try {
      count = write();
      select(mc, count);
      mc.reloadResources();
      state = dirty ? State.WAITING : State.APPLIED;
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Texture mix could not be applied: {}", e.toString());
      state = State.FAILED;
    }
  }

  private int write() throws IOException {
    Map<String, String> picks = studio.mix().snapshot();
    File packsDir = MinecraftClient.getInstance().getResourcePackLoader().getResourcePackDir();
    Path folder = new File(packsDir, MIX_FOLDER).toPath();
    return PackWriter.write(folder, picks, studio::pack, META, LegacyAssets::legacyKey);
  }

  private static void select(MinecraftClient mc, int written) {
    ResourcePackLoader loader = mc.getResourcePackLoader();
    loader.initResourcePacks();
    List<ResourcePackLoader.Entry> chosen = new ArrayList<>(loader.getSelectedResourcePacks());
    chosen.removeIf(entry -> entry.getName().equals(MIX_FOLDER));
    if (written > 0) {
      for (ResourcePackLoader.Entry entry : loader.getAvailableResourcePacks()) {
        if (entry.getName().equals(MIX_FOLDER)) {
          chosen.add(entry);
        }
      }
    }
    loader.setSelectedResourcePacks(chosen);
    mc.options.resourcePacks.clear();
    for (ResourcePackLoader.Entry entry : chosen) {
      mc.options.resourcePacks.add(entry.getName());
    }
    mc.options.save();
  }

  @Override
  public Assets vanilla() {
    try {
      URL url = MinecraftClient.class.getResource(PROBE);
      if (url == null || !"jar".equals(url.getProtocol())) {
        throw new IOException("the game's assets are not in a jar");
      }
      File jar = new File(((JarURLConnection) url.openConnection()).getJarFileURL().toURI());
      return new LegacyAssets(new ZipAssets(jar.toPath()));
    } catch (IOException | java.net.URISyntaxException e) {
      throw new IllegalStateException("Vanilla assets could not be read", e);
    }
  }

  @Override
  public Assets adapt(Assets imported) {
    return new LegacyAssets(imported);
  }

  @Override
  public Path packsFolder() {
    return packs;
  }

  @Override
  public List<Path> installed() {
    List<Path> found = new ArrayList<>();
    File packsDir = MinecraftClient.getInstance().getResourcePackLoader().getResourcePackDir();
    Path folder = packsDir.toPath();
    if (Files.isDirectory(folder)) {
      try (Stream<Path> list = Files.list(folder)) {
        list.forEach(found::add);
      } catch (IOException e) {
        CxVisualsClient.LOG.warn("Could not list the resource packs: {}", e.toString());
      }
    }
    return found;
  }

  @Override
  public String gameVersion() {
    return GAME_VERSION;
  }

  @Override
  public void pickFiles() {
    if (!dialog.compareAndSet(false, true)) {
      return;
    }
    Thread picker = new Thread(this::pick, "CxVisuals File Dialog");
    picker.setDaemon(true);
    picker.start();
  }

  private void pick() {
    try {
      FileDialog chooser = new FileDialog((Frame) null, Lang.tr(DIALOG_TITLE), FileDialog.LOAD);
      chooser.setDirectory(home().toString());
      chooser.setMultipleMode(true);
      chooser.setFilenameFilter((directory, name) -> name.toLowerCase().endsWith(".zip"));
      chooser.setVisible(true);
      File[] files = chooser.getFiles();
      if (files.length > 0) {
        studio.importFiles(Arrays.stream(files).map(File::toPath).toList());
      }
    } catch (RuntimeException | java.awt.AWTError e) {
      CxVisualsClient.LOG.error("The file dialog could not open", e);
    } finally {
      dialog.set(false);
    }
  }

  private static Path home() {
    Path user = Path.of(System.getProperty("user.home", "."));
    Path downloads = user.resolve("Downloads");
    return Files.isDirectory(downloads) ? downloads : user;
  }

  @Override
  public void failed(String message) {
    CxVisualsClient.LOG.warn("Texture Mixer could not use {}", message);
  }

  @Override
  public State state() {
    return state;
  }

  @Override
  public int applied() {
    return count;
  }

  @Override
  public boolean enabled() {
    return module.live.get();
  }

  @Override
  public void enabled(boolean on) {
    module.live.set(on);
    if (on && studio != null) {
      dirty = true;
      dirtyAt = System.nanoTime();
      state = State.WAITING;
    }
  }
}
