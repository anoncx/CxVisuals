package me.cxiy.cxvisuals.mc.compat;

import java.util.HashMap;
import java.util.Map;
import org.lwjgl.input.Keyboard;

/** Translates between LWJGL 2 key codes and the codes the shared code and configs use. */
public final class Keys {
  private static final Map<Integer, Integer> TO_LIB = new HashMap<>();
  private static final Map<Integer, Integer> TO_VANILLA = new HashMap<>();
  private static final int MOUSE_OFFSET = -100;

  static {
    for (char letter = 'A'; letter <= 'Z'; letter++) {
      pair(Keyboard.getKeyIndex(String.valueOf(letter)), letter);
    }
    for (char digit = '0'; digit <= '9'; digit++) {
      pair(Keyboard.getKeyIndex(String.valueOf(digit)), digit);
    }
    for (int i = 1; i <= 12; i++) {
      pair(Keyboard.getKeyIndex("F" + i), 289 + i);
    }
    pair(Keyboard.KEY_SPACE, 32);
    pair(Keyboard.KEY_MINUS, 45);
    pair(Keyboard.KEY_EQUALS, 61);
    pair(Keyboard.KEY_ESCAPE, 256);
    pair(Keyboard.KEY_RETURN, 257);
    pair(Keyboard.KEY_TAB, 258);
    pair(Keyboard.KEY_BACK, 259);
    pair(Keyboard.KEY_INSERT, 260);
    pair(Keyboard.KEY_DELETE, 261);
    pair(Keyboard.KEY_RIGHT, 262);
    pair(Keyboard.KEY_LEFT, 263);
    pair(Keyboard.KEY_DOWN, 264);
    pair(Keyboard.KEY_UP, 265);
    pair(Keyboard.KEY_PRIOR, 266);
    pair(Keyboard.KEY_NEXT, 267);
    pair(Keyboard.KEY_HOME, 268);
    pair(Keyboard.KEY_END, 269);
    pair(Keyboard.KEY_LSHIFT, 340);
    pair(Keyboard.KEY_LCONTROL, 341);
    pair(Keyboard.KEY_LMENU, 342);
    pair(Keyboard.KEY_RSHIFT, 344);
    pair(Keyboard.KEY_RCONTROL, 345);
    pair(Keyboard.KEY_RMENU, 346);
    pair(Keyboard.KEY_SUBTRACT, 333);
    pair(Keyboard.KEY_ADD, 334);
    pair(Keyboard.KEY_NUMPADENTER, 335);
  }

  private Keys() {}

  private static void pair(int vanilla, int lib) {
    TO_LIB.put(vanilla, lib);
    TO_VANILLA.put(lib, vanilla);
  }

  /** The shared code for an LWJGL key; unknown keys are offset so they never collide. */
  public static int lib(int vanilla) {
    if (vanilla == Keyboard.KEY_NONE) {
      return -1;
    }
    Integer lib = TO_LIB.get(vanilla);
    return lib != null ? lib : 1000 + vanilla;
  }

  /** The LWJGL code for a shared key code; mouse buttons stay as the game stores them. */
  public static int vanilla(int lib) {
    if (lib < 0) {
      return lib <= MOUSE_OFFSET ? lib : Keyboard.KEY_NONE;
    }
    Integer vanilla = TO_VANILLA.get(lib);
    if (vanilla != null) {
      return vanilla;
    }
    return lib >= 1000 ? lib - 1000 : Keyboard.KEY_NONE;
  }
}
