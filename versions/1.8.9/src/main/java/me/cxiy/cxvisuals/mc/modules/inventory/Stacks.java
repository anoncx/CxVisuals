package me.cxiy.cxvisuals.mc.modules.inventory;

import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.modules.inventory.Handles;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

/** Hands out small integer handles for item stacks so shared GUI code can draw them. */
public final class Stacks {
  public static final int NONE = Handles.NONE;

  private static final String EXACT_PREFIX = "exact:";
  private static final Handles HANDLES = new Handles();
  private static final List<ItemStack> TABLE = new ArrayList<>(4096);

  private Stacks() {}

  /** The name, search text and namespace table behind the item list. */
  public static Handles handles() {
    return HANDLES;
  }

  /** Returns the stack behind a handle, or null for {@link #NONE} and unknown handles. */
  public static ItemStack get(int handle) {
    return handle >= 0 && handle < TABLE.size() ? TABLE.get(handle) : null;
  }

  /** The key one kind of item is stored under: its id, plus its variant when it has one. */
  public static String keyOf(ItemStack stack) {
    String base = Item.REGISTRY.getIdentifier(stack.getItem()).toString();
    if (stack.getItem() == Items.ENCHANTED_BOOK && stack.hasNbt()) {
      return base + "#" + Integer.toHexString(stack.getNbt().hashCode());
    }
    int variant = stack.isDamageable() ? 0 : stack.getData();
    return variant == 0 ? base : base + "@" + variant;
  }

  /** Adds a one-count copy of the stack under the key if unknown; returns the key's handle. */
  public static int register(String key, ItemStack stack) {
    int known = HANDLES.find(key);
    if (known != Handles.NONE) {
      return known;
    }
    ItemStack shown = stack.copy();
    shown.count = 1;
    Identifier id = Item.REGISTRY.getIdentifier(stack.getItem());
    int handle = HANDLES.intern(key, shown.getCustomName(), id.getNamespace(), "");
    TABLE.add(shown);
    return handle;
  }

  /** Returns the handle for this kind of item, ignoring wear, adding it on first sight. */
  public static int ofKind(ItemStack stack) {
    return register(keyOf(stack), stack);
  }

  /** Returns the handle for this exact stack, adding it on first sight; null stacks give NONE. */
  public static int of(ItemStack stack) {
    if (stack == null) {
      return NONE;
    }
    return register(
        EXACT_PREFIX
            + Item.getRawId(stack.getItem())
            + ":"
            + stack.getData()
            + ":"
            + stack.getDamage(),
        stack);
  }
}
