package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.Notification;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.NotificationKind;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.*;
import com.yourssincerelyjapan.scheduler.NotificationCleanup;
import com.yourssincerelyjapan.service.CommentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Replies to comments and what members are told about, with the real web layer and database. */
@SpringBootTest
@AutoConfigureMockMvc
class ReplyAndNotificationFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArticleRepository articleRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private DreamRepository dreamRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationCleanup notificationCleanup;

    private User writer;
    private User first;
    private User second;
    private Article story;

    @BeforeEach
    void setUp() {
        this.writer = newUser("Writer");
        this.first = newUser("First");
        this.second = newUser("Second");
        this.story = this.articleRepository.save(Article.builder().title("Story " + UUID.randomUUID())
                .content("A quiet week on the islands of Goto.").pictures(new ArrayList<>())
                .createdOn(LocalDateTime.now()).user(this.writer).build());
    }

    private User newUser(String name) {
        final String suffix = UUID.randomUUID().toString().substring(0, 8);
        return this.userRepository.save(User.builder().email(name.toLowerCase() + "-" + suffix + "@test.bg")
                .fullName(name + " " + suffix).password("x").enabled(true).createdOn(LocalDateTime.now())
                .roles(new ArrayList<>(this.userRoleRepository.findByName(UserRoleEnum.USER))).build());
    }

    private static RequestPostProcessor as(User member) {
        return user(member.getEmail()).roles("USER");
    }

    private Comment comment(User by, String words) throws Exception {
        this.mockMvc.perform(post("/articles/single-article/comment/" + this.story.getId())
                .param("commentContent", words).with(as(by)).with(csrf())).andExpect(status().is3xxRedirection());
        return newestOf(by);
    }

    private Comment reply(User by, Comment to, String words) throws Exception {
        this.mockMvc.perform(post("/articles/single-article/comment/reply/" + to.getId())
                .param("commentContent", words).with(as(by)).with(csrf())).andExpect(status().is3xxRedirection());
        return newestOf(by);
    }

    private Comment newestOf(User user) {
        return this.commentRepository.findAll().stream()
                .filter(comment -> comment.getUser() != null && comment.getUser().getId().equals(user.getId()))
                .reduce((older, newer) -> newer).orElseThrow();
    }

    private List<NotificationKind> kindsFor(User user) {
        return this.notificationRepository.findByUser_IdOrderByCreatedOnDesc(user.getId()).stream()
                .map(Notification::getKind).toList();
    }

    private String storyPage() {
        return "/articles/single-article/" + this.story.getId();
    }

    @Test
    void aConversationTellsEverybodyInItOnce() throws Exception {
        final Comment start = comment(this.first, "Which island first?");
        final Comment answer = reply(this.writer, start, "Fukue, for the beaches.");
        // Answering a reply stays in the same conversation.
        final Comment third = reply(this.second, answer, "And Nakadori for the churches.");

        assertThat(this.commentRepository.countVisible(this.story.getId())).isEqualTo(3);
        assertThat(kindsFor(this.first)).containsExactly(NotificationKind.REPLY, NotificationKind.REPLY);
        assertThat(kindsFor(this.writer)).containsExactly(NotificationKind.REPLY, NotificationKind.COMMENT);
        assertThat(kindsFor(this.second)).isEmpty();

        this.mockMvc.perform(get(storyPage()))
                .andExpect(content().string(containsString("Comments (3)")))
                .andExpect(content().string(containsString("id=\"comment-" + third.getId() + "\"")))
                .andExpect(content().string(not(containsString("Post reply"))));
        this.mockMvc.perform(get("/comments/" + third.getId()))
                .andExpect(redirectedUrl(storyPage() + "?page=0#comment-" + third.getId()));
    }

    @Test
    void aReplyIsFoundOnTheRightPageOfComments() throws Exception {
        final Comment start = comment(this.first, "The first one");
        for (int i = 0; i < CommentService.COMMENTS_PER_PAGE; i++) {
            comment(this.second, "Newer " + i);
        }
        final Comment answer = reply(this.writer, start, "An answer");

        this.mockMvc.perform(get("/comments/" + answer.getId()))
                .andExpect(redirectedUrl(storyPage() + "?page=1#comment-" + answer.getId()));
        this.mockMvc.perform(get(storyPage()).param("page", "1")).andExpect(content().string(containsString("An answer")));
    }

    @Test
    void editingACommentOnALaterPageGoesBackToIt() throws Exception {
        final Comment start = comment(this.first, "The first one");
        for (int i = 0; i < CommentService.COMMENTS_PER_PAGE; i++) {
            comment(this.second, "Newer " + i);
        }

        this.mockMvc.perform(patch("/articles/single-article/comment/edit/" + start.getId())
                        .param("commentContent", "The first one, better").with(as(this.first)).with(csrf()))
                .andExpect(redirectedUrl(storyPage() + "?page=1#comment-" + start.getId()));

        // A member whose posts are hidden can still edit, and goes back to the story's comments.
        this.first.setPostsHidden(true);
        this.userRepository.save(this.first);
        this.mockMvc.perform(patch("/articles/single-article/comment/edit/" + start.getId())
                        .param("commentContent", "Edited once more").with(as(this.first)).with(csrf()))
                .andExpect(redirectedUrl(storyPage() + "#comments"));
    }

    @Test
    void notificationsAreCountedUntilTheyAreSeen() throws Exception {
        comment(this.first, "Lovely!");

        this.mockMvc.perform(get("/about").with(as(this.writer))).andExpect(content().string(containsString("Notifications (1)")));
        this.mockMvc.perform(get("/users/notifications").with(as(this.writer)))
                .andExpect(content().string(containsString("wrote a comment on your story")))
                .andExpect(content().string(containsString("Lovely!")))
                .andExpect(content().string(containsString(">New<")));
        this.mockMvc.perform(get("/about").with(as(this.writer))).andExpect(content().string(not(containsString("Notifications ("))));
        this.mockMvc.perform(get("/users/notifications").with(as(this.writer)))
                .andExpect(content().string(containsString("Lovely!")))
                .andExpect(content().string(not(containsString(">New<"))));
        this.mockMvc.perform(get("/users/notifications")).andExpect(redirectedUrl("/users/login"));
    }

    @Test
    void deletingACommentTakesItsRepliesAndNotifications() throws Exception {
        final Comment start = comment(this.first, "Which island first?");
        final Comment answer = reply(this.writer, start, "Fukue.");

        this.mockMvc.perform(delete("/articles/single-article/comment/delete/" + start.getId()).with(as(this.first)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(this.commentRepository.existsById(answer.getId())).isFalse();
        assertThat(kindsFor(this.first)).isEmpty();
        assertThat(kindsFor(this.writer)).isEmpty();
    }

    @Test
    void deletingAStoryTakesItsConversations() throws Exception {
        final Comment start = comment(this.first, "Which island first?");
        final Comment answer = reply(this.writer, start, "Fukue.");

        this.mockMvc.perform(delete("/articles/delete/" + this.story.getId()).with(as(this.writer)).with(csrf()))
                .andExpect(redirectedUrl("/"));

        assertThat(this.articleRepository.existsById(this.story.getId())).isFalse();
        assertThat(this.commentRepository.findAllById(List.of(start.getId(), answer.getId()))).isEmpty();
    }

    @Test
    void whatABlockedMemberWroteIsHiddenWithItsReplies() throws Exception {
        final Comment start = comment(this.first, "Something unkind");
        reply(this.second, start, "Please be kind");

        this.first.setPostsHidden(true);
        this.userRepository.save(this.first);

        this.mockMvc.perform(get(storyPage()))
                .andExpect(content().string(not(containsString("Something unkind"))))
                .andExpect(content().string(not(containsString("Please be kind"))))
                .andExpect(content().string(containsString("No comments yet")));
        this.mockMvc.perform(get("/comments/" + start.getId())).andExpect(status().isNotFound());
        this.mockMvc.perform(post("/articles/single-article/comment/reply/" + start.getId())
                .param("commentContent", "Hello?").with(as(this.second)).with(csrf())).andExpect(status().isNotFound());
        this.mockMvc.perform(get("/users/notifications").with(as(this.writer)))
                .andExpect(content().string(containsString("Nothing new yet")));
    }

    @Test
    void anEmptyReplyIsNotPostedAndVisitorsSignInFirst() throws Exception {
        final Comment start = comment(this.first, "Which island first?");
        final String form = "/articles/single-article/comment/reply/" + start.getId();

        this.mockMvc.perform(post(form).param("commentContent", "  ").with(as(this.second)).with(csrf()))
                .andExpect(redirectedUrl(storyPage() + "?page=0#comment-" + start.getId()));
        this.mockMvc.perform(post(form).param("commentContent", "Hello").with(csrf())).andExpect(redirectedUrl("/users/login"));

        assertThat(this.commentRepository.countVisible(this.story.getId())).isEqualTo(1);
    }

    @Test
    void meTooNamesTheMemberAndFollowDoesNot() throws Exception {
        final Dream dream = this.dreamRepository.save(Dream.builder().user(this.writer).words("A night in a temple")
                .createdOn(LocalDateTime.now()).build());
        press("/dreams/" + dream.getId() + "/me-too", this.first, true);
        press("/members/" + this.writer.getId() + "/follow", this.second, true);

        this.mockMvc.perform(get("/users/notifications").with(as(this.writer)))
                .andExpect(content().string(containsString(this.first.getFullName())))
                .andExpect(content().string(containsString("A night in a temple")))
                .andExpect(content().string(containsString("A member started following")))
                .andExpect(content().string(not(containsString(this.second.getFullName()))));

        // Pressed by mistake: the notification goes as well.
        press("/dreams/" + dream.getId() + "/me-too", this.first, false);
        press("/members/" + this.writer.getId() + "/follow", this.second, false);
        assertThat(kindsFor(this.writer)).isEmpty();
    }

    private void press(String url, User by, boolean on) throws Exception {
        this.mockMvc.perform(post(url).param("on", String.valueOf(on)).with(as(by)).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void openingNotificationsMarksOnlyThoseOnThePageAsRead() throws Exception {
        final int perPage = NotificationController.NOTIFICATIONS_PER_PAGE;
        for (int i = 0; i < perPage + 3; i++) {
            notification(0);
        }

        this.mockMvc.perform(get("/users/notifications").with(as(this.writer))).andExpect(status().isOk());

        this.mockMvc.perform(get("/about").with(as(this.writer))).andExpect(content().string(containsString("Notifications (3)")));
        this.mockMvc.perform(get("/users/notifications").param("page", "1").with(as(this.writer))).andExpect(status().isOk());
        this.mockMvc.perform(get("/about").with(as(this.writer))).andExpect(content().string(not(containsString("Notifications ("))));
    }

    @Test
    void aLongListShowsAtMostFivePageNumbersAroundThisOne() throws Exception {
        for (int i = 0; i < 9 * NotificationController.NOTIFICATIONS_PER_PAGE; i++) {
            notification(0);
        }

        this.mockMvc.perform(get("/users/notifications").param("page", "4").with(as(this.writer)))
                .andExpect(content().string(containsString("aria-label=\"Page 3\"")))
                .andExpect(content().string(containsString("aria-label=\"Page 7\"")))
                .andExpect(content().string(not(containsString("aria-label=\"Page 2\""))))
                .andExpect(content().string(not(containsString("aria-label=\"Page 8\""))))
                .andExpect(content().string(containsString("Last page")));

        // A page number far past the end, typed into the address, shows no page numbers (it used to count down to them).
        final String farPast = this.mockMvc.perform(get("/users/notifications").param("page", "1000000").with(as(this.writer)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(farPast).doesNotContain("aria-label=\"Page ").contains("First page");
    }

    @Test
    void meTooOnAListKeepsTheCardsShortListOfNames() throws Exception {
        final Dream dream = this.dreamRepository.save(Dream.builder().user(this.writer).words("Snow monkeys")
                .createdOn(LocalDateTime.now()).build());

        this.mockMvc.perform(post("/dreams/" + dream.getId() + "/me-too").param("on", "true").param("names", "few")
                        .with(as(this.first)).with(csrf()))
                .andExpect(redirectedUrl("/dreams/" + dream.getId() + "?names=few"));
        this.mockMvc.perform(post("/dreams/" + dream.getId() + "/me-too").param("on", "true")
                        .with(as(this.second)).with(csrf()))
                .andExpect(redirectedUrl("/dreams/" + dream.getId()));
        press("/dreams/" + dream.getId() + "/me-too", newUser("Third"), true);
        press("/dreams/" + dream.getId() + "/me-too", newUser("Fourth"), true);

        // What the list swaps in names three and counts the rest; the dream's own page names everybody.
        this.mockMvc.perform(get("/dreams/" + dream.getId()).param("names", "few"))
                .andExpect(content().string(containsString("1 other")));
        this.mockMvc.perform(get("/dreams/" + dream.getId()))
                .andExpect(content().string(not(containsString("1 other"))));
    }

    @Test
    void notificationsAreDeletedAfterNinetyDays() {
        final Notification old = notification(91);
        final Notification recent = notification(89);

        this.notificationCleanup.deleteOldNotifications();

        assertThat(this.notificationRepository.existsById(old.getId())).isFalse();
        assertThat(this.notificationRepository.existsById(recent.getId())).isTrue();
    }

    private Notification notification(int daysAgo) {
        return this.notificationRepository.save(Notification.builder().user(this.writer).actor(this.first)
                .kind(NotificationKind.FOLLOW).createdOn(LocalDateTime.now().minusDays(daysAgo)).build());
    }
}
