package tg.agriconnect.storage.application;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.storage.domain.StorageErrorCode;

/**
 * Vérifie et réencode une photo (ADR 0007) : type réel par les octets de signature (JPEG ou PNG),
 * dimensions lues avant décodage (protection contre les « bombes » de décompression), orientation
 * EXIF appliquée, puis deux JPEG sans métadonnées : affichage et miniature.
 */
public final class ImageProcessor {

    public static final int DISPLAY_MAX_SIDE = 1280;
    public static final int THUMBNAIL_MAX_SIDE = 320;
    static final int MAX_SIDE = 12_000;
    static final long MAX_PIXELS = 50_000_000L;
    static final float DISPLAY_QUALITY = 0.8f;
    static final float THUMBNAIL_QUALITY = 0.75f;

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private ImageProcessor() {}

    /** Résultat : dimensions de l'image affichée (après redressement) et les deux JPEG. */
    public record Processed(int width, int height, byte[] display, byte[] thumbnail) {}

    public static Processed process(byte[] data) {
        String format = detectFormat(data);
        BufferedImage image = decode(data, format);
        if ("jpeg".equals(format)) {
            image = orient(image, ExifOrientation.of(data));
        }
        BufferedImage display = fit(image, DISPLAY_MAX_SIDE);
        BufferedImage thumbnail = fit(display, THUMBNAIL_MAX_SIDE);
        return new Processed(
                display.getWidth(),
                display.getHeight(),
                encode(display, DISPLAY_QUALITY),
                encode(thumbnail, THUMBNAIL_QUALITY));
    }

    static String detectFormat(byte[] data) {
        if (startsWith(data, JPEG)) {
            return "jpeg";
        }
        if (startsWith(data, PNG)) {
            return "png";
        }
        throw new BusinessException(StorageErrorCode.MEDIA_TYPE_NOT_ALLOWED, "JPEG ou PNG uniquement");
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static BufferedImage decode(byte[] data, String format) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format);
            if (input == null || !readers.hasNext()) {
                throw invalid();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0
                        || height <= 0
                        || width > MAX_SIDE
                        || height > MAX_SIDE
                        || (long) width * height > MAX_PIXELS) {
                    throw invalid();
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException unreadable) {
            if (unreadable instanceof BusinessException business) {
                throw business;
            }
            throw invalid();
        }
    }

    /** Applique l'orientation EXIF (1 à 8) : rotations et symétries. */
    static BufferedImage orient(BufferedImage image, int orientation) {
        if (orientation <= 1 || orientation > 8) {
            return image;
        }
        int w = image.getWidth();
        int h = image.getHeight();
        boolean swap = orientation >= 5;
        AffineTransform t = new AffineTransform();
        switch (orientation) {
            case 2 -> t.setTransform(-1, 0, 0, 1, w, 0);
            case 3 -> t.setTransform(-1, 0, 0, -1, w, h);
            case 4 -> t.setTransform(1, 0, 0, -1, 0, h);
            case 5 -> t.setTransform(0, 1, 1, 0, 0, 0);
            case 6 -> t.setTransform(0, 1, -1, 0, h, 0);
            case 7 -> t.setTransform(0, -1, -1, 0, h, w);
            case 8 -> t.setTransform(0, -1, 1, 0, 0, w);
            default -> {
                return image;
            }
        }
        BufferedImage target = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.drawImage(image, t, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    /**
     * Réduit l'image pour que son plus grand côté fasse au plus {@code maxSide} (jamais
     * d'agrandissement), sur fond blanc (transparence PNG), par étapes pour garder la netteté.
     */
    static BufferedImage fit(BufferedImage source, int maxSide) {
        double scale = Math.min(1.0, (double) maxSide / Math.max(source.getWidth(), source.getHeight()));
        int targetW = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage current = source;
        int w = source.getWidth();
        int h = source.getHeight();
        do {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            if (scale == 1.0) {
                w = targetW;
                h = targetH;
            }
            BufferedImage step = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = step.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.drawImage(current, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            current = step;
        } while (w != targetW || h != targetH);
        return current;
    }

    /** JPEG sans métadonnées (ImageIO n'écrit que ce qu'on lui donne : aucun EXIF). */
    static byte[] encode(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("Encodage JPEG impossible", e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static BusinessException invalid() {
        return new BusinessException(StorageErrorCode.MEDIA_INVALID_IMAGE, "Image illisible ou trop grande");
    }
}
