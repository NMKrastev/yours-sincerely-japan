package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.repository.ArticlePictureRepository;
import com.yourssincerelyjapan.repository.ProfilePictureRepository;
import com.yourssincerelyjapan.service.ArticlePictureService;
import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.MediaService;
import com.yourssincerelyjapan.service.ProfilePictureService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pictures stored on disk: upload, the served sizes and deletion. */
@SpringBootTest
@AutoConfigureMockMvc
class PhotoStorageFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private com.yourssincerelyjapan.repository.UserRepository userRepository;
    @Autowired private ArticlePictureService articlePictureService;
    @Autowired private ProfilePictureService profilePictureService;
    @Autowired private ArticlePictureRepository articlePictureRepository;
    @Autowired private ProfilePictureRepository profilePictureRepository;
    @Autowired private MediaStorage storage;
    @Autowired private TransactionTemplate transaction;
    @Autowired private MediaService mediaService;
    @Autowired private MissingVersions missingVersions;
    @Autowired private PictureFiles pictureFiles;
    @Autowired private com.yourssincerelyjapan.service.ArticleService articleService;
    @Autowired private com.yourssincerelyjapan.service.DreamService dreamService;
    @Autowired private com.yourssincerelyjapan.repository.ArticleRepository articleRepository;
    @Autowired private com.yourssincerelyjapan.service.UserService userService;
    @Autowired private com.yourssincerelyjapan.web.view.StoryPhotos storyPhotos;

    @MockitoBean private EmailService emailService;

    private Path folder(String kind, long id) {
        return this.storage.root().resolve(kind).resolve(Long.toString(id));
    }

    private int servedWidth(String url) throws Exception {
        final byte[] body = this.mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return TestImages.read(body).getWidth();
    }

    @Test
    void uploadedArticlePhotosAreStoredOnDiskAndServedInThreeSizes() throws Exception {
        final ArticlePicture picture = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "kyoto.jpg", "image/jpeg", TestImages.jpeg(2400, 1600))), this.articlePictureService::saveArticlePictures).get(0);

        assertThat(picture.isStoredOnDisk()).isTrue();
        assertThat(folder("articles", picture.getId()).resolve("original")).exists();
        assertThat(folder("articles", picture.getId()).resolve("large.jpg")).exists();
        assertThat(folder("articles", picture.getId()).resolve("medium.jpg")).exists();
        assertThat(folder("articles", picture.getId()).resolve("thumb.jpg")).exists();

        this.mockMvc.perform(get("/media/articles/" + picture.getId()))
                .andExpect(content().contentType("image/jpeg"));
        assertThat(servedWidth("/media/articles/" + picture.getId())).isEqualTo(1600);
        assertThat(servedWidth("/media/articles/" + picture.getId() + "/medium")).isEqualTo(1000);
        assertThat(servedWidth("/media/articles/" + picture.getId() + "/thumb")).isEqualTo(640);
    }

    @Test
    void photosUploadedBeforeTheMediumSizeGetItAndServeTheLargeOneMeanwhile() throws Exception {
        final ArticlePicture picture = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "nara.jpg", "image/jpeg", TestImages.jpeg(2400, 1600))), this.articlePictureService::saveArticlePictures).get(0);
        final Path medium = folder("articles", picture.getId()).resolve("medium.jpg");
        Files.delete(medium);

        // Not made yet: the large one, not the much bigger original and not "not found".
        assertThat(servedWidth("/media/articles/" + picture.getId() + "/medium")).isEqualTo(1600);

        assertThat(this.missingVersions.addAll()).isGreaterThanOrEqualTo(1);
        assertThat(medium).exists();
        assertThat(servedWidth("/media/articles/" + picture.getId() + "/medium")).isEqualTo(1000);
        // Done once: the next start finds nothing to make for this picture.
        assertThat(this.pictureFiles.addMissingVersions(PictureKind.ARTICLE, picture.getId())).isFalse();
    }

    @Test
    void picturesThatCouldNotBeResizedAreNotTriedAgain() throws Exception {
        // As an unreadable picture from before uploads like it were refused.
        final long id = 9_000_001L;
        this.pictureFiles.store(PictureKind.ARTICLE, id, "not a picture".getBytes());

        assertThat(this.pictureFiles.addMissingVersions(PictureKind.ARTICLE, id)).isFalse();
        assertThat(folder("articles", id).resolve("medium.jpg")).doesNotExist();
        assertThat(this.pictureFiles.load(PictureKind.ARTICLE, id, ImageSize.LARGE)).isEmpty();
    }

    @Test
    void browsersThatKnowWebpGetItAndAllOthersGetJpeg() throws Exception {
        final long id = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "uji.jpg", "image/jpeg", TestImages.jpeg(2400, 1600))), this.articlePictureService::saveArticlePictures).get(0).getId();
        final String safari = "image/webp,image/avif,image/jxl,image/heic,image/heic-sequence,video/*;q=0.8,image/png,image/svg+xml,image/*;q=0.8,*/*;q=0.5";

        // Not made yet: a JPEG for everybody.
        this.mockMvc.perform(get("/media/articles/" + id).header("Accept", safari)).andExpect(content().contentType("image/jpeg"));

        assertThat(this.pictureFiles.addWebp(PictureKind.ARTICLE, id)).isTrue();

        final int[] widths = {1600, 1344, 1000, 640};
        final String[] sizes = {"", "/wide", "/medium", "/thumb"};
        for (int i = 0; i < 4; i++) {
            final String url = "/media/articles/" + id + sizes[i];
            final var webp = this.mockMvc.perform(get(url).header("Accept", safari)).andExpect(status().isOk())
                    .andExpect(content().contentType("image/webp"))
                    .andExpect(header().string("Vary", org.hamcrest.Matchers.containsString("Accept")))
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")))
                    .andReturn().getResponse().getContentAsByteArray();
            assertThat(TestImages.read(webp).getWidth()).isEqualTo(widths[i]);
            // Share previews, and browsers that don't name WebP.
            for (String accept : new String[] {"*/*", "image/png,image/*;q=0.8"}) {
                final var jpeg = this.mockMvc.perform(get(url).header("Accept", accept))
                        .andExpect(content().contentType("image/jpeg"))
                        .andExpect(header().string("Vary", org.hamcrest.Matchers.containsString("Accept")))
                        .andReturn().getResponse().getContentAsByteArray();
                assertThat(webp.length).isLessThan(jpeg.length);
            }
            this.mockMvc.perform(get(url)).andExpect(content().contentType("image/jpeg"));
        }
        // All there: nothing more to make.
        assertThat(this.pictureFiles.addWebp(PictureKind.ARTICLE, id)).isFalse();
        this.storage.delete(PictureKind.ARTICLE, id);
        assertThat(folder("articles", id)).doesNotExist();
    }

    @Test
    void phonePhotosStoredSidewaysAreUprightInWebpToo() throws Exception {
        final long id = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "phone.jpg", "image/jpeg", TestImages.jpegWithOrientation(1200, 800, 6))), this.articlePictureService::saveArticlePictures).get(0).getId();
        this.pictureFiles.addWebp(PictureKind.ARTICLE, id);
        final var webp = TestImages.read(Files.readAllBytes(folder("articles", id).resolve("large.v2.webp")));
        assertThat(webp.getWidth()).isEqualTo(800);
        assertThat(webp.getHeight()).isEqualTo(1200);
    }

    @Test
    void transparentAndUnreadablePicturesGetNoWebp() throws Exception {
        final var saved = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "logo.png", "image/png", TestImages.png(900, 900, true))), this.articlePictureService::saveArticlePictures);
        this.pictureFiles.store(PictureKind.ARTICLE, 9_000_002L, "not a picture".getBytes());
        for (long id : new long[]{saved.get(0).getId(), 9_000_002L}) {
            assertThat(this.pictureFiles.addWebp(PictureKind.ARTICLE, id)).isFalse();
            assertThat(folder("articles", id).resolve("large.v2.webp")).doesNotExist();
        }
    }

    @Test
    void storyPagesLetPhonesPickASmallerPhoto() throws Exception {
        final ArticlePicture picture = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "osaka.jpg", "image/jpeg", TestImages.jpeg(2400, 1600))), this.articlePictureService::saveArticlePictures).get(0);
        final long id = picture.getId();

        assertThat(this.storyPhotos.srcset(id)).isEqualTo(
                "/media/articles/" + id + "/thumb 640w, /media/articles/" + id + "/medium 1000w, "
                        + "/media/articles/" + id + "/wide 1344w, /media/articles/" + id + " 1600w");
        this.mockMvc.perform(head("/media/articles/" + id + "/medium")).andExpect(status().isOk());
        this.mockMvc.perform(head("/media/articles/" + id + "/wide")).andExpect(status().isOk());
    }

    @Test
    void sharePreviewsGetThePhotosSizeAndHeadRequestsAreAnswered() throws Exception {
        final ArticlePicture picture = this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "fuji.jpg", "image/jpeg", TestImages.jpeg(2400, 1600))), this.articlePictureService::saveArticlePictures).get(0);

        assertThat(this.mediaService.getArticlePictureDimensions(picture.getId()))
                .contains(new PictureDimensionsDTO(1600, 1067));
        // Link preview tools may ask with HEAD first: they get the picture's headers, not the login page.
        this.mockMvc.perform(head("/media/articles/" + picture.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"));
        this.mockMvc.perform(head("/media/articles/" + picture.getId() + "/thumb")).andExpect(status().isOk());
    }

    @Test
    void profilePicturesAreServedLargeAndSmall() throws Exception {
        final UserProfilePicture picture = this.profilePictureService.prepareAndSave(
                new MockMultipartFile("profilePicture", "me.png", "image/png", TestImages.png(1200, 1200, false)), this.profilePictureService::saveProfilePicture);
        this.userRepository.save(com.yourssincerelyjapan.model.entity.User.builder().fullName("Photo Owner").password("x")
                .email("photo-owner-" + java.util.UUID.randomUUID() + "@test.bg").enabled(true)
                .createdOn(java.time.LocalDateTime.now()).profilePicture(picture).build());

        assertThat(servedWidth("/media/profiles/" + picture.getId())).isEqualTo(800);
        assertThat(servedWidth("/media/profiles/" + picture.getId() + "/small")).isEqualTo(200);
    }

    @Test
    void uploadsThatAreNotPicturesAreRefusedAndLeaveNothingBehind() {
        final long before = this.articlePictureRepository.count();
        final List<Long> folders = this.storage.ids(PictureKind.ARTICLE);

        assertThatThrownBy(() -> this.articlePictureService.prepareAndSave(List.of(
                new MockMultipartFile("uploadImages", "good.jpg", "image/jpeg", TestImages.jpeg(900, 600)),
                new MockMultipartFile("uploadImages", "page.png", "image/png", "<script>alert(1)</script>".getBytes())), this.articlePictureService::saveArticlePictures))
                .isInstanceOf(UnreadablePictureException.class).hasMessageContaining("page.png");

        assertThat(this.articlePictureRepository.count()).isEqualTo(before);
        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(folders);
    }

    @Test
    void deletingAPictureDeletesItsFilesAfterTheCommit() {
        final UserProfilePicture picture = this.profilePictureService.prepareAndSave(
                new MockMultipartFile("profilePicture", "me.jpg", "image/jpeg", TestImages.jpeg(400, 400)), this.profilePictureService::saveProfilePicture);
        final Path files = folder("profiles", picture.getId());
        assertThat(files).exists();

        this.transaction.executeWithoutResult(status -> {
            this.profilePictureService.deleteProfilePicture(
                    this.profilePictureRepository.findById(picture.getId()).orElseThrow());
            this.profilePictureRepository.flush();
            assertThat(files).as("still there until the commit").exists();
        });

        assertThat(files).doesNotExist();
    }

    @Test
    void whenSavingIsUndoneThePhotosLeaveNoFilesBehind() {
        final List<Long> articles = this.storage.ids(PictureKind.ARTICLE);
        final List<Long> profiles = this.storage.ids(PictureKind.PROFILE);
        final var photo = new MockMultipartFile("photo", "kyoto.jpg", "image/jpeg", TestImages.jpeg(400, 300));

        // The photos themselves are fine; something after them fails.
        assertThatThrownBy(() -> this.transaction.executeWithoutResult(status -> {
            this.articlePictureService.prepareAndSave(List.of(photo, photo), this.articlePictureService::saveArticlePictures);
            this.profilePictureService.prepareAndSave(photo, this.profilePictureService::saveProfilePicture);
            assertThat(this.storage.ids(PictureKind.ARTICLE)).hasSize(articles.size() + 2);
            assertThat(this.storage.ids(PictureKind.PROFILE)).hasSize(profiles.size() + 1);
            throw new IllegalStateException("later");
        })).hasMessage("later");

        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(articles);
        assertThat(this.storage.ids(PictureKind.PROFILE)).isEqualTo(profiles);
    }

    @Test
    void whenTheLastStepOfSavingFailsThePhotosLeaveNoFilesBehind() {
        final long story = this.articleRepository.save(com.yourssincerelyjapan.model.entity.Article.builder().title("A walk")
                .content("x".repeat(30)).createdOn(java.time.LocalDateTime.now()).build()).getId();
        final List<Long> folders = this.storage.ids(PictureKind.ARTICLE);

        // The title is too long, which is noticed only at the commit.
        assertThatThrownBy(() -> this.transaction.executeWithoutResult(status -> {
            this.articlePictureService.prepareAndSave(List.of(
                    new MockMultipartFile("photo", "kyoto.jpg", "image/jpeg", TestImages.jpeg(400, 300))), this.articlePictureService::saveArticlePictures);
            this.articleRepository.findById(story).orElseThrow().setTitle("x".repeat(60));
        })).isInstanceOf(org.springframework.transaction.TransactionSystemException.class);

        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(folders);
    }

    @Test
    void aStoryThatCannotBeSavedLeavesNoPhotosBehind() {
        final List<Long> folders = this.storage.ids(PictureKind.ARTICLE);
        final long rows = this.articlePictureRepository.count();
        final var story = com.yourssincerelyjapan.model.dto.ArticleDTO.builder().title("A walk").content("x".repeat(30))
                .uploadImages(List.of(new MockMultipartFile("uploadImages", "a.jpg", "image/jpeg", TestImages.jpeg(400, 300))))
                .selected(List.of()).build();

        assertThatThrownBy(() -> this.articleService.createArticle(story, "nobody@nowhere.bg"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(folders);
        assertThat(this.articlePictureRepository.count()).isEqualTo(rows);
    }

    /** Their own transactions, with none around them: the writer isn't found after the photo is stored. */
    @Test
    void aStoryOrDreamThatCannotBeSavedLeavesNoPhotoBehind() {
        final List<Long> folders = this.storage.ids(PictureKind.ARTICLE);
        final long rows = this.articlePictureRepository.count();
        final MockMultipartFile photo = new MockMultipartFile("photo", "kyoto.jpg", "image/jpeg", TestImages.jpeg(400, 300));
        final var story = com.yourssincerelyjapan.model.dto.ArticleDTO.builder().title("Lost").content("Never saved, but long enough.")
                .selected(List.of("FOOD")).uploadImages(List.of(photo)).build();
        final var dream = new com.yourssincerelyjapan.model.dto.DreamFormDTO();
        dream.setWords("To see snow in Hokkaido");
        dream.setPhoto(photo);
        final var nobody = org.springframework.security.core.userdetails.User.withUsername("nobody@nowhere.bg").password("x").roles("USER").build();

        assertThatThrownBy(() -> this.articleService.createArticle(story, nobody.getUsername())).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> this.dreamService.create(dream, nobody)).isInstanceOf(RuntimeException.class);

        assertThat(this.storage.ids(PictureKind.ARTICLE)).isEqualTo(folders);
        assertThat(this.articlePictureRepository.count()).isEqualTo(rows);
    }

    @Test
    void aSignUpThatCannotBeSavedLeavesNoPictureBehind() {
        final List<Long> folders = this.storage.ids(PictureKind.PROFILE);
        final long rows = this.profilePictureRepository.count();
        final var form = new com.yourssincerelyjapan.model.dto.UserRegistrationDTO();
        form.setEmail("no-name@test.bg"); // no name: the database refuses it, after the picture is stored
        form.setPassword("Some-pass-1");
        form.setConfirmPassword("Some-pass-1");
        form.setProfilePicture(new MockMultipartFile("profilePicture", "me.jpg", "image/jpeg", TestImages.jpeg(400, 400)));

        assertThatThrownBy(() -> this.userService.registerUser(form))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);

        assertThat(this.storage.ids(PictureKind.PROFILE)).isEqualTo(folders);
        assertThat(this.profilePictureRepository.count()).isEqualTo(rows);
    }

    @Test
    void aRolledBackDeletionKeepsTheFiles() {
        final UserProfilePicture picture = this.profilePictureService.prepareAndSave(
                new MockMultipartFile("profilePicture", "me.jpg", "image/jpeg", TestImages.jpeg(400, 400)), this.profilePictureService::saveProfilePicture);

        this.transaction.executeWithoutResult(status -> {
            this.profilePictureRepository.delete(this.profilePictureRepository.findById(picture.getId()).orElseThrow());
            this.profilePictureRepository.flush();
            status.setRollbackOnly();
        });

        assertThat(folder("profiles", picture.getId())).exists();
        assertThat(this.profilePictureRepository.findById(picture.getId())).isPresent();
    }

    @Test
    void aPictureWithoutFilesIsNotFound() throws Exception {
        final long article = this.articlePictureRepository.save(
                ArticlePicture.builder().name("old.jpg").type("image/jpeg").build()).getId();
        final long profile = this.profilePictureRepository.save(
                UserProfilePicture.builder().name("old.png").type("image/png").build()).getId();

        this.mockMvc.perform(get("/media/articles/" + article)).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/media/profiles/" + profile)).andExpect(status().isNotFound());
    }
}
