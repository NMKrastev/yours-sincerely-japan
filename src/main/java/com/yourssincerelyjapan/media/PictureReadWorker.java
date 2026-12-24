package com.yourssincerelyjapan.media;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The small program that opens an uploaded picture. It never runs inside the site: {@link PictureReader} starts it as
 * a process of its own, with its own memory and time.
 * <p>
 * It reads the picture file and writes its dots: width, height, whether it has room for transparency, and four bytes
 * for each dot. A width of 0 means that it isn't a readable picture. This class is copied out of the site alone, so it may use nothing but Java itself.
 */
public final class PictureReadWorker {

    private PictureReadWorker() {
    }

    /** Arguments: the format, the longest side the largest version needs, the most dots a picture may have. */
    public static void main(String[] args) throws Exception {

        stopThisOneFirst();
        // The file is in memory already: no copy of it on the disk.
        ImageIO.setUseCache(false);
        final byte[] file = System.in.readAllBytes();
        final BufferedImage picture = read(file, args[0], Integer.parseInt(args[1]), Long.parseLong(args[2]));
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out))) {
            write(picture, out);
        }
    }

    private static void write(BufferedImage picture, DataOutputStream out) throws IOException {

        if (picture == null) {
            out.writeInt(0);
            return;
        }
        out.writeInt(picture.getWidth());
        out.writeInt(picture.getHeight());
        out.writeBoolean(picture.getColorModel().hasAlpha());
        final int[] dots = ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
        final ByteBuffer row = ByteBuffer.allocate(picture.getWidth() * 4);
        for (int y = 0; y < picture.getHeight(); y++) {
            row.clear().asIntBuffer().put(dots, y * picture.getWidth(), picture.getWidth());
            out.write(row.array());
        }
    }

    /** If the server ever runs out of memory, Linux stops this program and not the site. */
    private static void stopThisOneFirst() {
        try {
            final Path score = Path.of("/proc/self/oom_score_adj");
            if (Files.exists(score)) {
                Files.writeString(score, "1000");
            }
        } catch (IOException | RuntimeException e) {
            // Not allowed here: then it is only not the first.
        }
    }

    private static BufferedImage read(byte[] file, String format, int largest, long mostDots) {

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
            final ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
            reader.setInput(input, true, true);
            final int width = reader.getWidth(0);
            final int height = reader.getHeight(0);
            final long dots = (long) width * height;
            if (dots <= 0 || dots > mostDots) {
                return null;
            }
            final ImageReadParam param = reader.getDefaultReadParam();
            final int step = steps(Math.max(width, height), largest);
            if (step > 1) {
                param.setSourceSubsampling(step, step, 0, 0);
            }
            final BufferedImage picture = reader.read(0, param);
            return picture == null ? null : inPlainColours(picture);
        } catch (IOException | IllegalArgumentException | IllegalStateException | IndexOutOfBoundsException
                 | NegativeArraySizeException | ArithmeticException | NullPointerException | ClassCastException
                 | UnsupportedOperationException | StackOverflowError e) {
            // What the readers throw at damaged files.
            return null;
        }
    }

    /** Whatever colours the file uses (grey, a palette, 16 bits), as red, green, blue and transparency. */
    private static BufferedImage inPlainColours(BufferedImage picture) {

        final BufferedImage plain = new BufferedImage(picture.getWidth(), picture.getHeight(),
                picture.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = plain.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.drawImage(picture, 0, 0, null);
        g.dispose();
        return plain;
    }

    /**
     * Every how many pixels to read. Aim for twice {@code largest}, so the halving afterwards keeps fine patterns
     * (fabric, brick, writing) sharp; but a picture at least twice {@code largest} is never read whole, and none is
     * read smaller than {@code largest}.
     */
    static int steps(int longest, int largest) {
        if (largest <= 0) {
            return 1;
        }
        return Math.max(1, Math.max(longest / (2 * largest), Math.min(2, longest / largest)));
    }
}
