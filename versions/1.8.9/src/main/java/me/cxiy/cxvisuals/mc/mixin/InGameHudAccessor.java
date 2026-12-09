package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(InGameHud.class)
public interface InGameHudAccessor {
  @Invoker("renderHotbarItem")
  void cxvisuals$renderHotbarItem(int slot, int x, int y, float tickDelta, PlayerEntity player);
}
