package me.cxiy.cxvisuals.legacy.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import java.util.Objects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/**
 * Draws interface geometry in submission order on top of whatever the game has drawn. Units are
 * the game's scaled interface units. Call {@link #end} after {@link #begin}, or nothing reaches the
 * screen and the pose stack stays open.
 */
public final class Gfx {
  public static final Gfx INSTANCE = new Gfx();

  private static final float DEPTH = 3000.0F;
  private static final int UNITS = 4;
  private static final long TICKS_PER_DAY = 24000L;

  private final Matrix3x2fStack pose = new Matrix3x2fStack(48);
  private final Mesh mesh = new Mesh();
  private final Uniforms projection = new Uniforms(64);
  private final Uniforms transforms = new Uniforms(160);
  private final Uniforms globals = new Uniforms(64);
  private final Matrix4f ortho = new Matrix4f();
  private final Matrix4f active = new Matrix4f();
  private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
  private final int[] samplers = new int[2];

  private int depth;
  private int frameWidth;
  private int frameHeight;
  private int scale = 1;
  private float width;
  private float height;
  private RenderPipeline pipeline;
  private TextureSetup textures;
  private ScreenRectangle scissor;
  private Runnable beforeDraw = () -> {};

  private Gfx() {}

  /** Runs before every batch, for uploads the batch depends on. */
  public void beforeDraw(Runnable task) {
    beforeDraw = task;
  }

  public Matrix3x2fStack pose() {
    return pose;
  }

  public int guiWidth() {
    return (int) Math.ceil(width);
  }

  public int guiHeight() {
    return (int) Math.ceil(height);
  }

  public int frameWidth() {
    return frameWidth;
  }

  public int frameHeight() {
    return frameHeight;
  }

  public int guiScale() {
    return scale;
  }

  /** Starts a frame of drawing; calls may nest. */
  public void begin() {
    if (depth++ > 0) {
      return;
    }
    MinecraftClient client = MinecraftClient.getInstance();
    Window window = new Window(client);
    frameWidth = client.width;
    frameHeight = client.height;
    scale = window.getScaleFactor();
    width = (float) window.getScaledWidth();
    height = (float) window.getScaledHeight();
    pose.clear();
    inherit();
    ortho.setOrtho(0.0F, width, height, 0.0F, -DEPTH, DEPTH);
    upload(ortho);

    long time = client.world == null ? 0L : client.world.getLastUpdateTime();
    transforms
        .reset()
        .mat4(new Matrix4f())
        .mat4(new Matrix4f())
        .vec4(1.0F, 1.0F, 1.0F, 1.0F)
        .vec3(0.0F, 0.0F, 0.0F);
    globals
        .reset()
        .ivec3(0, 0, 0)
        .vec3(0.0F, 0.0F, 0.0F)
        .vec2(frameWidth, frameHeight)
        .number(1.0F)
        .number((time % TICKS_PER_DAY) / (float) TICKS_PER_DAY)
        .integer(0)
        .integer(0);
  }

  /** Binds the shared per-frame uniforms for a custom full-screen pass drawn inside begin and end. */
  public void bindGlobals() {
    globals.bind(GlProgram.GLOBALS);
  }

  /** Starts the pose from the game's own transform, so drawing follows moved HUD parts. */
  private void inherit() {
    matrix.clear();
    GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
    pose.set(matrix.get(0), matrix.get(1), matrix.get(4), matrix.get(5), matrix.get(12), matrix.get(13));
  }

  public void end() {
    if (--depth == 0) {
      flush();
    }
  }

  /** Draws with {@code warp} applied after the pose, or flat again when {@code warp} is null. */
  public void tilt(Matrix4fc warp) {
    flush();
    upload(warp == null ? ortho : new Matrix4f(ortho).mul(warp));
  }

  private void upload(Matrix4fc next) {
    active.set(next);
    projection.reset().mat4(next);
  }

  public void submit(GuiElementRenderState state) {
    if (state.pipeline() != pipeline
        || state.textureSetup() != textures
        || !Objects.equals(state.scissorArea(), scissor)) {
      flush();
      pipeline = state.pipeline();
      textures = state.textureSetup();
      scissor = state.scissorArea();
    }
    state.buildVertices(mesh);
  }

  /** Draws what has been submitted so far, leaving the game's GL state as it was. */
  public void flush() {
    if (mesh.isEmpty()) {
      pipeline = null;
      return;
    }
    beforeDraw.run();
    boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
    boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GlStateManager.activeTexture(GL13.GL_TEXTURE0);
    int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

    GlStateManager.disableDepthTest();
    GlStateManager.disableAlphaTest();
    GlStateManager.disableCull();
    GlStateManager.enableBlend();
    if (pipeline.blend() == BlendFunction.TRANSLUCENT) {
      GlStateManager.blendFuncSeparate(
          GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    } else {
      GlStateManager.blendFuncSeparate(
          GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }
    GL20.glUseProgram(pipeline.program().id());
    projection.bind(GlProgram.PROJECTION);
    transforms.bind(GlProgram.TRANSFORMS);
    globals.bind(GlProgram.GLOBALS);
    bindTextures();
    if (scissor != null) {
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      GL11.glScissor(
          scissor.left() * scale,
          frameHeight - scissor.bottom() * scale,
          Math.max(0, scissor.width() * scale),
          Math.max(0, scissor.height() * scale));
    }

    mesh.draw();

    if (scissor != null) {
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }
    for (int i = 0; i < textures.textures().length && i < samplers.length; i++) {
      GL33.glBindSampler(i, 0);
    }
    GlStateManager.activeTexture(GL13.GL_TEXTURE0);
    GlStateManager.bindTexture(texture);
    GL20.glUseProgram(program);
    GlStateManager.blendFuncSeparate(
        GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    if (!blend) {
      GlStateManager.disableBlend();
    }
    if (depthTest) {
      GlStateManager.enableDepthTest();
    }
    if (alphaTest) {
      GlStateManager.enableAlphaTest();
    }
    if (cull) {
      GlStateManager.enableCull();
    }
    pipeline = null;
  }

  private void bindTextures() {
    TextureSetup.Texture[] bound = textures.textures();
    for (int i = 0; i < bound.length && i < UNITS; i++) {
      GlStateManager.activeTexture(GL13.GL_TEXTURE0 + i);
      GlStateManager.bindTexture(bound[i].id());
      if (i < samplers.length) {
        GL33.glBindSampler(i, sampler(bound[i].linear()));
      }
    }
  }

  private int sampler(boolean linear) {
    int index = linear ? 1 : 0;
    if (samplers[index] == 0) {
      int id = GL33.glGenSamplers();
      int filter = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
      GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_MIN_FILTER, filter);
      GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_MAG_FILTER, filter);
      GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
      GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
      samplers[index] = id;
    }
    return samplers[index];
  }

  /**
   * Runs fixed-function game drawing (items, vanilla text) under the current pose and tilt. The
   * game's matrices are restored afterwards.
   */
  public void vanilla(Runnable draw) {
    flush();
    GlStateManager.matrixMode(GL11.GL_PROJECTION);
    GlStateManager.pushMatrix();
    load(active);
    GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    GlStateManager.pushMatrix();
    load(
        new Matrix4f(
            pose.m00(), pose.m01(), 0.0F, 0.0F, pose.m10(), pose.m11(), 0.0F, 0.0F, 0.0F, 0.0F, 1.0F,
            0.0F, pose.m20(), pose.m21(), 0.0F, 1.0F));
    GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

    draw.run();

    GlStateManager.matrixMode(GL11.GL_PROJECTION);
    GlStateManager.popMatrix();
    GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    GlStateManager.popMatrix();
  }

  private void load(Matrix4fc value) {
    GlStateManager.loadIdentity();
    matrix.clear();
    value.get(matrix);
    GlStateManager.multiMatrix(matrix);
  }

  /** Sends further drawing into {@code target}, cleared to transparent; returns the old target. */
  public int redirect(Target target) {
    flush();
    target.size(frameWidth, frameHeight);
    int previous = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.framebuffer());
    GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
    GlStateManager.clearDepth(1.0);
    GlStateManager.depthMask(true);
    GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    return previous;
  }

  public void restore(int framebuffer) {
    flush();
    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
  }
}
