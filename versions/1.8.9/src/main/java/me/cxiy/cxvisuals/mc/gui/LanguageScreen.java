package me.cxiy.cxvisuals.mc.gui;

import java.util.function.Supplier;
import me.cxiy.cxvisuals.gui.LanguagePicker;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.menu.MenuStage;
import net.minecraft.client.gui.screen.Screen;

public final class LanguageScreen extends LegacyScreen {
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;

  private final Screen parent;
  private final LanguagePicker picker;
  private final Supplier<Theme> theme;
  private final McCanvas canvas = new McCanvas();
  private float pointerScale = 1.0F;

  public LanguageScreen(Screen parent, LanguagePicker picker, Supplier<Theme> theme) {
    this.parent = parent;
    this.picker = picker;
    this.theme = theme;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    int guiScale = gfx.guiScale();
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / interfaceScale;
    picker.resize(gfx.frameWidth() / interfaceScale, gfx.frameHeight() / interfaceScale);

    if (!MenuStage.backdrop(this, gfx, mouseX, mouseY)) {
      fill(0, 0, width, height, theme.get().paper() | OPAQUE);
    }
    McCanvas.glassBlur(FROST);
    canvas.begin(gfx, interfaceScale, guiScale);
    picker.draw(canvas, theme.get(), mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
    McCanvas.glassBlur(0.0F);
  }

  @Override
  public void tick() {
    if (picker.closed() && client.currentScreen == this) {
      client.setScreen(parent);
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0) {
      picker.mouseDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      picker.mouseUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    return picker.keyDown(key, shift);
  }

  @Override
  protected void escape() {}
}
