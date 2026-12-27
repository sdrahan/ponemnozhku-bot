package dev.drahan.ponemnozhku.painting;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Not a test: run it after adding a painting to the index. It crops and shrinks the museums' images into the resources
 * and writes contact sheets to target/paintings, to see whether each painting splits well. Index lines without an
 * image in the folder given as argument are left as they are. See docs/paintings.md.
 */
class PreparePaintings {

    private static final int LONG_SIDE = 1028;
    private static final int PAINTINGS_PER_PAGE = 6;
    private static final File RESOURCES = new File("src/main/resources/paintings");
    private static final File SHEETS = new File("target/paintings");

    private record Shot(String label, BufferedImage image) {
    }

    public static void main(String[] args) throws IOException {
        SHEETS.mkdirs();
        var overview = new ArrayList<Shot>();
        int page = 1;
        for (Gallery.Entry entry : Gallery.index("/paintings/")) {
            String name = entry.painting().file();
            var download = new File(args[0], name + ".jpg");
            if (!download.exists()) {
                continue;
            }
            Files.write(new File(RESOURCES, name + ".jpg").toPath(),
                    Painter.jpeg(prepare(ImageIO.read(download), entry.crop())));
            var painting = new RealPainting(ImageIO.read(new File(RESOURCES, name + ".jpg")), name.hashCode());
            List<Shot> shots = shots(painting);
            String title = entry.day().toString().substring(2) + "  " + entry.painting().title();
            write(shots, 4, 640, title, new File(SHEETS, name + ".jpg"));
            System.out.println(title + ": " + name);

            overview.add(new Shot(title, shots.get(1).image));
            overview.add(new Shot("Parts 1, 3, 5", shots.get(2).image));
            overview.add(new Shot("Parts 1, 3, 5, end of day", shots.get(3).image));
            overview.add(new Shot("Finished", shots.getLast().image));
            if (overview.size() == 4 * PAINTINGS_PER_PAGE) {
                write(overview, 4, 480, "Overview " + page, new File(SHEETS, "overview-" + page++ + ".jpg"));
                overview.clear();
            }
        }
        if (!overview.isEmpty()) {
            write(overview, 4, 480, "Overview " + page, new File(SHEETS, "overview-" + page + ".jpg"));
        }
    }

    private static List<Shot> shots(RealPainting painting) {
        Part[] parts = Part.values();
        var shots = new ArrayList<Shot>();
        shots.add(new Shot("The six parts", map(painting.regions)));
        shots.add(new Shot("Sketch", painting.paint(new Picture(Set.of(), false))));
        Set<Part> half = Set.of(parts[0], parts[2], parts[4]);
        shots.add(new Shot("Parts 1, 3, 5", painting.paint(new Picture(half, false))));
        shots.add(new Shot("Parts 1, 3, 5, end of day", painting.paint(new Picture(half, true))));
        for (Part part : parts) {
            String weight = " (" + Math.round(painting.regions.weights[part.ordinal()] * 100) + "%)";
            shots.add(new Shot("Only part " + (part.ordinal() + 1) + weight,
                    painting.paint(new Picture(Set.of(part), false))));
        }
        shots.add(new Shot("Parts 2 and 5", painting.paint(new Picture(Set.of(parts[1], parts[4]), false))));
        shots.add(new Shot("Finished", painting.paint(new Picture(Set.of(parts), false))));
        return shots;
    }

    private static BufferedImage prepare(BufferedImage image, double[] crop) {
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
        int cellHeight = shots.stream().mapToInt(shot -> Math.min(cell, height(shot, cell))).max().orElseThrow();
        int cellWidth = cell;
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
            int height = Math.min(cellHeight, height(shots.get(i), cell));
            int width = height * shots.get(i).image.getWidth() / shots.get(i).image.getHeight();
            g.drawImage(shots.get(i).image, x, y + label, width, height, null);
        }
        g.dispose();
        ImageIO.write(sheet, "jpg", file);
    }

    private static int height(Shot shot, int width) {
        return width * shot.image.getHeight() / shot.image.getWidth();
    }
}
