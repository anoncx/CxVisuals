package me.cxiy.cxvisuals.mc.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.screen.SoundsScreen$SoundButtonWidget")
public interface SoundSliderAccessor {
  @Accessor("volume")
  float cxvisuals$volume();

  @Accessor("mouseButtonPressed")
  void cxvisuals$pressed(boolean pressed);
}
