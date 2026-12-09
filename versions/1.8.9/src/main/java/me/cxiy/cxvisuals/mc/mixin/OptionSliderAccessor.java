package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.client.gui.widget.OptionSliderWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OptionSliderWidget.class)
public interface OptionSliderAccessor {
  @Accessor("value")
  float cxvisuals$value();
}
