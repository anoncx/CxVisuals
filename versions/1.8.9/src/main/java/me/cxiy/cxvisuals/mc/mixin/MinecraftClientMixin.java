package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.menu.MenuStage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
  @Inject(method = "initializeGame", at = @At("TAIL"))
  private void cxvisuals$started(CallbackInfo ci) {
    CxVisualsClient.started();
  }

  @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
  private Screen cxvisuals$menu(Screen screen) {
    MinecraftClient mc = (MinecraftClient) (Object) this;
    boolean title = screen instanceof TitleScreen || (screen == null && mc.world == null);
    return title && MenuStage.enabled() ? MenuStage.create() : screen;
  }

  @Inject(method = "tick", at = @At("TAIL"))
  private void cxvisuals$tick(CallbackInfo ci) {
    CxVisualsClient.ticked((MinecraftClient) (Object) this);
  }

  @Inject(method = "stop", at = @At("HEAD"))
  private void cxvisuals$stopping(CallbackInfo ci) {
    CxVisualsClient.stopping();
  }
}
