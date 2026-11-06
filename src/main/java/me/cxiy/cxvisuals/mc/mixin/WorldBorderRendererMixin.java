package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.shaders.BorderShaders;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldBorderRenderer.class)
public abstract class WorldBorderRendererMixin {
  @Inject(method = "prepare", at = @At("HEAD"))
  private void cxvisuals$fade(
      WorldBorderRenderState state,
      Vec3 cameraPos,
      double renderDistance,
      double depthFar,
      CallbackInfo ci) {
    state.alpha *= BorderShaders.vanillaShare();
  }
}
