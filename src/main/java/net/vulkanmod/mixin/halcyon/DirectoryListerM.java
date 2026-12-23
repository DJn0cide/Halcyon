package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.renderer.texture.atlas.sources.DirectoryLister;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.vulkanmod.halcyon.material.PbrAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

/** Keeps the material and normal maps of resource packs out of the game's own atlases (PbrAtlas reads them itself). */
@Mixin(DirectoryLister.class)
public class DirectoryListerM {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"))
    private Map<ResourceLocation, Resource> halcyon$noMaps(FileToIdConverter files, ResourceManager packs) {
        return PbrAtlas.withoutMaps(files.listMatchingResources(packs), packs);
    }
}
