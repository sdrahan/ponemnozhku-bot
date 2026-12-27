package dev.drahan.ponemnozhku.painting;

import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.TreeSet;
import java.util.stream.IntStream;

/**
 * Experiment: splits a painting into connected regions of similar colour and similar visual weight, numbered from top
 * to bottom. It starts with a coarse grid of cells and keeps joining the two neighbours that differ least.
 */
final class Regions {

    private static final int LONG_SIDE = 110;
    /** How much distance counts compared to colour. More gives rounder regions, less follows colours further. */
    private static final float COMPACTNESS = 0.25f;

    final int width;
    final int height;
    /** Region number of every cell. */
    final int[] labels;
    /** Share of the painting's visual weight per region. */
    final double[] weights;

    private record Pair(double cost, int a, int b, int versionA, int versionB) {
    }

    /** @param channels ink densities for red, green and blue */
    Regions(Plane[] channels, int count) {
        int fullWidth = channels[0].width();
        int fullHeight = channels[0].height();
        float scale = (float) LONG_SIDE / Math.max(fullWidth, fullHeight);
        width = Math.round(fullWidth * scale);
        height = Math.round(fullHeight * scale);
        int cells = width * height;

        // Per region: weight, then weighted sums of three colours and two coordinates.
        var sums = new double[cells][6];
        var cellWeights = new double[cells];
        double total = 0;
        for (int c = 0; c < 3; c++) {
            Plane smooth = channels[c].blur(Math.round(0.6f / scale), 2);
            for (int i = 0; i < cells; i++) {
                float ink = smooth.between((i % width + 0.5f) / width, (i / width + 0.5f) / height);
                // Closer to how different two colours look than plain ink density.
                sums[i][1 + c] = 1 - Math.exp(-ink * 0.8);
            }
        }
        for (int i = 0; i < cells; i++) {
            double[] s = sums[i];
            // Bare paper still counts for something, but strong colour is what one notices.
            double weight = 0.35 + (s[1] + s[2] + s[3]) / 3;
            double grey = (s[1] + s[2] + s[3]) / 3;
            for (int c = 1; c <= 3; c++) {
                s[c] = grey + (s[c] - grey) * 1.8;
            }
            s[4] = i % width / (double) LONG_SIDE;
            s[5] = i / width / (double) LONG_SIDE;
            for (int k = 1; k < 6; k++) {
                s[k] *= weight;
            }
            s[0] = weight;
            cellWeights[i] = weight;
            total += weight;
        }

        var parent = new int[cells];
        var version = new int[cells];
        var neighbours = new TreeSet[cells];
        var queue = new PriorityQueue<Pair>(Comparator.comparingDouble(Pair::cost)
                .thenComparingInt(Pair::a).thenComparingInt(Pair::b));
        for (int i = 0; i < cells; i++) {
            parent[i] = i;
            neighbours[i] = new TreeSet<Integer>();
        }
        for (int i = 0; i < cells; i++) {
            if (i % width + 1 < width) {
                connect(neighbours, i, i + 1);
                queue.add(new Pair(cost(sums[i], sums[i + 1], total, count), i, i + 1, 0, 0));
            }
            if (i + width < cells) {
                connect(neighbours, i, i + width);
                queue.add(new Pair(cost(sums[i], sums[i + width], total, count), i, i + width, 0, 0));
            }
        }
        int left = cells;
        while (left > count) {
            Pair pair = queue.remove();
            int a = pair.a;
            int b = pair.b;
            if (parent[a] != a || parent[b] != b || version[a] != pair.versionA || version[b] != pair.versionB) {
                continue;
            }
            parent[b] = a;
            version[a]++;
            for (int k = 0; k < 6; k++) {
                sums[a][k] += sums[b][k];
            }
            for (Object next : neighbours[b]) {
                int n = (Integer) next;
                neighbours[n].remove(b);
                if (n != a) {
                    connect(neighbours, a, n);
                }
            }
            for (Object next : neighbours[a]) {
                int n = (Integer) next;
                queue.add(new Pair(cost(sums[a], sums[n], total, count), a, n, version[a], version[n]));
            }
            left--;
        }

        int[] roots = IntStream.range(0, cells).filter(i -> parent[i] == i).boxed()
                .sorted(Comparator.comparingDouble(i -> sums[i][5] / sums[i][0])).mapToInt(i -> i).toArray();
        var number = new int[cells];
        for (int r = 0; r < count; r++) {
            number[roots[r]] = r;
        }
        var joined = new int[cells];
        Arrays.setAll(joined, i -> {
            int root = i;
            while (parent[root] != root) {
                root = parent[root];
            }
            return number[root];
        });
        labels = withoutTentacles(joined, count);
        weights = new double[count];
        for (int i = 0; i < cells; i++) {
            weights[labels[i]] += cellWeights[i] / total;
        }
    }

    /** Every cell joins the region that is most common around it, so thin arms and frayed outlines disappear. */
    private int[] withoutTentacles(int[] from, int count) {
        int[] current = from;
        for (int pass = 0; pass < 3; pass++) {
            var next = new int[from.length];
            for (int i = 0; i < from.length; i++) {
                var votes = new int[count];
                for (int y = Math.max(0, i / width - 3); y <= Math.min(height - 1, i / width + 3); y++) {
                    for (int x = Math.max(0, i % width - 3); x <= Math.min(width - 1, i % width + 3); x++) {
                        votes[current[y * width + x]]++;
                    }
                }
                int best = current[i];
                for (int r = 0; r < count; r++) {
                    best = votes[r] > votes[best] ? r : best;
                }
                next[i] = best;
            }
            current = next;
        }
        return current;
    }

    @SuppressWarnings("unchecked")
    private static void connect(TreeSet<?>[] neighbours, int a, int b) {
        ((TreeSet<Integer>) neighbours[a]).add(b);
        ((TreeSet<Integer>) neighbours[b]).add(a);
    }

    private static double cost(double[] a, double[] b, double total, int count) {
        double difference = 0;
        for (int k = 1; k < 6; k++) {
            double d = a[k] / a[0] - b[k] / b[0];
            difference += d * d * (k > 3 ? COMPACTNESS : 1);
        }
        double share = (a[0] + b[0]) / total * count;
        // Two regions that together weigh much more than an equal share stay apart if anything else can be joined.
        double crowding = share > 1.6 ? 20 * share : 0.15 + share * share;
        return a[0] * b[0] / (a[0] + b[0]) * (difference + 1e-5) * crowding;
    }
}
