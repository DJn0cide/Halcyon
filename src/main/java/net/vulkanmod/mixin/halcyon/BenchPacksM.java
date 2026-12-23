package net.vulkanmod.mixin.halcyon;

import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Test runs do not depend on the resource packs the player has on: -Dhalcyon.packs=a.zip;b.zip (files of run/resourcepacks, the last on top) starts the
 * game with those; a bench run without it starts with none. The player's own list in options.txt stays as it is.
 */
@Mixin(Options.class)
public class BenchPacksM {
    @Shadow public List<String> resourcePacks;
    @Shadow public List<String> incompatibleResourcePacks;
    private List<String> halcyon$own, halcyon$ownOld;

    @Inject(method = "loadSelectedResourcePacks", at = @At("HEAD"))
    private void halcyon$swap(PackRepository repository, CallbackInfo ci) {
        String want = System.getProperty("halcyon.packs", System.getProperty("halcyon.bench.scene") == null ? null : "");
        if (want == null) return;
        halcyon$own = resourcePacks;
        halcyon$ownOld = incompatibleResourcePacks;
        resourcePacks = new ArrayList<>(halcyon$own);
        resourcePacks.removeIf(p -> p.startsWith("file/"));
        incompatibleResourcePacks = new ArrayList<>();
        for (String p : want.split(";")) if (!p.isBlank()) {
            String id = "file/" + p.trim();
            resourcePacks.add(id);
            var pack = repository.getPack(id);   // a fitting pack on the second list is not started
            if (pack != null && !pack.getCompatibility().isCompatible()) incompatibleResourcePacks.add(id);
        }
    }

    @Inject(method = "loadSelectedResourcePacks", at = @At("RETURN"))
    private void halcyon$restore(PackRepository repository, CallbackInfo ci) {
        if (halcyon$own == null) return;
        resourcePacks = halcyon$own;
        incompatibleResourcePacks = halcyon$ownOld;
        halcyon$own = halcyon$ownOld = null;
    }
}
