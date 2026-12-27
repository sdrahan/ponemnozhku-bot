package dev.drahan.ponemnozhku.painting;

import java.awt.Shape;

/**
 * One layer of watercolour.
 *
 * @param colour   what white paper looks like under one full layer
 * @param strength amount of pigment
 * @param wobble   how far the outline strays, in pixels
 * @param softness blur of the outline, in pixels
 * @param edge     how much pigment gathers along the outline
 * @param density  pigment per point, 1 being normal
 */
record Wash(Shape shape, int colour, float strength, float wobble, int softness, float edge, Density density) {

    interface Density {
        float at(float x, float y);
    }

    Wash(Shape shape, int colour, float strength, float wobble, int softness, float edge) {
        this(shape, colour, strength, wobble, softness, edge, (x, y) -> 1);
    }

    Wash diluted(float share) {
        return new Wash(shape, colour, strength * share, wobble, softness, edge, density);
    }
}
