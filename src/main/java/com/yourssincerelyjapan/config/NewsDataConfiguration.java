package com.yourssincerelyjapan.config;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Getter
@Setter
@ToString
@Configuration
@ConfigurationProperties(prefix = "news.data")
public class NewsDataConfiguration {

    private String protocol;
    private String host;
    private String path;
    private String apikey;
    /** News is about Japan when its title has one of these words. Joined with " OR " they may have 100 characters. */
    private List<String> words = List.of();
    private String excludeCategories;
    private String language;
    private String image;
    private String timeframe;
    private boolean enabled;
    /** News older than this many days (by publication date) is not saved, and is deleted after each fetch. */
    private int keepDays = 30;
}
