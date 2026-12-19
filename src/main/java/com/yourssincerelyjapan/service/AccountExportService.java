package com.yourssincerelyjapan.service;

import org.springframework.security.core.userdetails.UserDetails;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Map;

public interface AccountExportService {

    /** Everything the site keeps about the signed-in user. */
    Export export(UserDetails principal);

    /** Writes it as a zip: my-data.json, and the folder photos with the photos as they were uploaded. */
    void writeZip(Export export, OutputStream output) throws IOException;

    /**
     * @param json   the data as pretty-printed JSON; it names the photos' files
     * @param photos the files on the server's disk by their name in the zip
     */
    record Export(byte[] json, Map<String, Path> photos) {
    }
}
