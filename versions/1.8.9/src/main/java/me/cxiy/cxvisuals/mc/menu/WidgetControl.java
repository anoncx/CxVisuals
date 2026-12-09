package me.cxiy.cxvisuals.mc.menu;

import java.util.List;
import me.cxiy.cxvisuals.gui.StyledText;
import me.cxiy.cxvisuals.mc.mixin.ButtonAccessor;
import me.cxiy.cxvisuals.mc.mixin.OptionSliderAccessor;
import me.cxiy.cxvisuals.mc.mixin.ScreenAccessor;
import me.cxiy.cxvisuals.mc.mixin.SoundSliderAccessor;
import me.cxiy.cxvisuals.menu.model.Control;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.OptionSliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.resource.language.I18n;

/** A vanilla button, slider or text field seen as a themed control. */
final class WidgetControl implements Control {
  private static final String SEPARATOR = ": ";
  private static final String ELLIPSIS = "...";
  private static final int SLIDER_INSET = 4;

  private final Screen screen;
  private final ButtonWidget button;
  private final TextFieldWidget field;
  private final List<TextFieldWidget> peers;
  private final String caption;
  private final Kind kind;
  private final boolean leads;

  private WidgetControl(
      Screen screen,
      ButtonWidget button,
      TextFieldWidget field,
      List<TextFieldWidget> peers,
      String caption,
      Kind kind,
      boolean leads) {
    this.screen = screen;
    this.button = button;
    this.field = field;
    this.peers = peers;
    this.caption = caption;
    this.kind = kind;
    this.leads = leads;
  }

  /** Wraps a visible button; the kind follows the widget type and the shape of its label. */
  static WidgetControl of(Screen screen, ButtonWidget button, boolean leads) {
    Kind kind = Kind.BUTTON;
    if (button instanceof OptionSliderWidget || button instanceof SoundSliderAccessor) {
      kind = Kind.SLIDER;
    } else if (button.message.contains(SEPARATOR)) {
      String value = after(StyledText.strip(button.message));
      boolean toggle =
          value.equals(I18n.translate("options.on")) || value.equals(I18n.translate("options.off"));
      kind = toggle ? Kind.TOGGLE : Kind.CYCLE;
    }
    return new WidgetControl(screen, button, null, null, null, kind, leads);
  }

  /** Wraps a text field; {@code peers} are all the screen's fields, so editing can focus one. */
  static WidgetControl of(
      Screen screen, TextFieldWidget field, List<TextFieldWidget> peers, String caption) {
    return new WidgetControl(screen, null, field, peers, caption, Kind.TEXT, false);
  }

  private static String after(String text) {
    int at = text.lastIndexOf(SEPARATOR);
    return at < 0 ? "" : text.substring(at + SEPARATOR.length());
  }

  @Override
  public Kind kind() {
    return kind;
  }

  @Override
  public String label() {
    if (field != null) {
      return caption;
    }
    String text = StyledText.strip(button.message).strip();
    if (kind != Kind.BUTTON) {
      int at = text.lastIndexOf(SEPARATOR);
      return at < 0 ? text : text.substring(0, at);
    }
    return text.endsWith(ELLIPSIS)
        ? text.substring(0, text.length() - ELLIPSIS.length()).stripTrailing()
        : text;
  }

  @Override
  public String value() {
    return button == null || kind == Kind.BUTTON ? "" : after(StyledText.strip(button.message));
  }

  @Override
  public boolean on() {
    return kind == Kind.TOGGLE && value().equals(I18n.translate("options.on"));
  }

  @Override
  public boolean enabled() {
    return field != null || button.active;
  }

  @Override
  public boolean leads() {
    return leads;
  }

  @Override
  public float fraction() {
    if (kind != Kind.SLIDER) {
      return 0.0F;
    }
    return button instanceof SoundSliderAccessor sound
        ? sound.cxvisuals$volume()
        : ((OptionSliderAccessor) button).cxvisuals$value();
  }

  @Override
  public void fraction(float next) {
    if (kind != Kind.SLIDER) {
      return;
    }
    if (button instanceof SoundSliderAccessor sound) {
      sound.cxvisuals$pressed(true);
    } else {
      ((OptionSliderWidget) button).dragging = true;
    }
    int travel = button.getWidth() - SLIDER_INSET * 2;
    int mouseX = button.x + SLIDER_INSET + Math.round(next * travel);
    MinecraftClient client = MinecraftClient.getInstance();
    ((ButtonAccessor) button).cxvisuals$mouseDragged(client, mouseX, button.y);
  }

  @Override
  public void release() {
    if (button != null) {
      button.mouseReleased(0, 0);
    }
  }

  @Override
  public void press() {
    if (button != null && button.active) {
      button.playDownSound(MinecraftClient.getInstance().getSoundManager());
      ((ScreenAccessor) screen).cxvisuals$buttonClicked(button);
    }
  }

  @Override
  public String text() {
    return field == null ? "" : field.getText();
  }

  /**
   * Sets the field, then lets the screen run its own key handling with that field focused so
   * its derived state (enabled buttons, folder names) follows the text.
   */
  @Override
  public void text(String next) {
    if (field == null || next.equals(field.getText())) {
      return;
    }
    for (TextFieldWidget peer : peers) {
      peer.setFocused(peer == field);
    }
    field.setText(next);
    ((ScreenAccessor) screen).cxvisuals$keyPressed('\0', 0);
    for (TextFieldWidget peer : peers) {
      peer.setFocused(false);
    }
  }

  @Override
  public int limit() {
    return field == null ? Control.super.limit() : field.getMaxLength();
  }
}
