package me.cxiy.cxvisuals.legacy.gpu;

public record TextureSetup(Texture... textures) {
  private static final TextureSetup NONE = new TextureSetup();

  public record Texture(int id, boolean linear) {}

  public static TextureSetup noTexture() {
    return NONE;
  }

  public static TextureSetup singleTexture(int id, boolean linear) {
    return new TextureSetup(new Texture(id, linear));
  }

  public static TextureSetup doubleTexture(
      int first, boolean firstLinear, int second, boolean secondLinear) {
    return new TextureSetup(new Texture(first, firstLinear), new Texture(second, secondLinear));
  }
}
