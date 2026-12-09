package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.zoom.Zoom;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryMixin {
  @Inject(method = "scrollInHotbar", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$zoomScroll(int direction, CallbackInfo ci) {
    if (Zoom.scroll(direction)) {
      ci.cancel();
    }
  }
}
