package me.cxiy.cxvisuals.mc.menu;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.mixin.ListWidgetAccessor;
import me.cxiy.cxvisuals.mc.mixin.ScreenAccessor;
import me.cxiy.cxvisuals.menu.model.Control;
import me.cxiy.cxvisuals.menu.model.Form;
import me.cxiy.cxvisuals.menu.model.FormSource;
import me.cxiy.cxvisuals.menu.model.ItemList;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ListWidget;
import net.minecraft.client.gui.widget.OptionButtonWidget;
import net.minecraft.client.gui.widget.OptionSliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.resource.language.I18n;
import org.lwjgl.input.Keyboard;

/**
 * Feeds the themed form page from a vanilla screen: its buttons, text fields, list and the
 * strings it drew. Every press and edit is passed back to the vanilla widgets.
 */
final class FormBridge implements FormSource {
  private static final int FOOTER = 60;
  private static final int LABEL_REACH = 24;
  private static final int BACK_ID = 200;
  private static final int[] OWN_KEYS = {256, 257, 335, 32, 258, 262, 263, 264, 265};
  private static final String[] BACK_KEYS = {"gui.done", "gui.back", "gui.cancel", "gui.no"};
  private static final Comparator<Part> READING =
      Comparator.<Part>comparingInt(part -> part.y).thenComparingInt(part -> part.x);

  /** A control or caption placed on the vanilla screen. */
  private record Part(int x, int y, Control control, String caption) {}

  private final Screen screen;
  private final List<Captions.Line> captions = new ArrayList<>();
  private long signature = Long.MIN_VALUE;

  FormBridge(Screen screen) {
    this.screen = screen;
  }

  /** Whether every widget on the screen can be shown as a themed control. */
  static boolean adaptable(Screen screen) {
    for (ButtonWidget button : buttons(screen)) {
      if (!themable(button.getClass())) {
        return false;
      }
    }
    List<ListWidget> lists = held(screen, ListWidget.class);
    if (lists.size() > 1) {
      return false;
    }
    return lists.isEmpty()
        || screen instanceof SelectWorldScreen
        || screen instanceof MultiplayerScreen;
  }

  /**
   * Plain buttons, option widgets, and buttons a screen declares itself (the Realms and sound
   * sliders, skin toggles). Those only change click sound, label or drag, which the controls
   * drive through the widget's own methods.
   */
  private static boolean themable(Class<?> type) {
    if (type == ButtonWidget.class
        || type == OptionButtonWidget.class
        || type == OptionSliderWidget.class) {
      return true;
    }
    Class<?> owner = type.getEnclosingClass();
    return type.getSuperclass() == ButtonWidget.class
        && owner != null
        && Screen.class.isAssignableFrom(owner);
  }

  private static List<ButtonWidget> buttons(Screen screen) {
    return ((ScreenAccessor) screen).cxvisuals$buttons();
  }

  /** Non-null instances of {@code type} held in fields of the screen's class chain. */
  private static <T> List<T> held(Screen screen, Class<T> type) {
    List<T> found = new ArrayList<>();
    for (Class<?> at = screen.getClass(); at != Screen.class; at = at.getSuperclass()) {
      for (Field field : at.getDeclaredFields()) {
        if (!type.isAssignableFrom(field.getType())) {
          continue;
        }
        try {
          field.setAccessible(true);
          Object value = field.get(screen);
          if (value != null) {
            found.add(type.cast(value));
          }
        } catch (ReflectiveOperationException e) {
          CxVisualsClient.LOG.error("Cannot read {} of {}", field.getName(), at.getName(), e);
        }
      }
    }
    return found;
  }

  private List<TextFieldWidget> fields() {
    return held(screen, TextFieldWidget.class);
  }

  private ListWidget list() {
    List<ListWidget> lists = held(screen, ListWidget.class);
    return lists.isEmpty() ? null : lists.get(0);
  }

  /** Runs the vanilla draw and keeps the strings it drew; the themed page reads them next. */
  void capture(Runnable render) {
    Captions.record(captions, render);
  }

  private long stamp() {
    long hash = 17L;
    for (ButtonWidget button : buttons(screen)) {
      hash = hash * 31L + System.identityHashCode(button);
      hash = hash * 31L + (button.visible ? 1L : 0L);
    }
    for (TextFieldWidget field : fields()) {
      hash = hash * 31L + System.identityHashCode(field);
      hash = hash * 31L + (field.isVisible() ? 1L : 0L);
    }
    ListWidget list = list();
    if (list != null) {
      hash = hash * 31L + ((ListWidgetAccessor) list).cxvisuals$entryCount();
    }
    for (Captions.Line line : captions) {
      hash = hash * 31L + (line.centered() ? line.text().hashCode() : 1L);
    }
    return hash;
  }

  private ItemList items(ListWidget list) {
    if (screen instanceof SelectWorldScreen worlds) {
      return new WorldItems(worlds, list);
    }
    return new ServerItems((MultiplayerScreen) screen, (MultiplayerServerListWidget) list);
  }

  @Override
  public boolean changed() {
    return stamp() != signature;
  }

  @Override
  public void back() {
    for (String key : BACK_KEYS) {
      String label = I18n.translate(key);
      for (ButtonWidget button : buttons(screen)) {
        if (button.visible && button.active && button.message.equals(label)) {
          WidgetControl.of(screen, button, false).press();
          return;
        }
      }
    }
    ((ScreenAccessor) screen).cxvisuals$keyPressed('\u001b', Keyboard.KEY_ESCAPE);
  }

  @Override
  public boolean key(int keyCode, int scanCode, int modifiers) {
    for (int owned : OWN_KEYS) {
      if (owned == keyCode) {
        return false;
      }
    }
    char character = Keyboard.getEventCharacter();
    if (character >= ' ' && character != 127) {
      return false;
    }
    ((ScreenAccessor) screen).cxvisuals$keyPressed(character, scanCode);
    return true;
  }

  @Override
  public Form read() {
    signature = stamp();
    Form next = new Form();
    List<Captions.Line> centered = new ArrayList<>();
    List<Captions.Line> left = new ArrayList<>();
    for (Captions.Line line : captions) {
      if (!plain(line).isBlank()) {
        (line.centered() ? centered : left).add(line);
      }
    }
    centered.sort(Comparator.comparingInt(Captions.Line::y));
    if (!centered.isEmpty()) {
      next.title = plain(centered.remove(0));
    }

    List<Part> rows = new ArrayList<>();
    List<TextFieldWidget> fields = fields();
    for (TextFieldWidget field : fields) {
      field.setFocused(false);
      if (field.isVisible()) {
        Captions.Line label = labelFor(field, left);
        left.remove(label);
        String caption = label == null ? "" : plain(label);
        Control control = WidgetControl.of(screen, field, fields, caption);
        rows.add(new Part(field.x, field.y, control, null));
      }
    }

    List<ButtonWidget> buttons = new ArrayList<>();
    ListWidget list = list();
    boolean simple = list == null;
    for (ButtonWidget button : buttons(screen)) {
      if (button.visible) {
        buttons.add(button);
        simple &= WidgetControl.of(screen, button, false).kind() == Control.Kind.BUTTON;
      }
    }
    for (Part row : rows) {
      simple &= row.control.kind() == Control.Kind.TEXT;
    }
    buttons.sort(
        Comparator.<ButtonWidget>comparingInt(button -> button.y)
            .thenComparingInt(button -> button.x));
    for (ButtonWidget button : buttons) {
      if (simple || isAction(button)) {
        next.actions.add(WidgetControl.of(screen, button, next.actions.isEmpty()));
      } else {
        rows.add(new Part(button.x, button.y, WidgetControl.of(screen, button, false), null));
      }
    }

    List<Captions.Line> rest = new ArrayList<>(centered);
    rest.addAll(left);
    if (simple) {
      rest.sort(Comparator.comparingInt(Captions.Line::y));
      for (Captions.Line line : rest) {
        next.lines.add(plain(line));
      }
    } else {
      for (Captions.Line line : rest) {
        rows.add(new Part(line.x(), line.y(), null, plain(line)));
      }
    }
    rows.sort(READING);
    for (Part row : rows) {
      next.rows.add(row.control == null ? Form.Row.caption(row.caption) : Form.Row.of(row.control));
    }
    if (list != null) {
      next.items = items(list);
    }
    next.busy =
        screen instanceof ConnectScreen
            || screen instanceof ProgressScreen
            || screen instanceof DownloadingTerrainScreen;
    return next;
  }

  private static String plain(Captions.Line line) {
    return StyledText.strip(line.text()).strip();
  }

  /** The closest left-aligned string just above (or level with) the field. */
  private static Captions.Line labelFor(TextFieldWidget field, List<Captions.Line> left) {
    Captions.Line best = null;
    for (Captions.Line line : left) {
      int above = field.y - line.y();
      if (above >= 0 && above <= LABEL_REACH && (best == null || line.y() > best.y())) {
        best = line;
      }
    }
    return best;
  }

  private boolean isAction(ButtonWidget button) {
    if (button.id == BACK_ID || button.y >= screen.height - FOOTER) {
      return true;
    }
    for (String key : BACK_KEYS) {
      if (button.message.equals(I18n.translate(key))) {
        return true;
      }
    }
    return false;
  }
}
