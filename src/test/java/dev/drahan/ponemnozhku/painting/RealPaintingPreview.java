package dev.drahan.ponemnozhku.painting;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Experiment, not a test: shows how four real paintings look when they are revealed step by step. Arguments: the
 * folder with the four downloaded images and the folder for the results. The images are not in git; see SOURCES.
 */
class RealPaintingPreview {

    private static final int LONG_SIDE = 1028;

    /** One museum image; the crop (left, top, right, bottom as shares) removes the mount around the painting. */
    private record Source(String file, String title, String museum, String record, String image,
                          double[] crop) {
    }

    private static final List<Source> SOURCES = List.of(
            new Source("met-16577", "Henry Farrer, Winter Scene in Moonlight, 1869", "The Met, public domain",
                    "https://www.metmuseum.org/art/collection/search/16577",
                    "https://images.metmuseum.org/CRDImages/ad/original/DT1541.jpg",
                    new double[]{0.026, 0.018, 0.985, 0.985}),
            new Source("aic-16779", "Winslow Homer, Breaking Storm, Coast of Maine, 1894",
                    "Art Institute of Chicago, public domain",
                    "https://www.artic.edu/artworks/16779",
                    "https://www.artic.edu/iiif/2/6794f986-98db-4e2e-9b38-8d13b7201d10/full/843,/0/default.jpg",
                    new double[]{0.006, 0.006, 0.994, 0.994}),
            new Source("met-11376", "John La Farge, Wild Roses and Irises, 1887", "The Met, public domain",
                    "https://www.metmuseum.org/art/collection/search/11376",
                    "https://images.metmuseum.org/CRDImages/ad/original/DP119120.jpg",
                    new double[]{0.065, 0.05, 0.925, 0.875}),
            new Source("aic-39008", "George Pyne, High Street, Eton, c. 1845",
                    "Art Institute of Chicago, public domain",
                    "https://www.artic.edu/artworks/39008",
                    "https://www.artic.edu/iiif/2/4fd2664d-c81f-fd65-adbe-6bbf6cf4f85b/full/843,/0/default.jpg",
                    new double[]{0.018, 0.03, 0.978, 0.94}));

    private record Shot(String label, BufferedImage image) {
    }

    public static void main(String[] args) throws IOException {
        var results = new File(args[1]);
        results.mkdirs();
        for (Source source : SOURCES) {
            BufferedImage prepared = prepare(ImageIO.read(new File(args[0], source.file + ".jpg")), source.crop);
            ImageIO.write(prepared, "png", new File(results, source.file + "-prepared.png"));
            var painting = new RealPainting(prepared, source.file.hashCode());
            Set<Integer> all = IntStream.range(0, RealPainting.PARTS).boxed().collect(Collectors.toSet());

            var shots = new ArrayList<Shot>();
            shots.add(new Shot("Sketch", painting.byArea(Set.of(), false)));
            shots.add(new Shot("AREA: 3 of 6 (parts 1, 3, 5)", painting.byArea(Set.of(0, 2, 4), false)));
            shots.add(new Shot("AREA: only parts 2 and 5", painting.byArea(Set.of(1, 4), false)));
            shots.add(new Shot("AREA: 3 of 6, end of day", painting.byArea(Set.of(0, 2, 4), true)));
            shots.add(new Shot("Finished", painting.byArea(all, false)));
            shots.add(new Shot("LAYER: a third done", painting.byLayer(1 / 3f, false)));
            shots.add(new Shot("LAYER: half done", painting.byLayer(0.5f, false)));
            shots.add(new Shot("LAYER: half done, end of day", painting.byLayer(0.5f, true)));
            write(shots, 4, 800, source.title + "  ·  " + source.museum, new File(results, source.file + ".jpg"));

            ImageIO.write(shots.get(1).image, "png", new File(results, source.file + "-area-full-size.png"));

            var parts = new ArrayList<Shot>();
            parts.add(new Shot("The six parts", map(painting.regions)));
            for (int part : all) {
                String weight = " (" + Math.round(painting.regions.weights[part] * 100) + "% of the weight)";
                parts.add(new Shot("Only part " + (part + 1) + weight, painting.byArea(Set.of(part), false)));
            }
            for (int part : new int[]{0, 5}) {
                Set<Integer> others = all.stream().filter(i -> i != part).collect(Collectors.toSet());
                parts.add(new Shot("All but part " + (part + 1), painting.byArea(others, false)));
            }
            write(parts, 3, 640, source.title, new File(results, source.file + "-parts.jpg"));
        }
    }

    static BufferedImage prepare(BufferedImage image, double[] crop) {
        int left = (int) (image.getWidth() * crop[0]);
        int top = (int) (image.getHeight() * crop[1]);
        int right = (int) (image.getWidth() * crop[2]);
        int bottom = (int) (image.getHeight() * crop[3]);
        double scale = (double) LONG_SIDE / Math.max(right - left, bottom - top);
        return scaled(image.getSubimage(left, top, right - left, bottom - top), scale);
    }

    private static BufferedImage scaled(BufferedImage image, double scale) {
        // Halving first avoids the jagged look of one big step down.
        BufferedImage current = image;
        double left = scale;
        while (true) {
            double step = left < 0.5 ? 0.5 : left;
            var next = new BufferedImage((int) Math.round(current.getWidth() * step),
                    (int) Math.round(current.getHeight() * step), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, step == 0.5
                    ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(current, 0, 0, next.getWidth(), next.getHeight(), null);
            g.dispose();
            current = next;
            if (step == left) {
                return current;
            }
            left /= step;
        }
    }

    private static BufferedImage map(Regions regions) {
        int[] colours = {0x4E79A7, 0xF28E2B, 0x59A14F, 0xE15759, 0xB07AA1, 0xEDC948};
        var image = new BufferedImage(regions.width, regions.height, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < regions.labels.length; i++) {
            image.setRGB(i % regions.width, i / regions.width, colours[regions.labels[i]]);
        }
        return image;
    }

    private static void write(List<Shot> shots, int columns, int cell, String title, File file) throws IOException {
        BufferedImage first = shots.get(1).image;
        int cellWidth = first.getWidth() >= first.getHeight() ? cell : cell * first.getWidth() / first.getHeight();
        int cellHeight = cellWidth * first.getHeight() / first.getWidth();
        int gap = 16;
        int label = 40;
        int rows = (shots.size() + columns - 1) / columns;
        var sheet = new BufferedImage(columns * (cellWidth + gap) + gap, 60 + rows * (cellHeight + label + gap),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(Color.DARK_GRAY);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        g.drawString(title, gap, 40);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        for (int i = 0; i < shots.size(); i++) {
            int x = gap + i % columns * (cellWidth + gap);
            int y = 60 + i / columns * (cellHeight + label + gap);
            g.drawString(shots.get(i).label, x, y + 27);
            g.drawImage(shots.get(i).image, x, y + label, cellWidth, cellHeight, null);
        }
        g.dispose();
        ImageIO.write(sheet, "jpg", file);
    }
}
