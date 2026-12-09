package me.cxiy.cxvisuals.mc.modules.environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import me.cxiy.cxvisuals.gui.FontStyle;
import me.cxiy.cxvisuals.gui.text.FontFace;
import me.cxiy.cxvisuals.gui.text.GlyphAtlas;
import me.cxiy.cxvisuals.gui.text.TextRun;
import me.cxiy.cxvisuals.legacy.gpu.GlProgram;
import me.cxiy.cxvisuals.legacy.gpu.Identifier;
import me.cxiy.cxvisuals.legacy.gpu.Uniforms;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.McCanvas;
import me.cxiy.cxvisuals.modules.environment.EnvironmentModule;
import me.cxiy.cxvisuals.modules.environment.lyrics.Effects;
import me.cxiy.cxvisuals.modules.environment.lyrics.Stanza;
import me.cxiy.cxvisuals.modules.environment.lyrics.WorldLyrics;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws the lyric stanzas as distance-field glyph quads floating in the world. */
final class WorldTextRenderer {
  static final FontStyle STYLE = FontStyle.TITLE;

  private static final int MAX_QUADS = 2048;
  private static final int VERTEX = 28;
  private static final int QUAD = VERTEX * 6;
  private static final int MAX_PAGES = 16;
  private static final float TEXEL = 1.0F / GlyphAtlas.PAGE_SIZE;
  private static final float UNSUNG = 0.45F;
  private static final float PULSE = 0.08F;
  private static final float GONE = 0.004F;
  private static final float SHADOW = 0.4F;
  private static final float SHADOW_X = 0.8F;
  private static final float SHADOW_Y = 1.2F;

  private static final ByteBuffer DATA =
      ByteBuffer.allocateDirect(MAX_QUADS * QUAD).order(ByteOrder.nativeOrder());
  private static final Effects.Sample SAMPLE = new Effects.Sample();
  private static final Matrix4f IDENTITY = new Matrix4f();
  private static final int[] FIRST = new int[MAX_PAGES];
  private static final int[] COUNT = new int[MAX_PAGES];
  private static final Uniforms PROJECTION = new Uniforms(64);
  private static final Uniforms TRANSFORMS = new Uniforms(64 + 64 + 16 + 16);

  private static GlProgram program;
  private static int array;
  private static int buffer;

  private WorldTextRenderer() {}

  /** Compiles the shader once; false when it does not build on this driver. */
  static boolean usable() {
    if (program != null) {
      return true;
    }
    try {
      Identifier shader = new Identifier(CxVisualsClient.MOD_ID, "core/world_text");
      program = GlProgram.load(shader, shader);
      return true;
    } catch (IllegalStateException e) {
      CxVisualsClient.LOG.warn("World text shader failed to compile: {}", e.getMessage());
      return false;
    }
  }

  /** Frees the vertex buffer, for when drawing is switched off after a failure. */
  static void release() {
    if (buffer != 0) {
      GL15.glDeleteBuffers(buffer);
      GL30.glDeleteVertexArrays(array);
      buffer = 0;
      array = 0;
    }
  }

  /** Draws the live stanzas into the current framebuffer; returns the glyph quad count. */
  static int draw(
      Matrix4fc viewRotation,
      Matrix4fc projection,
      Vec3d camera,
      WorldLyrics world,
      EnvironmentModule module,
      long nowNanos) {
    FontFace face = McCanvas.engine().face(STYLE);
    float cap = face.capHeight() * 0.5F;
    float opacity = (float) (module.opacity.get() / 100.0);
    boolean calm = module.calm.get();
    EnvironmentModule.Arrive arrive = module.arrive.get();
    EnvironmentModule.Leave leave = module.leave.get();

    for (int i = 0; i < WorldLyrics.CAPACITY; i++) {
      Stanza s = world.stanza(i);
      if (s.alive) {
        for (int part = 0; part < s.words; part++) {
          face.field(s.parts[part]);
        }
      }
    }
    int pages = Math.min(MAX_PAGES, McCanvas.engine().atlas().pageCount());
    DATA.clear();
    int quads = 0;
    for (int page = 0; page < pages; page++) {
      FIRST[page] = quads * 6;
      for (int i = 0; i < WorldLyrics.CAPACITY && quads < MAX_QUADS; i++) {
        Stanza s = world.stanza(i);
        if (s.alive) {
          quads =
              stanza(
                  s, face, page, true, cap, opacity, calm, arrive, leave, camera, nowNanos, quads);
        }
      }
      for (int i = 0; i < WorldLyrics.CAPACITY && quads < MAX_QUADS; i++) {
        Stanza s = world.stanza(i);
        if (s.alive) {
          quads =
              stanza(
                  s, face, page, false, cap, opacity, calm, arrive, leave, camera, nowNanos, quads);
        }
      }
      COUNT[page] = quads * 6 - FIRST[page];
    }
    if (quads == 0) {
      return 0;
    }
    DATA.flip();
    McCanvas.syncFonts();
    submit(viewRotation, projection, module.occlude.get(), pages);
    return quads;
  }

  /** Sets the draw state, draws each glyph page and restores the state it changed. */
  private static void submit(
      Matrix4fc viewRotation, Matrix4fc projection, boolean occlude, int pages) {
    PROJECTION.reset().mat4(projection);
    TRANSFORMS
        .reset()
        .mat4(viewRotation)
        .mat4(IDENTITY)
        .vec4(1.0F, 1.0F, 1.0F, 1.0F)
        .vec3(0.0F, 0.0F, 0.0F);
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    int previousUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    GL13.glActiveTexture(GL13.GL_TEXTURE0);
    int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    GL11.glEnable(GL11.GL_BLEND);
    GL14.glBlendFuncSeparate(
        GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    if (occlude) {
      GL11.glEnable(GL11.GL_DEPTH_TEST);
      GL11.glDepthFunc(GL11.GL_LEQUAL);
    } else {
      GL11.glDisable(GL11.GL_DEPTH_TEST);
    }
    GL11.glDepthMask(false);
    GL11.glDisable(GL11.GL_CULL_FACE);
    GL11.glDisable(GL11.GL_ALPHA_TEST);
    GL20.glUseProgram(program.id());
    PROJECTION.bind(GlProgram.PROJECTION);
    TRANSFORMS.bind(GlProgram.TRANSFORMS);
    upload();
    for (int page = 0; page < pages; page++) {
      if (COUNT[page] > 0) {
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, McCanvas.fontTexture(page));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, FIRST[page], COUNT[page]);
      }
    }
    GL30.glBindVertexArray(0);
    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
    GL13.glActiveTexture(previousUnit);
    GL20.glUseProgram(previousProgram);
    GL11.glPopAttrib();
  }

  /** Creates the vertex array on first use and streams the collected quads into it. */
  private static void upload() {
    if (array == 0) {
      array = GL30.glGenVertexArrays();
      buffer = GL15.glGenBuffers();
      GL30.glBindVertexArray(array);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
      for (int i = 0; i < 4; i++) {
        GL20.glEnableVertexAttribArray(i);
      }
      GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, VERTEX, 0);
      GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, VERTEX, 12);
      GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, VERTEX, 16);
      GL30.glVertexAttribIPointer(3, 2, GL11.GL_SHORT, VERTEX, 24);
    } else {
      GL30.glBindVertexArray(array);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
    }
    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, DATA, GL15.GL_STREAM_DRAW);
  }

  /** Appends the quads of one stanza that sit on this glyph page; returns the new quad count. */
  private static int stanza(
      Stanza s,
      FontFace face,
      int page,
      boolean shadow,
      float cap,
      float opacity,
      boolean calm,
      EnvironmentModule.Arrive arrive,
      EnvironmentModule.Leave leave,
      Vec3d camera,
      long now,
      int quads) {
    float age = (now - s.born) / 1.0e9F;
    float leaving = s.leaving == Long.MAX_VALUE ? -1.0F : (now - s.leaving) / 1.0e9F;
    float baseX = (float) (s.x - camera.x);
    float baseY = (float) (s.y - camera.y);
    float baseZ = (float) (s.z - camera.z);
    float cos = (float) Math.cos(s.roll);
    float sin = (float) Math.sin(s.roll);
    float scale = s.scale;
    for (int part = 0; part < s.words; part++) {
      TextRun run = face.field(s.parts[part]);
      if (run.lastPage < page || run.firstPage > page) {
        continue;
      }
      float brightness =
          !s.whole || part < s.sung
              ? 1.0F
              : part == s.sung ? UNSUNG + (1.0F - UNSUNG) * s.fill : UNSUNG;
      float swell =
          s.whole && part == s.sung && !calm
              ? 1.0F + PULSE * (1.0F - s.fill) * (1.0F - s.fill) * (1.0F - s.fill)
              : 1.0F;
      float centreX = s.lefts[part] + s.widths[part] * 0.5F;
      float centreY = s.tops[part];
      for (int g = 0; g < run.count && quads < MAX_QUADS; g++) {
        GlyphAtlas.Glyph glyph = run.glyphs[g];
        if (glyph.page() != page) {
          continue;
        }
        Effects.sample(
            arrive, leave, calm, s.letters[part] + g, s.letterCount, age, leaving, SAMPLE);
        float alpha = opacity * SAMPLE.alpha * brightness;
        if (alpha <= GONE || SAMPLE.erosion >= 1.0F) {
          continue;
        }
        float left = centreX + (s.lefts[part] + run.xs[g] - centreX) * swell + SAMPLE.drift;
        float top = centreY + (cap + run.ys[g]) * swell - SAMPLE.lift;
        float right = left + glyph.width() * run.glyphScale * swell;
        float bottom = top + glyph.height() * run.glyphScale * swell;
        float u0 = glyph.u() * TEXEL;
        float v0 = glyph.v() * TEXEL;
        float u1 = (glyph.u() + glyph.width()) * TEXEL;
        float v1 = (glyph.v() + glyph.height()) * TEXEL;
        int shade = Math.min(255, Math.round(alpha * 255.0F));
        short erosion = (short) Math.round(Math.max(0.0F, SAMPLE.erosion) * 1000.0F);
        short seed = (short) ((s.seed + g * 7) & 0x3FF);
        if (shadow) {
          int dark = Math.round(shade * SHADOW);
          quad(
              s,
              baseX,
              baseY,
              baseZ,
              cos,
              sin,
              scale,
              left + SHADOW_X,
              top + SHADOW_Y,
              right + SHADOW_X,
              bottom + SHADOW_Y,
              u0,
              v0,
              u1,
              v1,
              0,
              dark,
              erosion,
              seed);
        } else {
          quad(
              s, baseX, baseY, baseZ, cos, sin, scale, left, top, right, bottom, u0, v0, u1, v1,
              0xFF, shade, erosion, seed);
        }
        quads++;
      }
    }
    return quads;
  }

  /** Appends one glyph as two triangles, rotated by the stanza roll and set in its plane. */
  private static void quad(
      Stanza s,
      float baseX,
      float baseY,
      float baseZ,
      float cos,
      float sin,
      float scale,
      float left,
      float top,
      float right,
      float bottom,
      float u0,
      float v0,
      float u1,
      float v1,
      int tone,
      int alpha,
      short erosion,
      short seed) {
    vertex(s, baseX, baseY, baseZ, cos, sin, scale, left, top, u0, v0, tone, alpha, erosion, seed);
    vertex(
        s, baseX, baseY, baseZ, cos, sin, scale, left, bottom, u0, v1, tone, alpha, erosion, seed);
    vertex(
        s, baseX, baseY, baseZ, cos, sin, scale, right, bottom, u1, v1, tone, alpha, erosion, seed);
    vertex(s, baseX, baseY, baseZ, cos, sin, scale, left, top, u0, v0, tone, alpha, erosion, seed);
    vertex(
        s, baseX, baseY, baseZ, cos, sin, scale, right, bottom, u1, v1, tone, alpha, erosion, seed);
    vertex(s, baseX, baseY, baseZ, cos, sin, scale, right, top, u1, v0, tone, alpha, erosion, seed);
  }

  /** Writes one vertex: camera-relative position, tone and alpha, glyph uv, erosion and seed. */
  private static void vertex(
      Stanza s,
      float baseX,
      float baseY,
      float baseZ,
      float cos,
      float sin,
      float scale,
      float localX,
      float localY,
      float u,
      float v,
      int tone,
      int alpha,
      short erosion,
      short seed) {
    float x = (localX * cos - localY * sin) * scale;
    float y = (localX * sin + localY * cos) * scale;
    DATA.putFloat(baseX + s.rx * x - s.ux * y);
    DATA.putFloat(baseY + s.ry * x - s.uy * y);
    DATA.putFloat(baseZ + s.rz * x - s.uz * y);
    DATA.put((byte) tone).put((byte) tone).put((byte) tone).put((byte) alpha);
    DATA.putFloat(u).putFloat(v);
    DATA.putShort(erosion).putShort(seed);
  }
}
