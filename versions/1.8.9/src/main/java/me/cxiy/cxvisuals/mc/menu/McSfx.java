package me.cxiy.cxvisuals.mc.menu;

import me.cxiy.cxvisuals.mc.CxVisuals;
import me.cxiy.cxvisuals.mc.CxVisualsClient;
import me.cxiy.cxvisuals.mc.gui.UiSounds;
import me.cxiy.cxvisuals.menu.views.Sfx;
import net.minecraft.util.Identifier;

/** Menu sounds, scaled by the menu volume setting. */
final class McSfx implements Sfx {
  private static final float HOVER_PITCH = 0.96F;
  private static final float HOVER_STEP = 0.03F;
  private static final float HOVER_SHARE = 0.55F;
  private static final float FULL = 100.0F;
  private static final float STEADY = 1.0F;

  private static void play(String name, float pitch, float share) {
    float volume = CxVisuals.registry().client().menuVolume.get().floatValue() / FULL * share;
    if (volume > 0.0F) {
      Identifier id = new Identifier(CxVisualsClient.MOD_ID, "menu." + name);
      UiSounds.play(id, volume, pitch);
    }
  }

  @Override
  public void hover(int column) {
    play("tick", HOVER_PITCH + HOVER_STEP * column, HOVER_SHARE);
  }

  @Override
  public void press() {
    play("thock", STEADY, STEADY);
  }

  @Override
  public void launch() {
    play("launch", STEADY, STEADY);
  }

  @Override
  public void back() {
    play("back", STEADY, STEADY);
  }

  @Override
  public void turn() {
    play("turn", STEADY, STEADY);
  }
}
