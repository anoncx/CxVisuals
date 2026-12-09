package me.cxiy.cxvisuals.mc.modules.inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import me.cxiy.cxvisuals.mc.mixin.ShapedRecipeTypeAccessor;
import me.cxiy.cxvisuals.mc.mixin.ShapelessRecipeTypeAccessor;
import me.cxiy.cxvisuals.modules.inventory.Kind;
import me.cxiy.cxvisuals.modules.inventory.Recipe;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.itemgroup.ItemGroup;
import net.minecraft.recipe.RecipeDispatcher;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.ShapedRecipeType;
import net.minecraft.recipe.ShapelessRecipeType;
import net.minecraft.recipe.SmeltingRecipeRegistry;

/** Reads the item list and the crafting and smelting recipes out of the 1.8.9 registries. */
final class VanillaData {
  private static final int OPTION_LIMIT = 32;
  private static final int ANY_VARIANT = 32767;
  private static final int[] NO_OPTIONS = new int[0];
  private static final int SMELT_SECONDS = 10;

  private VanillaData() {}

  /** Lists every creative tab item once, in tab order, registering each in {@link Stacks}. */
  static int[] items() {
    List<ItemStack> stacks = new ArrayList<>(2048);
    for (ItemGroup group : ItemGroup.itemGroups) {
      if (group != ItemGroup.SEARCH && group != ItemGroup.INVENTORY) {
        group.showItems(stacks);
      }
    }
    Set<Integer> order = new LinkedHashSet<>(stacks.size());
    for (ItemStack stack : stacks) {
      order.add(Stacks.ofKind(stack));
    }
    return toArray(order);
  }

  /** Converts the shaped, shapeless and furnace recipes; special recipes are skipped. */
  static List<Recipe> recipes() {
    List<Recipe> out = new ArrayList<>(512);
    int table = Stacks.ofKind(new ItemStack(Blocks.CRAFTING_TABLE));
    for (RecipeType type : RecipeDispatcher.getInstance().getAllRecipes()) {
      Recipe recipe = null;
      if (type instanceof ShapedRecipeType shaped) {
        ShapedRecipeTypeAccessor access = (ShapedRecipeTypeAccessor) shaped;
        recipe =
            grid(
                Kind.CRAFT,
                access.cxvisuals$width(),
                access.cxvisuals$height(),
                Arrays.asList(access.cxvisuals$ingredients()),
                type.getOutput(),
                table,
                "");
      } else if (type instanceof ShapelessRecipeType shapeless) {
        List<ItemStack> parts = ((ShapelessRecipeTypeAccessor) shapeless).cxvisuals$stacks();
        int columns = parts.size() <= 1 ? 1 : parts.size() <= 4 ? 2 : 3;
        int rows = (parts.size() + columns - 1) / columns;
        recipe = grid(Kind.CRAFT, columns, rows, parts, type.getOutput(), table, "Shapeless");
      }
      if (recipe != null) {
        out.add(recipe);
      }
    }
    addSmelting(out);
    return out;
  }

  private static void addSmelting(List<Recipe> out) {
    SmeltingRecipeRegistry smelting = SmeltingRecipeRegistry.getInstance();
    int furnace = Stacks.ofKind(new ItemStack(Blocks.FURNACE));
    for (Map.Entry<ItemStack, ItemStack> entry : smelting.getRecipeMap().entrySet()) {
      float xp = smelting.getXp(entry.getValue());
      String note = SMELT_SECONDS + "s" + (xp > 0.0F ? "  " + trim(xp) + " xp" : "");
      Recipe recipe =
          grid(Kind.SMELT, 1, 1, List.of(entry.getKey()), entry.getValue(), furnace, note);
      if (recipe != null) {
        out.add(recipe);
      }
    }
  }

  private static Recipe grid(
      Kind kind,
      int columns,
      int rows,
      List<ItemStack> slots,
      ItemStack result,
      int station,
      String note) {
    if (result == null || result.getItem() == null) {
      return null;
    }
    int[][] inputs = new int[slots.size()][];
    int[] counts = new int[slots.size()];
    for (int i = 0; i < inputs.length; i++) {
      inputs[i] = options(slots.get(i));
      counts[i] = 1;
    }
    return new Recipe(
        kind, columns, rows, inputs, counts, Stacks.ofKind(result), result.count, station, note);
  }

  private static int[] options(ItemStack slot) {
    if (slot == null || slot.getItem() == null) {
      return NO_OPTIONS;
    }
    if (slot.getData() != ANY_VARIANT) {
      return new int[] {Stacks.ofKind(slot)};
    }
    List<ItemStack> variants = new ArrayList<>();
    Item item = slot.getItem();
    item.appendItemStacks(item, item.getItemGroup(), variants);
    Set<Integer> unique = new LinkedHashSet<>();
    for (ItemStack variant : variants) {
      if (unique.size() < OPTION_LIMIT) {
        unique.add(Stacks.ofKind(variant));
      }
    }
    return unique.isEmpty() ? new int[] {Stacks.ofKind(new ItemStack(item))} : toArray(unique);
  }

  private static int[] toArray(Set<Integer> handles) {
    int[] out = new int[handles.size()];
    int index = 0;
    for (int handle : handles) {
      out[index++] = handle;
    }
    return out;
  }

  private static String trim(float value) {
    return value == (int) value
        ? String.valueOf((int) value)
        : String.format(Locale.ROOT, "%.1f", value);
  }
}
