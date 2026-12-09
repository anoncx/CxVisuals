package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import net.minecraft.client.gui.hud.ChatHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
  private static final float CHAT_FLOOR = 40.0F;
  private static final float CHAT_PAD = 12.0F;

  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$chatBegin(int ticks, CallbackInfo ci) {
    if (Hud.feedActive()) {
      ci.cancel();
      return;
    }
    ChatHud chat = (ChatHud) (Object) this;
    Gfx gfx = Gfx.INSTANCE;
    float height = chat.getHeight();
    Hud.chat.natural(
        0.0F, gfx.guiHeight() - CHAT_FLOOR - height, chat.getWidth() + CHAT_PAD, height);
    if (Hud.begin(Hud.chat, gfx)) {
      ci.cancel();
    }
  }

  @Inject(method = "render", at = @At("RETURN"))
  private void cxvisuals$chatEnd(int ticks, CallbackInfo ci) {
    Hud.end(Hud.chat, Gfx.INSTANCE);
  }
}
