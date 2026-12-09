package me.cxiy.cxvisuals.mc.modules.shaders;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.cxiy.cxvisuals.mc.McKeyBinder;
import me.cxiy.cxvisuals.modules.shaders.ShadersModule;
import net.minecraft.entity.EntityType;

public final class Shaders {
  private static ShadersModule module;

  private Shaders() {}

  public static ShadersModule create(McKeyBinder keys) {
    module = new ShadersModule(keys);
    List<String> names = new ArrayList<>(EntityType.getEntityNames());
    Collections.sort(names);
    module.others.options(names, names);
    return module;
  }

  public static ShadersModule module() {
    return module;
  }
}
