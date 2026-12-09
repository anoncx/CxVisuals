package me.cxiy.cxvisuals.legacy.gpu;

public record Identifier(String namespace, String path) {
  public static Identifier fromNamespaceAndPath(String namespace, String path) {
    return new Identifier(namespace, path);
  }
}
