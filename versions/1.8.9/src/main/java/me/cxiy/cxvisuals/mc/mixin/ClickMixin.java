package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.hud.Probe;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class ClickMixin {
  @Inject(method = "doAttack", at = @At("HEAD"))
  private void cxvisuals$leftClick(CallbackInfo ci) {
    Probe.click(0);
  }

  @Inject(method = "doUse", at = @At("HEAD"))
  private void cxvisuals$rightClick(CallbackInfo ci) {
    Probe.click(1);
  }
}
