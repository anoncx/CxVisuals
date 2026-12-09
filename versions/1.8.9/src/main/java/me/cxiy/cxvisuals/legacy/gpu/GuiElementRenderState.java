package me.cxiy.cxvisuals.legacy.gpu;

public interface GuiElementRenderState {
  void buildVertices(VertexConsumer consumer);

  RenderPipeline pipeline();

  TextureSetup textureSetup();

  ScreenRectangle scissorArea();

  ScreenRectangle bounds();
}
