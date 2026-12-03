package tg.agriconnect.storage.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.storage.TestImages;

class ImageProcessorTest {

    private static BufferedImage read(byte[] jpeg) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(jpeg));
    }

    @Test
    void readsTheExifOrientationOfTheTestImage() {
        assertThat(ExifOrientation.of(TestImages.jpegWithExif(40, 20, 6))).isEqualTo(6);
        assertThat(ExifOrientation.of(TestImages.jpeg(40, 20))).isEqualTo(ExifOrientation.NORMAL);
        assertThat(ExifOrientation.of(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F}))
                .isEqualTo(ExifOrientation.NORMAL);
    }

    @Test
    void removesExifAndGpsAndAppliesTheOrientation() throws IOException {
        byte[] source = TestImages.jpegWithExif(400, 200, 6);
        assertThat(TestImages.contains(source, TestImages.GPS_MARKER)).isTrue();

        ImageProcessor.Processed processed = ImageProcessor.process(source);

        for (byte[] output : new byte[][] {processed.display(), processed.thumbnail()}) {
            assertThat(TestImages.contains(output, TestImages.GPS_MARKER)).isFalse();
            assertThat(TestImages.contains(output, "Exif")).isFalse();
        }
        // Orientation 6 (rotation de 90°) : le paysage 400×200 devient un portrait 200×400.
        assertThat(processed.width()).isEqualTo(200);
        assertThat(processed.height()).isEqualTo(400);
        BufferedImage display = read(processed.display());
        assertThat(display.getWidth()).isEqualTo(200);
        // Le coin jaune (en haut à gauche de la source) se retrouve en haut à droite.
        assertThat(new java.awt.Color(display.getRGB(190, 10)).getRed()).isGreaterThan(200);
        assertThat(new java.awt.Color(display.getRGB(10, 10)).getRed()).isLessThan(80);
    }

    @Test
    void resizesToDisplayAndThumbnailWithoutUpscaling() throws IOException {
        ImageProcessor.Processed large = ImageProcessor.process(TestImages.png(3000, 1500));
        assertThat(large.width()).isEqualTo(1280);
        assertThat(large.height()).isEqualTo(640);
        BufferedImage thumbnail = read(large.thumbnail());
        assertThat(thumbnail.getWidth()).isEqualTo(320);
        assertThat(thumbnail.getHeight()).isEqualTo(160);

        ImageProcessor.Processed small = ImageProcessor.process(TestImages.jpeg(300, 200));
        assertThat(small.width()).isEqualTo(300);
        assertThat(read(small.thumbnail()).getWidth()).isEqualTo(300);
    }

    @Test
    void rejectsFilesThatAreNotJpegOrPngWhateverTheirDeclaredType() {
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ImageProcessor.process(gif))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode().code())
                .isEqualTo("MEDIA_TYPE_NOT_ALLOWED");
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ImageProcessor.process(html)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsTruncatedImages() {
        byte[] jpeg = TestImages.jpeg(200, 200);
        byte[] truncated = java.util.Arrays.copyOf(jpeg, 40);
        assertThatThrownBy(() -> ImageProcessor.process(truncated))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode().code())
                .isEqualTo("MEDIA_INVALID_IMAGE");
    }
}
