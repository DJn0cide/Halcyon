package net.vulkanmod.halcyon.material;

import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Whether a quad's texture has no transparent texel, so it can go into the solid layer and the rays need not test it (the unique
 * opaque layer otherwise puts every solid block with the cutouts). Called by the mesh threads.
 */
public final class OpaqueQuads {
    private static final Map<TextureAtlasSprite, Boolean> SPRITES = new ConcurrentHashMap<>();

    private OpaqueQuads() {}

    public static boolean opaque(QuadView quad) {
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite sprite = SpriteFinder.get(atlas).find(quad);
        return sprite != null && SPRITES.computeIfAbsent(sprite, OpaqueQuads::scan);
    }

    private static boolean scan(TextureAtlasSprite sprite) {
        var image = sprite.contents().originalImage;   // all animation frames
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                if ((image.getPixelRGBA(x, y) >>> 24) != 255) return false;
        return true;
    }
}
