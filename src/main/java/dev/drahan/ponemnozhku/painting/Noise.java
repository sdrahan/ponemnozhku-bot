package dev.drahan.ponemnozhku.painting;

/** Smooth value noise. The same input always gives the same output. */
final class Noise {

    private Noise() {
    }

    /** Pseudo-random value from 0 to 1 for a grid point. */
    static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffff) / (float) 0xffffff;
    }

    /** Several octaves of noise added up; averages about 0.5. */
    static float fractal(float x, float y, int seed, int octaves) {
        float sum = 0;
        float weight = 0.5f;
        float total = 0;
        for (int octave = 0; octave < octaves; octave++) {
            sum += weight * smooth(x, y, seed + octave * 17);
            total += weight;
            x *= 2.03f;
            y *= 2.03f;
            weight *= 0.5f;
        }
        return sum / total;
    }

    private static float smooth(float x, float y, int seed) {
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        float a = x - left;
        float b = y - top;
        a = a * a * (3 - 2 * a);
        b = b * b * (3 - 2 * b);
        return (hash(left, top, seed) * (1 - a) + hash(left + 1, top, seed) * a) * (1 - b)
                + (hash(left, top + 1, seed) * (1 - a) + hash(left + 1, top + 1, seed) * a) * b;
    }
}
