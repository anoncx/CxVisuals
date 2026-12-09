package me.cxiy.cxvisuals.mc.menu;

import me.cxiy.cxvisuals.mc.compat.Keys;
import me.cxiy.cxvisuals.mc.mixin.ScreenAccessor;
import me.cxiy.cxvisuals.menu.views.Shell;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Routes the mouse and keyboard of a themed vanilla screen to the menu shell. */
public final class MenuInput {
  private static final float NOTCH = 120.0F;
  private static final int PRIMARY = 0;
  private static final int SHIFT = 1;
  private static final int CONTROL = 2;

  private static int held = -1;

  private MenuInput() {}

  /**
   * Drains this tick's input events for a themed screen. Returns false when the screen is not
   * themed and its own input handling should run.
   */
  public static boolean handle(Screen screen) {
    Skins.Skin skin = Skins.of(screen);
    if (skin == null || skin.kind != Skins.Kind.NATIVE) {
      return false;
    }
    Shell shell = MenuStage.shell();
    while (Mouse.isCreated() && Mouse.next()) {
      mouse(screen, shell);
    }
    while (Keyboard.isCreated() && Keyboard.next()) {
      key(screen, shell);
    }
    return true;
  }

  private static void mouse(Screen screen, Shell shell) {
    MinecraftClient client = MinecraftClient.getInstance();
    float scale = Skins.pointerScale();
    float x = Mouse.getEventX() * (float) screen.width / client.width * scale;
    float rows = (client.height - Mouse.getEventY() - 1) * (float) screen.height / client.height;
    float y = rows * scale;
    int button = Mouse.getEventButton();
    int wheel = Mouse.getEventDWheel();
    if (wheel != 0) {
      shell.scroll(x, y, wheel / NOTCH);
    }
    if (button >= 0) {
      if (Mouse.getEventButtonState()) {
        held = button;
        if (button == PRIMARY) {
          shell.mouseDown(x, y);
        }
      } else {
        held = -1;
        if (button == PRIMARY) {
          shell.mouseUp(x, y);
        }
      }
    } else if (held == PRIMARY) {
      shell.mouseDrag(x, y);
    }
  }

  private static void key(Screen screen, Shell shell) {
    char character = Keyboard.getEventCharacter();
    int code = Keyboard.getEventKey();
    if (Keyboard.getEventKeyState()) {
      boolean control = Screen.hasControlDown();
      int mods = (Screen.hasShiftDown() ? SHIFT : 0) | (control ? CONTROL : 0);
      boolean used = code != Keyboard.KEY_NONE && shell.keyDown(Keys.lib(code), code, mods);
      if (!used && code == Keyboard.KEY_ESCAPE) {
        ((ScreenAccessor) screen).cxvisuals$keyPressed(character, code);
      } else if (!control && character >= ' ' && character != 127) {
        shell.charTyped(character);
      }
    } else if (code == Keyboard.KEY_NONE && character >= ' ') {
      shell.charTyped(character);
    }
    MinecraftClient.getInstance().handleKeyInput();
  }
}
