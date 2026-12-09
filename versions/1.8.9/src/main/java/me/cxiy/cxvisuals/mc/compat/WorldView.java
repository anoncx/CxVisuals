package me.cxiy.cxvisuals.mc.compat;

import java.nio.FloatBuffer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public final class WorldView {
  private static final FloatBuffer BUFFER = BufferUtils.createFloatBuffer(16);
  private static final Matrix4f MODEL_VIEW = new Matrix4f();
  private static final Matrix4f PROJECTION = new Matrix4f();
  private static final Matrix4f INVERSE = new Matrix4f();
  private static final Matrix4f LENS = new Matrix4f();
  private static final Vector3f AXIS = new Vector3f();

  private static double x;
  private static double y;
  private static double z;
  private static float tickDelta;
  private static long frame;
  private static boolean ready;

  private WorldView() {}

  public static void capture(float partial) {
    Entity camera = MinecraftClient.getInstance().getCameraEntity();
    if (camera == null) {
      return;
    }
    read(GL11.GL_MODELVIEW_MATRIX, MODEL_VIEW);
    MODEL_VIEW.translate(0.0F, camera.getEyeHeight(), 0.0F);
    read(GL11.GL_PROJECTION_MATRIX, PROJECTION);
    MODEL_VIEW.invert(INVERSE);
    LENS.set(PROJECTION).mul(MODEL_VIEW);
    tickDelta = partial;
    frame++;
    x = camera.prevX + (camera.x - camera.prevX) * partial;
    y = camera.prevY + (camera.y - camera.prevY) * partial + camera.getEyeHeight();
    z = camera.prevZ + (camera.z - camera.prevZ) * partial;
    ready = true;
  }

  public static long frame() {
    return frame;
  }

  public static float tickDelta() {
    return tickDelta;
  }

  public static boolean ready() {
    return ready;
  }

  public static Matrix4f modelView() {
    return MODEL_VIEW;
  }

  public static Matrix4f projection() {
    return PROJECTION;
  }

  public static Matrix4f lens() {
    return LENS;
  }

  public static double x() {
    return x;
  }

  public static double y() {
    return y;
  }

  public static double z() {
    return z;
  }

  public static Vector3f direction(float dx, float dy, float dz) {
    return INVERSE.transformDirection(AXIS.set(dx, dy, dz));
  }

  private static void read(int which, Matrix4f into) {
    BUFFER.clear();
    GL11.glGetFloat(which, BUFFER);
    into.set(BUFFER);
  }
}
