package net.vulkanmod.halcyon.rt;

import java.util.List;

/**
 * Something that puts geometry into the scene: chunks, entities, far tiles (docs/plans/M2/design.md). The scene
 * knows nothing about where the geometry comes from; a source only lists its instances, already in TLAS space.
 */
public interface AccelSource {
    String name();

    /** True once after the source's instances changed since the last call (the top level must be rebuilt). */
    default boolean consumeDirty() { return false; }

    /** True for a source whose instances change every frame (entities): kept apart, so the rest is not rewritten. */
    default boolean dynamic() { return false; }

    /** True when geometry under unchanged instances moved this frame (the top level must be refitted). */
    default boolean moved() { return false; }

    /** Adds this source's instances; positions are world coordinates minus (rebaseX, rebaseY, rebaseZ). */
    void collect(List<AccelInstance> out, long rebaseX, long rebaseY, long rebaseZ);
}
