package com.yourssincerelyjapan.storyqueue;

import com.yourssincerelyjapan.media.TestImages;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.repository.UserRoleRepository;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.FileSystemUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A prepared story from its folder to the page a visitor sees, with the real services, database and files. */
@SpringBootTest(properties = {
        "yours.sincerely.japan.story-queue.dir=target/test-media/story-queue-flow",
        "yours.sincerely.japan.story-queue.author=" + PreparedStoryFlowTest.AUTHOR,
        // Never by itself during the test.
        "yours.sincerely.japan.story-queue.cron=0 0 3 1 1 *"})
@AutoConfigureMockMvc
class PreparedStoryFlowTest {

    static final String AUTHOR = "prepared-stories@test.bg";

    @Autowired private MockMvc mockMvc;
    @Autowired private StoryQueuePublisher publisher;
    @Autowired private MemberService memberService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Value("${yours.sincerely.japan.story-queue.dir}") private Path queue;

    @MockitoBean private EmailService emailService;

    @Test
    void aFolderBecomesAStoryWithItsPhotosPlaceAndTags() throws Exception {
        for (final String folder : List.of("waiting", "posted", "failed")) {
            FileSystemUtils.deleteRecursively(this.queue.resolve(folder));
        }
        // The database of the tests on MySQL may already have the account.
        final User author = this.userRepository.findByEmail(AUTHOR).orElseGet(() -> this.userRepository.save(User.builder()
                .email(AUTHOR).fullName("Prepared Author").password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build()));
        final Path folder = Files.createDirectories(this.queue.resolve("waiting/01-steam"));
        Files.writeString(folder.resolve("story.txt"), """
                Title: Steam over Beppu
                Category: Travel, Food
                Place: Oita
                Tags: onsen, winter

                The whole town breathes steam in the morning.

                We boiled our eggs in it.
                """);
        Files.write(folder.resolve("photo-1.jpg"), TestImages.jpeg(1200, 800));
        Files.write(folder.resolve("photo-2.png"), TestImages.png(500, 400, false));

        assertThat(this.publisher.publishNext()).isTrue();

        final GetArticleDTO story = this.memberService.findStories(author.getId(), PageRequest.of(0, 1)).getContent().get(0);
        assertThat(story.getTitle()).isEqualTo("Steam over Beppu");
        assertThat(story.getContent()).isEqualTo("The whole town breathes steam in the morning.\n\nWe boiled our eggs in it.");
        assertThat(story.getPlace()).isEqualTo(Prefecture.OITA);
        assertThat(story.getTags()).containsExactlyInAnyOrder("onsen", "winter");
        assertThat(story.getCategories()).extracting("name").containsExactlyInAnyOrder("TRAVEL", "FOOD");
        assertThat(story.getPictures()).hasSize(2);

        this.mockMvc.perform(get("/articles/single-article/" + story.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Steam over Beppu")))
                .andExpect(content().string(containsString("We boiled our eggs in it.")));
        for (final var picture : story.getPictures()) {
            this.mockMvc.perform(get("/media/articles/" + picture.getId() + "/thumb")).andExpect(status().isOk())
                    .andExpect(content().contentType("image/jpeg"));
        }

        assertThat(this.queue.resolve("waiting")).isEmptyDirectory();
        assertThat(this.queue.resolve("failed")).doesNotExist();
        try (var left = Files.list(this.queue.resolve("posted/01-steam"))) {
            assertThat(left.map(file -> file.getFileName().toString())).containsExactly("story.txt");
        }
    }
}
