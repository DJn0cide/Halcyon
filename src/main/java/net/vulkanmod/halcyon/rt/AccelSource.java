package net.vulkanmod.halcyon.rt;

import java.util.List;

/**
 * Something that puts geometry into the scene: chunks, entities, far tiles (docs/plans/M2/design.md). The scene
 * knows nothing about where the geometry comes from; a source only lists its instances, already in TLAS space.
 */
public interface AccelSource {
    String name();

    /** Adds this source's instances; positions are world coordinates minus (rebaseX, rebaseY, rebaseZ). */
    void collect(List<AccelInstance> out, long rebaseX, long rebaseY, long rebaseZ);
}
