package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.hands.Hands;
import me.cxiy.cxvisuals.mc.modules.swings.Swings;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
  private static final String GL = "Lcom/mojang/blaze3d/platform/GlStateManager;";
  private static final String RENDER_ITEM =
      "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;"
          + "Lnet/minecraft/client/render/model/json/ModelTransformation$Mode;)V";

  @Unique private static float cxvisuals$swing;

  @Inject(
      method = "renderArmHoldingItem",
      at =
          @At(
              value = "INVOKE",
              target = GL + "pushMatrix()V",
              shift = At.Shift.AFTER,
              ordinal = 0))
  private void cxvisuals$handPosition(float tickDelta, CallbackInfo ci) {
    Hands.position();
  }

  @Inject(
      method = "renderArmHoldingItem",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/render/item/HeldItemRenderer;" + RENDER_ITEM))
  private void cxvisuals$heldItem(float tickDelta, CallbackInfo ci) {
    Hands.item();
  }

  @ModifyVariable(
      method = "applyEquipAndSwingOffset",
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0)
  private float cxvisuals$equipDip(float equip) {
    return Hands.equipHeight(equip);
  }

  @Inject(method = "translateSwingProgress", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$noSwingShift(float swing, CallbackInfo ci) {
    if (Hands.replacesSwing()) {
      ci.cancel();
    }
  }

  @ModifyVariable(
      method = "applyEquipAndSwingOffset",
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 1)
  private float cxvisuals$swingValue(float swing) {
    if (Hands.replacesSwing()) {
      cxvisuals$swing = swing;
      return 0.0F;
    }
    return swing;
  }

  @Inject(
      method = "applyEquipAndSwingOffset",
      at = @At(value = "INVOKE", target = GL + "scale(FFF)V"))
  private void cxvisuals$swingAnimation(float equip, float swing, CallbackInfo ci) {
    if (Hands.replacesSwing()) {
      Hands.swing(cxvisuals$swing);
    }
  }

  @Inject(
      method = RENDER_ITEM,
      at = @At("HEAD"))
  private void cxvisuals$swingEnter(
      LivingEntity entity, ItemStack stack, ModelTransformation.Mode mode, CallbackInfo ci) {
    Swings.enter(entity, stack, mode);
  }

  @Inject(
      method = RENDER_ITEM,
      at = @At("RETURN"))
  private void cxvisuals$swingExit(
      LivingEntity entity, ItemStack stack, ModelTransformation.Mode mode, CallbackInfo ci) {
    Swings.exit();
  }
}
