package me.cxiy.cxvisuals.mc.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.mc.modules.avatar.Avatars;
import me.cxiy.cxvisuals.mc.modules.deaths.DeathEffects;
import me.cxiy.cxvisuals.mc.modules.nametags.Nametags;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
  private static final double NAME_RANGE = 64.0;
  private static final double SNEAK_RANGE = 32.0;

  @Shadow
  protected abstract boolean hasLabel(LivingEntity entity);

  @Inject(
      method = "render(Lnet/minecraft/entity/LivingEntity;DDDFF)V",
      at = @At("HEAD"),
      cancellable = true)
  private void cxvisuals$corpse(
      LivingEntity entity, double x, double y, double z, float yaw, float tickDelta,
      CallbackInfo ci) {
    if (DeathEffects.quiet(entity)) {
      ci.cancel();
    }
  }

  @Inject(
      method = "renderModel(Lnet/minecraft/entity/LivingEntity;FFFFFF)V",
      at = @At("HEAD"),
      cancellable = true)
  private void cxvisuals$avatar(
      LivingEntity entity, float f1, float f2, float f3, float f4, float f5, float scale,
      CallbackInfo ci) {
    if (!(entity instanceof PlayerEntity player) || !Avatars.wants(player)) {
      return;
    }
    GlStateManager.translate(0.0F, 1.5078125F, 0.0F);
    GlStateManager.scale(-1.0F, -1.0F, 1.0F);
    GlStateManager.rotate(-180.0F, 0.0F, 1.0F, 0.0F);
    boolean drawn = Avatars.draw(player, WorldView.tickDelta());
    GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
    GlStateManager.scale(-1.0F, -1.0F, 1.0F);
    GlStateManager.translate(0.0F, -1.5078125F, 0.0F);
    if (drawn) {
      ci.cancel();
    }
  }

  @Inject(
      method = "renderFeatures(Lnet/minecraft/entity/LivingEntity;FFFFFFF)V",
      at = @At("HEAD"),
      cancellable = true)
  private void cxvisuals$noFeatures(
      LivingEntity entity, float f1, float f2, float f3, float f4, float f5, float f6, float f7,
      CallbackInfo ci) {
    if (Avatars.replacing()) {
      Avatars.end();
      ci.cancel();
    }
  }

  @Inject(method = "method_10256", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$label(
      LivingEntity entity, double x, double y, double z, CallbackInfo ci) {
    MinecraftClient mc = MinecraftClient.getInstance();
    boolean self =
        entity == mc.player && Nametags.showsSelf() && mc.options.perspective != 0;
    if (!hasLabel(entity) && !self) {
      return;
    }
    double range = entity.isSneaking() ? SNEAK_RANGE : NAME_RANGE;
    if (entity.squaredDistanceTo(mc.getCameraEntity()) >= range * range) {
      return;
    }
    if (Nametags.capture(entity, entity.getName().asFormattedString(), x, y, z)) {
      ci.cancel();
    }
  }
}
