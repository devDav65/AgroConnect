package tg.agriconnect.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Images de test, dont un JPEG portant un EXIF avec orientation et coordonnées GPS. */
public final class TestImages {

    /** Marqueur présent dans le bloc GPS de l'EXIF : ne doit plus apparaître après traitement. */
    public static final String GPS_MARKER = "AGRI-GPS-SECRET";

    private TestImages() {}

    public static byte[] jpeg(int width, int height) {
        return encode(image(width, height), "jpeg");
    }

    public static byte[] png(int width, int height) {
        return encode(image(width, height), "png");
    }

    /** JPEG avec un segment APP1 EXIF : orientation, et un IFD GPS contenant {@link #GPS_MARKER}. */
    public static byte[] jpegWithExif(int width, int height, int orientation) {
        byte[] jpeg = jpeg(width, height);
        byte[] marker = (GPS_MARKER + "\0").getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream tiff = new ByteArrayOutputStream();
        // En-tête TIFF big-endian, IFD0 à l'offset 8.
        write(tiff, 'M', 'M', 0, 42, 0, 0, 0, 8);
        // IFD0 : 2 entrées (orientation, pointeur GPS), puis pas d'IFD suivant.
        int gpsIfdOffset = 8 + 2 + 2 * 12 + 4;
        write(tiff, 0, 2);
        write(tiff, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation, 0, 0);
        write(tiff, 0x88, 0x25, 0, 4, 0, 0, 0, 1);
        write(tiff, 0, 0, 0, gpsIfdOffset);
        write(tiff, 0, 0, 0, 0);
        // IFD GPS : 1 entrée ASCII (GPSProcessingMethod, 0x001B) dont la valeur suit l'IFD.
        int valueOffset = gpsIfdOffset + 2 + 12 + 4;
        write(tiff, 0, 1);
        write(tiff, 0x00, 0x1B, 0, 2, 0, 0, 0, marker.length);
        write(tiff, 0, 0, 0, valueOffset);
        write(tiff, 0, 0, 0, 0);
        tiff.writeBytes(marker);

        byte[] tiffBytes = tiff.toByteArray();
        int length = 2 + 6 + tiffBytes.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2); // SOI
        write(out, 0xFF, 0xE1, length >> 8, length & 0xFF);
        out.writeBytes("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(tiffBytes);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    public static boolean contains(byte[] data, String text) {
        byte[] needle = text.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= data.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (data[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static BufferedImage image(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(0x1B5E20));
        g.fillRect(0, 0, width, height);
        g.setColor(Color.YELLOW);
        g.fillRect(0, 0, width / 4, height / 4); // coin repère, pour vérifier l'orientation
        g.dispose();
        return image;
    }

    private static byte[] encode(BufferedImage image, String format) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, format, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, int... bytes) {
        for (int b : bytes) {
            out.write(b);
        }
    }
}
