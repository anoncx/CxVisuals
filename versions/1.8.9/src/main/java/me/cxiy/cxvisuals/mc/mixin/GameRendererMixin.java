package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.mc.menu.MenuStage;
import me.cxiy.cxvisuals.mc.modules.fullbright.Fullbright;
import com.mojang.blaze3d.platform.GlStateManager;
import me.cxiy.cxvisuals.mc.modules.animations.Animations;
import me.cxiy.cxvisuals.mc.modules.idlecamera.CameraHook;
import me.cxiy.cxvisuals.modules.animations.Teleports;
import net.minecraft.client.gui.screen.Screen;
import me.cxiy.cxvisuals.mc.modules.idlecamera.IdleCamera;
import me.cxiy.cxvisuals.mc.modules.motionblur.MotionBlur;
import me.cxiy.cxvisuals.mc.compat.WorldView;
import me.cxiy.cxvisuals.mc.modules.environment.Environment;
import me.cxiy.cxvisuals.mc.modules.avatar.Avatars;
import me.cxiy.cxvisuals.mc.modules.deaths.DeathEffects;
import me.cxiy.cxvisuals.mc.modules.shaders.BorderShaders;
import me.cxiy.cxvisuals.mc.modules.shaders.EntityShaders;
import me.cxiy.cxvisuals.mc.modules.shaders.EntityTrails;
import me.cxiy.cxvisuals.mc.modules.shaders.JumpCircles;
import me.cxiy.cxvisuals.mc.modules.shaders.OutlineShaders;
import me.cxiy.cxvisuals.mc.modules.shaders.SkyShaders;
import me.cxiy.cxvisuals.mc.modules.swings.Swings;
import me.cxiy.cxvisuals.mc.modules.zoom.Zoom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
  @Shadow private int[] lightmapTexturePixels;

  @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
  private void cxvisuals$zoomFov(
      float tickDelta, boolean world, CallbackInfoReturnable<Float> cir) {
    if (world) {
      cir.setReturnValue(Zoom.fov(CameraHook.fov(cir.getReturnValueF())));
    }
  }

  @Inject(method = "render(FJ)V", at = @At("HEAD"))
  private void cxvisuals$cinematic(float tickDelta, long limit, CallbackInfo ci) {
    Animations.frame();
    CameraHook.frame(MinecraftClient.getInstance(), tickDelta);
  }

  @Inject(
      method = "setupCamera",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/render/GameRenderer;transformCamera(F)V"))
  private void cxvisuals$roll(float tickDelta, int pass, CallbackInfo ci) {
    if (CameraHook.roll != 0.0F) {
      GlStateManager.rotate(CameraHook.roll, 0.0F, 0.0F, 1.0F);
    }
  }

  @Inject(method = "setupCamera", at = @At("RETURN"))
  private void cxvisuals$teleportGlide(float tickDelta, int pass, CallbackInfo ci) {
    Swings.view(tickDelta);
    WorldView.capture(tickDelta);
    Teleports teleport = Animations.teleport();
    if (teleport.gliding() && IdleCamera.weight <= 0.0F) {
      GlStateManager.translate(-teleport.offsetX(), -teleport.offsetY(), -teleport.offsetZ());
    }
  }

  @Redirect(
      method = "render(FJ)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(IIF)V"))
  private void cxvisuals$screenOpen(Screen screen, int mouseX, int mouseY, float tickDelta) {
    Animations.screenBegin(screen);
    if (!MenuStage.render(screen, mouseX, mouseY, tickDelta)) {
      screen.render(mouseX, mouseY, tickDelta);
    }
    Avatars.flushPreviews();
    Animations.screenEnd();
  }

  @Inject(
      method = "renderWorld(IFJ)V",
      at =
          @At(
              value = "INVOKE",
              target = "Lcom/mojang/blaze3d/platform/GlStateManager;clear(I)V",
              ordinal = 1))
  private void cxvisuals$motionBlur(int pass, float tickDelta, long limit, CallbackInfo ci) {
    Swings.render();
    SkyShaders.render();
    BorderShaders.render();
    OutlineShaders.render();
    DeathEffects.render();
    EntityShaders.render();
    Environment.render(tickDelta);
    JumpCircles.render(tickDelta);
    EntityTrails.render(tickDelta);
    MotionBlur.apply(tickDelta);
  }

  @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$rain(float tickDelta, CallbackInfo ci) {
    if (Environment.replacesRain()) {
      ci.cancel();
    }
  }

  @Inject(method = "tickRainSplashing", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$splashes(CallbackInfo ci) {
    if (Environment.replacesRain()) {
      ci.cancel();
    }
  }

  @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$noHand(float tickDelta, int pass, CallbackInfo ci) {
    if (IdleCamera.weight > 0.0F) {
      ci.cancel();
    }
  }

  @Redirect(
      method = "renderHand",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/render/item/HeldItemRenderer;renderArmHoldingItem(F)V"))
  private void cxvisuals$handEffect(HeldItemRenderer renderer, float tickDelta) {
    renderer.renderArmHoldingItem(tickDelta);
    EntityShaders.hand(() -> renderer.renderArmHoldingItem(tickDelta));
  }

  @ModifyArg(
      method = "render(FJ)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/entity/player/ClientPlayerEntity;increaseTransforms(FF)V"),
      index = 0)
  private float cxvisuals$zoomTurnX(float amount) {
    return (float) Zoom.turn(amount);
  }

  @ModifyArg(
      method = "render(FJ)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/entity/player/ClientPlayerEntity;increaseTransforms(FF)V"),
      index = 1)
  private float cxvisuals$zoomTurnY(float amount) {
    return (float) Zoom.turn(amount);
  }

  @Redirect(
      method = "render(FJ)V",
      at =
          @At(
              value = "FIELD",
              target = "Lnet/minecraft/client/option/GameOptions;smoothCameraEnabled:Z",
              opcode = Opcodes.GETFIELD))
  private boolean cxvisuals$zoomSmooth(GameOptions options) {
    return options.smoothCameraEnabled || Zoom.smoothTurn();
  }

  @Inject(
      method = "updateLightmap",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/texture/NativeImageBackedTexture;upload()V"))
  private void cxvisuals$fullbright(float tickDelta, CallbackInfo ci) {
    Fullbright.apply(lightmapTexturePixels);
  }
}
