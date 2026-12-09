package me.cxiy.cxvisuals.mc.modules.inventory;

import me.cxiy.cxvisuals.modules.inventory.Kind;
import me.cxiy.cxvisuals.modules.inventory.Recipe;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.LiteralText;

/** Moves a recipe's ingredients from the inventory into the crafting grid with slot clicks. */
final class Filler {
  private static final int RESULT = 0;
  private static final int INVENTORY_GRID = 2;
  private static final int TABLE_GRID = 3;
  private static final int INVENTORY_FIRST = 9;
  private static final int TABLE_FIRST = 10;
  private static final int PICKUP = 0;
  private static final int QUICK_MOVE = 1;

  private Filler() {}

  /** Whether the recipe is a crafting recipe that fits the open handler's grid. */
  static boolean supports(ScreenHandler handler, Recipe recipe) {
    if (recipe.kind() != Kind.CRAFT) {
      return false;
    }
    int grid = gridWidth(handler);
    return grid != 0 && recipe.columns() <= grid && recipe.rows() <= grid;
  }

  private static int gridWidth(ScreenHandler handler) {
    if (handler instanceof PlayerScreenHandler) {
      return INVENTORY_GRID;
    }
    return handler instanceof CraftingScreenHandler ? TABLE_GRID : 0;
  }

  /** Clears the grid and fills it from the inventory, or reports missing ingredients and stops. */
  static void fill(MinecraftClient mc, ScreenHandler handler, Recipe recipe) {
    int grid = gridWidth(handler);
    if (grid == 0 || mc.interactionManager == null || mc.player == null) {
      return;
    }
    int firstInventory = grid == INVENTORY_GRID ? INVENTORY_FIRST : TABLE_FIRST;
    int total = handler.slots.size();
    int[] reserved = new int[total];
    int[] sources = new int[recipe.cells()];
    for (int i = 0; i < sources.length; i++) {
      sources[i] = -1;
      int[] options = recipe.inputs()[i];
      if (options.length == 0) {
        continue;
      }
      for (int s = firstInventory; s < total && sources[i] < 0; s++) {
        ItemStack held = handler.slots.get(s).getStack();
        if (held == null || held.count - reserved[s] <= 0) {
          continue;
        }
        for (int option : options) {
          if (Stacks.keyOf(held).equals(Stacks.keyOf(Stacks.get(option)))) {
            sources[i] = s;
            reserved[s]++;
            break;
          }
        }
      }
      if (sources[i] < 0) {
        mc.player.addMessage(new LiteralText("Missing ingredients"));
        return;
      }
    }
    int first = RESULT + 1;
    for (int s = first; s < first + grid * grid; s++) {
      if (handler.slots.get(s).hasStack()) {
        click(mc, handler, s, 0, QUICK_MOVE);
      }
    }
    for (int i = 0; i < sources.length; i++) {
      if (sources[i] < 0) {
        continue;
      }
      int target = first + (i / recipe.columns()) * grid + (i % recipe.columns());
      click(mc, handler, sources[i], 0, PICKUP);
      click(mc, handler, target, 1, PICKUP);
      click(mc, handler, sources[i], 0, PICKUP);
    }
  }

  private static void click(
      MinecraftClient mc, ScreenHandler handler, int slot, int button, int mode) {
    mc.interactionManager.clickSlot(handler.syncId, slot, button, mode, mc.player);
  }
}
