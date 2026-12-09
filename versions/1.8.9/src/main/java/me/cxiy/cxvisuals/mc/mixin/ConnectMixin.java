package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.accounts.Accounts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiplayerScreen.class)
public abstract class ConnectMixin {
  @Inject(
      method = "connect(Lnet/minecraft/client/network/ServerInfo;)V",
      at = @At("HEAD"),
      cancellable = true)
  private void cxvisuals$linkedAccount(ServerInfo server, CallbackInfo ci) {
    if (Accounts.connecting((Screen) (Object) this, MinecraftClient.getInstance(), server)) {
      ci.cancel();
    }
  }
}
