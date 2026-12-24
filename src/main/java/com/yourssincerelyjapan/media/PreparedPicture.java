package com.yourssincerelyjapan.media;

import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * An uploaded picture with its versions, not saved yet. Making them can take a while (see {@link ImageResizer}), so it is
 * done before the database is asked for anything: a few slow pictures must not keep its connections from everybody else.
 */
public record PreparedPicture(MultipartFile file, Map<ImageSize, EncodedImage> versions) {
}
