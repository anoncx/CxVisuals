package me.cxiy.cxvisuals.mc.modules.inventory;

import java.util.ArrayList;
import java.util.List;
import me.cxiy.cxvisuals.modules.inventory.Handles;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

public final class Stacks {
  public static final int NONE = Handles.NONE;

  private static final String EXACT_PREFIX = "exact:";
  private static final Handles HANDLES = new Handles();
  private static final List<ItemStack> TABLE = new ArrayList<>(4096);

  private Stacks() {}

  public static Handles handles() {
    return HANDLES;
  }

  public static ItemStack get(int handle) {
    return handle >= 0 && handle < TABLE.size() ? TABLE.get(handle) : null;
  }

  public static String keyOf(ItemStack stack) {
    String base = Item.REGISTRY.getIdentifier(stack.getItem()).toString();
    if (stack.getItem() == Items.ENCHANTED_BOOK && stack.hasNbt()) {
      return base + "#" + Integer.toHexString(stack.getNbt().hashCode());
    }
    int variant = stack.isDamageable() ? 0 : stack.getData();
    return variant == 0 ? base : base + "@" + variant;
  }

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

  public static int ofKind(ItemStack stack) {
    return register(keyOf(stack), stack);
  }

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
