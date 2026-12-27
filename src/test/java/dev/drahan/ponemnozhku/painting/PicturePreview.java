package dev.drahan.ponemnozhku.painting;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Not a test: run it to see a change to the look without the bot. Writes target/preview.png with a sketch, a
 * half-painted day, the same day finished in pale colours, and then six full days in a row. The optional argument is
 * the first date.
 */
class PicturePreview {

    private static final int WIDTH = 540;
    private static final int HEIGHT = 405;

    public static void main(String[] args) throws IOException {
        LocalDate first = args.length > 0 ? LocalDate.parse(args[0]) : LocalDate.now();
        Set<Part> half = EnumSet.of(Part.SKY, Part.MOUNTAINS, Part.TREES);
        var painter = new Painter(new Gallery());
        var sheet = new BufferedImage(3 * WIDTH, 3 * HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        for (int i = 0; i < 9; i++) {
            LocalDate date = first.plusDays(Math.max(0, i - 3));
            Picture picture = switch (i) {
                case 0 -> new Picture(Set.of(), false);
                case 1 -> new Picture(half, false);
                case 2 -> new Picture(half, true);
                default -> new Picture(EnumSet.allOf(Part.class), false);
            };
            var image = ImageIO.read(new ByteArrayInputStream(painter.paint(date, picture)));
            g.drawImage(image, i % 3 * WIDTH, i / 3 * HEIGHT, WIDTH, HEIGHT, null);
        }
        g.dispose();
        var file = new File("target/preview.png");
        ImageIO.write(sheet, "png", file);
        System.out.println("Wrote " + file.getAbsolutePath());
    }
}
