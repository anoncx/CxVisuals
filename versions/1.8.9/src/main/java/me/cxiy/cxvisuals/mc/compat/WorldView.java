package me.cxiy.cxvisuals.mc.compat;

import java.nio.FloatBuffer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/**
 * The world camera's rotation, projection and eye position, captured once per frame after
 * setupCamera. The game's modelview moves the origin down by the eye height; that is undone, so
 * points are given relative to the eye. Third-person distance stays in the matrix.
 */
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

  /** Reads the current GL matrices and the camera entity's interpolated eye position. */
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

  /** Counts captures, so a once-per-frame effect can tell whether it already ran. */
  public static long frame() {
    return frame;
  }

  /** The partial tick of the frame the matrices were captured in. */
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

  /** Projection times modelview, for clip-space transforms of camera-relative points. */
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

  /** Rotates a camera-space direction into world space; the result is reused by the next call. */
  public static Vector3f direction(float dx, float dy, float dz) {
    return INVERSE.transformDirection(AXIS.set(dx, dy, dz));
  }

  private static void read(int which, Matrix4f into) {
    BUFFER.clear();
    GL11.glGetFloat(which, BUFFER);
    into.set(BUFFER);
  }
}
