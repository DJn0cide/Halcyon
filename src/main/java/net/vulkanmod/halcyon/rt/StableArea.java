package net.vulkanmod.halcyon.rt;

/** Implemented by AreaBuffer through AreaBufferM when ray tracing frame work is on: its number that survives reallocation. */
public interface StableArea {
    int halcyon$stableId();
}
