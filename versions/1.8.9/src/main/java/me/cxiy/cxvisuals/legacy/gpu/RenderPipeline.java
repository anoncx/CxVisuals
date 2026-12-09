package me.cxiy.cxvisuals.legacy.gpu;

/** A shader pair and its blend, built the way the newest version declares pipelines. */
public final class RenderPipeline {
  private final Identifier vertexShader;
  private final Identifier fragmentShader;
  private final BlendFunction blend;
  private GlProgram program;
  private boolean broken;

  private RenderPipeline(Identifier vertexShader, Identifier fragmentShader, BlendFunction blend) {
    this.vertexShader = vertexShader;
    this.fragmentShader = fragmentShader;
    this.blend = blend;
  }

  /** Starts an empty description. */
  public static Builder builder() {
    return new Builder();
  }

  /** The blend to draw with. */
  public BlendFunction blend() {
    return blend;
  }

  /** The linked program, compiled on first use; null when it does not compile. */
  public GlProgram program() {
    if (program == null && !broken) {
      try {
        program = GlProgram.load(vertexShader, fragmentShader);
      } catch (IllegalStateException e) {
        broken = true;
        throw e;
      }
    }
    return program;
  }

  /** Collects the parts of a pipeline. */
  public static final class Builder {
    private Identifier vertexShader;
    private Identifier fragmentShader;
    private BlendFunction blend = BlendFunction.TRANSLUCENT;

    public Builder withBindGroupLayout(BindGroupLayouts layout) {
      return this;
    }

    public Builder withLocation(Identifier location) {
      return this;
    }

    public Builder withVertexShader(Identifier shader) {
      vertexShader = shader;
      return this;
    }

    public Builder withFragmentShader(Identifier shader) {
      fragmentShader = shader;
      return this;
    }

    public Builder withColorTargetState(ColorTargetState state) {
      blend = state.blend();
      return this;
    }

    public Builder withVertexBinding(int slot, DefaultVertexFormat format) {
      return this;
    }

    public Builder withPrimitiveTopology(PrimitiveTopology topology) {
      return this;
    }

    public RenderPipeline build() {
      return new RenderPipeline(vertexShader, fragmentShader, blend);
    }
  }
}
