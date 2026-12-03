package tg.agriconnect.storage.application;

/**
 * Lit la balise d'orientation EXIF (0x0112) d'un JPEG, pour redresser l'image avant de la
 * réencoder (le réencodage supprime l'EXIF, donc l'orientation qu'il portait).
 */
final class ExifOrientation {

    static final int NORMAL = 1;

    private ExifOrientation() {}

    /** Orientation 1 à 8 ; {@link #NORMAL} si absente, illisible ou si ce n'est pas un JPEG. */
    static int of(byte[] jpeg) {
        try {
            return read(jpeg);
        } catch (RuntimeException malformed) {
            return NORMAL;
        }
    }

    private static int read(byte[] data) {
        if (data.length < 4 || u8(data, 0) != 0xFF || u8(data, 1) != 0xD8) {
            return NORMAL;
        }
        int offset = 2;
        while (offset + 4 <= data.length) {
            if (u8(data, offset) != 0xFF) {
                return NORMAL;
            }
            int marker = u8(data, offset + 1);
            if (marker == 0xDA || marker == 0xD9) {
                return NORMAL; // début des données d'image : pas d'EXIF avant
            }
            int length = (u8(data, offset + 2) << 8) | u8(data, offset + 3);
            if (marker == 0xE1 && length >= 8 && isExifHeader(data, offset + 4)) {
                return fromTiff(data, offset + 10, offset + 2 + length);
            }
            offset += 2 + length;
        }
        return NORMAL;
    }

    private static boolean isExifHeader(byte[] data, int at) {
        return at + 6 <= data.length
                && data[at] == 'E'
                && data[at + 1] == 'x'
                && data[at + 2] == 'i'
                && data[at + 3] == 'f'
                && data[at + 4] == 0
                && data[at + 5] == 0;
    }

    private static int fromTiff(byte[] data, int tiff, int end) {
        boolean little = data[tiff] == 'I' && data[tiff + 1] == 'I';
        int ifd = tiff + u32(data, tiff + 4, little);
        int entries = u16(data, ifd, little);
        for (int i = 0; i < entries; i++) {
            int entry = ifd + 2 + i * 12;
            if (entry + 12 > end) {
                return NORMAL;
            }
            if (u16(data, entry, little) == 0x0112) {
                int value = u16(data, entry + 8, little);
                return value >= 1 && value <= 8 ? value : NORMAL;
            }
        }
        return NORMAL;
    }

    private static int u8(byte[] data, int at) {
        return data[at] & 0xFF;
    }

    private static int u16(byte[] data, int at, boolean little) {
        return little ? u8(data, at) | (u8(data, at + 1) << 8) : (u8(data, at) << 8) | u8(data, at + 1);
    }

    private static int u32(byte[] data, int at, boolean little) {
        return little
                ? u16(data, at, true) | (u16(data, at + 2, true) << 16)
                : (u16(data, at, false) << 16) | u16(data, at + 2, false);
    }
}
