package com.yourssincerelyjapan.model.dto;

import lombok.*;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class NewsDataDTO {

    private static final Pattern SITE = Pattern.compile(
            "^https?://(?:[^/?#@\\\\]*@)?(?:www\\.)?([^/?#:@\\\\]+)", Pattern.CASE_INSENSITIVE);

    private Long id;

    private String title;

    private String newsUrl;

    private String description;

    private String imageUrl;

    private String createdOn;

    /** The news site the link leads to, such as "japantimes.co.jp", or null if there is no link. */
    public String getSite() {
        final Matcher site = SITE.matcher(this.newsUrl == null ? "" : this.newsUrl);
        return site.find() ? site.group(1).toLowerCase(Locale.ROOT) : null;
    }
}
