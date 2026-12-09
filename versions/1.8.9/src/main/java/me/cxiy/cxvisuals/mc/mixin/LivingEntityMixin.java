package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.hands.Hands;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
  @Inject(method = "getMiningSpeedMultiplier", at = @At("RETURN"), cancellable = true)
  private void cxvisuals$swingSpeed(CallbackInfoReturnable<Integer> cir) {
    if ((Object) this == MinecraftClient.getInstance().player) {
      cir.setReturnValue(Hands.swingDuration(cir.getReturnValueI()));
    }
  }
}
