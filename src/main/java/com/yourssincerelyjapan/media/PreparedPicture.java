package com.yourssincerelyjapan.media;

import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;

/**
 * An uploaded picture with its versions, not saved yet. Making them can take a while (see {@link ImageResizer}), so it is
 * done before the database is asked for anything: a few slow pictures must not keep its connections from everybody else.
 *
 * @param versions files with the names they will be stored under. In a temporary folder, because the versions of one
 *                 story can take hundreds of megabytes, too much to keep in memory until it is saved.
 */
public record PreparedPicture(MultipartFile file, List<Path> versions) {
}
