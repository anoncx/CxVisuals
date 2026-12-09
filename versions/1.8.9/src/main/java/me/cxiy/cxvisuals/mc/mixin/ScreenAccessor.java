package me.cxiy.cxvisuals.mc.mixin;

import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Screen.class)
public interface ScreenAccessor {
  @Accessor("buttons")
  List<ButtonWidget> cxvisuals$buttons();

  @Invoker("buttonClicked")
  void cxvisuals$buttonClicked(ButtonWidget button);

  @Invoker("keyPressed")
  void cxvisuals$keyPressed(char character, int key);
}
