package me.cxiy.cxvisuals.mc;

import me.cxiy.cxvisuals.core.settings.KeyHandle;
import me.cxiy.cxvisuals.mc.compat.Keys;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;

final class McKeyHandle implements KeyHandle {
  private final KeyBinding binding;

  McKeyHandle(KeyBinding binding) {
    this.binding = binding;
  }

  @Override
  public String label() {
    int code = binding.getCode();
    return code == 0 ? "NONE" : GameOptions.getFormattedNameForKeyCode(code);
  }

  @Override
  public void rebind(int keyCode, int scanCode) {
    binding.setCode(Keys.vanilla(keyCode));
    KeyBinding.updateKeysByCode();
    MinecraftClient.getInstance().options.save();
  }
}
