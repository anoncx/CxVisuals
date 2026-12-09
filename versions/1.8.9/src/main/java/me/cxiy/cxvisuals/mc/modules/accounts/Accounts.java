package me.cxiy.cxvisuals.mc.modules.accounts;

import java.nio.file.Path;
import me.cxiy.cxvisuals.core.module.ClientSettings;
import me.cxiy.cxvisuals.gui.Themes;
import me.cxiy.cxvisuals.gui.accounts.AccountsView;
import me.cxiy.cxvisuals.gui.accounts.SwitchView;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.mc.gui.AccountsScreen;
import me.cxiy.cxvisuals.mc.gui.SwitchScreen;
import me.cxiy.cxvisuals.modules.accounts.AccountsModule;
import me.cxiy.cxvisuals.modules.accounts.Entry;
import me.cxiy.cxvisuals.modules.accounts.Hub;
import me.cxiy.cxvisuals.modules.accounts.JavaHttp;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;

public final class Accounts {
  private static final String FOLDER = "accounts";

  private static AccountsModule module;
  private static Hub hub;
  private static Sessions sessions;
  private static Themes themes;
  private static ClientSettings client;
  private static KeyBinding openKey;
  private static volatile boolean bypass;

  private Accounts() {}

  public static AccountsModule create(McKeyBinder keys, ClientSettings settings) {
    client = settings;
    themes = new Themes(settings);
    sessions = new Sessions();
    module = new AccountsModule(keys, Accounts::open, Accounts::lock);
    Path directory =
        FabricLoader.getInstance().getConfigDir().resolve(CxVisualsClient.MOD_ID).resolve(FOLDER);
    hub = new Hub(module, directory, new JavaHttp(), sessions);
    openKey = keys.mapping(AccountsModule.OPEN_KEY);
    hub.describeVault();
    hub.startLater();
    Runtime.getRuntime()
        .addShutdownHook(new Thread(() -> hub.cancelMicrosoft(), "CxVisuals-Accounts-Exit"));
    return module;
  }

  public static AccountsModule module() {
    return module;
  }

  public static Hub hub() {
    return hub;
  }

  public static boolean live() {
    return module != null && module.live();
  }

  public static float settleSeconds() {
    return module == null ? 1.5F : module.settleSeconds();
  }

  public static void tick(MinecraftClient mc) {
    if (module == null) {
      return;
    }
    sessions.tick(mc);
    while (openKey.wasPressed()) {
      if (mc.currentScreen == null && live()) {
        open();
      }
    }
  }

  public static void open() {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (module == null || !module.live() || mc.currentScreen instanceof AccountsScreen) {
      return;
    }
    mc.setScreen(
        new AccountsScreen(mc.currentScreen, new AccountsView(hub, client.motion::get), themes));
  }

  public static void rejoin(
      Hub.Ready ready, ServerInfo server, java.util.function.Consumer<String> done) {
    sessions.rejoin(ready, server, done);
  }

  public static void lock() {
    if (hub != null) {
      hub.lock();
    }
  }

  /** Intercepts a join when the server has a linked account; returns true when it took over. */
  public static boolean connecting(Screen parent, MinecraftClient mc, ServerInfo data) {
    if (bypass
        || module == null
        || hub == null
        || mc.world != null
        || mc.getNetworkHandler() != null
        || sessions.busy()) {
      return false;
    }
    String text = data.address;
    Entry linked = hub.linked(text);
    if (linked == null || hub.isActive(linked)) {
      return false;
    }
    SwitchView view = new SwitchView(hub, linked, text, client.motion::get);
    Runnable go = () -> connect(parent, mc, data);
    SwitchScreen screen = new SwitchScreen(parent, view, themes, go);
    mc.setScreen(screen);
    hub.resolve(
        linked,
        (ready, error) -> {
          if (mc.currentScreen != screen || view.result() != SwitchView.Result.WAITING) {
            return;
          }
          if (error != null) {
            view.fail(error);
            return;
          }
          String problem = Sessions.apply(ready);
          if (problem != null) {
            view.fail(problem);
            return;
          }
          hub.book().used(linked.id, System.currentTimeMillis());
          view.close();
          go.run();
        });
    return true;
  }

  static void connect(Screen parent, MinecraftClient mc, ServerInfo data) {
    bypass = true;
    try {
      mc.setScreen(new ConnectScreen(parent, mc, data));
    } finally {
      bypass = false;
    }
  }
}
