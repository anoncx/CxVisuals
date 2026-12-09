package me.cxiy.cxvisuals.mc.compat;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import me.cxiy.cxvisuals.mc.CxVisualsClient;

public final class Desktop {
  private Desktop() {}

  /** Opens a web address in the default browser. */
  public static void openUri(String uri) {
    try {
      java.awt.Desktop.getDesktop().browse(URI.create(uri));
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Could not open {}", uri, e);
    }
  }

  /** Opens a folder or file with the system handler. */
  public static void openPath(Path path) {
    try {
      java.awt.Desktop.getDesktop().open(path.toFile());
    } catch (IOException | RuntimeException e) {
      CxVisualsClient.LOG.warn("Could not open {}", path, e);
    }
  }
}
