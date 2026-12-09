package me.cxiy.cxvisuals.mc.gui;

import java.util.function.Supplier;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.gui.accounts.SwitchView;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.menu.MenuStage;
import net.minecraft.client.gui.screen.Screen;

/** The screen shown while a linked account is switched in before joining a server. */
public final class SwitchScreen extends LegacyScreen {
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;

  private final Screen parent;
  private final SwitchView view;
  private final Supplier<Theme> theme;
  private final Runnable proceed;
  private final McCanvas canvas = new McCanvas();
  private float pointerScale = 1.0F;
  private boolean left;

  public SwitchScreen(Screen parent, SwitchView view, Supplier<Theme> theme, Runnable proceed) {
    ShapePipeline.recheck();
    GlassPipeline.recheck();
    this.parent = parent;
    this.view = view;
    this.theme = theme;
    this.proceed = proceed;
  }

  public SwitchView view() {
    return view;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    if (client.world == null && !MenuStage.backdrop(this, gfx, mouseX, mouseY)) {
      fill(0, 0, width, height, theme.get().paper() | OPAQUE);
    }
    int guiScale = gfx.guiScale();
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / interfaceScale;
    view.resize(gfx.frameWidth() / interfaceScale, gfx.frameHeight() / interfaceScale);
    McCanvas.glassBlur(FROST);
    canvas.begin(gfx, interfaceScale, guiScale);
    view.draw(canvas, theme.get(), mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
    McCanvas.glassBlur(0.0F);
  }

  @Override
  public void tick() {
    if (!left && view.closed() && client.currentScreen == this) {
      left = true;
      if (view.result() == SwitchView.Result.PROCEED) {
        proceed.run();
      } else {
        client.setScreen(parent);
      }
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0) {
      view.mouseDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      view.mouseUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    return view.keyDown(key);
  }

  @Override
  protected void escape() {}
}
