package com.yourssincerelyjapan.media;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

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
        final byte[] exif = {
                'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0, 0x2A, 0, 0, 0, 8,              // big-endian TIFF header, first IFD at 8
                0, 1,                                        // one entry
                0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, // Orientation, SHORT, 1 value
                0, 0, 0, 0                                   // no next IFD
        };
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

    private static byte[] encode(BufferedImage image, String format) {
        try {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
