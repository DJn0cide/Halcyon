package net.vulkanmod.halcyon.material;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.vulkanmod.halcyon.rt.TraceQuality;
import net.vulkanmod.vulkan.texture.VulkanImage;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The resource packs' material and normal maps for everything that is not a chunk: mobs, armour, chests, held and dropped items (docs/plans/M5/pbr.md).
 * Each texture the game draws them with gets two images of its own size, in {@link PbrAtlas}' format, so one uv reads all three. The block atlas has its own
 * already. Read when a texture is first drawn, away from the render thread; until then (and without maps) it has none.
 */
public final class EntityMaps {
    /** Material and normal image; either may be null. */
    public record Maps(VulkanImage material, VulkanImage normal) {}
    public static final Maps NONE = new Maps(null, null);

    private static final class Entry {
        CompletableFuture<PbrAtlas.Pixels> reading;
        Maps maps = NONE;
    }

    private static final Map<VulkanImage, Entry> KNOWN = new IdentityHashMap<>();
    private static int materials, normals;

    private EntityMaps() {}

    /** The maps that go with a texture (its image and its number in the game). Render thread. */
    public static Maps of(VulkanImage colour, int id) {
        if (colour == null || !TraceQuality.pbrPacks) return NONE;
        Entry e = KNOWN.get(colour);
        if (e == null) KNOWN.put(colour, e = start(colour, id));
        if (e.reading != null && e.reading.isDone()) {
            PbrAtlas.Pixels p = e.reading.exceptionally(t -> null).join();
            e.reading = null;
            if (p != null) e.maps = upload(p);
        }
        return e.maps;
    }

    private static Entry start(VulkanImage colour, int id) {
        Entry e = new Entry();
        ResourceLocation at = null;
        net.minecraft.client.renderer.texture.AbstractTexture texture = null;
        for (var known : Minecraft.getInstance().getTextureManager().byPath.entrySet()) if (known.getValue().id == id) {
            at = known.getKey();
            texture = known.getValue();
            break;
        }
        if (at == null) return e;
        ResourceManager packs = Minecraft.getInstance().getResourceManager();
        int w = colour.width, h = colour.height;
        if (texture instanceof TextureAtlas atlas) {
            if (at.equals(TextureAtlas.LOCATION_BLOCKS)) {
                if (PbrAtlas.active()) e.maps = new Maps(PbrAtlas.material(), PbrAtlas.normal());
                return e;
            }
            var sprites = java.util.List.copyOf(atlas.texturesByName.values());
            e.reading = CompletableFuture.supplyAsync(() -> PbrAtlas.pixels(packs, sprites, w, h), Util.backgroundExecutor());
            return e;
        }
        String path = at.getPath();
        if (!path.startsWith("textures/") || !path.endsWith(".png")) return e;   // a player's skin, a map, a picture made by a mod
        ResourceLocation name = at.withPath(path.substring(9, path.length() - 4));
        e.reading = CompletableFuture.supplyAsync(() -> PbrAtlas.pixels(packs, name, w, h), Util.backgroundExecutor());
        return e;
    }

    private static Maps upload(PbrAtlas.Pixels p) {
        try (p) {
            if (p.material() != 0) materials++;
            if (p.normal() != 0) normals++;
            return new Maps(p.material() == 0 ? null : PbrAtlas.image("Halcyon mob material", p.width(), p.height(), p.material()),
                    p.normal() == 0 ? null : PbrAtlas.image("Halcyon mob normal", p.width(), p.height(), p.normal()));
        }
    }

    /** The packs changed, or the setting: everything is read again when next drawn. */
    static void clear() {
        for (Entry e : KNOWN.values()) {
            if (e.reading != null) e.reading.thenAccept(p -> { if (p != null) p.close(); });
            if (e.maps.material != null && e.maps.material != PbrAtlas.materialOrNull()) e.maps.material.free();
            if (e.maps.normal != null && e.maps.normal != PbrAtlas.normalOrNull()) e.maps.normal.free();
        }
        KNOWN.clear();
        materials = normals = 0;
    }

    /** How many material and normal maps are loaded (the bench report). */
    public static int[] count() { return new int[]{materials, normals}; }
}
