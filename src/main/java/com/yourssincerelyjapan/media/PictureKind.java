package com.yourssincerelyjapan.media;

import java.util.Map;

/** The two kinds of pictures, their folder on disk, and the sizes made for each (longest side, in pixels). */
public enum PictureKind {

    ARTICLE("articles", Map.of(ImageSize.LARGE, 1600, ImageSize.WIDE, 1344, ImageSize.MEDIUM, 1000, ImageSize.THUMB, 640)),
    PROFILE("profiles", Map.of(ImageSize.LARGE, 800, ImageSize.SMALL, 200));

    private final String folder;
    private final Map<ImageSize, Integer> sizes;

    PictureKind(String folder, Map<ImageSize, Integer> sizes) {
        this.folder = folder;
        this.sizes = sizes;
    }

    public String folder() {
        return this.folder;
    }

    public Map<ImageSize, Integer> sizes() {
        return this.sizes;
    }
}
