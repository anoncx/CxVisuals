package me.cxiy.cxvisuals.mc.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.cxiy.cxvisuals.mc.modules.nametags.Nametags;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class ShowNameMixin {
  @ModifyExpressionValue(
      method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/Minecraft;getCameraEntity()Lnet/minecraft/world/entity/Entity;"))
  private Entity cxvisuals$showSelf(Entity camera) {
    return Nametags.showsSelf() ? null : camera;
  }
}
