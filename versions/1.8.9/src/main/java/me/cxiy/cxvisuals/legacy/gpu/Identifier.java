package me.cxiy.cxvisuals.legacy.gpu;

/** A namespaced resource name, as the newest version's render code writes it. */
public record Identifier(String namespace, String path) {
  /** Same factory the newest version uses. */
  public static Identifier fromNamespaceAndPath(String namespace, String path) {
    return new Identifier(namespace, path);
  }
}
