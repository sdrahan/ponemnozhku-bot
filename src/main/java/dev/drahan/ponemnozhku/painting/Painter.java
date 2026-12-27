package dev.drahan.ponemnozhku.painting;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import org.springframework.stereotype.Component;

/** Paints the picture of a day. The same input always gives the same picture. */
@Component
public class Painter {

    private static final float PALE = 0.3f;
    private static final float JPEG_QUALITY = 0.92f;

    private final Gallery gallery;

    protected Painter(Gallery gallery) {
        this.gallery = gallery;
    }

    /** The real painting of that date, if there is one. */
    public Optional<Painting> painting(LocalDate date) {
        return gallery.on(date);
    }

    /** Returns a JPEG image. */
    public byte[] paint(LocalDate date, Picture picture) {
        return jpeg(painting(date).flatMap(painting -> reveal(painting, picture))
                .orElseGet(() -> scene(date, picture)));
    }

    /** One at a time, because each needs about 70 MB. */
    private synchronized Optional<BufferedImage> reveal(Painting painting, Picture picture) {
        return gallery.image(painting)
                .map(image -> new RealPainting(image, painting.file().hashCode()).paint(picture));
    }

    private static BufferedImage scene(LocalDate date, Picture picture) {
        Scene scene = Scene.on(date);
        Sheet sheet = new Sheet((int) (date.toEpochDay() * 31));
        sheet.pencil(scene::sketch);
        for (Part part : Part.values()) {
            float strength = picture.painted().contains(part) ? 1 : picture.finished() ? PALE : 0;
            if (strength > 0) {
                List<Wash> washes = scene.washes(part);
                for (int i = 0; i < washes.size(); i++) {
                    sheet.paint(washes.get(i).diluted(strength), part.ordinal() * 20 + i);
                }
            }
        }
        return sheet.toImage();
    }

    static byte[] jpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();
        try (var out = ImageIO.createImageOutputStream(bytes)) {
            ImageWriteParam settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), settings);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
