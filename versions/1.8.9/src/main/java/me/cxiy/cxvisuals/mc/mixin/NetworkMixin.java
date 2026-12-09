package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.modules.chat.Chat;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.hud.PingProbe;
import me.cxiy.cxvisuals.mc.modules.hud.Probe;
import me.cxiy.cxvisuals.mc.modules.animations.Animations;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.StatsUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class NetworkMixin {
  @Inject(method = "onWorldTimeUpdate", at = @At("HEAD"))
  private void cxvisuals$serverTime(WorldTimeUpdateS2CPacket packet, CallbackInfo ci) {
    Probe.serverTime(packet.getTime());
  }

  @Inject(method = "onStatsUpdate", at = @At("HEAD"))
  private void cxvisuals$statistics(StatsUpdateS2CPacket packet, CallbackInfo ci) {
    PingProbe.stats();
  }

  @Inject(method = "onChatMessage", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$chat(ChatMessageS2CPacket packet, CallbackInfo ci) {
    if (!MinecraftClient.getInstance().isOnThread()) {
      return;
    }
    boolean system = packet.isNonChat();
    if (Chat.hides(packet.getMessage(), !system)) {
      ci.cancel();
      return;
    }
    Hud.feed(packet.getMessage(), system);
  }

  @Inject(method = "onPlayerPositionLook", at = @At("HEAD"))
  private void cxvisuals$beforeTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.player != null && mc.isOnThread()) {
      Animations.beforeTeleport(mc.player);
    }
  }

  @Inject(method = "onPlayerPositionLook", at = @At("RETURN"))
  private void cxvisuals$afterTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (mc.player != null && mc.isOnThread()) {
      Animations.afterTeleport(mc.player);
    }
  }

  @Inject(method = "onPlayerRespawn", at = @At("HEAD"))
  private void cxvisuals$respawn(PlayerRespawnS2CPacket packet, CallbackInfo ci) {
    if (MinecraftClient.getInstance().isOnThread()) {
      Animations.dimensionChanged();
    }
  }
}
