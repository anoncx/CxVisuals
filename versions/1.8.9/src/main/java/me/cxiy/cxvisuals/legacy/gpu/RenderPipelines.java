package me.cxiy.cxvisuals.legacy.gpu;

/** The two vanilla pipelines the interface borrows. */
public final class RenderPipelines {
  public static final RenderPipeline GUI_TEXTURED = textured(BlendFunction.TRANSLUCENT);
  public static final RenderPipeline GUI_TEXTURED_PREMULTIPLIED_ALPHA =
      textured(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA);

  private RenderPipelines() {}

  private static RenderPipeline textured(BlendFunction blend) {
    Identifier shader = Identifier.fromNamespaceAndPath("cxvisuals", "legacy/gui_textured");
    return RenderPipeline.builder()
        .withVertexShader(shader)
        .withFragmentShader(shader)
        .withColorTargetState(new ColorTargetState(blend))
        .build();
  }
}
