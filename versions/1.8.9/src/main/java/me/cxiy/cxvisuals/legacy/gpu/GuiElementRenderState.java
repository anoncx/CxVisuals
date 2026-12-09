package me.cxiy.cxvisuals.legacy.gpu;

/** One piece of interface geometry waiting to be drawn. */
public interface GuiElementRenderState {
  void buildVertices(VertexConsumer consumer);

  RenderPipeline pipeline();

  TextureSetup textureSetup();

  ScreenRectangle scissorArea();

  ScreenRectangle bounds();
}
