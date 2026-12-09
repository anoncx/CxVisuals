package me.cxiy.cxvisuals.mc.gui;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.compat.Keys;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * A screen drawn with the shared interface code: input arrives in unrounded interface units and
 * shared key codes, and drawing happens between {@link Gfx#begin} and {@link Gfx#end}.
 */
public abstract class LegacyScreen extends Screen {
  private static final float MAX_FRAME_SECONDS = 0.1F;
  private static final float NOTCH = 120.0F;

  private long lastNanos;
  private int held = -1;
  private float lastX;
  private float lastY;

  protected abstract void draw(Gfx gfx, float mouseX, float mouseY, float dt);

  protected void pointerDown(float x, float y, int button) {}

  protected void pointerUp(float x, float y, int button) {}

  protected void pointerDrag(float x, float y, int button) {}

  protected void pointerScroll(float x, float y, float amount) {}

  /** Returns true when the key was used. */
  protected boolean keyDown(int key, int scan, boolean control, boolean shift) {
    return false;
  }

  protected void typed(int codePoint) {}

  /** What Escape does when no widget used it. */
  protected void escape() {
    client.setScreen(null);
  }

  @Override
  public void init() {
    Keyboard.enableRepeatEvents(true);
  }

  @Override
  public void removed() {
    Keyboard.enableRepeatEvents(false);
  }

  @Override
  public void render(int mouseX, int mouseY, float tickDelta) {
    long now = System.nanoTime();
    float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, MAX_FRAME_SECONDS);
    lastNanos = now;

    Gfx gfx = Gfx.INSTANCE;
    gfx.begin();
    draw(gfx, unitsX(Mouse.getX()), unitsY(Mouse.getY()), dt);
    gfx.end();
  }

  private float unitsX(int pixel) {
    return pixel * (float) width / client.width;
  }

  private float unitsY(int pixel) {
    return (client.height - pixel - 1) * (float) height / client.height;
  }

  @Override
  public void handleMouse() {
    float x = unitsX(Mouse.getEventX());
    float y = unitsY(Mouse.getEventY());
    int button = Mouse.getEventButton();
    int wheel = Mouse.getEventDWheel();
    if (wheel != 0) {
      pointerScroll(x, y, wheel / NOTCH);
    }
    if (button >= 0) {
      if (Mouse.getEventButtonState()) {
        held = button;
        pointerDown(x, y, button);
      } else {
        if (held == button) {
          held = -1;
        }
        pointerUp(x, y, button);
      }
    } else if (held >= 0 && (x != lastX || y != lastY)) {
      pointerDrag(x, y, held);
    }
    lastX = x;
    lastY = y;
  }

  @Override
  public void handleKeyboard() {
    char character = Keyboard.getEventCharacter();
    int code = Keyboard.getEventKey();
    if (Keyboard.getEventKeyState()) {
      int key = Keys.lib(code);
      boolean control = hasControlDown();
      boolean used = code != Keyboard.KEY_NONE && keyDown(key, code, control, hasShiftDown());
      if (!used && code == Keyboard.KEY_ESCAPE) {
        escape();
      } else if (!control && character >= ' ' && character != 127) {
        typed(character);
      }
    } else if (code == Keyboard.KEY_NONE && character >= ' ') {
      typed(character);
    }
    client.handleKeyInput();
  }

  @Override
  public boolean shouldPauseGame() {
    return false;
  }
}
