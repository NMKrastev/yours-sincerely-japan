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
                            .append(COUNTRY_PARAM)
                            .append(LANGUAGE_PARAM)
                            /*.append(IMAGE_PARAM)*/
                            /*.append(TIMEFRAME_IN_HOURS_PARAM)*/;

            final Map<String, String> requestParams = Map.of(
                    "apikey", this.newsDataConfiguration.getApikey(),
                    "country", this.newsDataConfiguration.getCountry(),
                    "language", this.newsDataConfiguration.getLanguage()
                    /*"image", this.newsDataConfiguration.getImage(),*/
                    /*"timeframe", this.newsDataConfiguration.getTimeframe()*/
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

        return this.newsDataRepository.findTop10ByOrderByIdDesc()
                .stream()
                .map(this.newsDataMapper::newsDataToNewsDataDto)
                .toList();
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

            final List<NewsData> newsData = noDuplicatesNewsDataDTOS
                    .stream()
                    .map(this.newsDataMapper::newsDataDtoToNewsData)
                    .filter(n -> n.getCreatedOn() == null || !n.getCreatedOn().isBefore(cutoff))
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
                .toList();
    }
}
