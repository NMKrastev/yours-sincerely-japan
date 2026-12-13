package com.yourssincerelyjapan.service;

import java.time.LocalDate;
import java.util.List;

/** The public pages search engines should know about. */
public interface SitemapService {

    /** Leaves out lists without stories, and the stories of blocked members. */
    List<SitemapPage> findPages();

    /** @param changedOn when the page last changed, or null if unknown */
    record SitemapPage(String path, LocalDate changedOn) {
    }
}
