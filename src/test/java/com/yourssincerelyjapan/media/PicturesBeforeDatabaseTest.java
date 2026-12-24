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

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
