package me.cxiy.cxvisuals.mc.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.LegacyScreen;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.menu.nav.Section;
import me.cxiy.cxvisuals.menu.views.FormPage;
import me.cxiy.cxvisuals.menu.views.Page;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.AddServerScreen;
import net.minecraft.client.gui.screen.DirectConnectScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.EditWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import org.lwjgl.input.Mouse;

/**
 * Dresses vanilla screens in the custom menu while no world is loaded. Screens whose widgets can
 * all be themed are replaced by a form page; the rest keep their widgets over the dotted
 * backdrop.
 */
final class Skins {
  enum Kind {
    NONE,
    NATIVE,
    BACKDROP
  }

  static final class Skin {
    final Kind kind;
    final Page page;
    final FormBridge bridge;
    final Section section;

    Skin(Kind kind, Page page, FormBridge bridge, Section section) {
      this.kind = kind;
      this.page = page;
      this.bridge = bridge;
      this.section = section;
    }
  }

  private static final String VANILLA = "net.minecraft.client.gui.screen.";
  private static final int HIDDEN = -10000;
  private static final int TRAIL = 16;
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;
  private static final Skin PLAIN = new Skin(Kind.NONE, null, null, Section.OTHER);
  private static final Map<Screen, Skin> SKINS = new WeakHashMap<>();
  private static final List<Screen> TRAIL_SCREENS = new ArrayList<>();
  private static final McCanvas CANVAS = new McCanvas();

  private static float pointerScale = 1.0F;

  private Skins() {}

  /** The skin of a screen, or null when the screen keeps its vanilla look. */
  static Skin of(Screen screen) {
    if (screen == null || !MenuStage.enabled() || MinecraftClient.getInstance().world != null) {
      return null;
    }
    Skin skin = SKINS.computeIfAbsent(screen, Skins::create);
    return skin.kind == Kind.NONE ? null : skin;
  }

  private static Skin create(Screen screen) {
    String name = screen.getClass().getName();
    if (screen instanceof LegacyScreen || !name.startsWith(VANILLA)) {
      return PLAIN;
    }
    Section section = section(screen);
    try {
      if (FormBridge.adaptable(screen)) {
        FormBridge bridge = new FormBridge(screen);
        return new Skin(Kind.NATIVE, new FormPage(bridge), bridge, section);
      }
    } catch (RuntimeException e) {
      CxVisualsClient.LOG.error("Custom menu could not dress {}, it keeps its own look", name, e);
      return PLAIN;
    }
    return new Skin(Kind.BACKDROP, null, null, section);
  }

  private static Section section(Screen screen) {
    if (screen instanceof SelectWorldScreen
        || screen instanceof CreateWorldScreen
        || screen instanceof EditWorldScreen) {
      return Section.WORLDS;
    }
    if (screen instanceof MultiplayerScreen
        || screen instanceof AddServerScreen
        || screen instanceof DirectConnectScreen) {
      return Section.SERVERS;
    }
    String name = screen.getClass().getName();
    return name.contains(".options.") || name.contains("Settings") || name.contains("Options")
        ? Section.OPTIONS
        : Section.OTHER;
  }

  /**
   * Forgets the screens the player came through; the title screen is the root. Also drops their
   * skins, which hold the screen and so would never leave the weak map.
   */
  static void home() {
    TRAIL_SCREENS.clear();
    SKINS.clear();
  }

  /** Scale from game interface units to the shared interface units. */
  static float pointerScale() {
    return pointerScale;
  }

  /** The mouse in the game's scaled interface units, measured from the top left. */
  static float mouseX(Screen screen) {
    return Mouse.getX() * (float) screen.width / MinecraftClient.getInstance().width;
  }

  /** See {@link #mouseX}. */
  static float mouseY(Screen screen) {
    MinecraftClient client = MinecraftClient.getInstance();
    return (client.height - Mouse.getY() - 1) * (float) screen.height / client.height;
  }

  private static void arrive(Skin skin, Screen screen) {
    if (MenuStage.shell().stage().page() == skin.page) {
      return;
    }
    int depth = TRAIL_SCREENS.indexOf(screen);
    if (depth >= 0) {
      TRAIL_SCREENS.subList(depth + 1, TRAIL_SCREENS.size()).clear();
    } else {
      if (TRAIL_SCREENS.size() == TRAIL) {
        TRAIL_SCREENS.remove(0);
      }
      TRAIL_SCREENS.add(screen);
      depth = TRAIL_SCREENS.size() - 1;
    }
    MenuStage.shell().show(skin.page, skin.section, depth + 1, false);
  }

  /**
   * Draws a themed screen in place of its vanilla one. The vanilla screen still draws first, off
   * screen, so its own bookkeeping (server pings, the strings the form shows) keeps running.
   * Returns false when the screen is not themed and should draw itself.
   */
  static boolean render(Screen screen, int mouseX, int mouseY, float tickDelta) {
    Skin skin = of(screen);
    if (skin == null || skin.kind != Kind.NATIVE) {
      return false;
    }
    skin.bridge.capture(() -> screen.render(HIDDEN, HIDDEN, tickDelta));

    Gfx gfx = Gfx.INSTANCE;
    gfx.begin();
    int guiScale = gfx.guiScale();
    float scale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / scale;
    float dt = MenuStage.delta();
    float x = mouseX(screen);
    float y = mouseY(screen);
    Theme theme = MenuStage.theme();
    if (!MenuStage.dots(gfx, theme, x * guiScale, y * guiScale, dt)) {
      DrawableHelper.fill(0, 0, screen.width, screen.height, theme.paper() | OPAQUE);
    }
    arrive(skin, screen);
    MenuStage.shell().motion(CxVisuals.registry().client().motion.get());
    MenuStage.shell().resize(gfx.frameWidth() / scale, gfx.frameHeight() / scale);
    McCanvas.glassBlur(FROST);
    CANVAS.begin(gfx, scale, guiScale);
    MenuStage.shell().draw(CANVAS, theme, x * pointerScale, y * pointerScale, dt);
    CANVAS.end();
    McCanvas.glassBlur(0.0F);
    gfx.end();
    return true;
  }

  /**
   * Replaces the vanilla background of a themed screen. Native screens draw their backdrop with
   * the page; backdrop screens get the dots now. Returns true when the vanilla background must
   * be skipped.
   */
  static boolean background(Screen screen) {
    Skin skin = of(screen);
    if (skin == null) {
      return false;
    }
    if (skin.kind == Kind.BACKDROP) {
      Gfx gfx = Gfx.INSTANCE;
      gfx.begin();
      float x = mouseX(screen) * gfx.guiScale();
      float y = mouseY(screen) * gfx.guiScale();
      Theme theme = MenuStage.theme();
      if (!MenuStage.dots(gfx, theme, x, y, MenuStage.delta())) {
        DrawableHelper.fill(0, 0, screen.width, screen.height, theme.paper() | OPAQUE);
      }
      gfx.end();
    }
    return true;
  }
}
