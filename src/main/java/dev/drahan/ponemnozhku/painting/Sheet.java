package dev.drahan.ponemnozhku.painting;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** A sheet of warm paper that takes pencil and watercolour. Layers multiply, so their order doesn't matter. */
final class Sheet {

    static final int WIDTH = 1080;
    static final int HEIGHT = 810;
    private static final int EDGE_REACH = 7;

    private final float[] light = new float[WIDTH * HEIGHT * 3];
    private final int seed;

    Sheet(int seed) {
        this.seed = seed;
        rows(0, HEIGHT, y -> {
            for (int x = 0; x < WIDTH; x++) {
                float grain = (Noise.fractal(x / 4f, y / 4f, 1, 3) - 0.5f) * 0.05f
                        + (Noise.fractal(x / 300f, y / 300f, 2, 2) - 0.5f) * 0.03f;
                int i = (y * WIDTH + x) * 3;
                light[i] = 0.978f + grain;
                light[i + 1] = 0.955f + grain;
                light[i + 2] = 0.905f + grain;
            }
        });
    }

    /** Draws thin, slightly shaky lines. */
    void pencil(Consumer<Graphics2D> drawing) {
        byte[] drawn = rasterize(new Rectangle(0, 0, WIDTH, HEIGHT), g -> {
            g.setStroke(new BasicStroke(2.1f));
            drawing.accept(g);
        });
        rows(0, HEIGHT, y -> {
            for (int x = 0; x < WIDTH; x++) {
                int fromX = clamp(Math.round(x + (Noise.fractal(x / 30f, y / 30f, 50, 2) - 0.5f) * 7), WIDTH);
                int fromY = clamp(Math.round(y + (Noise.fractal(x / 30f, y / 30f, 51, 2) - 0.5f) * 7), HEIGHT);
                int ink = drawn[fromY * WIDTH + fromX] & 255;
                if (ink == 0) {
                    continue;
                }
                float dark = ink / 255f * (0.15f + 0.75f * Noise.fractal(x / 2.5f, y / 2.5f, 52, 2)) * 0.85f;
                for (int c = 0; c < 3; c++) {
                    light[(y * WIDTH + x) * 3 + c] *= 1 - dark;
                }
            }
        });
    }

    /** Paints one layer. The number makes this layer's blooms and outline differ from the others. */
    void paint(Wash wash, int number) {
        int margin = Math.round(wash.wobble()) + 2 * (wash.softness() + EDGE_REACH) + 2;
        Rectangle area = wash.shape().getBounds();
        area.grow(margin, margin);
        area = area.intersection(new Rectangle(0, 0, WIDTH, HEIGHT));
        if (area.isEmpty()) {
            return;
        }
        int left = area.x;
        int top = area.y;
        int width = area.width;
        int height = area.height;
        int layer = seed + number * 131;
        byte[] shape = rasterize(area, g -> g.fill(wash.shape()));

        float[] outline = new float[width * height];
        rows(0, height, row -> {
            for (int column = 0; column < width; column++) {
                float x = (left + column) / 45f;
                float y = (top + row) / 45f;
                int fromX = Math.round(column + (Noise.fractal(x, y, layer, 4) - 0.5f) * wash.wobble() * 2);
                int fromY = Math.round(row + (Noise.fractal(x, y, layer + 99, 4) - 0.5f) * wash.wobble() * 2);
                outline[row * width + column] =
                        (shape[clamp(fromY, height) * width + clamp(fromX, width)] & 255) / 255f;
            }
        });
        float[] wide = blur(outline, width, height, EDGE_REACH);
        float[] mask = blur(outline, width, height, Math.max(1, wash.softness()));

        float[] absorbed = new float[3];
        for (int c = 0; c < 3; c++) {
            absorbed[c] = -(float) Math.log(((wash.colour() >> (16 - 8 * c) & 255) + 1) / 256.0);
        }
        rows(0, height, row -> {
            for (int column = 0; column < width; column++) {
                int i = row * width + column;
                if (mask[i] < 0.004f) {
                    continue;
                }
                int x = left + column;
                int y = top + row;
                float bloom = Noise.fractal(x / 150f, y / 150f, layer + 7, 5);
                float granulation = Noise.fractal(x / 3f, y / 3f, 5, 2) - 0.5f;
                float gathered = wash.edge() * Math.max(0, 1 - wide[i]) * 1.5f;
                float pigment = (0.35f + 1.3f * bloom + 0.55f * granulation + gathered)
                        * mask[i] * wash.strength() * wash.density().at(x, y);
                if (pigment <= 0) {
                    continue;
                }
                for (int c = 0; c < 3; c++) {
                    light[(y * WIDTH + x) * 3 + c] *= (float) Math.exp(-absorbed[c] * pigment);
                }
            }
        });
    }

    BufferedImage toImage() {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[WIDTH];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int rgb = 0;
                for (int c = 0; c < 3; c++) {
                    rgb = rgb << 8 | clamp(Math.round(light[(y * WIDTH + x) * 3 + c] * 255), 256);
                }
                row[x] = rgb;
            }
            image.setRGB(0, y, WIDTH, 1, row, 0, WIDTH);
        }
        return image;
    }

    private static byte[] rasterize(Rectangle area, Consumer<Graphics2D> drawing) {
        BufferedImage image = new BufferedImage(area.width, area.height, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(Color.WHITE);
        g.translate(-area.x, -area.y);
        drawing.accept(g);
        g.dispose();
        return ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
    }

    /** Two passes of a box blur. */
    private static float[] blur(float[] source, int width, int height, int radius) {
        float[] a = source.clone();
        float[] b = new float[source.length];
        for (int pass = 0; pass < 2; pass++) {
            float[] in = pass == 0 ? source : a.clone();
            rows(0, height, y -> {
                float sum = 0;
                for (int x = -radius; x <= radius; x++) {
                    sum += in[y * width + clamp(x, width)];
                }
                for (int x = 0; x < width; x++) {
                    b[y * width + x] = sum / (2 * radius + 1);
                    sum += in[y * width + clamp(x + radius + 1, width)] - in[y * width + clamp(x - radius, width)];
                }
            });
            rows(0, width, x -> {
                float sum = 0;
                for (int y = -radius; y <= radius; y++) {
                    sum += b[clamp(y, height) * width + x];
                }
                for (int y = 0; y < height; y++) {
                    a[y * width + x] = sum / (2 * radius + 1);
                    sum += b[clamp(y + radius + 1, height) * width + x] - b[clamp(y - radius, height) * width + x];
                }
            });
        }
        return a;
    }

    private static void rows(int from, int to, IntConsumer work) {
        IntStream.range(from, to).parallel().forEach(work);
    }

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }
}
