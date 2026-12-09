package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.gui.hud.HudEditor;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;

/** The HUD layout editor, drawn over the live world. */
public final class HudEditorScreen extends LegacyScreen {
  private final HudEditor editor;
  private final McCanvas canvas = new McCanvas();
  private float pointerScale = 1.0F;

  public HudEditorScreen(HudEditor editor) {
    ShapePipeline.recheck();
    GlassPipeline.recheck();
    this.editor = editor;
    editor.open();
  }

  public HudEditor editor() {
    return editor;
  }

  public float pointerScale() {
    return pointerScale;
  }

  @Override
  protected void draw(Gfx gfx, float mouseX, float mouseY, float dt) {
    int guiScale = gfx.guiScale();
    float interfaceScale = McCanvas.interfaceScale(gfx.frameHeight());
    pointerScale = guiScale / interfaceScale;
    editor.resize(gfx.frameWidth() / interfaceScale, gfx.frameHeight() / interfaceScale);
    canvas.begin(gfx, interfaceScale, guiScale);
    editor.draw(canvas, mouseX * pointerScale, mouseY * pointerScale, dt);
    canvas.end();
  }

  @Override
  public void tick() {
    if (editor.closed()) {
      client.setScreen(null);
    }
  }

  @Override
  protected void pointerDown(float x, float y, int button) {
    if (button == 0) {
      boolean modified = hasShiftDown() || hasControlDown();
      if (!modified && Hud.click(x, y)) {
        return;
      }
      editor.mouseDown(x * pointerScale, y * pointerScale, modified);
    } else if (button == 1) {
      editor.secondaryDown(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerUp(float x, float y, int button) {
    if (button == 0) {
      editor.mouseUp(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerDrag(float x, float y, int button) {
    if (button == 0) {
      editor.mouseDrag(x * pointerScale, y * pointerScale);
    }
  }

  @Override
  protected void pointerScroll(float x, float y, float amount) {
    editor.scroll(x * pointerScale, y * pointerScale, amount);
  }

  @Override
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    return editor.keyDown(key, shift);
  }
}
