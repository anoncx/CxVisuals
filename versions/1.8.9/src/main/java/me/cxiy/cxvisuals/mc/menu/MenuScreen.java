package me.cxiy.cxvisuals.mc.menu;

import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.gui.LegacyScreen;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.menu.nav.Section;
import me.cxiy.cxvisuals.menu.views.Shell;
import me.cxiy.cxvisuals.menu.views.WiiHome;
import net.minecraft.client.gui.screen.Screen;

/** The custom title screen: the home page inside the shared menu shell. */
public final class MenuScreen extends LegacyScreen {
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;
  private static final int SHIFT = 1;
  private static final int CONTROL = 2;

  private final McCanvas canvas = new McCanvas();
  private final Shell shell = MenuStage.shell();
  private final TitleBridge bridge;
  private final WiiHome home;
  private float pointerScale = 1.0F;

  /** Builds the screen; it has to be created on the render thread after the menu is wired up. */
  MenuScreen() {
    bridge = new TitleBridge(this);
    home =
        new WiiHome(
            bridge,
            MenuStage.quick(),
            MenuStage.sfx(),
            MenuStage.layout(),
            MenuStage.pulse());
  }

  private void arrive() {
    Skins.home();
    shell.dock().bind(bridge, MenuStage::home);
    MenuStage.quick().refresh();
    shell.show(home, Section.HOME, 0, false);
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    if (shell.stage().page() != home) {
      arrive();
    }
    MenuStage.quick().tick();
    Theme t = MenuStage.theme();
    int guiScale = gfx.guiScale();
    float scale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / scale;
    if (!MenuStage.dots(gfx, t, mouseX * guiScale, mouseY * guiScale, dt)) {
      fill(0, 0, width, height, t.paper() | OPAQUE);
    }
    shell.motion(CxVisuals.registry().client().motion.get());
    shell.resize(gfx.frameWidth() / scale, gfx.frameHeight() / scale);
    McCanvas.glassBlur(FROST);
    canvas.begin(gfx, scale, guiScale);
    shell.draw(canvas, t, mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
    McCanvas.glassBlur(0.0F);
  }

  @Override
  public void removed() {
    super.removed();
    shell.rest();
    MenuStage.quick().rest();
    McCanvas.releaseIcons();
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0) {
      shell.mouseDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      shell.mouseUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerDrag(float x, float y, int button) {
    if (button == 0) {
      shell.mouseDrag(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerScroll(float x, float y, float amount) {
    shell.scroll(x * pointerScale, y * pointerScale, amount);
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    int mods = (shift ? SHIFT : 0) | (control ? CONTROL : 0);
    return shell.keyDown(key, scan, mods);
  }

  @Override
  protected void typed(int codePoint) {
    shell.charTyped(codePoint);
  }

  @Override
  protected void escape() {}
}
