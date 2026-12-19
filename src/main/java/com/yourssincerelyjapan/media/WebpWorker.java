package com.yourssincerelyjapan.media;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

/**
 * The small program that turns pictures into WebP. It never runs inside the site: {@link WebpEncoder} starts it as a
 * process of its own, because the WebP library is not Java code and a fault in it would stop whatever runs it.
 * <p>
 * It reads pictures as plain dots (count; then width, height and the dots of each) and writes the WebP files (length
 * and bytes of each). This class is copied out of the site alone, so it may use nothing but Java itself.
 */
public final class WebpWorker {

    private WebpWorker() {
    }

    public static void main(String[] args) throws Exception {

        final float quality = Float.parseFloat(args[0]);
        final float detailedQuality = Float.parseFloat(args[1]);
        final float detailed = Float.parseFloat(args[2]);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(System.in));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out))) {

            final int count = in.readInt();
            for (int i = 0; i < count; i++) {
                final int width = in.readInt();
                final int height = in.readInt();
                final byte[] dots = in.readNBytes(width * height * 3);
                final int[] colours = new int[width * height];
                for (int d = 0; d < colours.length; d++) {
                    colours[d] = (dots[3 * d] & 255) << 16 | (dots[3 * d + 1] & 255) << 8 | dots[3 * d + 2] & 255;
                }
                final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                image.setRGB(0, 0, width, height, colours, 0, width);

                byte[] webp = encode(image, quality);
                if (webp.length > detailed * width * height) {
                    webp = encode(image, detailedQuality);
                }
                out.writeInt(webp.length);
                out.write(webp);
            }
        }
    }

    private static byte[] encode(BufferedImage image, float quality) throws Exception {

        final ImageWriter writer = ImageIO.getImageWritersByMIMEType("image/webp").next();
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            final ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType("Lossy");
            param.setCompressionQuality(quality);
            // The slowest and most thorough way: a smaller file that looks the same. The library isn't on the
            // site's class path, so its own setting can only be found by name.
            param.getClass().getMethod("setMethod", int.class).invoke(param, 6);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
