package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.shaders.BorderShaders;
import me.cxiy.cxvisuals.mc.modules.shaders.OutlineShaders;
import me.cxiy.cxvisuals.mc.modules.shaders.SkyShaders;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
  @Inject(method = "renderWorldBorder", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$hideVanillaBorder(Entity entity, float tickDelta, CallbackInfo ci) {
    if (BorderShaders.vanillaShare() < 0.5) {
      ci.cancel();
    }
  }

  @Inject(method = "renderClouds(FI)V", at = @At("HEAD"))
  private void cxvisuals$skyBeforeClouds(float tickDelta, int pass, CallbackInfo ci) {
    SkyShaders.render();
  }

  @Inject(method = "drawBlockOutline", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$hideVanillaOutline(
      PlayerEntity player, BlockHitResult hit, int mode, float tickDelta, CallbackInfo ci) {
    if (OutlineShaders.replaces()) {
      ci.cancel();
    }
  }
}
