package dev.drahan.ponemnozhku.painting;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Experiment: time and memory for one picture, starting from the prepared file as the bot would. Arguments: a prepared
 * image and "area" or "layer". Run it with -Xmx256m, or less to find the limit.
 */
class RealPaintingTiming {

    public static void main(String[] args) throws IOException {
        var times = new long[12];
        int checksum = 0;
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            BufferedImage prepared = ImageIO.read(new File(args[0]));
            var painting = new RealPainting(prepared, 7);
            BufferedImage image = args[1].equals("area")
                    ? painting.byArea(Set.of(0, 2, 4), false) : painting.byLayer(0.5f, false);
            ImageIO.write(image, "jpg", new ByteArrayOutputStream());
            times[i] = (System.nanoTime() - start) / 1_000_000;
            int now = Arrays.hashCode(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0,
                    image.getWidth()));
            if (i > 0 && now != checksum) {
                throw new IllegalStateException("The same painting gave two different pictures");
            }
            checksum = now;
        }
        long collections = ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(gc -> gc.getCollectionTime()).sum();
        System.out.println(args[1] + ": first " + times[0] + " ms, later " + Arrays.stream(times).skip(4).sorted()
                .skip(4).findFirst().orElseThrow() + " ms, GC " + collections + " ms in all, picture " + checksum);
    }
}
