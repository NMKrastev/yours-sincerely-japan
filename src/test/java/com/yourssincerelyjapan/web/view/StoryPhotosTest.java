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
    void aWidePhotoOffersAllThreeSizesWithTheirWidths() {
        assertThat(srcsetFor(1600, 1200))
                .isEqualTo("/media/articles/7/thumb 640w, /media/articles/7/medium 1000w, /media/articles/7 1600w");
    }

    /** The sizes are for the longest side, so a tall photo's versions are narrower. */
    @Test
    void aTallPhotoGetsItsRealWidths() {
        assertThat(srcsetFor(1067, 1600))
                .isEqualTo("/media/articles/7/thumb 427w, /media/articles/7/medium 667w, /media/articles/7 1067w");
    }

    @Test
    void sizesThatWouldBeNoSmallerAreLeftOut() {
        assertThat(srcsetFor(900, 600)).isEqualTo("/media/articles/7/thumb 640w, /media/articles/7 900w");
        assertThat(srcsetFor(500, 400)).isNull();
    }

    @Test
    void noSizeKnownMeansNoChoice() {
        when(this.mediaService.getArticlePictureDimensions(8L)).thenReturn(Optional.empty());
        assertThat(this.storyPhotos.srcset(8L)).isNull();
    }
}
