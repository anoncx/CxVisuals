package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.menu.Captions;
import net.minecraft.client.gui.widget.ListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ListWidget.class)
public abstract class ListWidgetMixin {
  @Inject(method = "renderList", at = @At("HEAD"))
  private void cxvisuals$entriesStart(int x, int y, int mouseX, int mouseY, CallbackInfo ci) {
    Captions.pause(true);
  }

  @Inject(method = "renderList", at = @At("RETURN"))
  private void cxvisuals$entriesEnd(int x, int y, int mouseX, int mouseY, CallbackInfo ci) {
    Captions.pause(false);
  }
}
