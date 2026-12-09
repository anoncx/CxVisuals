package me.cxiy.cxvisuals.mc.modules.avatar;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.modules.avatar.format.ModelFormats;

/** Opens the system file picker on its own thread and hands the chosen models to the library. */
final class Importer {
  private static final String TITLE = Lang.key("Import avatar");
  private static final AtomicBoolean OPEN = new AtomicBoolean();

  private Importer() {}

  /** Opens the picker unless one is already showing. */
  static void open() {
    if (!OPEN.compareAndSet(false, true)) {
      return;
    }
    Thread picker = new Thread(Importer::pick, "CxVisuals File Dialog");
    picker.setDaemon(true);
    picker.start();
  }

  private static void pick() {
    try {
      FileDialog dialog = new FileDialog((Frame) null, Lang.tr(TITLE), FileDialog.LOAD);
      dialog.setDirectory(home().toString());
      dialog.setMultipleMode(true);
      List<String> extensions = ModelFormats.EXTENSIONS;
      dialog.setFilenameFilter(
          (directory, name) -> {
            String extension = name.substring(name.lastIndexOf('.') + 1);
            return extensions.contains(extension.toLowerCase(Locale.ROOT));
          });
      dialog.setVisible(true);
      File[] files = dialog.getFiles();
      if (files.length > 0) {
        Avatars.importFiles(Arrays.stream(files).map(File::toPath).toList());
      }
    } catch (RuntimeException | java.awt.AWTError e) {
      CxVisualsClient.LOG.error("The file dialog could not open", e);
    } finally {
      OPEN.set(false);
    }
  }

  private static Path home() {
    Path user = Path.of(System.getProperty("user.home", "."));
    Path downloads = user.resolve("Downloads");
    return Files.isDirectory(downloads) ? downloads : user;
  }
}
