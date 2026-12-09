package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.gui.ModulesView;
import me.cxiy.cxvisuals.gui.Themes;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.menu.MenuStage;
import net.minecraft.client.gui.screen.Screen;

public final class ModulesScreen extends LegacyScreen {
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;

  private final Screen parent;
  private ModulesView view;
  private final McCanvas canvas = new McCanvas();
  private final Themes themes = new Themes(CxVisuals.registry().client());
  private float pointerScale = 1.0F;

  public ModulesScreen(ModulesView view) {
    this(view, null);
  }

  public ModulesScreen(ModulesView view, Screen parent) {
    this.parent = parent;
    this.view = view;
    view.open();
  }

  public ModulesView view() {
    return view;
  }

  public void swap(ModulesView next) {
    view = next;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    int guiScale = gfx.guiScale();
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / interfaceScale;
    view.resize(gfx.frameWidth() / interfaceScale, gfx.frameHeight() / interfaceScale);

    if (parent != null) {
      if (!MenuStage.backdrop(this, gfx, mouseX, mouseY)) {
        fill(0, 0, width, height, themes.get().paper() | OPAQUE);
      }
      McCanvas.glassBlur(FROST);
    }
    canvas.begin(gfx, interfaceScale, guiScale);
    view.draw(canvas, mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
    if (parent != null) {
      McCanvas.glassBlur(0.0F);
    }
  }

  @Override
  public void tick() {
    if (view.closed()) {
      client.setScreen(parent);
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0 && !view.mouseDown(x * pointerScale, y * pointerScale)) {
      view.close();
    } else if (button == 1) {
      view.secondaryDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      view.mouseUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerDrag(float x, float y, int button) {
    if (button == 0) {
      view.mouseDrag(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerScroll(float x, float y, float amount) {
    view.scroll(x * pointerScale, y * pointerScale, amount);
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    return view.keyDown(key, scan, control, shift);
  }

  @Override
  protected void typed(int codePoint) {
    view.charTyped(codePoint);
  }

  @Override
  protected void escape() {
    view.close();
  }
}
