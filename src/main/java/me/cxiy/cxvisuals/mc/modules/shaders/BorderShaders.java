package me.cxiy.cxvisuals.mc.modules.shaders;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.nio.ByteBuffer;
import java.util.Optional;
import me.cxiy.cxvisuals.core.settings.Palette;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.compat.Gpu;
import me.cxiy.cxvisuals.modules.shaders.Border;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.border.BorderStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

public final class BorderShaders {
  private static final String BLOCK = "Border";
  private static final String DEPTH = "DepthSampler";
  private static final int UNIFORM_SIZE =
      new Std140SizeCalculator()
          .putMat4f()
          .putVec4()
          .putVec4()
          .putVec4()
          .putVec4()
          .putVec4()
          .putVec4()
          .putVec4()
          .putVec4()
          .get();
  private static final int UNIFORM_USAGE = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;
  private static final float CLOCK_WRAP = 3600.0F;
  private static final float LONGEST_FRAME = 0.1F;
  private static final float CHANNEL = 1.0F / 255.0F;
  private static final float FADE_SECONDS = 0.12F;
  private static final float SWAP_SECONDS = 0.1F;
  private static final float TINT_SECONDS = 0.2F;
  private static final float SETTLED = 0.002F;
  private static final double PERIOD = 64.0;
  private static final float EYE = 1.62F;
  private static final float SLACK = 1.0F;
  private static final RenderPipeline PIPELINE =
      FieldPasses.pass(
          "world_border",
          new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA),
          BindGroupLayout.builder()
              .withUniform(DEPTH, UniformType.COMBINED_IMAGE_SAMPLER)
              .withUniform(BLOCK, UniformType.UNIFORM_BUFFER)
              .build());
  private static final Matrix4f LENS = new Matrix4f();

  private static GpuBuffer uniforms;
  private static int passes;
  private static boolean compiled;
  private static boolean broken;
  private static float clock;
  private static long lastNanos;
  private static float presence;
  private static float blend = 1.0F;
  private static float tint;
  private static int tintColor;
  private static Border shown = Border.DOTS;
  private static Border faded = Border.HIDDEN;

  private BorderShaders() {}

  public static int passes() {
    return passes;
  }

  public static double vanillaShare() {
    return broken ? 1.0 : 1.0 - presence;
  }

  public static boolean warns() {
    ShadersModule module = Shaders.module();
    return broken || module == null || module.borderWarns();
  }

  public static void render(GameRenderer renderer) {
    ShadersModule module = Shaders.module();
    boolean live = !broken && module != null && module.borderLive();
    if (!live && presence <= SETTLED) {
      presence = 0.0F;
      lastNanos = 0L;
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    float frame = advance(mc, module);
    presence = ease(presence, live ? 1.0F : 0.0F, frame, FADE_SECONDS);
    restyle(module.borderStyle.get(), frame);
    retint(mc, module.borderTint.get(), frame);
    if (shown == Border.HIDDEN && (faded == Border.HIDDEN || blend == 1.0F)) {
      return;
    }
    try {
      draw(mc, renderer, module);
    } catch (RuntimeException e) {
      broken = true;
      presence = 0.0F;
      CxVisualsClient.LOG.error(
          "Border shader failed, the vanilla border is back for this session", e);
    }
  }

  private static float advance(Minecraft mc, ShadersModule module) {
    long now = System.nanoTime();
    float frame = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0e9F, LONGEST_FRAME);
    lastNanos = now;
    if (!mc.isPaused()) {
      clock = (clock + frame * module.borderSpeedScale()) % CLOCK_WRAP;
    }
    return frame;
  }

  private static void restyle(Border chosen, float frame) {
    if (presence <= SETTLED) {
      shown = chosen;
      faded = chosen;
      blend = 1.0F;
    } else if (chosen != shown) {
      if (chosen == faded) {
        faded = shown;
        blend = 1.0F - blend;
      } else {
        faded = blend < 0.5F ? faded : shown;
        blend = 0.0F;
      }
      shown = chosen;
    }
    blend = ease(blend, 1.0F, frame, SWAP_SECONDS);
  }

  private static void retint(Minecraft mc, boolean wanted, float frame) {
    BorderStatus status =
        mc.level == null ? BorderStatus.STATIONARY : mc.level.getWorldBorder().getStatus();
    boolean moving = status != BorderStatus.STATIONARY;
    if (moving) {
      tintColor = status.getColor();
    }
    tint = ease(tint, wanted && moving ? 1.0F : 0.0F, frame, TINT_SECONDS);
  }

  private static float ease(float value, float target, float frame, float seconds) {
    float next = value + (target - value) * (1.0F - (float) Math.exp(-frame / seconds));
    return Math.abs(target - next) < SETTLED ? target : next;
  }

  private static double wallDistance(WorldBorderRenderState border, Vec3 eye) {
    double outX = Math.max(border.minX - eye.x, eye.x - border.maxX);
    double outZ = Math.max(border.minZ - eye.z, eye.z - border.maxZ);
    if (outX <= 0.0 && outZ <= 0.0) {
      return -Math.max(outX, outZ);
    }
    return Math.hypot(Math.max(outX, 0.0), Math.max(outZ, 0.0));
  }

  private static void draw(Minecraft mc, GameRenderer renderer, ShadersModule module) {
    RenderTarget main = renderer.mainRenderTarget();
    if (main.width <= 0 || main.height <= 0 || main.getDepthTextureView() == null) {
      return;
    }
    CameraRenderState camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
    WorldBorderRenderState border =
        renderer.gameRenderState().levelRenderState.worldBorderRenderState;
    Vec3 eye = camera.pos;
    float reach = module.borderReach();
    if (wallDistance(border, eye) > reach + SLACK) {
      return;
    }
    GpuDevice device = RenderSystem.getDevice();
    if (!compiled && Gpu.ready()) {
      compiled = true;
      if (!Gpu.usable(PIPELINE)) {
        broken = true;
        presence = 0.0F;
        CxVisualsClient.LOG.warn("Border shader failed to compile, the vanilla border stays");
        return;
      }
    }
    Matrix4f projection = EntityShaders.lens();
    LENS.set(projection).mul(camera.viewRotationMatrix).invert();
    Entity viewer = mc.getCameraEntity();
    Vec3 feet =
        viewer == null
            ? eye.subtract(0.0, EYE, 0.0)
            : viewer.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    if (uniforms == null) {
      uniforms = device.createBuffer(() -> "cxvisuals_border", UNIFORM_USAGE, UNIFORM_SIZE);
    }
    boolean zeroToOne = device.getDeviceInfo().isZZeroToOne();
    Palette palette = module.borderPalette.get();
    int first = palette.first();
    int second = palette.second();
    CommandEncoder encoder = device.createCommandEncoder();
    try (MemoryStack memory = MemoryStack.stackPush()) {
      ByteBuffer data =
          Std140Builder.onStack(memory, UNIFORM_SIZE)
              .putMat4f(LENS)
              .putVec4(
                  (float) (border.minX - eye.x),
                  (float) (border.minZ - eye.z),
                  (float) (border.maxX - eye.x),
                  (float) (border.maxZ - eye.z))
              .putVec4(
                  zeroToOne ? 1.0F : 2.0F,
                  zeroToOne ? 0.0F : -1.0F,
                  2.0F / (Math.abs(projection.m11()) * main.height),
                  clock)
              .putVec4(
                  (float) (feet.x - eye.x),
                  (float) (feet.y - eye.y),
                  (float) (feet.z - eye.z),
                  reach)
              .putVec4(
                  (float) wrap(eye.x),
                  (float) wrap(eye.y),
                  (float) wrap(eye.z),
                  presence * module.borderIntensityScale())
              .putVec4(shown.ordinal(), faded.ordinal(), blend, 0.0F)
              .putVec4(red(first), green(first), blue(first), 1.0F)
              .putVec4(red(second), green(second), blue(second), 1.0F)
              .putVec4(red(tintColor), green(tintColor), blue(tintColor), tint)
              .get();
      encoder.writeToBuffer(uniforms.slice(), data);
    }
    try (RenderPass pass =
        encoder.createRenderPass(
            () -> "CxVisuals world border", main.getColorTextureView(), Optional.empty())) {
      Gpu.use(pass, PIPELINE);
      pass.setUniform(BLOCK, uniforms);
      Gpu.bind(
          pass,
          DEPTH,
          SceneDepth.view(main),
          RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      pass.draw(3, 1, 0, 0);
    }
    passes++;
  }

  private static double wrap(double coordinate) {
    return coordinate - Math.floor(coordinate / PERIOD) * PERIOD;
  }

  private static float red(int argb) {
    return (argb >> 16 & 0xFF) * CHANNEL;
  }

  private static float green(int argb) {
    return (argb >> 8 & 0xFF) * CHANNEL;
  }

  private static float blue(int argb) {
    return (argb & 0xFF) * CHANNEL;
  }
}
