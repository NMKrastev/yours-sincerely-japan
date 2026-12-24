package com.yourssincerelyjapan.media;

import com.yourssincerelyjapan.exception.PicturesBusyException;
import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.DreamFormDTO;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.DreamService;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Opening a picture can take many seconds. No upload may hold a database connection meanwhile: there are only ten. */
@SpringBootTest
class PicturesBeforeDatabaseTest {

    private static final MockMultipartFile PHOTO = new MockMultipartFile("photo", "slow.jpg", "image/jpeg", new byte[]{1});
    private static final UserDetails MEMBER = User.withUsername("nobody@test.bg").password("x").roles("USER").build();

    @Autowired private UserService userService;
    @Autowired private ArticleService articleService;
    @Autowired private DreamService dreamService;

    @MockitoBean private ImageResizer resizer;
    @MockitoBean private EmailService emailService;

    private final AtomicBoolean insideTransaction = new AtomicBoolean();

    @Test
    void onlyAFewUploadsAreOpenedUntilTheyAreSaved() throws Exception {
        final ImageResizer quick = mock(ImageResizer.class);
        when(quick.resize(any(), any(PictureKind.class))).thenReturn(Map.of(ImageSize.SMALL, new EncodedImage(new byte[0], "image/jpeg", "jpg")));
        final PictureFiles files = new PictureFiles(mock(MediaStorage.class), quick, mock(WebpEncoder.class));
        final CountDownLatch saving = new CountDownLatch(PictureFiles.AT_ONCE);
        final CountDownLatch finish = new CountDownLatch(1);
        final AtomicInteger saved = new AtomicInteger();

        try (ExecutorService uploads = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int i = 0; i < PictureFiles.AT_ONCE + 3; i++) {
                    uploads.submit(() -> files.prepareAndSave(PictureKind.ARTICLE, List.of(PHOTO), pictures -> {
                        saving.countDown();
                        awaitQuietly(finish);
                        return saved.incrementAndGet();
                    }));
                }
                assertThat(saving.await(5, TimeUnit.SECONDS)).isTrue();
                Thread.sleep(300);
                verify(quick, times(PictureFiles.AT_ONCE)).resize(any(), any(PictureKind.class));
                // Without a picture there is nothing to wait for.
                assertThat(files.<Integer>prepareAndSave(PictureKind.ARTICLE, List.of(), List::size)).isZero();
            } finally {
                finish.countDown();
            }
        }
        assertThat(saved).hasValue(PictureFiles.AT_ONCE + 3);
    }

    /** More failures than there is room for: each gives its place back, and its temporary files go. */
    @Test
    void anUploadThatFailsLeavesNothingBehind() {
        final ImageResizer quick = mock(ImageResizer.class);
        when(quick.resize(any(), any(PictureKind.class))).thenReturn(Map.of(ImageSize.SMALL, new EncodedImage(new byte[]{1}, "image/jpeg", "jpg")));
        final PictureFiles files = new PictureFiles(mock(MediaStorage.class), quick, mock(WebpEncoder.class));
        final List<Path> versions = new ArrayList<>();

        for (int i = 0; i <= PictureFiles.AT_ONCE; i++) {
            assertThatThrownBy(() -> files.prepareAndSave(PictureKind.ARTICLE, List.of(PHOTO, PHOTO), pictures -> {
                pictures.forEach(picture -> versions.addAll(picture.versions()));
                throw new IllegalStateException("not saved");
            })).isInstanceOf(IllegalStateException.class);
        }

        assertThat(versions).hasSize(2 * (PictureFiles.AT_ONCE + 1)).noneMatch(version -> Files.exists(version.getParent().getParent()));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @BeforeEach
    void allBusy() {
        when(this.resizer.resize(any(), any(PictureKind.class))).thenAnswer(call -> {
            this.insideTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            throw new PicturesBusyException();
        });
    }

    @Test
    void aSignUp() {
        final UserRegistrationDTO form = new UserRegistrationDTO();
        form.setEmail("slow@test.bg");
        form.setPassword("Some-pass-1");
        form.setConfirmPassword("Some-pass-1");
        form.setProfilePicture(PHOTO);

        this.assertNoTransaction(() -> this.userService.registerUser(form));
    }

    @Test
    void aNewProfilePicture() {
        this.assertNoTransaction(() -> this.userService.updateProfilePicture(MEMBER, PHOTO));
    }

    @Test
    void aStory() {
        final ArticleDTO story = ArticleDTO.builder().title("Slow").content("x".repeat(30)).selected(List.of("FOOD"))
                .uploadImages(List.of(PHOTO)).build();

        this.assertNoTransaction(() -> this.articleService.createArticle(story, MEMBER.getUsername()));
        this.assertNoTransaction(() -> this.articleService.saveEditedArticle(1L, story, MEMBER));
    }

    @Test
    void aDream() {
        final DreamFormDTO dream = new DreamFormDTO();
        dream.setWords("To see snow in Hokkaido");
        dream.setPhoto(PHOTO);

        this.assertNoTransaction(() -> this.dreamService.create(dream, MEMBER));
    }

    private void assertNoTransaction(org.assertj.core.api.ThrowableAssert.ThrowingCallable upload) {
        this.insideTransaction.set(true);
        assertThatThrownBy(upload).isInstanceOf(PicturesBusyException.class);
        assertThat(this.insideTransaction).isFalse();
    }
}
