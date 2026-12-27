package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.entity.*;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import org.springframework.test.web.servlet.MvcResult;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Renders every page that shows articles, users or comments against a real (in-memory) database.
 * With spring.jpa.open-in-view=false, any page that reads data the service didn't load fails here
 * with a LazyInitializationException, instead of on the live site.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PageRenderingTest {

    private static final String ADMIN_EMAIL = "secret@test.bg";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ProfilePictureRepository profilePictureRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private com.yourssincerelyjapan.media.PictureFiles pictureFiles;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private org.springframework.cache.CacheManager cacheManager;

    private User author;
    private Article travelArticle;
    private Long travelArticlePictureId;
    private String travelTitle;
    private String commentText;

    /** See-through, so the site keeps it a PNG. */
    private static final byte[] PNG = com.yourssincerelyjapan.media.TestImages.png(8, 8, true);

    @BeforeEach
    void seed() {
        // The editor's list of categories may have been cached before any test created them.
        java.util.Objects.requireNonNull(this.cacheManager.getCache("categories")).clear();

        final String suffix = UUID.randomUUID().toString().substring(0, 8);

        final UserProfilePicture avatar = this.profilePictureRepository.save(UserProfilePicture.builder()
                .name("avatar.png").type("image/png").storedOnDisk(true).build());
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.PROFILE, avatar.getId(), PNG);

        this.author = this.userRepository.save(User.builder()
                .fullName("Author " + suffix)
                .email("author-" + suffix + "@test.bg")
                .password("x")
                .createdOn(LocalDateTime.now())
                .enabled(true)
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER)))
                .profilePicture(avatar)
                .articles(new ArrayList<>())
                .comments(new ArrayList<>())
                .build());

        this.travelTitle = "Kyoto trip " + suffix;
        this.travelArticle = saveArticle(this.travelTitle, CategoryEnum.TRAVEL, CategoryEnum.FOOD);
        this.travelArticlePictureId = this.travelArticle.getPictures().get(0).getId();

        this.commentText = "Great read " + suffix;
        this.commentRepository.save(Comment.builder()
                .commentContent(this.commentText)
                .createdOn(LocalDateTime.now())
                .user(this.author)
                .article(this.travelArticle)
                .build());
    }

    @Test
    void theSignInPageSaysThatTheEmailIsConfirmed() throws Exception {
        this.mockMvc.perform(get("/users/login").param("emailConfirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your email address is confirmed.")));
    }

    @Test
    void registrationPageShowsReCaptchaSiteKey() throws Exception {
        this.mockMvc.perform(get("/users/registration"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-sitekey=\"secret\"")))
                .andExpect(content().string(containsString("Shown with what you post. A first name or nickname is fine.")));
    }

    @Test
    void privacyPolicySaysWhatEuLawAsksFor() throws Exception {
        mockMvc.perform(get("/privacy-policy"))
                .andExpect(content().string(containsString("Who runs this site")))
                .andExpect(content().string(containsString("run by Nikola Krastev")))
                .andExpect(content().string(containsString("Why we may use it")))
                .andExpect(content().string(containsString("How long we keep it")))
                .andExpect(content().string(containsString("at least 16")))
                .andExpect(content().string(containsString("https://www.cpdp.bg")))
                .andExpect(content().string(containsString("are sent by Brevo")))
                .andExpect(content().string(containsString("outside the European Union, such as")))
                .andExpect(content().string(containsString("stay in Brevo's list of sent emails")))
                .andExpect(content().string(containsString("a form that makes the site send an email")))
                .andExpect(content().string(containsString("Gmail also sent most of the")));
    }

    @Test
    void theContactPageThanksByName() throws Exception {
        this.mockMvc.perform(get("/contacts").param("emailSent", "true").sessionAttr("fullName", "Yuki"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thank you, Yuki!")))
                .andExpect(content().string(containsString("answer you by email")));
        // A name the template could take for "false" is still shown.
        this.mockMvc.perform(get("/contacts").param("emailSent", "true").sessionAttr("fullName", "No"))
                .andExpect(content().string(containsString("Thank you, No!")));
    }

    @Test
    void theThankYouNameIsShownOnlyOnce() throws Exception {
        final MockHttpSession session = new MockHttpSession();
        session.setAttribute("fullName", "Yuki");
        this.mockMvc.perform(get("/contacts").param("emailSent", "true").session(session))
                .andExpect(content().string(containsString("Thank you, Yuki!")));
        this.mockMvc.perform(get("/contacts").param("emailSent", "true").session(session))
                .andExpect(content().string(not(containsString("Yuki"))));
    }

    @Test
    void signUpFormGivesTheMinimumAgeAndLinksThePrivacyPolicy() throws Exception {
        mockMvc.perform(get("/users/registration"))
                .andExpect(content().string(containsString("at least 16")))
                .andExpect(content().string(containsString("href=\"/privacy-policy\"")));
    }

    @Test
    void footerShowsTheCurrentYear() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString(
                        "All rights reserved. © " + java.time.Year.now().getValue())));
    }

    @Test
    void pagesLinkTheirStylesheetsDirectlyAndNeedNoJquery() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(matchesPattern("(?s).*<link rel=\"stylesheet\" href=\"/css/bootstrap\\.min-[0-9a-f]{32}\\.css\"/>.*")))
                .andExpect(content().string(matchesPattern("(?s).*<link rel=\"stylesheet\" href=\"/css/tokens-[0-9a-f]{32}\\.css\"/>.*")))
                .andExpect(content().string(not(containsString("site.css"))))
                .andExpect(content().string(not(containsString("jquery"))));
    }

    /** The theme must be picked before the styles draw the page, or a dark page flashes white. */
    @Test
    void themeIsPickedBeforeTheStylesAndCanBeSwitched() throws Exception {
        String html = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(html)
                .containsSubsequence("<script src=\"/js/theme-", "/css/bootstrap.min-", "theme-switch");
        this.mockMvc.perform(get("/js/theme.js")).andExpect(status().isOk());
    }

    @Test
    void everyLinkedStylesheetExists() throws Exception {
        String html = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher links = java.util.regex.Pattern.compile("href=\"(/css/[^\"]+)\"").matcher(html);
        int found = 0;
        while (links.find()) {
            found++;
            this.mockMvc.perform(get(links.group(1))).andExpect(status().isOk());
        }
        org.assertj.core.api.Assertions.assertThat(found).isGreaterThan(10);
    }

    @Test
    void homePageWelcomesVisitorsAndInvitesThemToJoin() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("Write home about Japan")))
                .andExpect(content().string(containsString("Join and share a story")))
                .andExpect(content().string(not(containsString("Write a story"))))
                .andExpect(content().string(containsString("Just arrived")))
                .andExpect(content().string(not(containsString("No stories yet"))));
    }

    @Test
    void aPagePastTheEndGoesToTheLastPage() throws Exception {
        this.mockMvc.perform(get("/categories/travel").param("page", "999"))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).matches("/categories/travel\\?page=\\d+"));
        // The page number written in another way is replaced too, so the browser isn't sent round and round.
        // (Tomcat decodes the name; MockMvc doesn't, so the request is built as Tomcat would hand it on.)
        this.mockMvc.perform(get("/categories/travel").param("page", "999").param("x", "a b")
                        .with(request -> {
                            request.setQueryString("pa%67e=999&x=a%20b");
                            return request;
                        }))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .matches("/categories/travel\\?x=a%20b&page=\\d+"));
        // A "+" in a word stays a "+".
        this.mockMvc.perform(get("/categories/travel").param("page", "999").param("q", "c++"))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .matches("/categories/travel\\?q=c%2B%2B&page=\\d+"));
        this.mockMvc.perform(get("/categories/travel").param("page", "0")).andExpect(status().isOk());
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()).param("page", "50"))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .matches("/articles/single-article/" + this.travelArticle.getId() + "\\?page=\\d+"));
        this.mockMvc.perform(get("/users/want-to-go").param("page", "50").with(user(this.author.getEmail()).roles("USER")))
                .andExpect(redirectedUrl("/users/want-to-go"));
    }

    @Test
    void categoryWithStoriesShowsNoEmptyState() throws Exception {
        this.mockMvc.perform(get("/categories/travel"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("No stories here yet"))));
    }

    @Test
    void homePageInvitesSignedInUsersToWrite() throws Exception {
        this.mockMvc.perform(get("/").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user(this.author.getEmail()).roles("USER")))
                .andExpect(content().string(containsString("Write a story")))
                .andExpect(content().string(not(containsString("Join and share a story"))));
    }

    @Test
    void writingAStoryIsCalledTheSameEverywhere() throws Exception {
        for (String page : java.util.List.of("/", "/articles/new", "/categories/all")) {
            this.mockMvc.perform(get(page).with(
                            org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                    .user(this.author.getEmail()).roles("USER")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Write a story")))
                    .andExpect(content().string(not(containsString("Write a letter"))));
        }
    }

    @Test
    void everyPageInTheJapanMenuOpensForVisitors() throws Exception {
        String html = this.mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        java.util.regex.Matcher links = java.util.regex.Pattern
                .compile("class=\"dropdown-item\" href=\"(/japan/[^\"]+)\"").matcher(html);
        int found = 0;
        while (links.find()) {
            found++;
            this.mockMvc.perform(get(links.group(1)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<h1")));
        }
        org.assertj.core.api.Assertions.assertThat(found).isEqualTo(7);
    }

    @Test
    void guidesShowTheirPhotoAndTheNewestFittingStories() throws Exception {
        for (String guide : List.of("regions", "seasons", "manners", "phrases", "good-to-know", "history")) {
            final String photo = "/images/guide-" + guide + ".jpg";
            this.mockMvc.perform(get(photo)).andExpect(status().isOk());
            this.mockMvc.perform(get("/japan/" + guide))
                    .andExpect(status().isOk())
                    .andExpect(content().string(matchesPattern("(?s).*<img src=\"/images/guide-" + guide + "-[0-9a-f]{32}\\.jpg\".*")));
        }
        // A travel and food story: it fits the regions, but not the phrases.
        this.mockMvc.perform(get("/japan/regions")).andExpect(content().string(containsString(this.travelTitle)));
        this.mockMvc.perform(get("/japan/phrases")).andExpect(content().string(not(containsString(this.travelTitle))));
    }

    /** Screen reader users jump between headings, and the keyboard's first stop is a way past the menu. */
    @Test
    void pagesCanBeUsedWithAKeyboardAndAScreenReader() throws Exception {
        for (String page : List.of("/", "/categories/all", "/categories/travel", "/about", "/contacts", "/house-rules",
                "/privacy-policy", "/users/login", "/users/registration", "/users/password/forgot",
                "/japan/history", "/japan/news", "/japan/regions", "/japan/seasons", "/japan/phrases", "/places", "/places/kyoto", "/tags", "/dreams", "/members/" + this.author.getId(),
                "/articles/single-article/" + this.travelArticle.getId())) {
            assertIsAccessible(page, this.mockMvc.perform(get(page)).andExpect(status().isOk()).andReturn());
        }
        for (String page : List.of("/users/profile", "/users/articles", "/articles/new", "/dreams", "/search?q=kyoto", "/dreams/new", "/users/following", "/users/notifications", "/members/" + this.author.getId(), "/members/" + this.author.getId() + "/stamps",
                "/articles/single-article/" + this.travelArticle.getId())) {
            assertIsAccessible(page, this.mockMvc.perform(get(page).with(user(this.author.getEmail()).roles("USER")))
                    .andExpect(status().isOk()).andReturn());
        }
    }

    private static void assertIsAccessible(String page, MvcResult result) throws Exception {
        final String html = result.getResponse().getContentAsString();
        assertThat(html).as(page).containsSubsequence("<a class=\"skip-link\" href=\"#main\">", "<main", "id=\"main\"");

        int level = 0;
        int mainHeadings = 0;
        // The dialogs after the page's footer are separate from the page's own headings.
        final java.util.regex.Matcher headings = java.util.regex.Pattern.compile("<h([1-6])\\b")
                .matcher(html.substring(0, html.indexOf("<footer")));
        while (headings.find()) {
            final int next = Integer.parseInt(headings.group(1));
            assertThat(next).as(page + ": h" + level + " is followed by h" + next).isLessThanOrEqualTo(level + 1);
            mainHeadings += next == 1 ? 1 : 0;
            level = next;
        }
        assertThat(mainHeadings).as(page + ": main headings").isEqualTo(1);

        final java.util.regex.Matcher fields = java.util.regex.Pattern.compile("<(?:input|select|textarea)\\b[^>]*>").matcher(html);
        while (fields.find()) {
            final String field = fields.group();
            if (field.contains("type=\"hidden\"") || field.contains("aria-label") || field.contains("name=\"removePictures\"")) {
                continue; // the box for removing a photo sits inside its label
            }
            final java.util.regex.Matcher id = java.util.regex.Pattern.compile("\\sid=\"([^\"]+)\"").matcher(field);
            assertThat(id.find()).as(page + ": " + field).isTrue();
            assertThat(html).as(page).contains("for=\"" + id.group(1) + "\"");
        }
    }

    @Test
    void menuHasNoDeadLinks() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(not(containsString("Travel guide"))))
                .andExpect(content().string(not(containsString("Wildlife"))))
                .andExpect(content().string(not(containsString("Interesting facts"))));
    }

    @Test
    void myArticlesShowsAFriendlyEmptyState() throws Exception {
        com.yourssincerelyjapan.model.entity.User newcomer = this.userRepository.save(
                com.yourssincerelyjapan.model.entity.User.builder()
                        .email("newcomer-" + java.util.UUID.randomUUID() + "@test.bg")
                        .fullName("Newcomer")
                        .password("x")
                        .enabled(true)
                        .createdOn(LocalDateTime.now())
                        .roles(new java.util.ArrayList<>(this.userRoleRepository.findByName(
                                com.yourssincerelyjapan.model.enums.UserRoleEnum.USER)))
                        .build());

        this.mockMvc.perform(get("/users/articles").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user(newcomer.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You haven&#39;t written a story yet")))
                .andExpect(content().string(containsString("Write a story")));
    }

    @Test
    void theSignUpFormIsSentOnce() throws Exception {
        this.mockMvc.perform(get("/users/registration"))
                .andExpect(content().string(matchesPattern("(?s).*<form[^>]* data-send-once[\\s>].*<button type=\"submit\" class=\"g-recaptcha [^>]*>Sign up<.*")))
                .andExpect(content().string(matchesPattern("(?s).*/js/checkedForm-.*/js/sendOnce-.*/js/recaptchaWhenNeeded-.*")));
    }

    @Test
    void pagesHaveTheirOwnTitles() throws Exception {
        this.mockMvc.perform(get("/about"))
                .andExpect(content().string(containsString("<title>About · Yours sincerely, Japan</title>")));
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("<title>Yours sincerely, Japan · Travel stories and tips</title>")))
                .andExpect(content().string(containsString("<meta property=\"og:image\" content=\"http://localhost:8080/images/header.jpg\"/>")))
                .andExpect(content().string(containsString("<meta name=\"twitter:image\" content=\"http://localhost:8080/images/header.jpg\"/>")));
    }

    @Test
    void storyPhotosLetPhonesPickASmallerVersion() throws Exception {
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, this.travelArticlePictureId,
                com.yourssincerelyjapan.media.TestImages.jpeg(2400, 1600));
        final String id = String.valueOf(this.travelArticlePictureId);
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(content().string(containsString("srcset=\"/media/articles/" + id + "/thumb 640w, /media/articles/"
                        + id + "/medium 1000w, /media/articles/" + id + "/wide 1344w, /media/articles/" + id + " 1600w\"")))
                .andExpect(content().string(containsString("sizes=\"" + com.yourssincerelyjapan.web.view.StoryPhotos.SIZES + "\"")))
                // So the page keeps its place while the photo loads.
                .andExpect(content().string(containsString("width=\"1600\" height=\"1067\"")));
    }

    @Test
    void articlePagesHaveASharePreviewWithTheirPhoto() throws Exception {
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(content().string(containsString("<title>" + this.travelTitle + " · Yours sincerely, Japan</title>")))
                .andExpect(content().string(containsString("<meta property=\"og:type\" content=\"article\"/>")))
                .andExpect(content().string(containsString("<meta property=\"og:image\" content=\"http://localhost:8080/media/articles/"
                        + this.travelArticlePictureId + "\"/>")))
                .andExpect(content().string(containsString("<meta property=\"og:image:alt\" content=\"" + this.travelTitle + "\"/>")))
                .andExpect(content().string(containsString("<meta name=\"twitter:title\" content=\"" + this.travelTitle + "\"/>")))
                .andExpect(content().string(containsString("<meta name=\"twitter:image\" content=\"http://localhost:8080/media/articles/"
                        + this.travelArticlePictureId + "\"/>")))
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"http://localhost:8080/articles/single-article/"
                        + this.travelArticle.getId() + "\"/>")));
    }

    @Test
    void privatePagesAskSearchEnginesNotToIndexThem() throws Exception {
        this.mockMvc.perform(get("/users/profile").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user(this.author.getEmail()).roles("USER")))
                .andExpect(content().string(containsString("<meta name=\"robots\" content=\"noindex\"/>")));
        this.mockMvc.perform(get("/about"))
                .andExpect(content().string(not(containsString("noindex"))));
    }

    @Test
    void datesAreShownAsFriendlyTimeElements() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("<time datetime=\"")))
                .andExpect(content().string(containsString(">just now</time>")));
    }

    @Test
    void unknownArticleIsNotFound() throws Exception {
        this.mockMvc.perform(get("/articles/single-article/999999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownCategoryIsNotFound() throws Exception {
        this.mockMvc.perform(get("/categories/no-such-category"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownUserInAdminIsNotFound() throws Exception {
        this.mockMvc.perform(get("/admin/users/edit/999999999").with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void homePageShowsLatestArticles() throws Exception {
        this.mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void allCategoriesPageShowsArticles() throws Exception {
        this.mockMvc.perform(get("/categories/all"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void singleCategoryPageShowsArticles() throws Exception {
        this.mockMvc.perform(get("/categories/food"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void articlePageShowsArticlePicturesAndComments() throws Exception {
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)))
                .andExpect(content().string(containsString("/media/articles/" + this.travelArticlePictureId)))
                .andExpect(content().string(containsString("/media/profiles/" + this.author.getProfilePicture().getId())))
                .andExpect(content().string(not(containsString("base64,"))))
                .andExpect(content().string(containsString(this.commentText)));
    }

    @Test
    void profilePageShowsProfilePictureUrl() throws Exception {
        this.mockMvc.perform(get("/users/profile").with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/media/profiles/" + this.author.getProfilePicture().getId())));
    }

    @Test
    void articlePictureIsServedWithLongCacheLifetime() throws Exception {
        this.mockMvc.perform(get("/media/articles/" + this.travelArticlePictureId))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
    }

    @Test
    void profilePictureIsServed() throws Exception {
        this.mockMvc.perform(get("/media/profiles/" + this.author.getProfilePicture().getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void theContentTypeAnUploadClaimsIsNeverServed() throws Exception {
        final ArticlePicture html = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("page.html").type("text/html").storedOnDisk(true).build());
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, html.getId(), PNG);

        this.mockMvc.perform(get("/media/articles/" + html.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void missingPictureIsNotFound() throws Exception {
        this.mockMvc.perform(get("/media/articles/999999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void userArticlesPageShowsOwnArticles() throws Exception {
        this.mockMvc.perform(get("/users/articles").with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void editArticlePageRenders() throws Exception {
        this.mockMvc.perform(get("/articles/edit/" + this.travelArticle.getId())
                        .with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void editingArticleKeepsPicturesAndUpdatesCategories() throws Exception {
        final String newTitle = this.travelTitle + " v2";

        this.mockMvc.perform(multipart("/articles/edit/" + this.travelArticle.getId())
                        .file(new MockMultipartFile("uploadImages", "", "application/octet-stream", new byte[0]))
                        .param("title", newTitle)
                        .param("content", "Updated content that is long enough.")
                        .param("selected", "travel")
                        .with(request -> {
                            request.setMethod("PATCH");
                            return request;
                        })
                        .with(user(this.author.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/articles/single-article/" + this.travelArticle.getId()));

        this.transactionTemplate.executeWithoutResult(s -> {
            final Article edited = this.articleRepository.findById(this.travelArticle.getId()).orElseThrow();
            assertEquals(newTitle, edited.getTitle());
            assertEquals(1, edited.getPictures().size());
            assertEquals(List.of(CategoryEnum.TRAVEL), edited.getCategories().stream().map(Category::getName).toList());
        });
    }

    @Test
    void homePageShowsTheNewestStoriesAndDropsDeletedOnes() throws Exception {
        final Article workArticle = saveArticle("Office life " + UUID.randomUUID().toString().substring(0, 8), CategoryEnum.WORK);

        this.mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(workArticle.getTitle())));

        this.mockMvc.perform(delete("/articles/delete/" + workArticle.getId())
                        .with(user(this.author.getEmail()).roles("USER"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        assertTrue(this.articleRepository.findById(workArticle.getId()).isEmpty());
        this.mockMvc.perform(get("/"))
                .andExpect(content().string(not(containsString(workArticle.getTitle()))));
    }

    @Test
    void storyCardsCarryTheirCategoryStamp() throws Exception {
        // Only one category: the database doesn't promise in which order a story's categories come back.
        saveArticle("Hakone onsen " + UUID.randomUUID(), CategoryEnum.TRAVEL);
        this.mockMvc.perform(get("/categories/travel"))
                .andExpect(content().string(containsString("stamp-travel")))
                .andExpect(content().string(containsString("旅")));
    }

    @Test
    void storyPageIsSignedByItsAuthorAndHidesAnEmptyPhotoBox() throws Exception {
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(content().string(containsString("Yours sincerely,<br/>" + this.author.getFullName())))
                .andExpect(content().string(containsString("articlePicturesCarousel")));

        final Article noPhoto = saveArticle("No photo " + UUID.randomUUID().toString().substring(0, 8), CategoryEnum.LIFE);
        this.transactionTemplate.executeWithoutResult(status ->
                this.articleRepository.findById(noPhoto.getId()).orElseThrow().getPictures().clear());

        this.mockMvc.perform(get("/articles/single-article/" + noPhoto.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("articlePicturesCarousel"))));
    }

    @Test
    void adminUserPagesRender() throws Exception {
        this.mockMvc.perform(get("/admin/users/all").with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.author.getEmail())));

        this.mockMvc.perform(get("/admin/users/edit/" + this.author.getId()).with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.author.getEmail())));
    }

    @Test
    void adminDeletingUserRemovesTheirArticlesAndComments() throws Exception {
        final Long articleId = this.travelArticle.getId();

        this.mockMvc.perform(delete("/admin/users/delete/" + this.author.getId())
                        .with(user(ADMIN_EMAIL).roles("ADMIN", "USER"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users/all"));

        assertTrue(this.userRepository.findById(this.author.getId()).isEmpty());
        assertTrue(this.articleRepository.findById(articleId).isEmpty());
    }

    @Test
    void anAdminIsNotDeletedByOneWrongClick() throws Exception {
        this.mockMvc.perform(get("/admin/users/all").with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(content().string(containsString("data-id=\"" + this.author.getId() + "\"")));

        this.author.getRoles().addAll(this.userRoleRepository.findByName(UserRoleEnum.ADMIN));
        this.userRepository.saveAndFlush(this.author);

        this.mockMvc.perform(delete("/admin/users/delete/" + this.author.getId())
                        .with(user(this.author.getEmail()).roles("ADMIN", "USER")).with(csrf()))
                .andExpect(status().isForbidden());
        assertTrue(this.userRepository.findById(this.author.getId()).isPresent());
        this.mockMvc.perform(get("/admin/users/all").with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(content().string(containsString(this.author.getEmail())))
                .andExpect(content().string(not(containsString("data-id=\"" + this.author.getId() + "\""))));
    }

    private org.springframework.test.web.servlet.ResultActions editAuthor(String name, String email, Long... roles) throws Exception {
        final var request = post("/admin/users/edit/" + this.author.getId()).param("_method", "PATCH")
                .param("fullName", name).param("email", email).param("enabled", "true");
        for (final Long role : roles) {
            request.param("selectedRoles", role.toString());
        }
        return this.mockMvc.perform(request.with(user(ADMIN_EMAIL).roles("ADMIN", "USER")).with(csrf()));
    }

    @Test
    void aRefusedEditOfAUserComesBackWithWhatWasTyped() throws Exception {
        final Long userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).get(0).getId();
        final String chosen = "value=\"" + userRole + "\" checked=\"checked\"";
        final String typed = "value=\"New name\"";

        editAuthor("New name", "no email", userRole).andExpect(status().isOk())
                .andExpect(content().string(containsString(typed))).andExpect(content().string(containsString(chosen)))
                .andExpect(content().string(containsString("is-invalid")));
        editAuthor("New name", ADMIN_EMAIL, userRole).andExpect(status().isOk())
                .andExpect(content().string(containsString(typed))).andExpect(content().string(containsString(chosen)))
                .andExpect(content().string(containsString("Another account uses this email.")));
        editAuthor("New name", this.author.getEmail()).andExpect(status().isOk())
                .andExpect(content().string(containsString(typed)))
                .andExpect(content().string(not(containsString("checked=\"checked\""))))
                .andExpect(content().string(containsString("Choose a role!")));
        assertFalse("New name".equals(this.userRepository.findById(this.author.getId()).orElseThrow().getFullName()));
    }

    @Test
    void aRoleThatDoesNotExistIsRefusedAsARole() throws Exception {
        final Long userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).get(0).getId();

        editAuthor("New name", this.author.getEmail(), userRole, 999L).andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a role!")))
                .andExpect(content().string(not(containsString("Another account uses this email."))));
    }

    @Test
    void theAddressSaysWhichUserIsEdited() throws Exception {
        final Long userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).get(0).getId();
        final User other = this.userRepository.save(User.builder().email("other-" + UUID.randomUUID() + "@test.bg")
                .fullName("Other").password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());

        this.mockMvc.perform(post("/admin/users/edit/" + this.author.getId()).param("_method", "PATCH")
                        .param("id", other.getId().toString()).param("fullName", "New name")
                        .param("email", this.author.getEmail()).param("enabled", "true")
                        .param("selectedRoles", userRole.toString())
                        .with(user(ADMIN_EMAIL).roles("ADMIN", "USER")).with(csrf()))
                .andExpect(redirectedUrl("/admin/users/all"));

        assertEquals("Other", this.userRepository.findById(other.getId()).orElseThrow().getFullName());
        assertEquals("New name", this.userRepository.findById(this.author.getId()).orElseThrow().getFullName());
    }

    @Test
    void spacesAroundAnEditedEmailAreDropped() throws Exception {
        final Long userRole = this.userRoleRepository.findByName(UserRoleEnum.USER).get(0).getId();
        final String email = "edited-" + UUID.randomUUID() + "@test.bg";

        editAuthor(" New name ", " " + email + " ", userRole).andExpect(redirectedUrl("/admin/users/all"));

        final User edited = this.userRepository.findById(this.author.getId()).orElseThrow();
        assertEquals(email, edited.getEmail());
        assertEquals("New name", edited.getFullName());
    }

    @Test
    void articleUrlsShowTheirOwnArticleWithoutASession() throws Exception {
        final Article other = saveArticle("Osaka food " + UUID.randomUUID(), CategoryEnum.FOOD);

        this.mockMvc.perform(get("/articles/single-article/" + other.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(other.getTitle())));

        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(this.travelTitle)));
    }

    @Test
    void articlePageHasAShareButtonWithItsOwnUrl() throws Exception {
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-share-url=\"/articles/single-article/" + this.travelArticle.getId() + "\"")))
                .andExpect(content().string(matchesPattern("(?s).*href=\"https://www\\.facebook\\.com/sharer/sharer\\.php\\?u=https?://[^\"]+/articles/single-article/" + this.travelArticle.getId() + "\".*")))
                .andExpect(content().string(matchesPattern("(?s).*href=\"https://x\\.com/intent/post\\?text=[^\"]+&amp;url=https?://[^\"]+/articles/single-article/" + this.travelArticle.getId() + "\".*")))
                .andExpect(content().string(matchesPattern("(?s).*/js/shareArticle-[0-9a-f]{32}\\.js.*")));
    }

    @Test
    void articleEditAndDeleteFormsAreOnlyForTheAuthorOrAnAdmin() throws Exception {
        final String url = "/articles/single-article/" + this.travelArticle.getId();
        final String deleteForm = "action=\"/articles/delete/" + this.travelArticle.getId() + "\"";

        final MvcResult anonymous = this.mockMvc.perform(get(url)).andExpect(status().isOk()).andReturn();
        assertThat(anonymous.getResponse().getContentAsString()).doesNotContain(deleteForm);
        assertThat(anonymous.getRequest().getSession(false)).isNull();

        this.mockMvc.perform(get(url).with(user("someone-else@test.bg").roles("USER")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(deleteForm))));

        this.mockMvc.perform(get(url).with(user(this.author.getEmail()).roles("USER")))
                .andExpect(content().string(containsString(deleteForm)));

        this.mockMvc.perform(get(url).with(user(ADMIN_EMAIL).roles("ADMIN", "USER")))
                .andExpect(content().string(containsString(deleteForm)));
    }

    @Test
    void writingInACategoryOpensTheEditorWithItTicked() throws Exception {
        final String link = "/articles/new?category=travel";
        category(CategoryEnum.TRAVEL);

        this.mockMvc.perform(get("/categories/travel"))
                .andExpect(content().string(not(containsString(link))));
        this.mockMvc.perform(get("/categories/travel").with(user(this.author.getEmail()).roles("USER")))
                .andExpect(content().string(containsString(link)));

        final String html = this.mockMvc.perform(get(link).with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(checkbox(html, "travel")).contains("checked");
        assertThat(html).contains("Please write in English");
    }

    @Test
    void aRefusedNewStoryKeepsWhatWasTyped() throws Exception {
        final String html = this.mockMvc.perform(multipart("/articles/new")
                        .param("title", "  ").param("content", "A long enough text that must not be lost.")
                        .param("selected", "food")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("A long enough text that must not be lost.", "Title must be between 1 and 50 characters.");
        assertThat(checkbox(html, "food")).contains("checked");
    }

    @Test
    void aNewStoryOpensOnceItIsPosted() throws Exception {
        category(CategoryEnum.FOOD);
        final String title = "Posted " + UUID.randomUUID().toString().substring(0, 8);

        final MvcResult posted = this.mockMvc.perform(multipart("/articles/new")
                        .param("title", title).param("content", "A story that is long enough.").param("selected", "food")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        this.mockMvc.perform(get(posted.getResponse().getRedirectedUrl())
                        .flashAttrs(posted.getFlashMap()).with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(title)))
                .andExpect(content().string(containsString("Your story is posted")));
    }

    @Test
    void theEditorShowsTheStoryAsItIsAndOnlyToItsAuthorOrAnAdmin() throws Exception {
        final String url = "/articles/edit/" + this.travelArticle.getId();

        final String html = this.mockMvc.perform(get(url).with(user(this.author.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(checkbox(html, "travel")).contains("checked");
        assertThat(html).contains("/media/articles/" + this.travelArticlePictureId + "/thumb", "name=\"removePictures\"");

        this.mockMvc.perform(get(url).with(user(ADMIN_EMAIL).roles("ADMIN", "USER"))).andExpect(status().isOk());
        this.mockMvc.perform(get(url).with(user("someone-else@test.bg").roles("USER"))).andExpect(status().isForbidden());
    }

    @Test
    void aRefusedEditKeepsTheChangesAndStaysOnTheStory() throws Exception {
        this.mockMvc.perform(edit().param("title", "x".repeat(51)).param("content", "My changed text, which is long enough.")
                        .param("selected", "travel")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("My changed text, which is long enough.")))
                .andExpect(content().string(containsString("action=\"/articles/edit/" + this.travelArticle.getId() + "\"")));
        assertEquals(this.travelTitle, this.articleRepository.findById(this.travelArticle.getId()).orElseThrow().getTitle());
    }

    @Test
    void aSecondEditorHearsThatTheStoryWasChangedBeforeReplacingIt() throws Exception {
        final String url = "/articles/edit/" + this.travelArticle.getId();
        final var author = user(this.author.getEmail()).roles("USER");
        final String opened = lastChanged(this.mockMvc.perform(get(url).with(author)).andReturn());
        assertThat(opened).isEmpty();

        editWith(opened, "The version of the admin, saved first.").andExpect(redirectedUrl("/articles/single-article/" + this.travelArticle.getId()));
        final var refused = editWith(opened, "The version of the writer, saved second.")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("this story was saved after you opened it")))
                .andExpect(content().string(containsString("The version of the writer, saved second.")))
                .andReturn();
        assertEquals("The version of the admin, saved first.", this.articleRepository.findById(this.travelArticle.getId()).orElseThrow().getContent());

        // A mistake in the form must not hide that the story was changed.
        final var mistake = editWith(opened, "short").andExpect(status().isOk()).andReturn();
        assertThat(lastChanged(mistake)).isEqualTo(opened);

        editWith(lastChanged(refused), "The version of the writer, saved second.")
                .andExpect(redirectedUrl("/articles/single-article/" + this.travelArticle.getId()));
        assertEquals("The version of the writer, saved second.", this.articleRepository.findById(this.travelArticle.getId()).orElseThrow().getContent());
    }

    private org.springframework.test.web.servlet.ResultActions editWith(String lastChanged, String content) throws Exception {
        return this.mockMvc.perform(edit().param("title", this.travelTitle).param("content", content).param("selected", "travel")
                .param("lastChanged", lastChanged).with(user(this.author.getEmail()).roles("USER")).with(csrf()));
    }

    private static String lastChanged(org.springframework.test.web.servlet.MvcResult page) throws Exception {
        final java.util.regex.Matcher field = java.util.regex.Pattern
                .compile("name=\"lastChanged\" value=\"([^\"]*)\"").matcher(page.getResponse().getContentAsString());
        assertThat(field.find()).isTrue();
        return field.group(1);
    }

    @Test
    void aWriterSaysWhatTheirPhotosShow() throws Exception {
        final String page = "/articles/single-article/" + this.travelArticle.getId();
        final Long otherPicture = saveArticle("Other story", CategoryEnum.FOOD).getPictures().get(0).getId();
        this.mockMvc.perform(get(page)).andExpect(content().string(containsString("alt=\"" + this.travelTitle + ", photo 1\"")));

        editDescribed(edit().param("pictureDescriptions[" + this.travelArticlePictureId + "]", " Steam,  snow and\u00a0a \"red\" gate ")
                .param("pictureDescriptions[" + otherPicture + "]", "Not mine"));
        assertEquals("Steam, snow and\u00a0a \"red\" gate", description(this.travelArticlePictureId));
        assertNull(description(otherPicture));
        this.mockMvc.perform(get(page))
                .andExpect(content().string(containsString("alt=\"Steam, snow and\u00a0a &quot;red&quot; gate\"")))
                .andExpect(content().string(containsString("og:image:alt\" content=\"Steam, snow")));
        this.mockMvc.perform(get("/articles/edit/" + this.travelArticle.getId()).with(user(this.author.getEmail()).roles("USER")))
                .andExpect(content().string(containsString("name=\"pictureDescriptions[" + this.travelArticlePictureId + "]\"")))
                .andExpect(content().string(containsString("value=\"Steam, snow")));

        // After a mistake elsewhere in the form their words are still there, but never more than the field takes.
        this.mockMvc.perform(edit().param("title", "x".repeat(51)).param("content", "Some article content that is long enough.")
                        .param("selected", "travel").param("pictureDescriptions[" + this.travelArticlePictureId + "]", "Snow" + "y".repeat(900))
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(content().string(matchesPattern("(?s).*value=\"Snowy{196}\".*")));

        // A form without the field changes nothing, an emptied field takes the words away.
        editDescribed(edit());
        assertNotNull(description(this.travelArticlePictureId));
        editDescribed(edit().param("pictureDescriptions[" + this.travelArticlePictureId + "]", " "));
        assertNull(description(this.travelArticlePictureId));
    }

    @Test
    void newPhotosAreDescribedInTheirOrder() throws Exception {
        final String title = "Described " + UUID.randomUUID().toString().substring(0, 8);
        this.mockMvc.perform(multipart("/articles/new")
                        .file(new MockMultipartFile("uploadImages", "a.jpg", "image/jpeg", TestImages.jpeg(400, 300)))
                        .file(new MockMultipartFile("uploadImages", "b.jpg", "image/jpeg", TestImages.jpeg(400, 300)))
                        .param("newDescriptions[0]", "").param("newDescriptions[1]", "A bowl of soba, " + "x".repeat(300))
                        .param("newDescriptions[999999]", "No such photo")
                        .param("title", title).param("content", "A story that is long enough.").param("selected", "travel")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andDo(posted -> this.mockMvc.perform(get(posted.getResponse().getRedirectedUrl()))
                        .andExpect(content().string(containsString("alt=\"" + title + ", photo 1\"")))
                        .andExpect(content().string(matchesPattern("(?s).*alt=\"A bowl of soba, x{184}\".*"))));
    }

    private void editDescribed(org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> edit) throws Exception {
        this.mockMvc.perform(edit.param("title", this.travelTitle).param("content", "Some article content that is long enough.")
                        .param("selected", "travel").with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/articles/single-article/" + this.travelArticle.getId()));
    }

    private String description(Long picture) {
        return this.articlePictureRepository.findById(picture).orElseThrow().getDescription();
    }

    @Test
    void aWriterCanRemoveOwnPhotosButNotSomebodyElses() throws Exception {
        final Article other = saveArticle("Other story", CategoryEnum.FOOD);
        final Long otherPicture = other.getPictures().get(0).getId();

        this.mockMvc.perform(edit().param("title", this.travelTitle).param("content", "Some article content that is long enough.")
                        .param("selected", "travel")
                        .param("removePictures", this.travelArticlePictureId.toString(), otherPicture.toString())
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl("/articles/single-article/" + this.travelArticle.getId()));

        assertTrue(this.articlePictureRepository.findById(this.travelArticlePictureId).isEmpty());
        assertTrue(this.articlePictureRepository.findById(otherPicture).isPresent());
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(content().string(not(containsString("articlePicturesCarousel"))));
    }

    private org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> edit() {
        return multipart("/articles/edit/" + this.travelArticle.getId()).with(request -> {
            request.setMethod("PATCH");
            return request;
        });
    }

    private static String checkbox(String html, String category) {
        final java.util.regex.Matcher box = java.util.regex.Pattern
                .compile("<input[^>]*value=\"" + category + "\"[^>]*>").matcher(html);
        assertThat(box.find()).isTrue();
        return box.group();
    }

    @Test
    void commentPaginationLinksKeepTheArticleId() throws Exception {
        for (int i = 0; i < 6; i++) {
            this.commentRepository.save(Comment.builder()
                    .commentContent("Comment " + i)
                    .createdOn(LocalDateTime.now())
                    .user(this.author)
                    .article(this.travelArticle)
                    .build());
        }

        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/articles/single-article/" + this.travelArticle.getId() + "?page=1#comments\"")))
                .andExpect(content().string(containsString("Comments (7)")))
                .andExpect(content().string(containsString("aria-label=\"Page 1\" aria-current=\"page\"")))
                .andExpect(content().string(not(containsString("href=\"#\""))));
    }

    @Test
    void storyPageOffersOtherStoriesButNotItself() throws Exception {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        final Article another = saveArticle("Another trip " + suffix, CategoryEnum.TRAVEL);

        final String html = this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("or <a href=\"/feed.xml\">RSS</a>").contains("<li><a href=\"/feed.xml\">RSS</a></li>");
        final String more = html.substring(html.indexOf("more-stories-heading"));
        assertThat(more).contains(another.getTitle()).doesNotContain(this.travelTitle);
        assertThat(more.split("class=\"story-card\"", -1).length - 1).isBetween(1, 3);
    }

    @Test
    void storyWithoutCommentsInvitesTheFirstOne() throws Exception {
        final Article quiet = saveArticle("Quiet story", CategoryEnum.LIFE);

        this.mockMvc.perform(get("/articles/single-article/" + quiet.getId()))
                .andExpect(content().string(containsString("No comments yet")));
        this.mockMvc.perform(get("/articles/single-article/" + this.travelArticle.getId()))
                .andExpect(content().string(not(containsString("No comments yet"))));
    }

    @Test
    void commentsAreCheckedAndTheReaderComesBackToThem() throws Exception {
        final String story = "/articles/single-article/" + this.travelArticle.getId();
        final String comment = "/articles/single-article/comment/";
        final Long commentId = this.commentRepository.findAll().stream()
                .filter(c -> this.commentText.equals(c.getCommentContent())).findFirst().orElseThrow().getId();
        final long before = this.commentRepository.count();

        this.mockMvc.perform(post(comment + this.travelArticle.getId()).param("commentContent", "   ")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl(story + "#comments"));
        assertEquals(before, this.commentRepository.count());

        this.mockMvc.perform(patch(comment + "edit/" + commentId).param("commentContent", "  ")
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl(story + "?page=0#comment-" + commentId));
        assertEquals(this.commentText, this.commentRepository.findById(commentId).orElseThrow().getCommentContent());

        this.mockMvc.perform(delete(comment + "delete/" + commentId)
                        .with(user(this.author.getEmail()).roles("USER")).with(csrf()))
                .andExpect(redirectedUrl(story + "#comments"));
        assertTrue(this.commentRepository.findById(commentId).isEmpty());
    }

    @Test
    void theOldAddressOfStoriesLeadsHome() throws Exception {
        this.mockMvc.perform(get("/articles/single-article"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    private Article saveArticle(String title, CategoryEnum... categories) {
        final ArticlePicture picture = this.articlePictureRepository.save(ArticlePicture.builder()
                .name("photo.png").type("image/png").storedOnDisk(true).build());
        this.pictureFiles.store(com.yourssincerelyjapan.media.PictureKind.ARTICLE, picture.getId(), PNG);

        final List<Category> articleCategories = new ArrayList<>();
        for (CategoryEnum name : categories) {
            articleCategories.add(category(name));
        }

        final Article article = this.articleRepository.save(Article.builder()
                .title(title)
                .content("Some article content that is long enough.")
                .createdOn(LocalDateTime.now())
                .categories(articleCategories)
                .pictures(new ArrayList<>(List.of(picture)))
                .user(this.author)
                .comments(new ArrayList<>())
                .build());

        return article;
    }

    @Test
    void listsOfCategoriesAndTheirStoriesHavePageNumbers() throws Exception {
        for (int i = 0; i < 11; i++) {
            saveArticle("Page number " + i, CategoryEnum.TRAVEL);
        }

        this.mockMvc.perform(get("/categories/travel"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/categories/travel?page=1\"")));
        this.mockMvc.perform(get("/categories/travel").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/categories/travel?page=0\"")))
                .andExpect(content().string(containsString("aria-current=\"page\">2</a>")));
        for (CategoryEnum name : CategoryEnum.values()) {
            category(name);
        }
        this.mockMvc.perform(get("/categories/all"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/categories/all?page=1\"")));
    }

    /** data.sql loads the categories (see TestDataTest); this only covers a test database without them. */
    private Category category(CategoryEnum name) {
        final Category existing = this.categoryRepository.findByName(name);
        if (existing != null) {
            return existing;
        }
        final Category category = new Category();
        category.setName(name);
        return this.categoryRepository.save(category);
    }
}
