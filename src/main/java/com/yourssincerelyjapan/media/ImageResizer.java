package com.yourssincerelyjapan.media;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.yourssincerelyjapan.exception.PicturesBusyException;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Makes the served versions of an uploaded picture: turned the right way up (phones store photos sideways and
 * note the rotation separately), scaled down, and re-encoded, which also drops hidden data such as the GPS
 * position of the photo. Pictures with transparent parts stay PNG; everything else becomes JPEG.
 * <p>
 * A small file can hold a huge picture (a 200 KB file can open as 7000 × 7000 pixels, about 200 MB in memory).
 * So a picture is read only at about twice the size the largest version needs, and at most two are worked on at
 * a time.
 */
@Component
public class ImageResizer {

    /** Pictures larger than this are refused, so a small file can't expand into gigabytes of memory. */
    static final long MAX_PIXELS = 50_000_000L;
    private static final float JPEG_QUALITY = 0.85f;
    /** Pictures worked on at the same time; others wait their turn, so many uploads at once can't use up memory. */
    static final int AT_A_TIME = 2;
    private static final Semaphore TURNS = new Semaphore(AT_A_TIME, true);
    /**
     * How long a picture waits for its turn. Uploads wait inside a database transaction, holding a connection, so
     * the wait is short: after it the writer is asked to send the photo again.
     */
    static final long WAIT_SECONDS = 15;
    private static final AtomicInteger WORKING = new AtomicInteger();
    private static final AtomicInteger MOST_AT_ONCE = new AtomicInteger();
    private static final Logger LOGGER = LoggerFactory.getLogger(ImageResizer.class);

    /**
     * The versions for this kind of picture, or an empty map when the file can't be read as a picture
     * (then only the original is kept).
     */
    public Map<ImageSize, EncodedImage> resize(byte[] data, PictureKind kind) {

        return this.resize(data, kind.sizes());
    }

    /** Only these versions (longest side, in pixels), e.g. a size added after the picture was uploaded. */
    public Map<ImageSize, EncodedImage> resize(byte[] data, Map<ImageSize, Integer> sizes) {

        final Map<ImageSize, EncodedImage> versions = new EnumMap<>(ImageSize.class);
        try {
            for (Map.Entry<ImageSize, BufferedImage> scaled : scale(data, sizes).entrySet()) {
                final BufferedImage image = scaled.getValue();
                versions.put(scaled.getKey(), image.getColorModel().hasAlpha() ? encodePng(image) : encodeJpeg(image));
            }
        } catch (IOException e) {
            LOGGER.warn("Could not encode a resized picture: {}", e.getMessage());
            return Map.of();
        }
        return versions;
    }

    /** The picture upright and scaled down to these sizes, not encoded yet. Empty when the file isn't a picture. */
    Map<ImageSize, BufferedImage> scale(byte[] data, Map<ImageSize, Integer> sizes) {

        try {
            if (!TURNS.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new PicturesBusyException();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PicturesBusyException();
        }
        try {
            MOST_AT_ONCE.accumulateAndGet(WORKING.incrementAndGet(), Math::max);
            return scaleNow(data, sizes);
        } finally {
            WORKING.decrementAndGet();
            TURNS.release();
        }
    }

    /** The most pictures ever worked on at the same moment, for the tests. */
    static int mostAtOnce() {
        return MOST_AT_ONCE.get();
    }

    private Map<ImageSize, BufferedImage> scaleNow(byte[] data, Map<ImageSize, Integer> sizes) {

        final int largest = sizes.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        final Optional<BufferedImage> decoded = decode(data, largest);
        if (decoded.isEmpty()) {
            return Map.of();
        }
        final BufferedImage upright = applyOrientation(withoutUnusedTransparency(decoded.get()), orientationOf(data));
        final Map<ImageSize, BufferedImage> scaled = new EnumMap<>(ImageSize.class);
        sizes.forEach((size, side) -> scaled.put(size, scaleDown(upright, side)));
        return scaled;
    }

    /**
     * Many programs save photos as PNG with room for transparency and use none of it. As PNG such a photo is up to
     * nine times heavier, so it is treated as what it is: a photo.
     */
    static BufferedImage withoutUnusedTransparency(BufferedImage image) {

        if (!image.getColorModel().hasAlpha()) {
            return image;
        }
        final int[] row = new int[image.getWidth()];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getRGB(0, y, row.length, 1, row, 0, row.length);
            for (int colour : row) {
                if (colour >>> 24 != 255) {
                    return image;
                }
            }
        }
        return copy(image, image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
    }

    static Optional<BufferedImage> decode(byte[] data) {
        return decode(data, 0);
    }

    /**
     * @param largest the longest side the largest version needs; the picture is read at about that size
     *                (never smaller), skipping the pixels in between. 0 reads it whole.
     */
    static Optional<BufferedImage> decode(byte[] data, int largest) {

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            if (input == null) {
                return Optional.empty();
            }
            final Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return Optional.empty();
            }
            final ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                final long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MAX_PIXELS) {
                    return Optional.empty();
                }
                final ImageReadParam param = reader.getDefaultReadParam();
                final int step = steps(Math.max(reader.getWidth(0), reader.getHeight(0)), largest);
                if (step > 1) {
                    param.setSourceSubsampling(step, step, 0, 0);
                }
                return Optional.ofNullable(reader.read(0, param));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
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

    /** The EXIF orientation (1 = upright), or 1 when the file has none. */
    static int orientationOf(byte[] data) {
        try {
            final Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(data));
            final ExifIFD0Directory exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (exif != null && exif.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return exif.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (Exception e) {
            // No readable metadata: treat as upright.
        }
        return 1;
    }

    /** Turns and mirrors the picture as the EXIF orientation says (values 2–8). */
    static BufferedImage applyOrientation(BufferedImage image, int orientation) {

        if (orientation < 2 || orientation > 8) {
            return image;
        }

        final int w = image.getWidth();
        final int h = image.getHeight();
        final boolean swap = orientation >= 5;
        final AffineTransform t = new AffineTransform();

        switch (orientation) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, h); t.scale(1, -1); }
            case 5 -> { t.rotate(Math.PI / 2); t.scale(1, -1); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { }
        }

        final BufferedImage turned = new BufferedImage(swap ? h : w, swap ? w : h, typeFor(image));
        final Graphics2D g = turned.createGraphics();
        g.drawImage(image, t, null);
        g.dispose();
        return turned;
    }

    /** Scales so the longest side is at most maxSide, halving in steps for a sharp result. Never enlarges. */
    static BufferedImage scaleDown(BufferedImage image, int maxSide) {

        final int longest = Math.max(image.getWidth(), image.getHeight());
        final int type = typeFor(image);
        if (longest <= maxSide) {
            return copy(image, image.getWidth(), image.getHeight(), type);
        }

        final double ratio = (double) maxSide / longest;
        final int targetW = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        final int targetH = Math.max(1, (int) Math.round(image.getHeight() * ratio));

        BufferedImage current = image;
        int w = image.getWidth();
        int h = image.getHeight();
        do {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            current = copy(current, w, h, type);
        } while (w != targetW || h != targetH);
        return current;
    }

    private static BufferedImage copy(BufferedImage source, int w, int h, int type) {
        final BufferedImage target = new BufferedImage(w, h, type);
        final Graphics2D g = target.createGraphics();
        if (type == BufferedImage.TYPE_INT_RGB) {
            // JPEG has no transparency: fill with white first.
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, w, h);
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        return target;
    }

    private static int typeFor(BufferedImage image) {
        return image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
    }

    private static EncodedImage encodeJpeg(BufferedImage image) throws IOException {
        final ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(output);
            final ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return new EncodedImage(out.toByteArray(), "image/jpeg", "jpg");
    }

    private static EncodedImage encodePng(BufferedImage image) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new EncodedImage(out.toByteArray(), "image/png", "png");
    }
}
