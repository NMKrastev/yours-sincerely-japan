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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** "All stories" shows the ten newest of each category, so a full one needs a link to the rest. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AllStoriesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;

    private String page() throws Exception {
        return this.mockMvc.perform(get("/categories/all")).andReturn().getResponse().getContentAsString()
                + this.mockMvc.perform(get("/categories/all").param("page", "1")).andReturn().getResponse().getContentAsString();
    }

    @Test
    void aCategoryWithTenStoriesLinksToAllOfThem() throws Exception {
        final User writer = this.userRepository.save(User.builder().email("ten-" + UUID.randomUUID() + "@test.bg")
                .fullName("Ten Stories").password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
        final int before = this.articleRepository.findTop10ByCategoriesOrderByCreatedOnDesc(cars()).size();
        assertThat(before).isLessThan(10);
        save(writer, 9 - before);
        assertThat(page()).doesNotContain("All Cars stories");

        save(writer, 1);
        assertThat(page()).contains("href=\"/categories/cars\"", ">All Cars stories</a>");
    }

    private Category cars() {
        return this.categoryRepository.findByName(CategoryEnum.CARS);
    }

    private void save(User writer, int number) {
        for (int i = 0; i < number; i++) {
            this.articleRepository.save(Article.builder().title("Drive " + i).content("A long road along the sea.")
                    .createdOn(LocalDateTime.now()).user(writer)
                    .categories(new ArrayList<>(List.of(cars()))).build());
        }
        this.articleRepository.flush();
    }
}
