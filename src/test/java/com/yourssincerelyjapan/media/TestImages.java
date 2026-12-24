package com.yourssincerelyjapan.media;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/** Small pictures made in code for the tests. */
public final class TestImages {

    private TestImages() {
    }

    public static byte[] jpeg(int width, int height) {
        return encode(solid(width, height, BufferedImage.TYPE_INT_RGB), "jpeg");
    }

    public static byte[] png(int width, int height, boolean transparent) {
        return encode(solid(width, height, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB), "png");
    }

    /** A JPEG with an EXIF block saying "rotate to display", like photos from a phone held upright. */
    public static byte[] jpegWithOrientation(int width, int height, int orientation) {
        final byte[] plain = jpeg(width, height);
        final byte[] exif = ByteBuffer.allocate(6 + 26).put("Exif\0\0".getBytes(StandardCharsets.US_ASCII))
                .put(exif(orientation)).array();
        final int length = exif.length + 2;
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 2);                              // SOI
        out.write(0xFF);
        out.write(0xE1);                                     // APP1
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.write(exif, 0, exif.length);
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    /** A 1×1 PNG whose hidden text unpacks to this many megabytes of nothing. */
    public static byte[] pngWithPackedText(int megabytes) {
        try {
            final ByteArrayOutputStream text = new ByteArrayOutputStream();
            text.write("Comment\0\0".getBytes(StandardCharsets.ISO_8859_1));
            try (DeflaterOutputStream packed = new DeflaterOutputStream(text)) {
                for (int i = 0; i < megabytes; i++) {
                    packed.write(new byte[1 << 20]);
                }
            }
            final byte[] plain = png(1, 1, false);
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(plain, 0, 33);                         // signature and IHDR
            out.write(pngChunk("zTXt", text.toByteArray()));
            out.write(plain, 33, plain.length - 33);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A 1×1 TIFF of 260 bytes that says its one tile is {@code side} pixels wide and high. */
    public static byte[] tiffWithTile(int side) {
        final int shortType = 3;
        final int longType = 4;
        final int[][] entries = {{256, longType, 1}, {257, longType, 1}, {258, shortType, 8}, {259, shortType, 5},
                {262, shortType, 1}, {277, shortType, 1}, {322, longType, side}, {323, longType, side},
                {324, longType, 200}, {325, longType, 9}};
        final ByteBuffer file = ByteBuffer.allocate(260).order(ByteOrder.LITTLE_ENDIAN);
        file.put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8).putShort((short) entries.length);
        for (int[] entry : entries) {
            file.putShort((short) entry[0]).putShort((short) entry[1]).putInt(1).putInt(entry[2]);
        }
        file.putInt(0);
        file.put(200, (byte) 0x80).put(202, (byte) 0x80);
        return file.array();
    }

    /** The same picture with an EXIF block, where PNG (eXIf) and WebP (EXIF) keep it. */
    public static byte[] pngWithOrientation(int width, int height, int orientation) {
        final byte[] plain = png(width, height, false);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 33);
        out.writeBytes(pngChunk("eXIf", exif(orientation)));
        out.write(plain, 33, plain.length - 33);
        return out.toByteArray();
    }

    /** Only the parts of a WebP that say how it is turned; there is no picture in it. */
    public static byte[] webpWithOrientation(int orientation) {
        final byte[] exif = exif(orientation);
        final ByteBuffer file = ByteBuffer.allocate(12 + 8 + 4 + 8 + exif.length).order(ByteOrder.LITTLE_ENDIAN);
        file.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(file.capacity() - 8)
                .put("WEBP".getBytes(StandardCharsets.US_ASCII));
        file.put("ICCP".getBytes(StandardCharsets.US_ASCII)).putInt(3).put(new byte[4]);   // filled up to even
        file.put("EXIF".getBytes(StandardCharsets.US_ASCII)).putInt(exif.length).put(exif);
        return file.array();
    }

    private static byte[] exif(int orientation) {
        return new byte[] {
                'M', 'M', 0, 0x2A, 0, 0, 0, 8,              // big-endian TIFF header, first IFD at 8
                0, 1,                                        // one entry
                0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, // Orientation, SHORT, 1 value
                0, 0, 0, 0                                   // no next IFD
        };
    }

    private static byte[] pngChunk(String kind, byte[] content) {
        final ByteBuffer chunk = ByteBuffer.allocate(12 + content.length);
        chunk.putInt(content.length).put(kind.getBytes(StandardCharsets.US_ASCII)).put(content);
        final CRC32 checksum = new CRC32();
        checksum.update(chunk.array(), 4, 4 + content.length);
        return chunk.putInt((int) checksum.getValue()).array();
    }

    public static BufferedImage read(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BufferedImage solid(int width, int height, int type) {
        final BufferedImage image = new BufferedImage(width, height, type);
        final Graphics2D g = image.createGraphics();
        g.setColor(type == BufferedImage.TYPE_INT_ARGB ? new Color(200, 0, 45, 120) : new Color(200, 0, 45));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }

    static byte[] encode(BufferedImage image, String format) {
        try {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
