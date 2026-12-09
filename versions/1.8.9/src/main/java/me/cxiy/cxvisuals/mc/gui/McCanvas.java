package me.cxiy.cxvisuals.mc.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.Arrays;
import me.cxiy.cxvisuals.gui.Canvas;
import me.cxiy.cxvisuals.gui.FontStyle;
import me.cxiy.cxvisuals.gui.Hsv;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.gui.TileSheet;
import me.cxiy.cxvisuals.gui.map.ChartBatch;
import me.cxiy.cxvisuals.gui.spatial.Warp;
import me.cxiy.cxvisuals.gui.text.FontFace;
import me.cxiy.cxvisuals.gui.text.TextEngine;
import me.cxiy.cxvisuals.gui.text.TextRun;
import me.cxiy.cxvisuals.legacy.gpu.Gfx;
import me.cxiy.cxvisuals.legacy.gpu.ScreenRectangle;
import me.cxiy.cxvisuals.legacy.gpu.TextureSetup;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.modules.inventory.Stacks;
import me.cxiy.cxvisuals.modules.map.MapAtlas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.SurvivalInventoryScreen;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.lwjgl.input.Mouse;

public final class McCanvas implements Canvas {
  private static final float HUE_BAR = -3.0F;
  private static final float COLOUR_FIELD = -1.0F;
  private static final String FONT_PATH = "/assets/cxvisuals/font/";
  private static final TextEngine ENGINE =
      new TextEngine(file -> McCanvas.class.getResourceAsStream(FONT_PATH + file));
  private static final FontTextures TEXTURES = new FontTextures();
  private static final FaceTextures FACES = new FaceTextures();
  private static final IconTextures ICONS = new IconTextures();
  private static final MobFaces MOBS = new MobFaces();
  private static final TileTextures TILES = new TileTextures();
  private static final MapTextures MAPS = new MapTextures();
  private static final ChatLines CHAT = new ChatLines();
  private static final FontStyle[] FONTS = FontStyle.values();
  private static ItemStack[] held;
  private static final float ITEM_FADE_FLOOR = 0.05F;
  private static final int DISSOLVE_NEST = 8;
  private static final float DISSOLVE_MIN = 0.001F;
  private static final float[] FLAT = {1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F};
  private static final float[] SCALES = {1.0F, 1.5F, 2.0F};
  private static final int STACK = 16;
  private static final float ITEM_EDGE = 1.0F;
  private static final float EDGE_PAD = 1.0F;
  private static final float CURVE_PAD = 1.5F;
  private static final float MITER_REACH = 2.2F;
  private static final float LINE_EXTRA = 3.0F;
  private static final float GLASS_BLUR = 7.0F;
  private static final float GLASS_FALLBACK_TINT = 0.72F;
  private static final float ITEM_SIZE = 16.0F;
  private static final float NAME_SCALE = 1.3F;
  private static final float NAME_LINE = 8.0F;
  private static final Matrix3x2f SLANT = new Matrix3x2f(1.0F, 0.0F, -0.2F, 1.0F, 0.0F, 0.0F);
  private static final float SLANT_REACH = 4.0F;
  private static final float RULE = 1.0F;
  private static final float UNDERLINE_DROP = 1.5F;
  private static final float STRIKE_RISE = 0.42F;
  private static final long SCRAMBLE_NANOS = 50_000_000L;
  private static final String[] SCRAMBLE =
      singles("ABCDEFGHJKLMNOPQRSTUVWXYZabcdefghkmnopqrstuvwxyz0123456789#$%&?@");

  private static final float PREVIEW_SCALE = 0.43F;
  private static final float PREVIEW_LIFT = 0.0625F;
  private static float glassBlur = GLASS_BLUR;
  private static ItemStack[] items;

  private final float[] baselines = new float[FONTS.length];
  private final float[] alphas = new float[STACK];
  private final int[] contrasts = new int[STACK];
  private final ScreenRectangle[] clips = new ScreenRectangle[STACK];
  private final float[] cuts = new float[STACK * 4];
  private final float[] layers = new float[STACK];
  private final Warp warp = new Warp();
  private boolean tilting;
  private boolean dissolving;
  private int dissolveDepth;
  private final boolean[] dissolveFallback = new boolean[DISSOLVE_NEST];
  private int layerDepth;
  private float height;
  private float unit = 1.0F;
  private float centreX;
  private float centreY;

  private Gfx graphics;
  private Matrix3x2fStack pose;
  private Matrix3x2f snapshot;
  private float uiScale = 1.0F;
  private float alpha = 1.0F;
  private int alphaDepth;
  private int clipDepth;
  private boolean shapes;
  private boolean adaptive;
  private boolean behindResolved;
  private static final int LARGEST_PREVIEW = 1024;
  private static final float SUPERSAMPLE = 1.5F;
  private static ModelPreviews previews;
  private int behindView;
  private ScreenRectangle screen;
  private int contrastDepth;

  private static String[] singles(String pool) {
    String[] out = new String[pool.length()];
    for (int i = 0; i < out.length; i++) {
      out[i] = String.valueOf(pool.charAt(i));
    }
    return out;
  }

  static FontTextures fontTextures() {
    return TEXTURES;
  }

  public McCanvas() {
    for (int i = 0; i < FONTS.length; i++) {
      baselines[i] = (FONTS[i].size + LINE_EXTRA + ENGINE.face(FONTS[i]).capHeight()) * 0.5F;
    }
  }

  public static void prewarm() {
    try {
      for (FontStyle style : FONTS) {
        ENGINE.face(style);
      }
    } catch (RuntimeException e) {
      CxVisualsClient.LOG.error("Settings window resources failed to load", e);
    }
  }

  /** Marks whether the HUD can take clicks this frame; 1.8.9 has no clickable chat lines. */
  public static void interactive(boolean on) {}

  public static void chat(int messageId, Text message) {
    CHAT.put(messageId, message);
  }

  public static TextEngine engine() {
    return ENGINE;
  }

  /** The GL texture holding the distance-field glyphs of one atlas page. */
  public static int fontTexture(int page) {
    return TEXTURES.setup(page).textures()[0].id();
  }

  public static void syncFonts() {
    TEXTURES.sync(ENGINE.atlas());
  }

  public static void glassBlur(float units) {
    glassBlur = units > 0.0F ? units : GLASS_BLUR;
  }

  public static void items(ItemStack[] source) {
    items = source;
  }

  public static float interfaceScale(int windowHeight) {
    if (windowHeight >= 1300) {
      return SCALES[2];
    }
    return windowHeight >= 900 ? SCALES[1] : SCALES[0];
  }

  public void begin(Gfx target, float interfaceScale, int guiScale) {
    graphics = target;
    pose = target.pose();
    target.beforeDraw(McCanvas::syncFonts);
    shapes = ShapePipeline.usable();
    adaptive = shapes && TextPipeline.usable();
    contrastDepth = 0;
    uiScale = interfaceScale;
    alpha = 1.0F;
    alphaDepth = 0;
    clipDepth = 0;
    behindResolved = false;
    if (screen == null
        || screen.width() != target.guiWidth()
        || screen.height() != target.guiHeight()) {
      screen = new ScreenRectangle(0, 0, target.guiWidth(), target.guiHeight());
    }
    unit = uiScale / guiScale;
    centreX = target.guiWidth() * 0.5F;
    centreY = target.guiHeight() * 0.5F;
    tilting = false;
    dissolving = false;
    dissolveDepth = 0;
    layerDepth = 0;
    height = 0.0F;
    pose.pushMatrix();
    pose.scale(unit, unit);
    snapshot = null;
  }

  public void end() {
    while (clipDepth > 0) {
      popClip();
    }
    flatten();
    if (dissolving) {
      dissolving = false;
      GuiTilt.end(graphics);
    }
    pose.popMatrix();
    graphics.flush();
    graphics = null;
    pose = null;
    snapshot = null;
  }

  private Matrix3x2f pose() {
    if (snapshot == null) {
      snapshot = new Matrix3x2f(pose);
    }
    return snapshot;
  }

  private int tint(int argb) {
    if (alpha >= 1.0F) {
      return argb;
    }
    int a = Math.round((argb >>> 24) * alpha);
    return (a << 24) | (argb & 0x00FFFFFF);
  }

  private float depth() {
    return tilting ? height : 0.0F;
  }

  private void flatten() {
    if (tilting) {
      tilting = false;
      GuiTilt.end(graphics);
    }
  }

  private void project(Matrix3x2f matrix, float x, float y) {
    warp.map(
        matrix.m00() * x + matrix.m10() * y + matrix.m20(),
        matrix.m01() * x + matrix.m11() * y + matrix.m21(),
        height);
  }

  private ScreenRectangle bounds(
      Matrix3x2f matrix, float left, float top, float right, float bottom) {
    int x0 = (int) Math.floor(left);
    int y0 = (int) Math.floor(top);
    int x1 = (int) Math.ceil(right);
    int y1 = (int) Math.ceil(bottom);
    ScreenRectangle rectangle =
        new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(matrix);
    return clipDepth > 0 ? clips[clipDepth - 1].intersection(rectangle) : rectangle;
  }

  private void shape(
      float x,
      float y,
      float w,
      float h,
      float radius,
      float softness,
      float border,
      float fade,
      float pad,
      int argb,
      int bottomArgb) {
    int color = tint(argb);
    int colorBottom = tint(bottomArgb);
    if (((color | colorBottom) >>> 24) == 0 || w <= 0.0F || h <= 0.0F) {
      return;
    }
    if (!shapes) {
      return;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x - pad, y - pad, x + w + pad, y + h + pad);
    if (bounds == null) {
      return;
    }
    float halfWidth = w * 0.5F;
    float halfHeight = h * 0.5F;
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    graphics.submit(
        new ShapeRenderState(
            matrix,
            x + halfWidth,
            y + halfHeight,
            halfWidth,
            halfHeight,
            pad,
            radius,
            softness,
            border,
            fade,
            color,
            colorBottom,
            scissor,
            bounds,
            depth(),
            cut(matrix)));
  }

  @Override
  public void roundRect(float x, float y, float w, float h, float radius, int argb) {
    shape(x, y, w, h, radius, 0.0F, 0.0F, 0.0F, EDGE_PAD, argb, argb);
  }

  @Override
  public void spectrum(float x, float y, float w, float h, float radius, float hue) {
    int pure = hue < 0.0F ? 0xFFFFFFFF : Hsv.argb(hue, 1.0F, 1.0F);
    shape(
        x, y, w, h, radius, 0.0F, hue < 0.0F ? HUE_BAR : COLOUR_FIELD, 0.0F, EDGE_PAD, pure, pure);
  }

  @Override
  public void roundRectGradient(
      float x, float y, float w, float h, float radius, int topArgb, int bottomArgb) {
    shape(x, y, w, h, radius, 0.0F, 0.0F, 0.0F, EDGE_PAD, topArgb, bottomArgb);
  }

  @Override
  public void rim(
      float x, float y, float w, float h, float radius, float width, float fade, int argb) {
    if (shapes) {
      shape(x, y, w, h, radius, 0.0F, width, fade, EDGE_PAD, argb, argb);
    }
  }

  @Override
  public void glass(float x, float y, float w, float h, float radius, int tintArgb) {
    TextureSetup backdrop = shapes && GlassPipeline.usable() ? Backdrop.request() : null;
    if (backdrop == null) {
      int alpha = Math.max(tintArgb >>> 24, Math.round(255.0F * GLASS_FALLBACK_TINT));
      roundRect(x, y, w, h, radius, (alpha << 24) | (tintArgb & 0x00FFFFFF));
      return;
    }
    if (alpha <= 0.002F || w <= 0.0F || h <= 0.0F) {
      return;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds =
        bounds(matrix, x - EDGE_PAD, y - EDGE_PAD, x + w + EDGE_PAD, y + h + EDGE_PAD);
    if (bounds == null) {
      return;
    }
    float halfWidth = w * 0.5F;
    float halfHeight = h * 0.5F;
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    graphics.submit(
        new GlassRenderState(
            matrix,
            x + halfWidth,
            y + halfHeight,
            halfWidth,
            halfHeight,
            radius,
            glassBlur,
            alpha,
            tintArgb,
            backdrop,
            scissor,
            bounds,
            depth(),
            cut(matrix)));
  }

  @Override
  public void roundRectBorder(
      float x, float y, float w, float h, float radius, float borderWidth, int argb) {
    shape(x, y, w, h, radius, 0.0F, borderWidth, 0.0F, EDGE_PAD, argb, argb);
  }

  @Override
  public void shadow(
      float x, float y, float w, float h, float radius, float blur, float offsetY, int argb) {
    shape(x, y + offsetY, w, h, radius, blur, 0.0F, 0.0F, blur, argb, argb);
  }

  @Override
  public void text(FontStyle style, String text, float x, float y, int argb) {
    if (text.indexOf(StyledText.MARK) >= 0) {
      styled(style, StyledText.of(text), x, y, argb);
      return;
    }
    int color = tint(argb);
    if ((color >>> 24) < 4) {
      return;
    }
    float originX = Math.round(x * uiScale) / uiScale;
    float originY = Math.round((y + baselines[style.ordinal()]) * uiScale) / uiScale;
    glyphs(ENGINE.face(style).layout(text, uiScale), pose(), originX, originY, 0.0F, color, true);
  }

  private void glyphs(
      TextRun run,
      Matrix3x2f matrix,
      float originX,
      float originY,
      float reach,
      int color,
      boolean contrast) {
    if (run.isEmpty()) {
      return;
    }
    ScreenRectangle bounds =
        bounds(
            matrix,
            originX + run.minX - 1.0F,
            originY + run.minY - 1.0F,
            originX + run.maxX + 1.0F + reach,
            originY + run.maxY + 1.0F);
    if (bounds == null) {
      return;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int behind = contrast && contrastDepth > 0 && adaptive ? behind() : 0;
    int plate = behind == 0 ? 0 : contrasts[contrastDepth - 1];
    for (int page = run.firstPage; page <= run.lastPage; page++) {
      TextureSetup setup = behind == 0 ? TEXTURES.setup(page) : TEXTURES.paired(page, behind);
      graphics.submit(
          new TextRenderState(
              matrix,
              run,
              page,
              originX,
              originY,
              uiScale,
              color,
              behind != 0,
              plate,
              setup,
              scissor,
              bounds,
              depth(),
              cut(matrix)));
    }
  }

  @Override
  public float styledWidth(FontStyle style, StyledText text) {
    float width = 0.0F;
    for (int i = 0; i < text.count; i++) {
      width += face(style, text.flags[i]).width(text.parts[i]);
    }
    return width;
  }

  @Override
  public void styled(FontStyle style, StyledText text, float x, float y, int argb) {
    if ((tint(argb) >>> 24) < 4) {
      return;
    }
    float pixel = 1.0F / uiScale;
    float originY = Math.round((y + baselines[style.ordinal()]) * uiScale) / uiScale;
    float cursor = x;
    for (int i = 0; i < text.count; i++) {
      int flags = text.flags[i];
      String part = text.parts[i];
      boolean inherit = text.colors[i] == 0;
      int ink = inherit ? argb : (argb & 0xFF000000) | (text.colors[i] & 0x00FFFFFF);
      int color = tint(ink);
      FontFace face = face(style, flags);
      float width = face.width(part);
      float originX = Math.round(cursor * uiScale) / uiScale;
      boolean slanted = (flags & StyledText.ITALIC) != 0;
      Matrix3x2f matrix =
          slanted
              ? new Matrix3x2f(pose)
                  .translate(originX, originY)
                  .mul(SLANT)
                  .translate(-originX, -originY)
              : pose();
      float reach = slanted ? SLANT_REACH : 0.0F;
      if ((flags & StyledText.OBFUSCATED) != 0) {
        int length = part.length();
        float slot = width / length;
        int beat = (int) (System.nanoTime() / SCRAMBLE_NANOS);
        for (int k = 0; k < length; k++) {
          if (part.charAt(k) == ' ') {
            continue;
          }
          int mix = (k + 1) * 0x9E3779B1 ^ beat * 0x85EBCA6B;
          mix = (mix ^ (mix >>> 15)) * 0x2C1B3C6D;
          String glyph = SCRAMBLE[((mix ^ (mix >>> 12)) >>> 1) % SCRAMBLE.length];
          float left =
              Math.round((cursor + k * slot + (slot - face.width(glyph)) * 0.5F) * uiScale)
                  / uiScale;
          glyphs(face.layout(glyph, uiScale), matrix, left, originY, reach, color, inherit);
        }
      } else {
        TextRun run = face.layout(part, uiScale);
        glyphs(run, matrix, originX, originY, reach, color, inherit);
        if ((flags & StyledText.BOLD) != 0 && face == ENGINE.face(style)) {
          glyphs(run, matrix, originX + pixel, originY, reach, color, inherit);
        }
      }
      if ((flags & StyledText.UNDERLINE) != 0) {
        roundRect(cursor, originY + UNDERLINE_DROP, width, RULE, 0.0F, ink);
      }
      if ((flags & StyledText.STRIKE) != 0) {
        roundRect(cursor, originY - face.capHeight() * STRIKE_RISE, width, RULE, 0.0F, ink);
      }
      cursor += width;
    }
  }

  private static FontFace face(FontStyle style, int flags) {
    return (flags & StyledText.BOLD) != 0 ? ENGINE.bold(style) : ENGINE.face(style);
  }

  private int behind() {
    if (!behindResolved) {
      behindResolved = true;
      behindView = Backdrop.request(false) != null ? Backdrop.texture() : 0;
    }
    return behindView;
  }

  private float nameScale() {
    return Math.max(1.0F, Math.round(NAME_SCALE * uiScale)) / uiScale;
  }

  @Override
  public float nameWidth(int entityId) {
    Text label = FACES.label(entityId);
    if (label == null) {
      return -1.0F;
    }
    return MinecraftClient.getInstance().textRenderer.getStringWidth(label.asFormattedString())
        * nameScale();
  }

  @Override
  public String clipboardText() {
    return Screen.getClipboard();
  }

  @Override
  public void clipboardText(String text) {
    Screen.setClipboard(text);
  }

  @Override
  public boolean name(int entityId, float x, float y, float height) {
    Text label = FACES.label(entityId);
    if (label == null) {
      return false;
    }
    vanillaText(label.asFormattedString(), x, y, height, 0x00FFFFFF);
    return true;
  }

  private void vanillaText(String text, float x, float y, float height, int rgb) {
    int opacity = Math.round(255.0F * Math.min(1.0F, alpha));
    if (opacity < 8) {
      return;
    }
    float scale = nameScale();
    pose.pushMatrix();
    pose.translate(x, y + (height - NAME_LINE * scale) * 0.5F);
    pose.scale(scale, scale);
    graphics.vanilla(
        () -> {
          GlStateManager.enableBlend();
          GlStateManager.enableTexture();
          MinecraftClient.getInstance()
              .textRenderer
              .drawWithShadow(text, 0.0F, 0.0F, (opacity << 24) | rgb);
        });
    pose.popMatrix();
  }

  @Override
  public boolean face(int entityId, float x, float y, float size, float radius) {
    if (!shapes || alpha <= 0.002F || !FacePipeline.usable()) {
      return false;
    }
    TextureSetup setup = FACES.setup(entityId);
    if (setup == null) {
      return false;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x, y, x + size, y + size);
    if (bounds == null) {
      return true;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color = (Math.round(255.0F * Math.min(1.0F, alpha)) << 24) | 0x00FFFFFF;
    graphics.submit(
        new FaceRenderState(
            matrix,
            x,
            y,
            size,
            radius,
            color,
            FacePipeline.FACE,
            setup,
            scissor,
            bounds,
            depth(),
            cut(matrix)));
    return true;
  }

  @Override
  public boolean mobFace(int entityId, float x, float y, float size, float radius, int backing) {
    if (!shapes || alpha <= 0.002F || !FacePipeline.usable()) {
      return false;
    }
    MobFaces.Face face = MOBS.face(entityId);
    if (face == null) {
      return false;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x, y, x + size, y + size);
    if (bounds == null) {
      return true;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color = (Math.round(255.0F * Math.min(1.0F, alpha)) << 24) | (backing & 0x00FFFFFF);
    graphics.submit(
        new MobFaceRenderState(
            matrix,
            x,
            y,
            size,
            radius,
            face.u0(),
            face.v0(),
            face.u1(),
            face.v1(),
            color,
            FacePipeline.MOB,
            face.setup(),
            scissor,
            bounds,
            depth()));
    return true;
  }

  /** Frees the textures behind every icon drawn so far; call on the render thread. */
  public static void releaseIcons() {
    ICONS.clear();
  }

  @Override
  public boolean icon(byte[] png, float x, float y, float size, float radius) {
    if (!shapes || alpha <= 0.002F || png == null || !FacePipeline.usable()) {
      return false;
    }
    TextureSetup setup = ICONS.setup(png);
    if (setup == null) {
      return false;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x, y, x + size, y + size);
    if (bounds == null) {
      return true;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color = (Math.round(255.0F * Math.min(1.0F, alpha)) << 24) | 0x00FFFFFF;
    graphics.submit(
        new FaceRenderState(
            matrix,
            x,
            y,
            size,
            radius,
            color,
            FacePipeline.ICON,
            setup,
            scissor,
            bounds,
            depth(),
            cut(matrix)));
    return true;
  }

  @Override
  public boolean tile(TileSheet sheet, int cell, float x, float y, float w, float h, float radius) {
    if (!shapes || alpha <= 0.002F || cell < 0 || !TilePipeline.usable()) {
      return false;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x, y, x + w, y + h);
    if (bounds == null) {
      return true;
    }
    TextureSetup setup = TILES.setup(sheet);
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color = (Math.round(255.0F * Math.min(1.0F, alpha)) << 24) | 0x00FFFFFF;
    int grid = (sheet.width() / sheet.edge()) | ((sheet.height() / sheet.edge()) << 8);
    graphics.submit(
        new TileRenderState(
            matrix,
            x,
            y,
            w,
            h,
            radius,
            cell,
            grid,
            color,
            TilePipeline.TILE,
            setup,
            scissor,
            bounds,
            depth(),
            cut(matrix)));
    return true;
  }

  @Override
  public boolean chart(ChartBatch batch) {
    if (!shapes || alpha <= 0.002F || batch.count == 0 || !MapPipeline.usable()) {
      return false;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds =
        bounds(matrix, batch.left, batch.top, batch.left + batch.width, batch.top + batch.height);
    if (bounds == null) {
      return true;
    }
    TextureSetup setup = MAPS.setup(batch.atlas);
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color =
        (Math.round(255.0F * Math.min(1.0F, alpha * batch.alpha)) << 24) | (batch.fog & 0xFFFFFF);
    graphics.submit(
        ChartRenderState.of(
            matrix, batch, color, MapPipeline.MAP, setup, scissor, bounds, depth()));
    return true;
  }

  /** Uploads any queued map tiles ahead of the first minimap draw. */
  public static void prepareMap(MapAtlas atlas) {
    MAPS.setup(atlas);
  }

  /** Frees the map textures of an atlas that is no longer shown. */
  public static void releaseMap(MapAtlas atlas) {
    MAPS.release(atlas);
  }

  @Override
  public int styleKey() {
    return Float.floatToIntBits(nameScale());
  }

  @Override
  public int lines(int messageId, float width) {
    return CHAT.split(messageId, Math.max(1, (int) (width / nameScale())));
  }

  @Override
  public boolean line(int messageId, int index, float x, float y, float height, int argb) {
    String text = CHAT.line(messageId, index);
    if (text == null) {
      return false;
    }
    vanillaText(text, x, y, height, argb & 0x00FFFFFF);
    return true;
  }

  @Override
  public void pushContrast(int plateArgb) {
    contrasts[contrastDepth++] = plateArgb;
  }

  @Override
  public void popContrast() {
    contrastDepth--;
  }

  @Override
  public float textWidth(FontStyle style, String text) {
    if (text.indexOf(StyledText.MARK) >= 0) {
      return styledWidth(style, StyledText.of(text));
    }
    return ENGINE.face(style).width(text);
  }

  @Override
  public float lineHeight(FontStyle style) {
    return style.size + LINE_EXTRA;
  }

  @Override
  public void pushClip(float x, float y, float w, float h) {
    int left = (int) Math.floor(x);
    int top = (int) Math.floor(y);
    int right = (int) Math.ceil(x + w);
    int bottom = (int) Math.ceil(y + h);
    ScreenRectangle rectangle =
        tilting
            ? enclosing(left, top, right, bottom)
            : new ScreenRectangle(left, top, right - left, bottom - top)
                .transformAxisAligned(pose());
    ScreenRectangle merged =
        (clipDepth > 0 ? clips[clipDepth - 1] : screen).intersection(rectangle);
    Matrix3x2f matrix = pose();
    int slot = clipDepth * 4;
    cuts[slot] = matrix.m00() * x + matrix.m20();
    cuts[slot + 1] = matrix.m11() * y + matrix.m21();
    cuts[slot + 2] = matrix.m00() * (x + w) + matrix.m20();
    cuts[slot + 3] = matrix.m11() * (y + h) + matrix.m21();
    if (clipDepth > 0) {
      cuts[slot] = Math.max(cuts[slot], cuts[slot - 4]);
      cuts[slot + 1] = Math.max(cuts[slot + 1], cuts[slot - 3]);
      cuts[slot + 2] = Math.min(cuts[slot + 2], cuts[slot - 2]);
      cuts[slot + 3] = Math.min(cuts[slot + 3], cuts[slot - 1]);
    }
    clips[clipDepth++] = merged == null ? ScreenRectangle.empty() : merged;
  }

  private Cut cut(Matrix3x2f matrix) {
    if (!tilting || clipDepth == 0) {
      return Cut.NONE;
    }
    int slot = (clipDepth - 1) * 4;
    return Cut.of(
        matrix,
        cuts[slot],
        cuts[slot + 1],
        Math.max(cuts[slot], cuts[slot + 2]),
        Math.max(cuts[slot + 1], cuts[slot + 3]));
  }

  private ScreenRectangle enclosing(float left, float top, float right, float bottom) {
    Matrix3x2f matrix = pose();
    project(matrix, left, top);
    float minX = warp.x();
    float maxX = minX;
    float minY = warp.y();
    float maxY = minY;
    for (int corner = 1; corner < 4; corner++) {
      project(matrix, (corner & 1) == 0 ? left : right, corner < 2 ? top : bottom);
      minX = Math.min(minX, warp.x());
      maxX = Math.max(maxX, warp.x());
      minY = Math.min(minY, warp.y());
      maxY = Math.max(maxY, warp.y());
    }
    int x0 = (int) Math.floor(minX) - 1;
    int y0 = (int) Math.floor(minY) - 1;
    return new ScreenRectangle(
        x0, y0, (int) Math.ceil(maxX) + 1 - x0, (int) Math.ceil(maxY) + 1 - y0);
  }

  @Override
  public void popClip() {
    clips[--clipDepth] = null;
  }

  @Override
  public void pushTransform(float scale, float pivotX, float pivotY) {
    pose.pushMatrix();
    pose.translate(pivotX, pivotY);
    pose.scale(scale, scale);
    pose.translate(-pivotX, -pivotY);
    snapshot = null;
  }

  @Override
  public void popTransform() {
    pose.popMatrix();
    snapshot = null;
  }

  @Override
  public void pushAffine(float scale, float shiftX, float shiftY, float pivotX, float pivotY) {
    pose.pushMatrix();
    pose.translate(pivotX + shiftX, pivotY + shiftY);
    pose.scale(scale, scale);
    pose.translate(-pivotX, -pivotY);
    snapshot = null;
  }

  @Override
  public void perspective(float yaw, float pitch, float distance) {
    perspective(yaw, pitch, distance, centreX / unit, centreY / unit);
  }

  @Override
  public void perspective(float yaw, float pitch, float distance, float pivotX, float pivotY) {
    flatten();
    if (!shapes || (yaw == 0.0F && pitch == 0.0F)) {
      return;
    }
    warp.set(yaw, pitch, pivotX * unit, pivotY * unit, distance * unit);
    tilting = GuiTilt.begin(graphics, warp, false);
  }

  @Override
  public void pushLayer(float elevation) {
    layers[layerDepth++] = height;
    height = elevation * unit;
  }

  @Override
  public void popLayer() {
    height = layers[--layerDepth];
  }

  @Override
  public void pushAlpha(float value) {
    alphas[alphaDepth++] = alpha;
    alpha *= Math.max(0.0F, Math.min(1.0F, value));
  }

  @Override
  public void beginDissolve(float x, float y, float w, float h, float erosion) {
    boolean wanted = erosion > DISSOLVE_MIN;
    boolean captured = false;
    if (wanted && shapes && !tilting) {
      if (!dissolving) {
        dissolving = GuiTilt.place(graphics, FLAT, 1.0F);
      }
      if (dissolving) {
        Matrix3x2f matrix = pose();
        Dissolve.add(
            matrix.m00() * x + matrix.m20(),
            matrix.m11() * y + matrix.m21(),
            matrix.m00() * (x + w) + matrix.m20(),
            matrix.m11() * (y + h) + matrix.m21(),
            erosion);
        captured = true;
      }
    }
    boolean fallback = wanted && !captured;
    if (fallback) {
      pushAlpha(1.0F - erosion);
    }
    dissolveFallback[dissolveDepth++] = fallback;
  }

  @Override
  public void endDissolve() {
    if (dissolveFallback[--dissolveDepth]) {
      popAlpha();
    }
  }

  @Override
  public void popAlpha() {
    alpha = alphas[--alphaDepth];
  }

  @Override
  public void item(int slot, float x, float y, float size) {
    if (items == null || alpha <= 0.002F) {
      return;
    }
    ItemStack stack = items[slot];
    if (stack == null) {
      return;
    }
    float unit = size / ITEM_SIZE;
    pose.pushMatrix();
    pose.translate(x, y);
    pose.scale(unit, unit);
    item(stack);
    pose.popMatrix();
  }

  @Override
  public boolean curves() {
    return shapes;
  }

  @Override
  public void stroke(float[] xs, float[] ys, int count, float width, float softness, int argb) {
    int color = tint(argb);
    if (!shapes || count < 2 || (color >>> 24) == 0) {
      return;
    }
    float half = width * 0.5F;
    emit(
        xs,
        ys,
        count,
        false,
        half,
        softness,
        half + Math.max(softness, 0.0F) + CURVE_PAD / uiScale,
        0.0F,
        color,
        color);
  }

  @Override
  public void area(float[] xs, float[] ys, int count, float base, int topArgb, int baseArgb) {
    int top = tint(topArgb);
    int bottom = tint(baseArgb);
    if (!shapes || count < 2 || ((top | bottom) >>> 24) == 0) {
      return;
    }
    emit(xs, ys, count, true, 0.0F, 0.0F, 0.0F, base, top, bottom);
  }

  private void emit(
      float[] xs,
      float[] ys,
      int count,
      boolean fill,
      float half,
      float softness,
      float extent,
      float base,
      int color,
      int colorBottom) {
    float minX = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int i = 0; i < count; i++) {
      minX = Math.min(minX, xs[i]);
      maxX = Math.max(maxX, xs[i]);
      minY = Math.min(minY, ys[i]);
      maxY = Math.max(maxY, ys[i]);
    }
    if (fill) {
      maxY = Math.max(maxY, base);
    }
    Matrix3x2f matrix = pose();
    float reach = extent * MITER_REACH;
    ScreenRectangle bounds = bounds(matrix, minX - reach, minY - reach, maxX + reach, maxY + reach);
    if (bounds == null) {
      return;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    graphics.submit(
        new CurveRenderState(
            matrix,
            Arrays.copyOf(xs, count),
            Arrays.copyOf(ys, count),
            count,
            fill,
            half,
            softness,
            extent,
            base,
            color,
            colorBottom,
            scissor,
            bounds,
            depth()));
  }

  @Override
  public float pixel() {
    return 1.0F / uiScale;
  }

  public static void held(ItemStack[] source) {
    held = source;
  }

  @Override
  public void map(int index, float x, float y, float size) {}

  @Override
  public void held(int index, float x, float y, float size) {
    if (held == null || index < 0 || index >= held.length || alpha <= 0.002F) {
      return;
    }
    shrunk(held[index], x, y, size);
  }

  @Override
  public void stack(int handle, float x, float y, float size) {
    if (alpha > 0.002F) {
      shrunk(Stacks.get(handle), x, y, size);
    }
  }

  private void shrunk(ItemStack stack, float x, float y, float size) {
    if (stack == null) {
      return;
    }
    float shrink = alpha >= 1.0F ? 1.0F : alpha * alpha * (3.0F - 2.0F * alpha);
    if (shrink <= ITEM_FADE_FLOOR) {
      return;
    }
    float unit = size * shrink / ITEM_SIZE;
    float inset = size * (1.0F - shrink) * 0.5F;
    pose.pushMatrix();
    pose.translate(x + inset, y + inset);
    pose.scale(unit, unit);
    item(stack);
    pose.popMatrix();
  }

  private void item(ItemStack stack) {
    if (clipDepth > 0 && !within(clips[clipDepth - 1])) {
      return;
    }
    graphics.vanilla(
        () -> {
          MinecraftClient client = MinecraftClient.getInstance();
          GlStateManager.enableRescaleNormal();
          GlStateManager.enableDepthTest();
          DiffuseLighting.enable();
          float depth = client.getItemRenderer().zOffset;
          client.getItemRenderer().zOffset = tilting ? -100.0F : depth;
          client.getItemRenderer().renderInGuiWithOverrides(stack, 0, 0);
          client.getItemRenderer().zOffset = depth;
          DiffuseLighting.disable();
          GlStateManager.disableDepthTest();
          GlStateManager.disableRescaleNormal();
        });
  }

  private boolean within(ScreenRectangle clip) {
    Matrix3x2f matrix = pose;
    float left = matrix.m20();
    float top = matrix.m21();
    float right = left + matrix.m00() * ITEM_SIZE;
    float bottom = top + matrix.m11() * ITEM_SIZE;
    return left >= clip.left() - ITEM_EDGE
        && top >= clip.top() - ITEM_EDGE
        && right <= clip.right() + ITEM_EDGE
        && bottom <= clip.bottom() + ITEM_EDGE;
  }

  @Override
  public void player(float x, float y, float w, float h, boolean follow) {
    MinecraftClient client = MinecraftClient.getInstance();
    if (graphics == null || client.player == null || alpha <= 0.002F || w <= 0.0F || h <= 0.0F) {
      return;
    }
    Matrix3x2f matrix = pose();
    float x0 = matrix.m00() * x + matrix.m20();
    float y0 = matrix.m11() * y + matrix.m21();
    float x1 = matrix.m00() * (x + w) + matrix.m20();
    float y1 = matrix.m11() * (y + h) + matrix.m21();
    if (x1 <= x0 || y1 <= y0) {
      return;
    }
    int size = Math.max(8, Math.round((y1 - y0) * PREVIEW_SCALE));
    float centre = (x0 + x1) * 0.5F;
    float middle = (y0 + y1) * 0.5F;
    float mouseX = centre;
    float mouseY = middle;
    if (follow) {
      mouseX = Mouse.getX() / (float) graphics.guiScale();
      mouseY = (graphics.frameHeight() - Mouse.getY()) / (float) graphics.guiScale();
    }
    int feet = Math.round(middle + size * (client.player.height * 0.5F + PREVIEW_LIFT));
    float lookX = centre - mouseX;
    float lookY = middle - mouseY;
    pose.pushMatrix();
    pose.identity();
    graphics.vanilla(
        () -> {
          GlStateManager.enableDepthTest();
          SurvivalInventoryScreen.renderEntity(
              Math.round(centre), feet, size, lookX, lookY, client.player);
          GlStateManager.disableDepthTest();
        });
    pose.popMatrix();
    snapshot = null;
  }

  @Override
  public void model(
      int handle, float x, float y, float w, float h, float yaw, boolean live, int audition) {
    if (previews == null || alpha <= 0.002F || w <= 0.0F || h <= 0.0F || !TilePipeline.usable()) {
      return;
    }
    int width = Math.min(LARGEST_PREVIEW, Math.max(8, Math.round(w * uiScale * SUPERSAMPLE)));
    int height = Math.min(LARGEST_PREVIEW, Math.max(8, Math.round(h * uiScale * SUPERSAMPLE)));
    TextureSetup setup = previews.request(handle, width, height, yaw, live, audition);
    if (setup == null) {
      return;
    }
    Matrix3x2f matrix = pose();
    ScreenRectangle bounds = bounds(matrix, x, y, x + w, y + h);
    if (bounds == null) {
      return;
    }
    ScreenRectangle scissor = clipDepth > 0 ? clips[clipDepth - 1] : null;
    int color = (Math.round(255.0F * Math.min(1.0F, alpha)) << 24) | 0x00FFFFFF;
    graphics.submit(
        new TileRenderState(
            matrix, x, y, w, h, 0.0F, 0, 1 | (1 << 8), color, TilePipeline.TILE, setup, scissor,
            bounds, depth(), cut(matrix)));
  }

  /** Sets where avatar previews come from; the canvas shows none until this is called. */
  public static void previews(ModelPreviews source) {
    previews = source;
  }
}
