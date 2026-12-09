package me.cxiy.cxvisuals.mc.mixin;

import java.util.Map;
import net.minecraft.client.texture.Texture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
  @Accessor("textures")
  Map<Identifier, Texture> cxvisuals$textures();
}
