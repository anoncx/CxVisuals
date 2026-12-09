package me.cxiy.cxvisuals.mc.modules.accounts;

import java.util.UUID;
import java.util.function.Consumer;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.Desktop;
import me.cxiy.cxvisuals.mc.mixin.MinecraftAccessor;
import me.cxiy.cxvisuals.modules.accounts.Hub;
import me.cxiy.cxvisuals.modules.accounts.Ids;
import me.cxiy.cxvisuals.modules.accounts.Platform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.Session;

final class Sessions implements Platform {
  private static final int LONGEST_WAIT = 400;

  private record Pending(Hub.Ready ready, ServerInfo server, int settle, Consumer<String> done) {}

  private Pending pending;
  private int waited;
  private int settled;

  @Override
  public String activeUuid() {
    Session user = MinecraftClient.getInstance().getSession();
    return user == null ? "" : Ids.plain(user.getUuid());
  }

  @Override
  public String activeName() {
    Session user = MinecraftClient.getInstance().getSession();
    return user == null ? "" : user.getUsername();
  }

  @Override
  public boolean inGame() {
    return MinecraftClient.getInstance().world != null;
  }

  @Override
  public String server() {
    MinecraftClient mc = MinecraftClient.getInstance();
    ServerInfo data = mc.getCurrentServerEntry();
    return mc.world == null || data == null || data.address == null ? "" : data.address;
  }

  @Override
  public void main(Runnable task) {
    MinecraftClient.getInstance().submit(task);
  }

  @Override
  public void open(String url) {
    Desktop.openUri(url);
  }

  @Override
  public void switchTo(Hub.Ready ready, Rejoin rejoin, Consumer<String> done) {
    MinecraftClient mc = MinecraftClient.getInstance();
    String address = server();
    if (rejoin != Rejoin.YES || address.isEmpty()) {
      done.accept(apply(ready));
      return;
    }
    rejoin(ready, mc.getCurrentServerEntry(), done);
  }

  void rejoin(Hub.Ready ready, ServerInfo server, Consumer<String> done) {
    if (pending != null) {
      done.accept(Lang.tr("Another switch is still running."));
      return;
    }
    pending =
        new Pending(
            ready,
            server,
            Math.max(1, Math.round(Accounts.settleSeconds() * 20.0F)),
            done);
    waited = 0;
    settled = 0;
    MinecraftClient mc = MinecraftClient.getInstance();
    mc.world.disconnect();
    mc.connect(null);
    mc.setScreen(new TitleScreen());
  }

  void tick(MinecraftClient mc) {
    Pending job = pending;
    if (job == null) {
      return;
    }
    waited++;
    boolean closed =
        mc.world == null
            && mc.player == null
            && mc.getNetworkHandler() == null
            && !(mc.currentScreen instanceof ConnectScreen);
    settled = closed ? settled + 1 : 0;
    if (settled < job.settle && waited < LONGEST_WAIT) {
      return;
    }
    pending = null;
    String problem = apply(job.ready);
    if (problem != null) {
      mc.setScreen(new MultiplayerScreen(new TitleScreen()));
      job.done.accept(problem);
      return;
    }
    job.done.accept(null);
    Accounts.connect(new MultiplayerScreen(new TitleScreen()), mc, job.server);
  }

  boolean busy() {
    return pending != null;
  }

  static String apply(Hub.Ready ready) {
    UUID id = Ids.parse(ready.uuid());
    if (id == null) {
      return Lang.tr("This account has no valid profile id.");
    }
    try {
      MinecraftClient mc = MinecraftClient.getInstance();
      String type = ready.token().isEmpty() ? "legacy" : "mojang";
      ((MinecraftAccessor) mc)
          .cxvisuals$session(
              new Session(ready.name(), Ids.plain(id.toString()), ready.token(), type));
      return null;
    } catch (RuntimeException e) {
      CxVisualsClient.LOG.error("The account session could not be switched", e);
      return Lang.tr("The session could not be switched, check the log.");
    }
  }
}
