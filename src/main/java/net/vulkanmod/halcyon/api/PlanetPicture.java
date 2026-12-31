package net.vulkanmod.halcyon.api;

import java.util.concurrent.CompletableFuture;

/**
 * The ground of the planet that hangs below the End, from whoever knows it: entry point "halcyon:planet". The picture is taken by an eye straight over the middle, every
 * place a direction, evenly by angle: place (i, j) of size x size lies at ((i, j) + 0.5) / size * 2 - 1 = (east, south), whose length times {@code half} is the angle from
 * straight down. Halcyon adds day and night, air, clouds and the glint of the sea.
 */
public interface PlanetPicture {
    /**
     * @param size places across; away: the eye's distance from the planet's middle, in its radii; half: angle to the edge of the picture, just the planet's limb
     * @param sunEast towards the sun at the place below the eye, for the shading of the hills (with up and south, length 1)
     */
    record View(int size, double away, double half, double sunEast, double sunUp, double sunSouth) {}

    /** @param latitude of the middle, radians; rgba: four bytes a place, colour (sRGB, matt), then 255 where open water mirrors the sun. */
    record Ground(int size, double latitude, byte[] rgba) {}

    /** Asked in every world, now and then: a good moment to begin making the picture and to keep it on the disk. Must return at once. */
    void prepare(View view);

    /** The picture for the world the player is in; null where there is none to come. Loaded or made off the render thread. */
    CompletableFuture<Ground> ground(View view);
}
