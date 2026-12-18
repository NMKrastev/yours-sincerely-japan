package com.yourssincerelyjapan.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ImageResizerTest {

    private final ImageResizer resizer = new ImageResizer();

    @Test
    void articlePhotosGetALargeAMediumAndACardVersion() {
        final Map<ImageSize, EncodedImage> versions = resizer.resize(TestImages.jpeg(3000, 2000), PictureKind.ARTICLE);

        assertThat(versions).containsOnlyKeys(ImageSize.LARGE, ImageSize.MEDIUM, ImageSize.THUMB);
        assertThat(TestImages.read(versions.get(ImageSize.MEDIUM).bytes()).getWidth()).isEqualTo(1000);
        final BufferedImage large = TestImages.read(versions.get(ImageSize.LARGE).bytes());
        final BufferedImage thumb = TestImages.read(versions.get(ImageSize.THUMB).bytes());
        assertThat(large.getWidth()).isEqualTo(1600);
        assertThat(large.getHeight()).isEqualTo(1067);
        assertThat(thumb.getWidth()).isEqualTo(640);
        assertThat(versions.get(ImageSize.LARGE).contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void aBigPictureIsReadOnlyAtTwiceTheSizeTheLargestVersionNeeds() {
        final byte[] big = TestImages.jpeg(6400, 4266);

        // Every second pixel still gives twice the 1600 px the largest version needs: a quarter of the memory.
        final BufferedImage read = ImageResizer.decode(big, 1600).orElseThrow();
        assertThat(read.getWidth()).isEqualTo(3200);
        assertThat(read.getHeight()).isEqualTo(2133);

        // And the versions still come out at exactly their sizes.
        final Map<ImageSize, EncodedImage> versions = resizer.resize(big, PictureKind.ARTICLE);
        assertThat(TestImages.read(versions.get(ImageSize.LARGE).bytes()).getWidth()).isEqualTo(1600);
        assertThat(TestImages.read(versions.get(ImageSize.MEDIUM).bytes()).getWidth()).isEqualTo(1000);
    }

    @Test
    void aBigPhonePhotoReadInPartsIsStillTurnedUpright() {
        final Map<ImageSize, EncodedImage> versions =
                resizer.resize(TestImages.jpegWithOrientation(6400, 4800, 6), PictureKind.ARTICLE);

        final BufferedImage large = TestImages.read(versions.get(ImageSize.LARGE).bytes());
        assertThat(large.getWidth()).isEqualTo(1200);
        assertThat(large.getHeight()).isEqualTo(1600);
    }

    @Test
    void picturesAreReadAtAboutTwiceWhatIsNeededButNeverLess() {
        assertThat(ImageResizer.steps(7000, 1600)).isEqualTo(2);   // read at 3500
        assertThat(ImageResizer.steps(6399, 1600)).isEqualTo(2);   // read at 3200, never whole
        assertThat(ImageResizer.steps(3200, 1600)).isEqualTo(2);   // read at 1600, never smaller
        assertThat(ImageResizer.steps(3199, 1600)).isEqualTo(1);   // read whole: every second pixel would be too few
        assertThat(ImageResizer.steps(6400, 1600)).isEqualTo(2);
        assertThat(ImageResizer.steps(9600, 1600)).isEqualTo(3);
        assertThat(ImageResizer.steps(1000, 1600)).isEqualTo(1);
        assertThat(ImageResizer.steps(7000, 0)).isEqualTo(1);
    }

    @Test
    void manyPicturesAtOnceAllComeOutTwoAtATime() throws Exception {
        final byte[] big = TestImages.jpeg(4000, 3000);
        final var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            final var results = new java.util.ArrayList<java.util.concurrent.Future<Map<ImageSize, EncodedImage>>>();
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit(() -> resizer.resize(big, PictureKind.ARTICLE)));
            }
            for (var result : results) {
                assertThat(result.get(60, java.util.concurrent.TimeUnit.SECONDS))
                        .containsOnlyKeys(ImageSize.LARGE, ImageSize.MEDIUM, ImageSize.THUMB);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(ImageResizer.mostAtOnce()).isBetween(1, ImageResizer.AT_A_TIME);
    }

    @Test
    void profilePicturesGetALargeAndASmallVersion() {
        final Map<ImageSize, EncodedImage> versions = resizer.resize(TestImages.jpeg(1000, 1000), PictureKind.PROFILE);

        assertThat(versions).containsOnlyKeys(ImageSize.LARGE, ImageSize.SMALL);
        assertThat(TestImages.read(versions.get(ImageSize.LARGE).bytes()).getWidth()).isEqualTo(800);
        assertThat(TestImages.read(versions.get(ImageSize.SMALL).bytes()).getWidth()).isEqualTo(200);
    }

    @Test
    void smallPicturesAreNeverEnlarged() {
        final Map<ImageSize, EncodedImage> versions = resizer.resize(TestImages.jpeg(300, 200), PictureKind.ARTICLE);

        assertThat(TestImages.read(versions.get(ImageSize.LARGE).bytes()).getWidth()).isEqualTo(300);
        assertThat(TestImages.read(versions.get(ImageSize.THUMB).bytes()).getWidth()).isEqualTo(300);
    }

    @Test
    void phonePhotosAreTurnedUprightAndLoseTheirHiddenData() {
        final byte[] sideways = TestImages.jpegWithOrientation(400, 200, 6);
        assertThat(ImageResizer.orientationOf(sideways)).isEqualTo(6);

        final EncodedImage large = resizer.resize(sideways, PictureKind.ARTICLE).get(ImageSize.LARGE);
        final BufferedImage upright = TestImages.read(large.bytes());

        assertThat(upright.getWidth()).isEqualTo(200);
        assertThat(upright.getHeight()).isEqualTo(400);
        // Re-encoded: no EXIF block (where cameras keep the GPS position) is copied.
        assertThat(new String(large.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
        assertThat(ImageResizer.orientationOf(large.bytes())).isEqualTo(1);
    }

    @Test
    void transparentPicturesStayPng() {
        final EncodedImage small = resizer.resize(TestImages.png(500, 500, true), PictureKind.PROFILE).get(ImageSize.SMALL);

        assertThat(small.contentType()).isEqualTo("image/png");
        assertThat(TestImages.read(small.bytes()).getColorModel().hasAlpha()).isTrue();
    }

    @Test
    void filesThatAreNotPicturesGiveNoVersions() {
        assertThat(resizer.resize("<html>hello</html>".getBytes(StandardCharsets.UTF_8), PictureKind.ARTICLE)).isEmpty();
        assertThat(resizer.resize(new byte[0], PictureKind.ARTICLE)).isEmpty();
    }

    /**
     * A 3×2 picture with a marked top-left corner: after applying each EXIF orientation, the marker must be where
     * a viewer would see it, and the sides are swapped for the turned orientations (5–8).
     */
    @ParameterizedTest
    @CsvSource({
            "1, 3, 2, 0, 0",
            "2, 3, 2, 2, 0",
            "3, 3, 2, 2, 1",
            "4, 3, 2, 0, 1",
            "5, 2, 3, 0, 0",
            "6, 2, 3, 1, 0",
            "7, 2, 3, 1, 2",
            "8, 2, 3, 0, 2"
    })
    void everyOrientationPutsTheTopLeftCornerWhereAViewerExpects(int orientation, int width, int height, int markerX, int markerY) {
        final BufferedImage source = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        source.setRGB(0, 0, 0xFFFFFF);

        final BufferedImage turned = ImageResizer.applyOrientation(source, orientation);

        assertThat(turned.getWidth()).isEqualTo(width);
        assertThat(turned.getHeight()).isEqualTo(height);
        assertThat(turned.getRGB(markerX, markerY) & 0xFFFFFF).isEqualTo(0xFFFFFF);
    }
}
