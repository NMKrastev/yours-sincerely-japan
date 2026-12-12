package com.yourssincerelyjapan.storyqueue;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

/** A photo from a prepared story's folder, in the form the site saves uploads from. */
record PhotoFile(String name, String contentType, byte[] content) implements MultipartFile {

    @Override
    public String getName() {
        return "uploadImages";
    }

    @Override
    public String getOriginalFilename() {
        return this.name;
    }

    @Override
    public String getContentType() {
        return this.contentType;
    }

    @Override
    public boolean isEmpty() {
        return this.content.length == 0;
    }

    @Override
    public long getSize() {
        return this.content.length;
    }

    @Override
    public byte[] getBytes() {
        return this.content;
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(this.content);
    }

    @Override
    public void transferTo(File destination) throws IOException {
        Files.write(destination.toPath(), this.content);
    }
}
