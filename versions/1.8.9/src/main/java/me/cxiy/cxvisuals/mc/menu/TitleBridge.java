package me.cxiy.cxvisuals.mc.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.modules.accounts.Accounts;
import me.cxiy.cxvisuals.menu.model.Control;
import me.cxiy.cxvisuals.menu.model.Glyph;
import me.cxiy.cxvisuals.menu.model.TitleSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SettingsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.options.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.resource.language.I18n;

/** Feeds the home page the title screen's actions, opening the vanilla screens they stand for. */
final class TitleBridge implements TitleSource {
  private static final String LABEL = "CxVisuals";
  private static final String ELLIPSIS = "...";

  private final String version;
  private final List<Control> nav = new ArrayList<>();
  private final Control options;
  private final Control quit;

  TitleBridge(Screen screen) {
    MinecraftClient mc = MinecraftClient.getInstance();
    version =
        ("Minecraft " + mc.getGameVersion() + "  ·  CxVisuals " + CxVisualsClient.version())
            .toUpperCase(Locale.ROOT);
    nav.add(
        action(
            "menu.singleplayer", Glyph.SINGLE, () -> mc.setScreen(new SelectWorldScreen(screen))));
    nav.add(
        action(
            "menu.multiplayer", Glyph.MULTI, () -> mc.setScreen(new MultiplayerScreen(screen))));
    nav.add(
        action(
            "options.language",
            Glyph.NONE,
            () ->
                mc.setScreen(
                    new LanguageOptionsScreen(screen, mc.options, mc.getLanguageManager()))));
    if (Accounts.live()) {
      nav.add(new Action(Lang.tr("Accounts"), Glyph.ACCOUNTS, Accounts::open));
    }
    nav.add(new Action(LABEL, Glyph.CX, () -> CxVisualsClient.openSettings(screen)));
    options =
        action(
            "menu.options",
            Glyph.OPTIONS,
            () -> mc.setScreen(new SettingsScreen(screen, mc.options)));
    quit = action("menu.quit", Glyph.QUIT, mc::scheduleStop);
  }

  private static Action action(String key, int glyph, Runnable press) {
    String text = I18n.translate(key).strip();
    if (text.endsWith(ELLIPSIS)) {
      text = text.substring(0, text.length() - ELLIPSIS.length()).stripTrailing();
    }
    return new Action(text, glyph, press);
  }

  @Override
  public boolean changed() {
    return false;
  }

  @Override
  public List<Control> nav() {
    return nav;
  }

  @Override
  public Control options() {
    return options;
  }

  @Override
  public Control quit() {
    return quit;
  }

  @Override
  public String version() {
    return version;
  }

  @Override
  public String player() {
    return MinecraftClient.getInstance().getSession().getUsername();
  }

  private static final class Action implements Control {
    private final String label;
    private final int glyph;
    private final Runnable press;

    Action(String label, int glyph, Runnable press) {
      this.label = label;
      this.glyph = glyph;
      this.press = press;
    }

    @Override
    public Kind kind() {
      return Kind.BUTTON;
    }

    @Override
    public String label() {
      return label;
    }

    @Override
    public int icon() {
      return glyph;
    }

    @Override
    public void press() {
      press.run();
    }
  }
}
