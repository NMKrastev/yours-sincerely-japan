package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CategoryRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Anyone, or any crawler, can add things to a page address. Only a page number is used; anything else must never
 * lead to an error page (each one used to be an error in the log and in the morning email).
 */
@SpringBootTest
@AutoConfigureMockMvc
class PageAddressesTest {

    private static final List<String> ODD_ENDINGS = List.of(
            "?sort=foo", "?sort=title,desc", "?sort=user.password", "?size=100000", "?page=-1", "?page=99999",
            "?page=1&sort=foo&size=0");

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;

    private User writer;
    private Article story;

    @BeforeEach
    void setUp() {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        this.writer = this.userRepository.save(User.builder().email("pages-" + suffix + "@test.bg")
                .fullName("Pages " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        Category food = this.categoryRepository.findByName(CategoryEnum.FOOD);
        if (food == null) {
            food = new Category();
            food.setName(CategoryEnum.FOOD);
            food = this.categoryRepository.save(food);
        }
        this.story = this.articleRepository.save(Article.builder().title("Pages " + suffix)
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .categories(new ArrayList<>(List.of(food))).createdOn(LocalDateTime.now()).user(this.writer).build());
    }

    @Test
    void oddEndingsOnPageAddressesStillShowThePage() throws Exception {
        final List<String> pages = List.of("/articles/single-article/" + this.story.getId(), "/categories/food",
                "/categories/all", "/users/articles", "/dreams", "/search?q=goto&x=1", "/members/" + this.writer.getId());

        for (String page : pages) {
            for (String ending : ODD_ENDINGS) {
                final String address = page.contains("?") ? page + "&" + ending.substring(1) : page + ending;
                final MvcResult result = this.mockMvc.perform(get(address).with(user(this.writer.getEmail()).roles("USER")))
                        .andReturn();
                // A page past the end goes on to the last page of the same list.
                if (result.getResponse().getStatus() == 302 && ending.contains("page=") && !ending.contains("page=-")) {
                    assertThat(result.getResponse().getRedirectedUrl()).as(address)
                            .startsWith(page.split("\\?")[0]).doesNotContain("page=99999").doesNotContain("page=1&");
                } else {
                    assertThat(result.getResponse().getStatus()).as(address).isEqualTo(200);
                }
            }
        }
    }

    @Test
    void aPageNumberThatIsNotANumberIsABadAddressNotAnError() throws Exception {
        for (String page : List.of("/articles/single-article/" + this.story.getId(), "/categories/food", "/users/articles")) {
            final MvcResult result = this.mockMvc.perform(get(page + "?page=abc").with(user(this.writer.getEmail()).roles("USER")))
                    .andReturn();
            assertThat(result.getResponse().getStatus()).as(page).isBetween(400, 499);
        }
    }
}
