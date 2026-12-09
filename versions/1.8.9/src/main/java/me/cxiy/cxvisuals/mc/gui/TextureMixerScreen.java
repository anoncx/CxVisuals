package me.cxiy.cxvisuals.mc.gui;

import java.util.function.Supplier;
import me.cxiy.cxvisuals.gui.TextureMixerView;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import net.minecraft.client.gui.screen.Screen;

/** The texture mixer studio, drawn with the shared interface code. */
public final class TextureMixerScreen extends LegacyScreen {
  private static final float FROST = 22.0F;
  private static final int OPAQUE = 0xFF000000;

  private final Screen parent;
  private final TextureMixerView view;
  private final Supplier<Theme> theme;
  private final McCanvas canvas = new McCanvas();
  private float pointerScale = 1.0F;

  public TextureMixerScreen(Screen parent, TextureMixerView view, Supplier<Theme> theme) {
    ShapePipeline.recheck();
    GlassPipeline.recheck();
    this.parent = parent;
    this.view = view;
    this.theme = theme;
    view.open();
  }

  public TextureMixerView view() {
    return view;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    if (client.world == null) {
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
    if (view.closed()) {
      client.setScreen(parent);
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    float scaledX = x * pointerScale;
    float scaledY = y * pointerScale;
    if (button == 0 && !view.mouseDown(scaledX, scaledY) && view.outside(scaledX, scaledY)) {
      view.close();
    } else if (button == 1) {
      view.secondaryDown(scaledX, scaledY);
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
    return view.keyDown(key, control, shift);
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
