package dev.drahan.ponemnozhku.painting;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PainterTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 25);
    private final Painter painter = new Painter();

    @Test
    void paintsTheSamePictureForTheSameDateAndAnotherForTheNext() throws IOException {
        Picture full = new Picture(EnumSet.allOf(Part.class), false);
        byte[] picture = painter.paint(DAY, full);
        assertThat(new Painter().paint(DAY, full)).isEqualTo(picture);
        assertThat(painter.paint(DAY.plusDays(1), full)).isNotEqualTo(picture);
        var image = ImageIO.read(new ByteArrayInputStream(picture));
        assertThat(image.getWidth()).isEqualTo(1080);
        assertThat(image.getHeight()).isEqualTo(810);
    }

    @Test
    void everyPartChangesThePicture() {
        byte[] sketch = painter.paint(DAY, new Picture(Set.of(), false));
        for (Part part : Part.values()) {
            assertThat(painter.paint(DAY, new Picture(Set.of(part), false))).isNotEqualTo(sketch);
        }
    }

    @Test
    void describesACompletePictureTheSameDuringAndAfterTheDay() {
        assertThat(new Picture(EnumSet.allOf(Part.class), true))
                .isEqualTo(new Picture(EnumSet.allOf(Part.class), false));
        assertThat(new Picture(Set.of(Part.SUN, Part.SKY), true).describe()).isEqualTo("SKY,SUN+pale");
    }
}
