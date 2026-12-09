package me.cxiy.cxvisuals.mc.mixin;

import java.util.List;
import me.cxiy.cxvisuals.mc.modules.inventory.Inventory;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.inventory.slot.Slot;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin extends Screen {
  private static final String TOOLTIP =
      "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;"
          + "renderTooltip(Lnet/minecraft/item/ItemStack;II)V";

  @Shadow protected int x;
  @Shadow protected int y;
  @Shadow protected int backgroundWidth;
  @Shadow protected int backgroundHeight;
  @Shadow private Slot focusedSlot;

  @Inject(method = "init", at = @At("TAIL"))
  private void cxvisuals$opened(CallbackInfo ci) {
    Inventory.opened(cxvisuals$self());
  }

  @Inject(method = "removed", at = @At("HEAD"))
  private void cxvisuals$closed(CallbackInfo ci) {
    Inventory.closed();
  }

  @Inject(
      method = "render",
      at =
          @At(
              value = "INVOKE",
              target = "Lcom/mojang/blaze3d/platform/GlStateManager;popMatrix()V",
              shift = At.Shift.AFTER))
  private void cxvisuals$inventory(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
    Inventory.render(
        cxvisuals$self(), mouseX, mouseY, x, y, backgroundWidth, backgroundHeight, focusedSlot);
    List<String> tooltip = Inventory.takeTooltip();
    if (tooltip != null) {
      renderTooltip(tooltip, mouseX, mouseY);
    }
  }

  @Redirect(
      method = "render",
      at =
          @At(
              value = "INVOKE",
              target = TOOLTIP))
  private void cxvisuals$slotTooltip(
      HandledScreen screen, ItemStack stack, int mouseX, int mouseY) {
    if (!Inventory.hidesTooltip(screen)) {
      renderTooltip(stack, mouseX, mouseY);
    }
  }

  @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$inventoryClick(int mouseX, int mouseY, int button, CallbackInfo ci) {
    if (Inventory.mouseClicked(cxvisuals$self(), mouseX, mouseY, button)) {
      ci.cancel();
    }
  }

  @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$inventoryRelease(int mouseX, int mouseY, int button, CallbackInfo ci) {
    if (Inventory.mouseReleased(cxvisuals$self(), mouseX, mouseY)) {
      ci.cancel();
    }
  }

  @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$inventoryDrag(
      int mouseX, int mouseY, int button, long time, CallbackInfo ci) {
    if (Inventory.mouseDragged(cxvisuals$self(), mouseX)) {
      ci.cancel();
    }
  }

  @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$inventoryKey(char character, int code, CallbackInfo ci) {
    if (Inventory.keyPressed(cxvisuals$self(), character, code, focusedSlot)) {
      ci.cancel();
    }
  }

  private HandledScreen cxvisuals$self() {
    return (HandledScreen) (Object) this;
  }
}
