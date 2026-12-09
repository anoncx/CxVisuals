package me.cxiy.cxvisuals.mc;

import java.util.HashMap;
import java.util.Map;
import me.cxiy.cxvisuals.core.module.KeyBinder;
import me.cxiy.cxvisuals.core.settings.KeyHandle;
import me.cxiy.cxvisuals.mc.compat.Keys;
import net.legacyfabric.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;

public final class McKeyBinder implements KeyBinder {
  private static final String PREFIX = "key." + CxVisualsClient.MOD_ID + ".";
  private static final String CATEGORY = "key.category." + CxVisualsClient.MOD_ID + ".main";

  private final Map<String, KeyBinding> mappings = new HashMap<>();

  @Override
  public KeyHandle bind(String id, String title, int defaultKey) {
    KeyBinding binding =
        KeyBindingHelper.registerKeyBinding(
            new KeyBinding(PREFIX + id, Keys.vanilla(defaultKey), CATEGORY));
    mappings.put(id, binding);
    return new McKeyHandle(binding);
  }

  public KeyBinding mapping(String id) {
    return mappings.get(id);
  }
}
