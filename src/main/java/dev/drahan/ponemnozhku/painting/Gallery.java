package dev.drahan.ponemnozhku.painting;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** The real paintings, at most one for each day of the year. They are packed into the jar next to their index. */
@Component
class Gallery {

    private static final Logger log = LoggerFactory.getLogger(Gallery.class);

    private final String folder;
    private final Map<MonthDay, Painting> paintings = new HashMap<>();

    Gallery() {
        this("/paintings/");
    }

    Gallery(String folder) {
        this.folder = folder;
        for (Entry entry : index(folder)) {
            String file = folder + entry.painting.file() + ".jpg";
            if (Gallery.class.getResource(file) != null) {
                paintings.put(entry.day, entry.painting);
            }
        }
        log.info("{} real paintings", paintings.size());
    }

    Optional<Painting> on(LocalDate date) {
        return Optional.ofNullable(paintings.get(MonthDay.from(date)));
    }

    /** Returns nothing if the file can't be read. */
    Optional<BufferedImage> image(Painting painting) {
        try (InputStream in = Gallery.class.getResourceAsStream(folder + painting.file() + ".jpg")) {
            BufferedImage image = in == null ? null : ImageIO.read(in);
            if (image == null) {
                log.warn("Can't read the painting {}", painting.file());
            }
            return Optional.ofNullable(image);
        } catch (IOException e) {
            log.warn("Can't read the painting {}", painting.file(), e);
            return Optional.empty();
        }
    }

    /** One line of the index. The crop holds left, top, right and bottom as shares of the museum's photo. */
    record Entry(MonthDay day, Painting painting, double[] crop) {
    }

    static List<Entry> index(String folder) {
        try (InputStream in = Gallery.class.getResourceAsStream(folder + "index.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#")).map(Gallery::entry).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Entry entry(String line) {
        String[] part = line.split("\\s*\\|\\s*");
        String[] crop = part[5].split(" ");
        return new Entry(MonthDay.parse("--" + part[0]), new Painting(part[2], part[3], part[4], part[1]),
                Arrays.stream(crop).mapToDouble(Double::parseDouble).toArray());
    }
}
