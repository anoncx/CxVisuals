package me.cxiy.cxvisuals.mc.mixin;

import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapelessRecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShapelessRecipeType.class)
public interface ShapelessRecipeTypeAccessor {
  @Accessor("stacks")
  List<ItemStack> cxvisuals$stacks();
}
