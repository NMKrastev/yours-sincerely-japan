package com.yourssincerelyjapan.service;

import org.springframework.security.core.userdetails.UserDetails;

public interface AccountExportService {

    /** Everything the site keeps about the signed-in user, as pretty-printed JSON. */
    byte[] exportAsJson(UserDetails principal);
}
