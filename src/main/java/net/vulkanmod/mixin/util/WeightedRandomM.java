package net.vulkanmod.mixin.util;

import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.random.WeightedRandom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import java.util.List;
import java.util.Optional;

@Mixin(WeightedRandom.class)
public class WeightedRandomM {
    /**
     * @author Halcyon
     * @reason asked for every grass, stone, sand... block that is meshed: 100 MB of iterators a second in flight
     */
    @Overwrite
    public static <T extends WeightedEntry> Optional<T> getWeightedItem(List<T> entries, int weight) {
        for (int i = 0, n = entries.size(); i < n; i++) {
            T e = entries.get(i);
            weight -= e.getWeight().asInt();
            if (weight < 0) return Optional.of(e);
        }
        return Optional.empty();
    }
}
