package dev.drahan.ponemnozhku.painting;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Experiment: one channel of an image. */
record Plane(int width, int height, float[] values) {

    interface Source {
        float at(int x, int y);
    }

    static Plane of(int width, int height, Source source) {
        var plane = new Plane(width, height, new float[width * height]);
        rows(height, y -> {
            for (int x = 0; x < width; x++) {
                plane.values[y * width + x] = source.at(x, y);
            }
        });
        return plane;
    }

    float at(int x, int y) {
        return values[y * width + x];
    }

    /** Reads between the pixels; x and y run from 0 to 1. */
    float between(float x, float y) {
        float px = Math.clamp(x * width - 0.5f, 0, width - 1);
        float py = Math.clamp(y * height - 0.5f, 0, height - 1);
        int left = (int) px;
        int top = (int) py;
        int right = Math.min(left + 1, width - 1);
        int bottom = Math.min(top + 1, height - 1);
        float a = px - left;
        float b = py - top;
        return (at(left, top) * (1 - a) + at(right, top) * a) * (1 - b)
                + (at(left, bottom) * (1 - a) + at(right, bottom) * a) * b;
    }

    /** Box blur; two passes look close to a Gaussian. */
    Plane blur(int radius, int passes) {
        Plane result = this;
        for (int pass = 0; pass < passes; pass++) {
            result = result.box(radius);
        }
        return result;
    }

    /** A guided filter: smooths this plane, but keeps or takes over the outlines found in the guide. */
    Plane guidedBy(Plane guide, int radius, float tolerance) {
        Plane meanGuide = guide.box(radius);
        Plane mean = box(radius);
        Plane both = of(width, height, (x, y) -> at(x, y) * guide.at(x, y)).box(radius);
        Plane square = of(width, height, (x, y) -> guide.at(x, y) * guide.at(x, y)).box(radius);
        Plane slope = of(width, height, (x, y) -> (both.at(x, y) - mean.at(x, y) * meanGuide.at(x, y))
                / (square.at(x, y) - meanGuide.at(x, y) * meanGuide.at(x, y) + tolerance));
        Plane offset = of(width, height, (x, y) -> mean.at(x, y) - slope.at(x, y) * meanGuide.at(x, y)).box(radius);
        Plane smoothSlope = slope.box(radius);
        return of(width, height, (x, y) -> smoothSlope.at(x, y) * guide.at(x, y) + offset.at(x, y));
    }

    private Plane box(int radius) {
        var across = new Plane(width, height, new float[values.length]);
        var result = new Plane(width, height, new float[values.length]);
        float share = 1f / (2 * radius + 1);
        rows(height, y -> {
            double sum = 0;
            for (int x = -radius; x <= radius; x++) {
                sum += at(Math.clamp(x, 0, width - 1), y);
            }
            for (int x = 0; x < width; x++) {
                across.values[y * width + x] = (float) sum * share;
                sum += at(Math.min(x + radius + 1, width - 1), y) - at(Math.max(x - radius, 0), y);
            }
        });
        // Whole rows at a time: much kinder to the cache than going down column by column.
        int band = 64;
        rows((width + band - 1) / band, b -> {
            int from = b * band;
            int to = Math.min(width, from + band);
            var sum = new double[to - from];
            for (int y = -radius; y <= radius; y++) {
                for (int x = from; x < to; x++) {
                    sum[x - from] += across.at(x, Math.clamp(y, 0, height - 1));
                }
            }
            for (int y = 0; y < height; y++) {
                int enters = Math.min(y + radius + 1, height - 1);
                int leaves = Math.max(y - radius, 0);
                for (int x = from; x < to; x++) {
                    result.values[y * width + x] = (float) sum[x - from] * share;
                    sum[x - from] += across.at(x, enters) - across.at(x, leaves);
                }
            }
        });
        return result;
    }

    static void rows(int count, IntConsumer work) {
        IntStream.range(0, count).parallel().forEach(work);
    }
}
