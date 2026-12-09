package me.cxiy.cxvisuals.mc.mixin;

import java.util.List;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SelectWorldScreen.class)
public interface SelectWorldScreenAccessor {
  @Accessor("worlds")
  List<LevelSummary> cxvisuals$worlds();
}
