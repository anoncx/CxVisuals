package me.cxiy.cxvisuals.mc.mixin;

import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.mc.gui.Backdrop;
import me.cxiy.cxvisuals.mc.modules.hud.Hud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreboardPlayerScore;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.entity.player.PlayerEntity;
import me.cxiy.cxvisuals.mc.modules.animations.Animations;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.Window;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
  private static final float HOTBAR_WIDTH = 182.0F;
  private static final float HOTBAR_REACH = 49.0F;
  private static final int BOSS_BAR_WIDTH = 182;
  private static final int SCOREBOARD_ROWS = 15;
  private static final String PUSH = "Lcom/mojang/blaze3d/platform/GlStateManager;pushMatrix()V";
  private static final String POP = "Lcom/mojang/blaze3d/platform/GlStateManager;popMatrix()V";
  private static final String FILL = "Lnet/minecraft/client/gui/hud/InGameHud;fill(IIIII)V";
  private static final String HOTBAR_ITEM =
      "Lnet/minecraft/client/gui/hud/InGameHud;"
          + "renderHotbarItem(IIIFLnet/minecraft/entity/player/PlayerEntity;)V";
  private static final String TITLE_TEXT =
      "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;FFIZ)I";

  @Shadow @Final private MinecraftClient client;
  @Shadow private int heldItemTooltipFade;
  @Shadow private ItemStack heldItem;
  @Shadow private String overlayMessage;
  @Shadow private String title;
  @Shadow private String subtitle;

  @Unique private int cxvisuals$scoreboardRows;
  @Unique private int cxvisuals$scoreboardFills;
  @Unique private boolean cxvisuals$scoreboardThemed;
  @Unique private boolean cxvisuals$actionBarHidden;
  @Unique private boolean cxvisuals$titleHidden;

  @Inject(method = "render", at = @At("HEAD"))
  private void cxvisuals$backdrop(float tickDelta, CallbackInfo ci) {
    Backdrop.captureIfRequested();
  }

  @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$hotbarBegin(Window window, float tickDelta, CallbackInfo ci) {
    if (cxvisuals$hotbar(window)) {
      ci.cancel();
    }
  }

  @Inject(method = "renderHotbar", at = @At("RETURN"))
  private void cxvisuals$hotbarEnd(Window window, float tickDelta, CallbackInfo ci) {
    Hud.end(Hud.hotbar, Gfx.INSTANCE);
  }

  @Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$barsBegin(Window window, CallbackInfo ci) {
    if (cxvisuals$hotbar(window)) {
      ci.cancel();
    }
  }

  @Inject(method = "renderStatusBars", at = @At("RETURN"))
  private void cxvisuals$barsEnd(Window window, CallbackInfo ci) {
    Hud.end(Hud.hotbar, Gfx.INSTANCE);
  }

  @Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$experienceBegin(Window window, int x, CallbackInfo ci) {
    if (cxvisuals$hotbar(window)) {
      ci.cancel();
    }
  }

  @Inject(method = "renderExperienceBar", at = @At("RETURN"))
  private void cxvisuals$experienceEnd(Window window, int x, CallbackInfo ci) {
    Hud.end(Hud.hotbar, Gfx.INSTANCE);
  }

  private boolean cxvisuals$hotbar(Window window) {
    float width = (float) window.getScaledWidth();
    float height = (float) window.getScaledHeight();
    Hud.hotbar.natural(
        width * 0.5F - HOTBAR_WIDTH * 0.5F, height - HOTBAR_REACH, HOTBAR_WIDTH, HOTBAR_REACH);
    return Hud.begin(Hud.hotbar, Gfx.INSTANCE);
  }

  @Inject(method = "renderScoreboardObjective", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$scoreboardBegin(
      ScoreboardObjective objective, Window window, CallbackInfo ci) {
    Hud.scoreboardStart();
    cxvisuals$scoreboardRows = cxvisuals$rowCount(objective);
    cxvisuals$scoreboardFills = 0;
    cxvisuals$scoreboardThemed = false;
    if (Hud.begin(Hud.scoreboard, Gfx.INSTANCE)) {
      ci.cancel();
    }
  }

  /** Counts the rows vanilla will list for this objective, which skips hidden and extra scores. */
  @Unique
  private static int cxvisuals$rowCount(ScoreboardObjective objective) {
    int rows = 0;
    for (ScoreboardPlayerScore score : objective.getScoreboard().getAllPlayerScores(objective)) {
      String name = score.getPlayerName();
      if (name != null && !name.startsWith("#")) {
        rows++;
      }
    }
    return Math.min(rows, SCOREBOARD_ROWS);
  }

  /**
   * Vanilla fills one strip per row, then the title strip and a rule. The first row strip stands in
   * for the whole panel, since the hook needs the panel before any text is drawn over it.
   */
  @Redirect(method = "renderScoreboardObjective", at = @At(value = "INVOKE", target = FILL))
  private void cxvisuals$scoreboardFill(int x0, int y0, int x1, int y1, int color) {
    if (cxvisuals$scoreboardFills++ == 0) {
      int row = y1 - y0;
      int top = y1 - (cxvisuals$scoreboardRows + 1) * row - 1;
      Hud.scoreboardFill(Gfx.INSTANCE, x0, top, x1, top + row);
      cxvisuals$scoreboardThemed = Hud.scoreboardFill(Gfx.INSTANCE, x0, y0, x1, y1);
    }
    if (!cxvisuals$scoreboardThemed) {
      DrawableHelper.fill(x0, y0, x1, y1, color);
    }
  }

  @Inject(method = "renderScoreboardObjective", at = @At("RETURN"))
  private void cxvisuals$scoreboardEnd(
      ScoreboardObjective objective, Window window, CallbackInfo ci) {
    Hud.end(Hud.scoreboard, Gfx.INSTANCE);
  }

  @Inject(method = "renderHeldItemName", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$itemNameBegin(Window window, CallbackInfo ci) {
    if (heldItemTooltipFade <= 0 || heldItem == null) {
      return;
    }
    int width = client.textRenderer.getStringWidth(heldItem.getCustomName());
    float top =
        (float) window.getScaledHeight()
            - 59.0F
            + (client.interactionManager.hasStatusBars() ? 0.0F : 14.0F);
    Hud.itemName.natural(
        (float) window.getScaledWidth() * 0.5F - width * 0.5F - 2.0F,
        top - 2.0F,
        width + 4.0F,
        13.0F);
    if (Hud.begin(Hud.itemName, Gfx.INSTANCE)) {
      ci.cancel();
    }
  }

  @Inject(method = "renderHeldItemName", at = @At("RETURN"))
  private void cxvisuals$itemNameEnd(Window window, CallbackInfo ci) {
    Hud.end(Hud.itemName, Gfx.INSTANCE);
  }

  @Redirect(
      method = "renderHotbar",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/gui/hud/InGameHud;drawTexture(IIIIII)V",
              ordinal = 1))
  private void cxvisuals$selectorGlide(
      InGameHud hud, int x, int y, int u, int v, int width, int height) {
    GlStateManager.pushMatrix();
    GlStateManager.translate(Animations.selectorShift(), 0.0F, 0.0F);
    hud.drawTexture(x, y, u, v, width, height);
    GlStateManager.popMatrix();
  }

  @Redirect(
      method = "renderHotbar",
      at =
          @At(
              value = "INVOKE",
              target = HOTBAR_ITEM))
  private void cxvisuals$slotBounce(
      InGameHud hud, int slot, int x, int y, float tickDelta, PlayerEntity player) {
    boolean bouncing = Animations.slotBegin(slot, x, y);
    ((InGameHudAccessor) hud).cxvisuals$renderHotbarItem(slot, x, y, tickDelta, player);
    if (bouncing) {
      Animations.slotEnd();
    }
  }

  @Inject(method = "renderBossBar", at = @At("HEAD"), cancellable = true)
  private void cxvisuals$bossBarBegin(CallbackInfo ci) {
    if (BossBar.name == null || BossBar.framesToLive <= 0) {
      return;
    }
    float pad = Hud.CARD_PAD;
    int widest = Math.max(BOSS_BAR_WIDTH, client.textRenderer.getStringWidth(BossBar.name));
    float centre = (float) new Window(client).getScaledWidth() * 0.5F;
    Hud.bossBars.natural(centre - widest * 0.5F - pad, 0.0F, widest + pad * 2.0F, 17.0F + pad);
    if (Hud.begin(Hud.bossBars, Gfx.INSTANCE)) {
      ci.cancel();
      return;
    }
    Hud.bossCard(Gfx.INSTANCE);
  }

  @Inject(method = "renderBossBar", at = @At("RETURN"))
  private void cxvisuals$bossBarEnd(CallbackInfo ci) {
    Hud.end(Hud.bossBars, Gfx.INSTANCE);
  }

  @Redirect(method = "render", at = @At(value = "INVOKE", target = PUSH, ordinal = 0))
  private void cxvisuals$actionBarBegin() {
    GlStateManager.pushMatrix();
    Window window = new Window(client);
    int width = client.textRenderer.getStringWidth(overlayMessage);
    Hud.actionBar.natural(
        (float) window.getScaledWidth() * 0.5F - width * 0.5F - 2.0F,
        (float) window.getScaledHeight() - 74.0F,
        width + 4.0F,
        13.0F);
    cxvisuals$actionBarHidden = Hud.begin(Hud.actionBar, Gfx.INSTANCE);
  }

  @Redirect(method = "render", at = @At(value = "INVOKE", target = POP, ordinal = 0))
  private void cxvisuals$actionBarEnd() {
    Hud.end(Hud.actionBar, Gfx.INSTANCE);
    GlStateManager.popMatrix();
  }

  @Redirect(
      method = "render",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;III)I"))
  private int cxvisuals$actionBarText(
      TextRenderer font, String text, int x, int y, int color) {
    return cxvisuals$actionBarHidden ? 0 : font.draw(text, x, y, color);
  }

  @Redirect(method = "render", at = @At(value = "INVOKE", target = PUSH, ordinal = 1))
  private void cxvisuals$titleBegin() {
    GlStateManager.pushMatrix();
    Window window = new Window(client);
    float centreX = (float) window.getScaledWidth() * 0.5F;
    float centreY = (float) window.getScaledHeight() * 0.5F;
    float width =
        Math.max(
            client.textRenderer.getStringWidth(subtitle) * 4.0F,
            client.textRenderer.getStringWidth(title) * 2.0F);
    Hud.title.natural(
        centreX - Hud.TITLE_WIDTH * 0.5F, centreY - 40.0F, Hud.TITLE_WIDTH, Hud.TITLE_HEIGHT);
    float fit = width <= Hud.TITLE_WIDTH ? 1.0F : Hud.TITLE_WIDTH / width;
    cxvisuals$titleHidden = Hud.begin(Hud.title, Gfx.INSTANCE, fit, centreX, centreY);
  }

  @Redirect(method = "render", at = @At(value = "INVOKE", target = POP, ordinal = 3))
  private void cxvisuals$titleEnd() {
    Hud.end(Hud.title, Gfx.INSTANCE);
    GlStateManager.popMatrix();
  }

  @Redirect(method = "render", at = @At(value = "INVOKE", target = TITLE_TEXT))
  private int cxvisuals$titleText(
      TextRenderer font, String text, float x, float y, int color, boolean shadow) {
    return cxvisuals$titleHidden ? 0 : font.draw(text, x, y, color, shadow);
  }
}
