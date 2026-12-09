package me.cxiy.cxvisuals.mc.mixin;

import net.minecraft.client.render.ModelBox;
import net.minecraft.client.util.TexturedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ModelBox.class)
public interface ModelBoxAccessor {
  @Accessor("quads")
  TexturedQuad[] cxvisuals$quads();
}
