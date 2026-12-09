package me.cxiy.cxvisuals.mc.menu;

import java.time.LocalDate;
import java.util.function.Supplier;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.AccountsScreen;
import me.cxiy.cxvisuals.mc.gui.DotField;
import me.cxiy.cxvisuals.mc.gui.LanguageScreen;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.gui.ModulesScreen;
import me.cxiy.cxvisuals.mc.gui.SwitchScreen;
import me.cxiy.cxvisuals.mc.modules.hud.Media;
import me.cxiy.cxvisuals.menu.model.Playtime;
import me.cxiy.cxvisuals.menu.views.Dock;
import me.cxiy.cxvisuals.menu.views.Shell;
import me.cxiy.cxvisuals.menu.views.Side;
import me.cxiy.cxvisuals.menu.views.Stage;
import me.cxiy.cxvisuals.modules.friends.Friends;
import me.cxiy.cxvisuals.modules.social.Account;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

public final class MenuStage {
  private static final float MAX_FRAME_SECONDS = 0.1F;
  private static final McSfx SFX = new McSfx();
  private static final QuickPlayBridge QUICK = new QuickPlayBridge();
  private static final McText LAYOUT = new McText(settings -> settings.menuLayout);
  private static final Playtime PLAYTIME = new Playtime(new McText(settings -> settings.playtime));
  private static final McPulse PULSE = new McPulse();

  private static Supplier<Theme> theme;
  private static Friends people;
  private static Account profile;
  private static Shell shell;
  private static long lastNanos;
  private static float seconds;

  private MenuStage() {}

  public static void init(Friends friends, Account account, Supplier<Theme> themes) {
    people = friends;
    profile = account;
    theme = themes;
    PULSE.friends(friends);
    PULSE.sources(QUICK, PLAYTIME);
    shell = newShell();
  }

  private static Shell newShell() {
    return new Shell(new Dock(profile, SFX, PULSE), new Stage(), new Side(people, Media::hub));
  }

  public static void relabel() {
    if (theme != null) {
      shell = newShell();
    }
  }

  static boolean backs(Screen screen) {
    return (screen instanceof LanguageScreen
            || screen instanceof ModulesScreen
            || screen instanceof AccountsScreen
            || screen instanceof SwitchScreen)
        && enabled()
        && MinecraftClient.getInstance().world == null
        && DotField.usable();
  }

  public static boolean backdrop(Screen screen, Gfx gfx, float mouseX, float mouseY) {
    return backs(screen)
        && dots(gfx, theme(), mouseX * gfx.guiScale(), mouseY * gfx.guiScale(), delta());
  }

  public static boolean render(Screen screen, int mouseX, int mouseY, float tickDelta) {
    return Skins.render(screen, mouseX, mouseY, tickDelta);
  }

  public static boolean background(Screen screen) {
    return Skins.background(screen);
  }

  static boolean dots(Gfx gfx, Theme t, float cursorX, float cursorY, float dt) {
    seconds += dt;
    float scale = McCanvas.interfaceScale(gfx.frameHeight());
    return DotField.draw(gfx, t, cursorX, cursorY, seconds, scale);
  }

  static float delta() {
    long now = System.nanoTime();
    float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, MAX_FRAME_SECONDS);
    lastNanos = now;
    return dt;
  }

  static void home() {
    MinecraftClient.getInstance().setScreen(null);
  }

  public static boolean enabled() {
    return theme != null && CxVisuals.registry().client().customMenu.get();
  }

  public static Screen create() {
    return new MenuScreen();
  }

  static Theme theme() {
    return theme.get();
  }

  static Shell shell() {
    return shell;
  }

  static QuickPlayBridge quick() {
    return QUICK;
  }

  static McSfx sfx() {
    return SFX;
  }

  static McText layout() {
    return LAYOUT;
  }

  static McPulse pulse() {
    return PULSE;
  }

  public static void tickPlaytime(boolean playing) {
    PLAYTIME.tick(playing, System.nanoTime(), LocalDate.now().toEpochDay());
  }

  public static void savePlaytime() {
    PLAYTIME.save();
  }
}
