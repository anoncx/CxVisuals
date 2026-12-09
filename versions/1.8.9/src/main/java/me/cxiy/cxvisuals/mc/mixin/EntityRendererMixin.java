package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.nametags.Nametags;
import me.cxiy.cxvisuals.mc.modules.shaders.EntityShaders;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
  @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$label(
      Entity entity, String name, double x, double y, double z, int maxDistance, CallbackInfo ci) {
    if (EntityShaders.masking()) {
      ci.cancel();
      return;
    }
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.getCameraEntity() == null
        || entity.squaredDistanceTo(mc.getCameraEntity()) > maxDistance * maxDistance) {
      return;
    }
    if (Nametags.capture(entity, name, x, y, z)) {
      ci.cancel();
    }
  }
}
