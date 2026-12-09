package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ButtonWidget.class)
public interface ButtonAccessor {
  @Invoker("mouseDragged")
  void cxvisuals$mouseDragged(MinecraftClient client, int mouseX, int mouseY);
}
