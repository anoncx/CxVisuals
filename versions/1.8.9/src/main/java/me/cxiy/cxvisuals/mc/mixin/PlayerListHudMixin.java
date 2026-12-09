package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$tabBegin(
      int width, Scoreboard scoreboard, ScoreboardObjective objective, CallbackInfo ci) {
    Hud.tabStart();
    if (Hud.begin(Hud.tabList, Gfx.INSTANCE)) {
      ci.cancel();
    }
  }

  @Inject(method = "render", at = @At("RETURN"))
  private void cxvisuals$tabEnd(
      int width, Scoreboard scoreboard, ScoreboardObjective objective, CallbackInfo ci) {
    Hud.tabEnd();
    Hud.end(Hud.tabList, Gfx.INSTANCE);
  }

  @Redirect(
      method = "render",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/gui/hud/PlayerListHud;fill(IIIII)V"))
  private void cxvisuals$tabFill(int x0, int y0, int x1, int y1, int color) {
    if (!Hud.tabFill(Gfx.INSTANCE, x0, y0, x1, y1, color)) {
      DrawableHelper.fill(x0, y0, x1, y1, color);
    }
  }
}
