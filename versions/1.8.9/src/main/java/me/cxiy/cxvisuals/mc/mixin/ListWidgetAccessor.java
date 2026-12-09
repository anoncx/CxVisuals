package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.client.gui.widget.ListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ListWidget.class)
public interface ListWidgetAccessor {
  @Invoker("getEntryCount")
  int cxvisuals$entryCount();

  @Invoker("isEntrySelected")
  boolean cxvisuals$selected(int index);

  @Invoker("selectEntry")
  void cxvisuals$select(int index, boolean doubleClick, int mouseX, int mouseY);
}
