package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapedRecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShapedRecipeType.class)
public interface ShapedRecipeTypeAccessor {
  @Accessor("width")
  int cxvisuals$width();

  @Accessor("height")
  int cxvisuals$height();

  @Accessor("ingredients")
  ItemStack[] cxvisuals$ingredients();
}
