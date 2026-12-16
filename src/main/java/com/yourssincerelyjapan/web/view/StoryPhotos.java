package com.yourssincerelyjapan.web.view;

import com.yourssincerelyjapan.media.ImageSize;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.service.MediaService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The versions of a story photo for the browser to pick from ({@code srcset}): a phone takes the medium or the
 * card version instead of the large one, which is two to five times smaller to download.
 */
@Component("storyPhotos")
public class StoryPhotos {

    /**
     * How wide the photo is on the page: the screen without the margins of .page and .sheet (base.css), at most
     * 42rem (article.css). On phones it counts as at most 20.8rem (333px), because the sharpest ones have three
     * dots per pixel and 3 x 333 is just what the medium version has. The widest of them would otherwise take the
     * large one for 5% more dots, which nobody sees. Full screen asks for the large one (photoFullscreen.js).
     */
    public static final String SIZES = "(max-width: 30rem) min(100vw - 5.5rem, 20.8rem), "
            + "min(42rem, 100vw - 3rem - max(2.5rem, 8vw))";

    private static final List<ImageSize> SMALL_TO_LARGE = List.of(ImageSize.THUMB, ImageSize.MEDIUM, ImageSize.LARGE);

    private final MediaService mediaService;

    public StoryPhotos(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    /** E.g. "/media/articles/7/thumb 640w, /media/articles/7/medium 1000w, /media/articles/7 1600w", or null. */
    public String srcset(Long id) {

        final PictureDimensionsDTO large = this.mediaService.getArticlePictureDimensions(id).orElse(null);
        if (large == null || large.width() <= 0 || large.height() <= 0) {
            return null;
        }
        final int longest = Math.max(large.width(), large.height());
        final Map<ImageSize, Integer> sides = PictureKind.ARTICLE.sizes();

        final List<String> sources = new ArrayList<>();
        for (ImageSize size : SMALL_TO_LARGE) {
            final boolean isLarge = size == ImageSize.LARGE;
            // A smaller version only exists as a smaller picture if the photo is bigger than it.
            if (!isLarge && sides.get(size) >= longest) {
                continue;
            }
            final int width = isLarge ? large.width()
                    : (int) Math.round((double) large.width() * sides.get(size) / longest);
            sources.add(address(id, size) + " " + width + "w");
        }
        return sources.size() > 1 ? String.join(", ", sources) : null;
    }

    public String sizes() {
        return SIZES;
    }

    private static String address(Long id, ImageSize size) {
        return size == ImageSize.LARGE ? "/media/articles/" + id : "/media/articles/" + id + "/" + size.fileName();
    }
}
