package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.SitemapService;
import com.yourssincerelyjapan.web.view.PageMeta;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.stream.Collectors;

/** The two files search engines ask for: where they may look, and which pages there are. */
@RestController
public class SearchEngineController {

    private final SitemapService sitemapService;
    private final PageMeta pageMeta;

    public SearchEngineController(SitemapService sitemapService, PageMeta pageMeta) {

        this.sitemapService = sitemapService;
        this.pageMeta = pageMeta;
    }

    /** Pages marked noindex are not listed here: search engines must be able to open them to see the mark. */
    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public String robots() {

        return """
                User-agent: *
                Disallow: /admin/
                Disallow: /report/

                Sitemap: %s
                """.formatted(this.pageMeta.absolute("/sitemap.xml"));
    }

    /** The addresses hold only letters, digits and dashes, so nothing in them needs escaping. */
    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() {

        return this.sitemapService.findPages().stream()
                .map(page -> "  <url><loc>" + this.pageMeta.absolute(page.path()) + "</loc>"
                        + (page.changedOn() == null ? "" : "<lastmod>" + page.changedOn() + "</lastmod>") + "</url>\n")
                .collect(Collectors.joining("",
                        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                                + "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n",
                        "</urlset>\n"));
    }
}
