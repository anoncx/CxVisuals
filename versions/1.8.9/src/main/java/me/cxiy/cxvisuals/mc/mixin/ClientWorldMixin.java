package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.download.Downloads;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {
  @Inject(method = "handleChunk", at = @At("HEAD"))
  private void cxvisuals$unloading(int x, int z, boolean load, CallbackInfo ci) {
    if (!load) {
      Downloads.unloading((ClientWorld) (Object) this, x, z);
    }
  }
}
