package dev.drahan.ponemnozhku.painting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PainterTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 25);
    private final Painter painter = new Painter(new Gallery("/test-paintings/"));

    @Test
    void paintsTheSamePictureForTheSameDateAndAnotherForTheNext() throws IOException {
        Picture full = new Picture(EnumSet.allOf(Part.class), false);
        byte[] picture = painter.paint(DAY, full);
        assertThat(new Painter(new Gallery("/test-paintings/")).paint(DAY, full)).isEqualTo(picture);
        assertThat(painter.paint(DAY.plusDays(1), full)).isNotEqualTo(picture);
        var image = ImageIO.read(new ByteArrayInputStream(picture));
        assertThat(image.getWidth()).isEqualTo(1080);
        assertThat(image.getHeight()).isEqualTo(810);
    }

    @Test
    void everyPartChangesThePicture() {
        for (LocalDate day : List.of(DAY, LocalDate.of(2027, 4, 10))) {
            byte[] sketch = painter.paint(day, new Picture(Set.of(), false));
            for (Part part : Part.values()) {
                assertThat(painter.paint(day, new Picture(Set.of(part), false))).as("%s on %s", part, day)
                        .isNotEqualTo(sketch);
            }
        }
    }

    @Test
    void showsSnowInWinterOnly() {
        assertThat(Scene.on(LocalDate.of(2028, 2, 29))).isInstanceOf(WinterScene.class);
        assertThat(Scene.on(LocalDate.of(2028, 3, 1))).isInstanceOf(SpringScene.class);
        assertThat(Scene.on(LocalDate.of(2028, 11, 30))).isInstanceOf(SpringScene.class);
        assertThat(Scene.on(LocalDate.of(2028, 12, 1))).isInstanceOf(WinterScene.class);
    }

    @Test
    void revealsTheRealPaintingOfItsDay() throws IOException {
        LocalDate day = DAY.plusDays(1);
        assertThat(painter.painting(day)).map(Painting::title).contains("Картина");
        byte[] sketch = painter.paint(day, new Picture(Set.of(), false));
        for (Part part : Part.values()) {
            byte[] one = painter.paint(day, new Picture(Set.of(part), false));
            assertThat(one).isNotEqualTo(sketch).isEqualTo(painter.paint(day, new Picture(Set.of(part), false)));
            assertThat(painter.paint(day, new Picture(Set.of(part), true))).isNotEqualTo(one);
        }
        // Next year the same painting comes back, and once it is finished its colours are the painter's own.
        Picture full = new Picture(EnumSet.allOf(Part.class), false);
        assertThat(painter.paint(day.plusYears(1), full)).isEqualTo(painter.paint(day, full));
        var original = new Color(new Gallery("/test-paintings/").image(painter.painting(day).orElseThrow())
                .orElseThrow().getRGB(200, 60));
        var shown = new Color(ImageIO.read(new ByteArrayInputStream(painter.paint(day, full)))
                .getRGB(200 + RealPainting.MARGIN, 60 + RealPainting.MARGIN));
        assertThat(shown.getRed()).isCloseTo(original.getRed(), within(8));
        assertThat(shown.getGreen()).isCloseTo(original.getGreen(), within(8));
        assertThat(shown.getBlue()).isCloseTo(original.getBlue(), within(8));
    }

    /** A missing file would show the painted scene without any error, so this is the place to notice it. */
    @Test
    void everyLineOfTheIndexHasItsPreparedImageAndADayOfItsOwn() {
        var gallery = new Gallery();
        var days = new HashSet<MonthDay>();
        for (Gallery.Entry entry : Gallery.index("/paintings/")) {
            String file = entry.painting().file();
            assertThat(days.add(entry.day())).as("only one painting on %s", entry.day()).isTrue();
            assertThat(gallery.image(entry.painting())).as(file).hasValueSatisfying(image ->
                    assertThat(Math.max(image.getWidth(), image.getHeight())).as(file).isEqualTo(1028));
        }
    }

    @Test
    void paintsTheSceneWhenAPaintingIsMissingOrBroken() {
        Picture full = new Picture(EnumSet.allOf(Part.class), false);
        assertThat(painter.painting(DAY.plusDays(2))).isEmpty();
        assertThat(painter.paint(DAY.plusDays(2), full)).isNotEmpty();
        assertThat(painter.paint(DAY.plusDays(3), full)).isNotEmpty();
    }

    @Test
    void describesACompletePictureTheSameDuringAndAfterTheDay() {
        assertThat(new Picture(EnumSet.allOf(Part.class), true))
                .isEqualTo(new Picture(EnumSet.allOf(Part.class), false));
        assertThat(new Picture(Set.of(Part.SUN, Part.SKY), true).describe()).isEqualTo("SKY,SUN+pale");
    }
}
