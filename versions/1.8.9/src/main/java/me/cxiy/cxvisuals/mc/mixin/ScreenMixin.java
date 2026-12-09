package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.menu.MenuInput;
import me.cxiy.cxvisuals.mc.menu.MenuStage;
import me.cxiy.cxvisuals.mc.modules.inventory.Inventory;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
  private static final float NOTCH = 120.0F;

  @Shadow public int width;
  @Shadow public int height;
  @Shadow protected MinecraftClient client;

  @Inject(method = "handleMouse", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$inventoryScroll(CallbackInfo ci) {
    int wheel = Mouse.getEventDWheel();
    if (wheel == 0 || !((Object) this instanceof HandledScreen)) {
      return;
    }
    float x = Mouse.getEventX() * (float) width / client.width;
    float y = height - Mouse.getEventY() * (float) height / client.height - 1.0F;
    if (Inventory.mouseScrolled((HandledScreen) (Object) this, x, y, wheel / NOTCH)) {
      ci.cancel();
    }
  }

  @Inject(method = "handleInput", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$menuInput(CallbackInfo ci) {
    if (MenuInput.handle((Screen) (Object) this)) {
      ci.cancel();
    }
  }

  @Inject(
      method = {"renderBackground()V", "renderBackground(I)V", "renderDirtBackground(I)V"},
      at = @At("HEAD"),
      cancellable = true)
  private void cxvisuals$menuBackdrop(CallbackInfo ci) {
    if (MenuStage.background((Screen) (Object) this)) {
      ci.cancel();
    }
  }
}
