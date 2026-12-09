package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.mc.modules.animations.Animations;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import me.cxiy.cxvisuals.mc.modules.idlecamera.IdleCamera;
import me.cxiy.cxvisuals.mc.modules.map.Maps;
import me.cxiy.cxvisuals.mc.modules.nametags.Nametags;
import me.cxiy.cxvisuals.mc.modules.social.FriendsLink;
import me.cxiy.cxvisuals.mc.modules.waypoints.Markers;
import me.cxiy.cxvisuals.mc.modules.zoom.Zoom;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class HudRenderMixin {
  private static final int BAR_COLOR = 0xFF000000;
  private static final McCanvas BARS = new McCanvas();

  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$hudFrame(float tickDelta, CallbackInfo ci) {
    Gfx gfx = Gfx.INSTANCE;
    gfx.begin();
    Maps.frame();
    Nametags.overlay(gfx);
    Markers.overlay(gfx);
    int veil = Animations.veil();
    if (veil != 0) {
      float scale = McCanvas.interfaceScale(gfx.frameHeight());
      BARS.begin(gfx, scale, gfx.guiScale());
      BARS.roundRect(0.0F, 0.0F, gfx.frameWidth() / scale, gfx.frameHeight() / scale, 0.0F, veil);
      BARS.end();
    }
    float amount = IdleCamera.letterboxAmount();
    if (amount > 0.0F) {
      float scale = McCanvas.interfaceScale(gfx.frameHeight());
      float width = gfx.frameWidth() / scale;
      float height = gfx.frameHeight() / scale;
      float bar = Math.max(0.0F, (height - width / IdleCamera.letterboxRatio()) * 0.5F) * amount;
      if (bar > 0.0F) {
        BARS.begin(gfx, scale, gfx.guiScale());
        BARS.roundRect(0.0F, 0.0F, width, bar, 0.0F, BAR_COLOR);
        BARS.roundRect(0.0F, height - bar, width, bar, 0.0F, BAR_COLOR);
        BARS.end();
      }
    }
    if (IdleCamera.hudHidden()) {
      gfx.end();
      ci.cancel();
      return;
    }
    Hud.frame(gfx, tickDelta);
    gfx.end();
  }

  @Inject(method = "render", at = @At("TAIL"))
  private void cxvisuals$hudOverlay(float tickDelta, CallbackInfo ci) {
    Gfx gfx = Gfx.INSTANCE;
    gfx.begin();
    Hud.settle(gfx, null);
    Hud.overlay(gfx);
    FriendsLink.overlay(gfx);
    Zoom.overlay(gfx);
    gfx.end();
  }
}
