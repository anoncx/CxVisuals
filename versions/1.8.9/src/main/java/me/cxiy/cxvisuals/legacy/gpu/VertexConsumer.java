package me.cxiy.cxvisuals.legacy.gpu;

import org.joml.Matrix3x2fc;

/** Receives vertices: a position first, then its attributes in any order. */
public interface VertexConsumer {
  VertexConsumer addVertex(float x, float y, float z);

  default VertexConsumer addVertexWith2DPose(Matrix3x2fc pose, float x, float y) {
    return addVertex(
        pose.m00() * x + pose.m10() * y + pose.m20(),
        pose.m01() * x + pose.m11() * y + pose.m21(),
        0.0F);
  }

  VertexConsumer setColor(int argb);

  VertexConsumer setUv(float u, float v);

  VertexConsumer setUv1(int u, int v);

  VertexConsumer setUv2(int u, int v);

  VertexConsumer setNormal(float x, float y, float z);
}
