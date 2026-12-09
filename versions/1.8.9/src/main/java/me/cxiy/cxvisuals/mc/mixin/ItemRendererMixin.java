package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.swings.Swings;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
  @Inject(
      method =
          "renderItem(Lnet/minecraft/item/ItemStack;"
              + "Lnet/minecraft/client/render/model/BakedModel;)V",
      at = @At("HEAD"))
  private void cxvisuals$swingLayer(ItemStack stack, BakedModel model, CallbackInfo ci) {
    Swings.layer();
  }
}
