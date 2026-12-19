package com.yourssincerelyjapan.service;

import org.springframework.security.core.userdetails.UserDetails;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Map;

public interface AccountExportService {

    /** What the site keeps about the signed-in user, without what would tell them about other people. */
    Export export(UserDetails principal);

    /**
     * Writes it as a zip: my-data.json, and the folder photos with the photos as they were uploaded.
     * When a photo can't be read it throws and leaves the zip unfinished, so nobody takes it for a whole one.
     */
    void writeZip(Export export, OutputStream output) throws IOException;

    /**
     * @param json   the data as pretty-printed JSON; it names the photos' files
     * @param photos the files on the server's disk by their name in the zip
     */
    record Export(byte[] json, Map<String, Path> photos) {
    }
}
