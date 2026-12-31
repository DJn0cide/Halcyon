package net.vulkanmod.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class MixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
        // LWJGL puts the list of the card's extensions on its stack of 64 KB a thread; NVIDIA's (292 on an RTX 4060) takes 76. Must be set before LWJGL's first use.
        if (System.getProperty("org.lwjgl.system.stackSize") == null) System.setProperty("org.lwjgl.system.stackSize", "512");
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // The ray tracing frame work is not compiled in when it is switched off (CLAUDE.md, docs/base).
        if (mixinClassName.contains(".halcyon.accel."))
            return !"false".equals(System.getProperty("halcyon.rt.accel"));   // RtSupport.wanted, whose class must not load this early
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {

    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

    }
}
