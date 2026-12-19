package net.vulkanmod.halcyon.material;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The material table: rows are shared and row 0 is the default. Block state lookups need the game and are tested in game. */
class MaterialsTest {
    @Test
    void defaultIsRowZero() {
        assertEquals(0, Materials.row(Material.DEFAULT));
        assertEquals(Material.DEFAULT, Materials.material(0));
    }

    @Test
    void equalMaterialsShareARow() {
        int a = Materials.row(Materials.WATER);
        int b = Materials.row(new Material(5, 0, 0, Material.Medium.WATER, Materials.WATER.absorption(), 0, 0, 0, 0));
        assertEquals(a, b);
        assertNotEquals(0, a);
        assertEquals(Material.Medium.WATER, Materials.material(a).medium());
    }

    @Test
    void differentMaterialsGetDifferentRowsBelowTheLimit() {
        int a = Materials.row(Material.DEFAULT.withEmission(7));
        int b = Materials.row(Material.DEFAULT.withEmission(9));
        assertNotEquals(a, b);
        assertTrue(Math.max(a, b) < Materials.MAX_ROWS);
    }

    @Test
    void unknownRowFallsBackToDefault() {
        assertEquals(Material.DEFAULT, Materials.material(60000));
    }
}
