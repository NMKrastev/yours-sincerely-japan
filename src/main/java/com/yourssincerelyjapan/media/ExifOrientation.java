package com.yourssincerelyjapan.media;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Which way up a photo is: phones store it sideways and note the rotation in the file's EXIF block. This one number
 * is all the site needs, so only this is read, straight from the file's bytes.
 */
final class ExifOrientation {

    static final int UPRIGHT = 1;

    private static final byte[] EXIF = {'E', 'x', 'i', 'f', 0, 0};
    private static final int ORIENTATION = 0x0112;
    private static final int SHORT = 3;
    private static final int IFD_ENTRY = 12;

    private ExifOrientation() {
    }

    /** The orientation (1 to 8), or 1 when the file has none or it can't be read. */
    static int of(byte[] data) {

        try {
            final int orientation = PictureFormat.of(data).map(format -> switch (format) {
                case JPEG -> inJpeg(data);
                case PNG -> inPng(data);
                case WEBP -> inWebp(data);
                case GIF -> UPRIGHT;
            }).orElse(UPRIGHT);
            return orientation >= 1 && orientation <= 8 ? orientation : UPRIGHT;
        } catch (IndexOutOfBoundsException e) {
            // Cut off or damaged: treat as upright.
            return UPRIGHT;
        }
    }

    /** A JPEG is a row of segments: FF, the kind, two bytes of length (which count themselves), the content. */
    private static int inJpeg(byte[] data) {

        final ByteBuffer file = ByteBuffer.wrap(data);
        int at = 2;
        while (at + 4 <= data.length && file.get(at) == (byte) 0xFF) {
            final int kind = file.get(at + 1) & 0xFF;
            if (kind == 0xFF) {
                at++;   // padding
                continue;
            }
            final int length = file.getShort(at + 2) & 0xFFFF;
            // DA: the picture itself begins, and what we look for always stands before it.
            if (kind == 0xDA || length < 2) {
                return UPRIGHT;
            }
            if (kind == 0xE1 && PictureFormat.startsWith(data, at + 4, EXIF)) {
                return inExif(data, at + 4 + EXIF.length, at + 2 + length);
            }
            at += 2 + length;
        }
        return UPRIGHT;
    }

    /** A PNG is a row of chunks: four bytes of length, the kind, the content, four bytes of checksum. */
    private static int inPng(byte[] data) {

        final ByteBuffer file = ByteBuffer.wrap(data);
        long at = 8;
        while (at + 12 <= data.length) {
            final long length = file.getInt((int) at) & 0xFFFFFFFFL;
            if ("eXIf".equals(name(data, (int) at + 4))) {
                return inExif(data, (int) at + 8, at + 8 + length);
            }
            at += 12 + length;
        }
        return UPRIGHT;
    }

    /** A WebP is a row of chunks too: the kind, four bytes of length, the content, filled up to an even length. */
    private static int inWebp(byte[] data) {

        final ByteBuffer file = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        long at = 12;
        while (at + 8 <= data.length) {
            final long length = file.getInt((int) at + 4) & 0xFFFFFFFFL;
            if ("EXIF".equals(name(data, (int) at))) {
                // Some programs repeat the JPEG's "Exif" mark here.
                final int start = (int) at + 8 + (PictureFormat.startsWith(data, (int) at + 8, EXIF) ? EXIF.length : 0);
                return inExif(data, start, at + 8 + length);
            }
            at += 8 + length + (length & 1);
        }
        return UPRIGHT;
    }

    /** The EXIF block: the byte order, 42, where the first list is; then the list, twelve bytes for each entry. */
    private static int inExif(byte[] data, int start, long end) {

        final int size = (int) Math.min(end, data.length) - start;
        final ByteBuffer exif = ByteBuffer.wrap(data, start, size).slice();
        final int byteOrder = exif.getShort(0);
        if (byteOrder != 0x4949 && byteOrder != 0x4D4D) {
            return UPRIGHT;
        }
        exif.order(byteOrder == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);

        final int list = exif.getInt(4);
        final int entries = exif.getShort(list) & 0xFFFF;
        for (int i = 0; i < entries; i++) {
            final int entry = list + 2 + i * IFD_ENTRY;
            if ((exif.getShort(entry) & 0xFFFF) == ORIENTATION) {
                return exif.getShort(entry + 2) == SHORT ? exif.getShort(entry + 8) : UPRIGHT;
            }
        }
        return UPRIGHT;
    }

    private static String name(byte[] data, int at) {
        return new String(data, at, 4, StandardCharsets.US_ASCII);
    }
}
