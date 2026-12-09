package me.cxiy.cxvisuals.mc;

import java.util.Locale;
import java.util.function.Supplier;
import me.cxiy.cxvisuals.core.i18n.Lang;
import me.cxiy.cxvisuals.core.i18n.Language;
import me.cxiy.cxvisuals.core.module.ClientSettings;
import me.cxiy.cxvisuals.gui.LanguagePicker;
import me.cxiy.cxvisuals.gui.Theme;
import me.cxiy.cxvisuals.mc.gui.LanguageScreen;
import me.cxiy.cxvisuals.mc.menu.MenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.LanguageDefinition;

public final class Languages {
  private static ClientSettings client;
  private static Supplier<Theme> theme;

  private Languages() {}

  static void init(ClientSettings settings, Supplier<Theme> themes) {
    client = settings;
    theme = themes;
    Lang.use(settings.language.get());
    settings.language.onChange(Languages::changed);
  }

  static void tick(MinecraftClient mc) {
    if (client.languagePicked.get() || !(mc.currentScreen instanceof MenuScreen title)) {
      return;
    }
    Language suggested = Language.ofMinecraft(mc.options.language.toLowerCase(Locale.ROOT));
    mc.setScreen(new LanguageScreen(title, new LanguagePicker(suggested, Languages::pick), theme));
  }

  private static void pick(Language language) {
    client.language.set(language);
    client.languagePicked.set(true);
    follow(language);
  }

  private static void changed() {
    client.languagePicked.set(true);
    follow(client.language.get());
  }

  private static void follow(Language language) {
    MinecraftClient mc = MinecraftClient.getInstance();
    if (Language.ofMinecraft(mc.options.language.toLowerCase(Locale.ROOT)) == language) {
      return;
    }
    for (LanguageDefinition definition : mc.getLanguageManager().getAllLanguages()) {
      if (definition.getCode().equalsIgnoreCase(language.minecraft)) {
        mc.getLanguageManager().setLanguage(definition);
        mc.options.language = definition.getCode();
        mc.reloadResources();
        mc.options.save();
        return;
      }
    }
  }
}
