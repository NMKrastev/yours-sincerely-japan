package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * Each new photo is work for the server and room on its disk, so one member can add photos to edited stories and
 * change their profile picture only so many times a day (2 here, 20 on the live site). Edits without photos are
 * never limited.
 */
@SpringBootTest(properties = "yours.sincerely.japan.limits.photo-change-per-member=2")
@AutoConfigureMockMvc
class PhotoLimitFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private org.springframework.transaction.support.TransactionTemplate transaction;

    @MockitoBean private EmailService emailService;

    private User member;
    private Article story;

    @BeforeEach
    void setUp() {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        this.member = this.userRepository.save(User.builder().email("photos-" + suffix + "@test.bg")
                .fullName("Photos " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        Category food = this.categoryRepository.findByName(CategoryEnum.FOOD);
        if (food == null) {
            food = new Category();
            food.setName(CategoryEnum.FOOD);
            food = this.categoryRepository.save(food);
        }
        this.story = this.articleRepository.save(Article.builder().title("Photos " + suffix)
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .categories(new ArrayList<>(List.of(food))).createdOn(LocalDateTime.now()).user(this.member).build());
    }

    private RequestPostProcessor asMember() {
        return user(this.member.getEmail()).roles("USER");
    }

    private static RequestPostProcessor patchMethod() {
        return request -> {
            request.setMethod("PATCH");
            return request;
        };
    }

    private MvcResult newProfilePicture() throws Exception {
        return this.mockMvc.perform(multipart("/users/profile/profilePicture")
                        .file(new MockMultipartFile("profilePicture", "me.jpg", "image/jpeg", TestImages.jpeg(300, 300)))
                        .with(patchMethod()).with(asMember()).with(csrf()))
                .andReturn();
    }

    private MvcResult editStory(boolean withPhoto) throws Exception {
        final MockMultipartHttpServletRequestBuilder edit = multipart("/articles/edit/" + this.story.getId());
        if (withPhoto) {
            edit.file(new MockMultipartFile("uploadImages", "goto.jpg", "image/jpeg", TestImages.jpeg(400, 300)));
        }
        return this.mockMvc.perform(edit.param("title", this.story.getTitle())
                        .param("content", "A quiet week on the islands of Goto, edited.").param("selected", "food")
                        .with(patchMethod()).with(asMember()).with(csrf()))
                .andReturn();
    }

    @Test
    void profilePicturesCanBeChangedOnlySoManyTimesADay() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(newProfilePicture().getFlashMap().get("profilePictureProblem")).as("change " + (i + 1)).isNull();
        }

        assertThat((String) newProfilePicture().getFlashMap().get("profilePictureProblem")).contains("many times today");
    }

    @Test
    void photosCanBeAddedToAStoryOnlySoManyTimesADayButTextEditsAlwaysWork() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(editStory(true).getResponse().getRedirectedUrl()).as("edit " + (i + 1))
                    .isEqualTo("/articles/single-article/" + this.story.getId());
        }

        final MvcResult refused = editStory(true);
        assertThat(refused.getResponse().getRedirectedUrl()).isNull();
        assertThat(refused.getResponse().getContentAsString()).contains("You have added photos many times today");
        final int photos = this.transaction.execute(status ->
                this.articleRepository.findById(this.story.getId()).orElseThrow().getPictures().size());
        assertThat(photos).isEqualTo(2);

        assertThat(editStory(false).getResponse().getRedirectedUrl())
                .isEqualTo("/articles/single-article/" + this.story.getId());
    }
}
