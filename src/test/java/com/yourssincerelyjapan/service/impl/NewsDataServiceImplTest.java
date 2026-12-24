package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.config.NewsDataConfiguration;
import com.yourssincerelyjapan.model.dto.FetchNewsDataDTO;
import com.yourssincerelyjapan.model.dto.FetchNewsDataWrapperDTO;
import com.yourssincerelyjapan.model.dto.NewsDataDTO;
import com.yourssincerelyjapan.model.entity.NewsData;
import com.yourssincerelyjapan.model.mapper.NewsDataMapper;
import com.yourssincerelyjapan.repository.NewsDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class NewsDataServiceImplTest {


    @Mock
    private NewsDataRepository newsDataRepository;

    @Mock
    private NewsDataConfiguration newsDataConfiguration;

    @Mock
    private RestClient restClient;

    @Mock
    private RestClient.RequestHeadersUriSpec<?> uriSpec;

    @Mock
    private RestClient.RequestHeadersSpec<?> headersSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    @Mock
    private NewsDataMapper newsDataMapper;

    @Mock
    private NewsDataServiceImpl newsDataService;

    @BeforeEach
    void setup() {
        MockitoAnnotations.openMocks(this);

        newsDataService =
                new NewsDataServiceImpl(newsDataRepository,
                        newsDataConfiguration,
                        restClient,
                        newsDataMapper);
    }

    @Test
    void fetchNews() {

        when(newsDataConfiguration.isEnabled()).thenReturn(true);
        when(newsDataConfiguration.getProtocol()).thenReturn("https://");
        when(newsDataConfiguration.getHost()).thenReturn("example.com");
        when(newsDataConfiguration.getPath()).thenReturn("/news");
        when(newsDataConfiguration.getApikey()).thenReturn("api-key");
        when(newsDataConfiguration.getWords()).thenReturn(List.of("Japan", "Tokyo"));
        when(newsDataConfiguration.getExcludeCategories()).thenReturn("sports");
        when(newsDataConfiguration.getLanguage()).thenReturn("en");
        doReturn(uriSpec).when(restClient).get();
        doReturn(headersSpec).when(uriSpec).uri(any(String.class), any(Map.class));
        doReturn(responseSpec).when(headersSpec).retrieve();
        when(responseSpec.body(FetchNewsDataWrapperDTO.class)).thenReturn(new FetchNewsDataWrapperDTO());
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(new NewsData());
        when(newsDataMapper.newsDataToNewsDataDto(any(NewsData.class))).thenReturn(new NewsDataDTO());
        when(newsDataRepository.saveAll(List.of())).thenReturn(List.of());

        newsDataService.fetchNews();

        verify(responseSpec, times(1)).body(FetchNewsDataWrapperDTO.class);

    }


    @Test
    void fetchNewsSavesArticlesEvenWhenOneHasNoDescription() {

        final FetchNewsDataDTO withoutDescription = new FetchNewsDataDTO();
        withoutDescription.setArticle_id("a1");
        withoutDescription.setTitle("Japan, no description");

        final FetchNewsDataDTO withDescription = new FetchNewsDataDTO();
        withDescription.setArticle_id("a2");
        withDescription.setTitle("Tokyo, with description");
        withDescription.setDescription("Tokyo news…");

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(withoutDescription, withDescription)));
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of());
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(new NewsData());

        newsDataService.fetchNews();

        verify(newsDataMapper, times(2)).newsDataDtoToNewsData(any(FetchNewsDataDTO.class));
        verify(newsDataRepository).saveAll(argThat(saved -> ((List<?>) saved).size() == 2));
        assertNull(withoutDescription.getDescription());
        assertEquals("Tokyo news", withDescription.getDescription());
    }

    @Test
    void fetchNewsIgnoresEmptyResponse() {

        stubNewsApi(null);

        assertDoesNotThrow(() -> newsDataService.fetchNews());
        verify(newsDataRepository, never()).saveAll(any());
    }

    @Test
    void fetchNewsSkipsSavedAndRepeatedArticlesWithOneQuery() {

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(article("old"), article("new"), article("new"))));
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of("old"));
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(new NewsData());

        newsDataService.fetchNews();

        verify(newsDataRepository, times(1)).findExistingFetchArticleIds(anyCollection());
        verify(newsDataRepository).saveAll(argThat(saved -> ((List<?>) saved).size() == 1));
    }

    @Test
    void fetchNewsAsksForNewsAboutJapanAndSavesNothingElse() {

        final FetchNewsDataDTO football = article("football");
        football.setTitle("Inter Milan defender dropped from squad");
        final FetchNewsDataDTO noTitle = article("no-title");
        noTitle.setTitle(null);
        final FetchNewsDataDTO tokyo = article("tokyo");
        tokyo.setTitle("Snow in TOKYO");

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(football, noTitle, tokyo)));
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of());
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(new NewsData());

        newsDataService.fetchNews();

        verify(uriSpec).uri(argThat((String url) -> url.contains("&qInTitle={words}") && !url.contains("country")),
                argThat((Map<String, ?> values) -> "Japan OR Tokyo".equals(values.get("words"))));
        verify(newsDataMapper, times(1)).newsDataDtoToNewsData(tokyo);
        verify(newsDataRepository).saveAll(argThat(saved -> ((List<?>) saved).size() == 1));
    }

    @Test
    void fetchNewsDropsArticlesOlderThanKeepDaysAndDeletesOldNews() {

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(article("ancient"))));
        when(newsDataConfiguration.getKeepDays()).thenReturn(30);
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of());
        final NewsData ancient = new NewsData();
        ancient.setCreatedOn(LocalDateTime.now().minusDays(90));
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(ancient);

        newsDataService.fetchNews();

        verify(newsDataRepository, never()).saveAll(any());
        verify(newsDataRepository).deleteByCreatedOnBefore(argThat(cutoff ->
                cutoff.isAfter(LocalDateTime.now().minusDays(31)) && cutoff.isBefore(LocalDateTime.now().minusDays(29))));
    }

    @Test
    void anArticleWithoutADateOrWithAVeryLongTitleIsSavedWithTheRest() {

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(article("no-date"))));
        when(newsDataConfiguration.getKeepDays()).thenReturn(30);
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of());
        final NewsData noDate = new NewsData();
        noDate.setTitle("Japan ".repeat(100));
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(noDate);

        newsDataService.fetchNews();

        verify(newsDataRepository).saveAll(argThat(saved -> ((List<?>) saved).size() == 1));
        assertNotNull(noDate.getCreatedOn());
        assertEquals(255, noDate.getTitle().length());
        assertTrue(noDate.getTitle().endsWith("…"));
    }

    @Test
    void anArticleWithAVeryLongLinkDoesNotStopTheRest() {

        final String longLink = "https://example.com/" + "a".repeat(NewsDataServiceImpl.LINK_LENGTH);
        final NewsData longPicture = new NewsData("p", "Long picture", "https://example.com/p", null, longLink, LocalDateTime.now());
        final NewsData longNews = new NewsData("n", "Long news", longLink, null, null, LocalDateTime.now());
        final NewsData longId = new NewsData("i".repeat(256), "Long number", "https://example.com/i", null, null, LocalDateTime.now());
        final NewsData good = new NewsData("g", "Good", "https://example.com/g", null, "https://example.com/g.jpg", LocalDateTime.now());

        stubNewsApi(new FetchNewsDataWrapperDTO(List.of(article("p"), article("n"), article("i"), article("g"))));
        when(newsDataConfiguration.getKeepDays()).thenReturn(30);
        when(newsDataRepository.findExistingFetchArticleIds(anyCollection())).thenReturn(Set.of());
        when(newsDataMapper.newsDataDtoToNewsData(any(FetchNewsDataDTO.class))).thenReturn(longPicture, longNews, longId, good);

        newsDataService.fetchNews();

        verify(newsDataRepository).saveAll(List.of(longPicture, good));
        assertNull(longPicture.getImageUrl());
        assertEquals("https://example.com/g.jpg", good.getImageUrl());
    }

    @Test
    void titlesAreCutByCharactersAsTheDatabaseCountsThem() {
        final String emojis = "🗾".repeat(300);
        final String cut = NewsDataServiceImpl.shortened(emojis);
        assertEquals(255, cut.codePointCount(0, cut.length()));
        assertEquals("Short", NewsDataServiceImpl.shortened("Short"));
        assertNull(NewsDataServiceImpl.shortened(null));
    }

    private static FetchNewsDataDTO article(String id) {
        final FetchNewsDataDTO dto = new FetchNewsDataDTO();
        dto.setArticle_id(id);
        dto.setTitle("A day in Japan");
        dto.setDescription("Text");
        return dto;
    }

    private void stubNewsApi(FetchNewsDataWrapperDTO response) {

        when(newsDataConfiguration.isEnabled()).thenReturn(true);
        when(newsDataConfiguration.getProtocol()).thenReturn("https://");
        when(newsDataConfiguration.getHost()).thenReturn("example.com");
        when(newsDataConfiguration.getPath()).thenReturn("/news");
        when(newsDataConfiguration.getApikey()).thenReturn("api-key");
        when(newsDataConfiguration.getWords()).thenReturn(List.of("Japan", "Tokyo"));
        when(newsDataConfiguration.getExcludeCategories()).thenReturn("sports");
        when(newsDataConfiguration.getLanguage()).thenReturn("en");
        doReturn(uriSpec).when(restClient).get();
        doReturn(headersSpec).when(uriSpec).uri(any(String.class), any(Map.class));
        doReturn(responseSpec).when(headersSpec).retrieve();
        when(responseSpec.body(FetchNewsDataWrapperDTO.class)).thenReturn(response);
    }

    @Test
    void getLatestNews() {

        when(newsDataRepository.findTop10ByOrderByCreatedOnDesc()).thenReturn(List.of(new NewsData()));

        // Mock newsDataMapper newsDataToNewsDataDto method
        when(newsDataMapper.newsDataToNewsDataDto(any(NewsData.class))).thenReturn(new NewsDataDTO());

        // Test getLatestNews method
        List<NewsDataDTO> result = newsDataService.getLatestNews();

        // Assertions
        assertNotNull(result);
        assertFalse(result.isEmpty());
        assertEquals(1, result.size());
    }


}