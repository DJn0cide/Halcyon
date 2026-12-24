package net.vulkanmod.halcyon.rt;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;

import static net.vulkanmod.halcyon.rt.Overlay.Fate.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OverlayTest {
    private static Overlay.Fate world(String shader, VertexFormat format, VertexFormat.Mode mode) { return Overlay.fate(shader, format, mode, false, false); }

    @Test void raysTakeMobsAndBlocks() {
        assertEquals(RAYS, world("rendertype_entity_cutout_no_cull", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS));
        assertEquals(RAYS, world("rendertype_eyes", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS));
        assertEquals(RAYS, world("rendertype_translucent_moving_block", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS));
    }

    @Test void whatRaysCannotDrawIsKept() {
        assertEquals(KEEP, world("particle", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS));
        assertEquals(KEEP, world("rendertype_text", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS));
        assertEquals(KEEP, world("rendertype_lines", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES));
        assertEquals(KEEP, world("rendertype_crumbling", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS));
        assertEquals(KEEP, world("rendertype_energy_swirl", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS));
    }

    @Test void whatRaysDrawThemselvesIsDropped() {
        assertEquals(DROP, Overlay.fate("position", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, false, true));
        assertEquals(DROP, world("rendertype_entity_shadow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS));
        assertEquals(DROP, world("rendertype_entity_glint_direct", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS));
        assertEquals(DRAW, world("rendertype_outline", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS));
    }
}
