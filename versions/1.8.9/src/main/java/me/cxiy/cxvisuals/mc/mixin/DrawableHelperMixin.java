package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.menu.Captions;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DrawableHelper.class)
public abstract class DrawableHelperMixin {
  @Inject(method = "drawCenteredString", at = @At("HEAD"))
  private void cxvisuals$centered(
      TextRenderer font, String text, int x, int y, int color, CallbackInfo ci) {
    if ((Object) this instanceof Screen) {
      Captions.add(text, x, y, true);
    }
  }

  @Inject(
      method = "drawWithShadow(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;III)V",
      at = @At("HEAD"))
  private void cxvisuals$left(
      TextRenderer font, String text, int x, int y, int color, CallbackInfo ci) {
    if ((Object) this instanceof Screen) {
      Captions.add(text, x, y, false);
    }
  }
}
