package dev.drahan.ponemnozhku.painting;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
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

    /** Returns a JPEG image. */
    public byte[] paint(LocalDate date, Picture picture) {
        Scene scene = new WinterScene(date);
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
        return jpeg(sheet.toImage());
    }

    private static byte[] jpeg(BufferedImage image) {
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
