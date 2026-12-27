package dev.drahan.ponemnozhku.painting;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Set;

/**
 * Experiment: turns one finished painting into a pencil sketch and everything between the sketch and the painting.
 *
 * <p>Colours are kept as ink density (0 is white, more is darker), so that thinning them looks like adding water and
 * not like fading a photo. The same image always gives the same pictures.
 */
final class RealPainting {

    static final int PARTS = 6;
    private static final int MARGIN = 26;
    private static final float PALE = 0.3f;
    private static final float[] PAPER = {0.978f, 0.955f, 0.905f};

    private final int width;
    private final int height;
    private final int seed;
    /** The painting on its sheet, with the margin repeating the outermost pixels. */
    private final Plane[] ink = new Plane[3];
    private final Plane light;
    private final Plane pencil;
    final Regions regions;

    RealPainting(BufferedImage image, int seed) {
        this.seed = seed;
        width = image.getWidth() + 2 * MARGIN;
        height = image.getHeight() + 2 * MARGIN;
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        for (int c = 0; c < 3; c++) {
            int shift = 16 - 8 * c;
            ink[c] = Plane.of(width, height, (x, y) -> {
                int px = Math.clamp(x - MARGIN, 0, image.getWidth() - 1);
                int py = Math.clamp(y - MARGIN, 0, image.getHeight() - 1);
                return -(float) Math.log(((pixels[py * image.getWidth() + px] >> shift & 255) + 1) / 256.0);
            });
        }
        light = Plane.of(width, height, (x, y) ->
                (float) Math.exp(-(0.3f * ink[0].at(x, y) + 0.55f * ink[1].at(x, y) + 0.15f * ink[2].at(x, y))));
        regions = new Regions(ink, PARTS);
        pencil = pencil();
    }

    /** Each part belongs to one region. After the day has ended, the other regions are finished in pale colours. */
    BufferedImage byArea(Set<Integer> painted, boolean finished) {
        Plane cells = Plane.of(regions.width, regions.height, (x, y) ->
                painted.contains(regions.labels[y * regions.width + x]) ? 1 : 0);
        Plane covered = Plane.of(width, height, (x, y) -> {
            float wobbleX = (Noise.fractal(x / 40f, y / 40f, seed + 1, 3) - 0.5f) * 14;
            float wobbleY = (Noise.fractal(x / 40f, y / 40f, seed + 2, 3) - 0.5f) * 14;
            return cells.between((x + wobbleX) / width, (y + wobbleY) / height);
        }).guidedBy(light, 22, 0.004f);
        // Very thin colour runs further out than the wash itself.
        Plane run = covered.blur(22, 2);
        float rest = finished ? PALE : 0;
        return compose((x, y, c) -> {
            float wet = bleed(covered.at(x, y), x, y);
            float tint = 0.16f * Math.clamp(run.at(x, y) * 1.6f, 0, 1);
            float share = Math.max(wet, tint);
            float gathered = 1 + 0.35f * wet * wet * (1 - wet) * 4 * (1 - rest);
            return ink[c].at(x, y) * (rest + (1 - rest) * share) * gathered;
        }, (x, y) -> 1 - bleed(covered.at(x, y), x, y) * 0.95f);
    }

    /** The whole sheet develops at once: pale washes first, then colour, then detail. */
    BufferedImage byLayer(float done, boolean finished) {
        if (finished) {
            float strength = PALE + (1 - PALE) * done;
            return compose((x, y, c) -> ink[c].at(x, y) * strength, (x, y) -> 1 - done);
        }
        var washes = new Plane[3];
        var colours = new Plane[3];
        for (int c = 0; c < 3; c++) {
            washes[c] = ink[c].guidedBy(light, 26, 0.02f);
            colours[c] = ink[c].guidedBy(light, 8, 0.003f);
        }
        return compose((x, y, c) -> {
            float t = progress(done, x, y) * 3;
            float wash = washes[c].at(x, y) * 0.5f;
            float colour = colours[c].at(x, y) * 0.92f;
            return t < 1 ? wash * t
                    : t < 2 ? wash + (colour - wash) * (t - 1)
                    : colour + (ink[c].at(x, y) - colour) * (t - 2);
        }, (x, y) -> 1 - done * 0.95f);
    }

    /** Some spots are ahead of others, as if the paint had been taken up unevenly. */
    private float progress(float done, int x, int y) {
        float uneven = (Noise.fractal(x / 130f, y / 130f, seed + 5, 4) - 0.5f) * 1.2f;
        return Math.clamp(done + uneven * done * (1 - done) * 2, 0, 1);
    }

    /** Turns the smooth edge of a region into an uneven wet one. Fully painted and fully empty stay as they are. */
    private float bleed(float covered, int x, int y) {
        float c = Math.clamp(covered, 0, 1);
        if (c < 0.01f || c > 0.99f) {
            return c < 0.5f ? 0 : 1;
        }
        float uneven = Noise.fractal(x / 26f, y / 26f, seed + 3, 4) - 0.5f;
        return smoothstep(0.08f, 0.92f, c + uneven * 4 * c * (1 - c) * 0.9f);
    }

    /** Thin outlines, fainter ones for large soft forms, and some hatching where the painting is dark. */
    private Plane pencil() {
        Plane fine = null;
        Plane broad = null;
        for (int c = 0; c < 3; c++) {
            // The texture of the paper and single brush hairs are not worth a line.
            Plane calm = ink[c].guidedBy(light, 6, 0.004f);
            fine = darker(fine, outlines(calm.blur(1, 2), 3));
            broad = darker(broad, outlines(calm.blur(4, 2), 9));
        }
        Plane thin = fine;
        Plane wide = broad;
        float thinLevel = level(thin);
        float wideLevel = level(wide);
        Plane tone = light.blur(6, 2);
        return Plane.of(width, height, (x, y) -> {
            float line = smoothstep(0.18f, 1.7f, thin.at(x, y) / thinLevel);
            float form = smoothstep(0.3f, 1.3f, wide.at(x, y) / wideLevel);
            float stroke = smoothstep(0.42f, 0.72f, Noise.fractal((x + y) / 3.2f, (x - y) / 70f, 53, 2));
            float shade = smoothstep(0.15f, 0.95f, 1 - tone.at(x, y)) * stroke;
            float grain = 0.4f + 0.9f * Noise.fractal(x / 2.5f, y / 2.5f, 52, 2);
            return (0.85f * line + 0.16f * form + 0.20f * shade) * grain;
        });
    }

    private Plane outlines(Plane plane, int radius) {
        Plane around = plane.blur(radius, 2);
        return Plane.of(width, height, (x, y) -> plane.at(x, y) - around.at(x, y));
    }

    private Plane darker(Plane a, Plane b) {
        return a == null ? b : Plane.of(width, height, (x, y) -> Math.max(a.at(x, y), b.at(x, y)));
    }

    /** What counts as a strong line in this painting; pale paintings get as clear a sketch as dark ones. */
    private static float level(Plane lines) {
        var sample = new float[lines.values().length / 16];
        for (int i = 0; i < sample.length; i++) {
            sample[i] = lines.values()[i * 16];
        }
        Arrays.sort(sample);
        return Math.max(0.045f, sample[(int) (sample.length * 0.96f)]);
    }

    private interface Ink {
        float at(int x, int y, int channel);
    }

    /** Puts pencil and paint on warm paper; the painting ends a little unevenly before the edge of the sheet. */
    private BufferedImage compose(Ink paint, Plane.Source pencilLeft) {
        var pixels = new int[width * height];
        Plane.rows(height, y -> {
            for (int x = 0; x < width; x++) {
                float edge = Math.min(Math.min(x, width - 1 - x), Math.min(y, height - 1 - y));
                float inside = edge > 2 * MARGIN ? 1 : smoothstep(MARGIN - 4, MARGIN + 3,
                        edge + (Noise.fractal(x / 35f, y / 35f, seed + 4, 4) - 0.5f) * 16);
                float grain = (Noise.fractal(x / 4f, y / 4f, 1, 3) - 0.5f) * 0.05f
                        + (Noise.fractal(x / 300f, y / 300f, 2, 2) - 0.5f) * 0.03f;
                float dark = inside == 0 ? 0 : pencil.at(x, y) * pencilLeft.at(x, y);
                int rgb = 0;
                for (int c = 0; c < 3; c++) {
                    float paper = -(float) Math.log(Math.min(1, PAPER[c] + grain));
                    float painted = inside == 0 ? 0 : paint.at(x, y, c);
                    // Paint covers the paper's own tint, so a finished painting keeps its exact colours.
                    float full = ink[c].at(x, y);
                    float cover = full < 0.004f ? 0 : Math.min(1, painted / full);
                    float density = paper * (1 - cover * inside) + (painted + dark) * inside;
                    rgb = rgb << 8 | Math.clamp(Math.round((float) Math.exp(-density) * 256 - 1), 0, 255);
                }
                pixels[y * width + x] = rgb;
            }
        });
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    private static float smoothstep(float from, float to, float value) {
        float t = Math.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
