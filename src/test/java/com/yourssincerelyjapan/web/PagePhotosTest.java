package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.web.view.Season;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The photos of the home page and the Japan pages come as WebP, in two sizes, with the JPEG for everything else. */
@SpringBootTest
@AutoConfigureMockMvc
class PagePhotosTest {

    private static final Pattern PICTURE = Pattern.compile(
            "<picture>\\s*<source type=\"image/webp\"\\s+srcset=\"(\\S+) 1000w, (\\S+) (\\d+)w\"\\s+sizes=\"[^\"]+\"\\s*/?>\\s*<img [^>]*src=\"(\\S+\\.jpg)\"");

    @Autowired private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/japan/regions", "/japan/seasons", "/japan/manners", "/japan/phrases",
            "/japan/good-to-know", "/japan/history"})
    void everyPhotoHasItsTwoWebpFiles(String page) throws Exception {
        final String html = this.mockMvc.perform(get(page)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        final Matcher picture = PICTURE.matcher(html);
        int found = 0;
        while (picture.find()) {
            found++;
            assertThat(this.widthOf(picture.group(1))).isEqualTo(1000);
            assertThat(this.widthOf(picture.group(2))).isEqualTo(Integer.parseInt(picture.group(3)));
            this.mockMvc.perform(get(picture.group(4))).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
        }
        assertThat(found).isEqualTo(page.equals("/japan/history") ? 2 : 1);
    }

    /** Facebook shows a link's picture on the first share only when it knows the size up front. */
    @ParameterizedTest
    @ValueSource(strings = {"/", "/about", "/categories/all", "/dreams", "/japan/regions", "/japan/seasons",
            "/japan/manners", "/japan/phrases", "/japan/good-to-know", "/japan/history"})
    void sharePreviewsSayTheSizeOfTheirPicture(String page) throws Exception {
        final String html = this.mockMvc.perform(get(page)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final java.awt.image.BufferedImage picture;
        try (InputStream in = new ClassPathResource("static" + shared(html, "").replaceFirst("https?://[^/]+", "")).getInputStream()) {
            picture = ImageIO.read(in);
        }
        assertThat(shared(html, ":width")).isEqualTo(String.valueOf(picture.getWidth()));
        assertThat(shared(html, ":height")).isEqualTo(String.valueOf(picture.getHeight()));
    }

    private static String shared(String html, String what) {
        final Matcher tag = Pattern.compile("<meta property=\"og:image" + what + "\" content=\"([^\"]+)\"/>").matcher(html);
        assertThat(tag.find()).isTrue();
        return tag.group(1);
    }

    /** The home page shows one season at a time, so the files of the other three are checked here. */
    @Test
    void everySeasonHasItsFiles() throws IOException {
        for (Season season : Season.values()) {
            final String jpeg = "static" + season.getPhoto();
            assertThat(width(jpeg)).isEqualTo(1300);
            assertThat(width(jpeg.replace(".jpg", ".webp"))).isEqualTo(1300);
            assertThat(width(jpeg.replace(".jpg", "-1000.webp"))).isEqualTo(1000);
        }
    }

    private int widthOf(String address) throws Exception {
        assertThat(address).matches(".*-[0-9a-f]{32}\\.webp");
        final byte[] file = this.mockMvc.perform(get(address)).andExpect(status().isOk())
                .andExpect(content().contentType("image/webp")).andReturn().getResponse().getContentAsByteArray();
        return ImageIO.read(new java.io.ByteArrayInputStream(file)).getWidth();
    }

    private static int width(String file) throws IOException {
        try (InputStream in = new ClassPathResource(file).getInputStream()) {
            return ImageIO.read(in).getWidth();
        }
    }
}
