package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.service.MediaService;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StoryPhotosTest {

    private final MediaService mediaService = mock(MediaService.class);
    private final StoryPhotos storyPhotos = new StoryPhotos(this.mediaService);

    private String srcsetFor(int width, int height) {
        when(this.mediaService.getArticlePictureDimensions(7L)).thenReturn(Optional.of(new PictureDimensionsDTO(width, height)));
        return this.storyPhotos.srcset(7L);
    }

    @Test
    void aWidePhotoOffersAllSizesWithTheirWidths() {
        assertThat(srcsetFor(1600, 1200))
                .isEqualTo("/media/articles/7/thumb 640w, /media/articles/7/medium 1000w, "
                        + "/media/articles/7/wide 1344w, /media/articles/7 1600w");
    }

    /** The sizes are for the longest side, so a tall photo's versions are narrower. */
    @Test
    void aTallPhotoGetsItsRealWidths() {
        assertThat(srcsetFor(1067, 1600))
                .isEqualTo("/media/articles/7/thumb 427w, /media/articles/7/medium 667w, "
                        + "/media/articles/7/wide 896w, /media/articles/7 1067w");
    }

    @Test
    void sizesThatWouldBeNoSmallerAreLeftOut() {
        assertThat(srcsetFor(900, 600)).isEqualTo("/media/articles/7/thumb 640w, /media/articles/7 900w");
        assertThat(srcsetFor(500, 400)).isNull();
    }

    private String sizesFor(int width, int height, boolean several) {
        when(this.mediaService.getArticlePictureDimensions(7L)).thenReturn(Optional.of(new PictureDimensionsDTO(width, height)));
        return this.storyPhotos.sizes(7L, several);
    }

    @Test
    void aPhotoThatFillsItsPlaceCountsAsTheWholePlace() {
        assertThat(sizesFor(1600, 1067, false)).isEqualTo(StoryPhotos.SIZES);
        assertThat(sizesFor(1600, 900, true)).isEqualTo(StoryPhotos.SIZES);
        assertThat(sizesFor(1600, 1200, false)).isEqualTo(StoryPhotos.SIZES);
    }

    /** In the 3:2 frame of several photos, a photo of 2:3 is four ninths as wide as the frame. */
    @Test
    void aTallPhotoAmongSeveralCountsOnlyAsThePartItFills() {
        assertThat(sizesFor(1000, 1500, true)).isEqualTo("(max-width: 30rem) calc(0.4444 * min(100vw - 5.5rem, 19.9rem)), "
                + "calc(0.4444 * min(42rem, 100vw - 3rem - max(2.5rem, 8vw)))");
        assertThat(sizesFor(1500, 1500, true)).contains("calc(0.6667 * ");
    }

    @Test
    void aTallPhotoAloneIsAtMostEightTenthsOfTheScreenHigh() {
        assertThat(sizesFor(1000, 1600, false)).isEqualTo("(max-width: 30rem) min(100vw - 5.5rem, 20.8rem, 50.00vh), "
                + "min(42rem, 100vw - 3rem - max(2.5rem, 8vw), 50.00vh)");
    }

    @Test
    void noSizeKnownMeansNoChoice() {
        when(this.mediaService.getArticlePictureDimensions(8L)).thenReturn(Optional.empty());
        assertThat(this.storyPhotos.srcset(8L)).isNull();
        assertThat(this.storyPhotos.sizes(8L, true)).isEqualTo(StoryPhotos.SIZES);
    }
}
