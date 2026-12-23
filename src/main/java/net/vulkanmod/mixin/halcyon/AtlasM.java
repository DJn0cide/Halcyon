package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.vulkanmod.halcyon.material.PbrAtlas;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** The block atlas is filled: the packs' material and normal maps get the same layout. */
@Mixin(TextureAtlas.class)
public class AtlasM {
    @Shadow @Final private ResourceLocation location;
    @Shadow private Map<ResourceLocation, TextureAtlasSprite> texturesByName;
    @Shadow private int width, height, mipLevel;

    @Inject(method = "upload", at = @At("TAIL"))
    private void halcyon$pbr(SpriteLoader.Preparations p, CallbackInfo ci) {
        if (!location.equals(TextureAtlas.LOCATION_BLOCKS)) return;
        PbrAtlas.rebuild(Minecraft.getInstance().getResourceManager(), texturesByName.values(), width, height, mipLevel + 1);
        net.vulkanmod.halcyon.rt.PrimaryPass.texturesChanged();
    }
}
