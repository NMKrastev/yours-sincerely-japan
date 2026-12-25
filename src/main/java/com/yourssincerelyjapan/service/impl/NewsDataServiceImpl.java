package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.NewsDataConfiguration;
import com.yourssincerelyjapan.model.dto.FetchNewsDataDTO;
import com.yourssincerelyjapan.model.dto.FetchNewsDataWrapperDTO;
import com.yourssincerelyjapan.model.dto.NewsDataDTO;
import com.yourssincerelyjapan.model.entity.NewsData;
import com.yourssincerelyjapan.model.mapper.NewsDataMapper;
import com.yourssincerelyjapan.repository.NewsDataRepository;
import com.yourssincerelyjapan.service.NewsDataService;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.yourssincerelyjapan.constant.NewsDataConstant.*;

@Service
public class NewsDataServiceImpl implements NewsDataService {

    private final NewsDataRepository newsDataRepository;
    private final NewsDataConfiguration newsDataConfiguration;
    private final RestClient restClient;
    private final NewsDataMapper newsDataMapper;

    /** The length of the columns title and fetch_article_id. */
    static final int TITLE_LENGTH = 255;

    /** The length of the columns news_url and image_url. */
    static final int LINK_LENGTH = 2048;

    public NewsDataServiceImpl(NewsDataRepository newsDataRepository, NewsDataConfiguration newsDataConfiguration,
                               RestClient restClient, NewsDataMapper newsDataMapper) {

        this.newsDataRepository = newsDataRepository;
        this.newsDataConfiguration = newsDataConfiguration;
        this.restClient = restClient;
        this.newsDataMapper = newsDataMapper;
    }

    @Override
    public void fetchNews() {

        if (this.newsDataConfiguration.isEnabled()) {

            final StringBuilder newsDataUrlTemplate = new StringBuilder();

                    newsDataUrlTemplate.append(this.newsDataConfiguration.getProtocol())
                            .append(this.newsDataConfiguration.getHost())
                            .append(this.newsDataConfiguration.getPath())
                            .append(API_KEY)
                            .append(WORDS_IN_TITLE_PARAM)
                            .append(EXCLUDE_CATEGORY_PARAM)
                            .append(LANGUAGE_PARAM);

            final Map<String, String> requestParams = Map.of(
                    "apikey", this.newsDataConfiguration.getApikey(),
                    "words", String.join(" OR ", this.newsDataConfiguration.getWords()),
                    "excludeCategories", this.newsDataConfiguration.getExcludeCategories(),
                    "language", this.newsDataConfiguration.getLanguage()
            );

            final FetchNewsDataWrapperDTO newsDataWrapperDTO = this.restClient
                    .get()
                    .uri(newsDataUrlTemplate.toString(), requestParams)
                    .retrieve()
                    .body(FetchNewsDataWrapperDTO.class);

            // An empty or failed response has nothing to save.
            if (newsDataWrapperDTO == null || newsDataWrapperDTO.getResults() == null) {
                return;
            }

            this.saveNewsData(newsDataWrapperDTO.getResults());
        }
    }

    @Override
    public List<NewsDataDTO> getLatestNews() {

        return this.newsDataRepository.findTop10ByOrderByCreatedOnDesc()
                .stream()
                .map(this.newsDataMapper::newsDataToNewsDataDto)
                .peek(NewsDataServiceImpl::readyToShow)
                .toList();
    }

    /** The links come from outside: only web addresses are allowed, never javascript: or data: links. */
    private static void readyToShow(NewsDataDTO news) {
        final String link = webAddress(news.getNewsUrl());
        news.setNewsUrl(link == null ? "#" : link);
        news.setImageUrl(webAddress(news.getImageUrl()));
        if (news.getDescription() != null) {
            news.setDescription(news.getDescription().strip().replaceAll("\\.+$", ""));
        }
    }

    private static String webAddress(String link) {
        final String address = link == null ? "" : link.strip().replace(" ", "%20");
        return address.toLowerCase(Locale.ROOT).matches("https?://\\S+") ? address : null;
    }

    /** At most TITLE_LENGTH characters, counted as the database does (an emoji is one), ending in "…" if cut. */
    static String shortened(String title) {
        if (title == null || title.codePointCount(0, title.length()) <= TITLE_LENGTH) {
            return title;
        }
        return title.substring(0, title.offsetByCodePoints(0, TITLE_LENGTH - 1)).strip() + "…";
    }

    private static boolean fits(String text, int length) {
        return text == null || text.codePointCount(0, text.length()) <= length;
    }

    private void saveNewsData(List<FetchNewsDataDTO> newsDataDTOS) {

        final LocalDateTime cutoff = LocalDateTime.now().minusDays(this.newsDataConfiguration.getKeepDays());

        final List<FetchNewsDataDTO> noDuplicatesNewsDataDTOS =
                this.checkForDuplicates(newsDataDTOS);

        if (!noDuplicatesNewsDataDTOS.isEmpty()) {

            // Some articles come without a description; they must not stop the rest from being saved.
            noDuplicatesNewsDataDTOS
                    .stream()
                    .filter(n -> n.getDescription() != null)
                    .forEach(n -> n.setDescription(n.getDescription().replace("…", "")));

            final LocalDateTime now = LocalDateTime.now();
            final List<NewsData> newsData = noDuplicatesNewsDataDTOS
                    .stream()
                    .map(this.newsDataMapper::newsDataDtoToNewsData)
                    .peek(n -> {
                        // One article without a date, or with a title longer than the column, must not stop the rest.
                        if (n.getCreatedOn() == null) {
                            n.setCreatedOn(now);
                        }
                        n.setTitle(shortened(n.getTitle()));
                    })
                    .filter(n -> !n.getCreatedOn().isBefore(cutoff))
                    // Half a link leads nowhere: without the picture's link the news can still be shown.
                    .filter(n -> fits(n.getNewsUrl(), LINK_LENGTH) && fits(n.getFetchArticleId(), TITLE_LENGTH))
                    .peek(n -> n.setImageUrl(fits(n.getImageUrl(), LINK_LENGTH) ? n.getImageUrl() : null))
                    .toList();

            if (!newsData.isEmpty()) {
                this.newsDataRepository.saveAll(newsData);
            }
        }

        // Keep the table from growing forever: about 10 articles arrive every 15 minutes.
        this.newsDataRepository.deleteByCreatedOnBefore(cutoff);
    }

    /**
     * Drops articles that are already saved (one query for the whole batch) or repeated within the batch.
     */
    private List<FetchNewsDataDTO> checkForDuplicates(List<FetchNewsDataDTO> fetchNewsDataDTO) {

        final List<String> ids = fetchNewsDataDTO
                .stream()
                .map(FetchNewsDataDTO::getArticle_id)
                .filter(Objects::nonNull)
                .toList();

        final Set<String> seen = ids.isEmpty()
                ? new HashSet<>()
                : new HashSet<>(this.newsDataRepository.findExistingFetchArticleIds(ids));

        return fetchNewsDataDTO
                .stream()
                .filter(e -> e.getArticle_id() != null && seen.add(e.getArticle_id()))
                .filter(e -> this.isAboutJapan(e.getTitle()))
                .toList();
    }

    /** The news service is asked for this too; checked here as well, so that other news never reaches the page. */
    private boolean isAboutJapan(String title) {

        return title != null && this.newsDataConfiguration.getWords()
                .stream()
                .anyMatch(word -> title.toLowerCase(Locale.ROOT).contains(word.toLowerCase(Locale.ROOT)));
    }
}
