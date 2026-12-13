package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.enums.NotificationKind;
import com.yourssincerelyjapan.repository.NotificationRepository;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.StoryMark;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import com.yourssincerelyjapan.repository.DreamMeTooRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.FollowRepository;
import com.yourssincerelyjapan.repository.StoryMarkRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.AccountExportService;
import com.yourssincerelyjapan.utils.EmailUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AccountExportServiceImpl implements AccountExportService {

    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final UserRepository userRepository;
    private final StoryMarkRepository storyMarkRepository;
    private final DreamRepository dreamRepository;
    private final FollowRepository followRepository;
    private final NotificationRepository notificationRepository;
    private final DreamMeTooRepository meTooRepository;
    private final SiteConfiguration siteConfiguration;

    public AccountExportServiceImpl(UserRepository userRepository, StoryMarkRepository storyMarkRepository,
                                    DreamRepository dreamRepository, DreamMeTooRepository meTooRepository,
                                    FollowRepository followRepository, NotificationRepository notificationRepository,
                                    SiteConfiguration siteConfiguration) {
        this.userRepository = userRepository;
        this.storyMarkRepository = storyMarkRepository;
        this.dreamRepository = dreamRepository;
        this.followRepository = followRepository;
        this.notificationRepository = notificationRepository;
        this.meTooRepository = meTooRepository;
        this.siteConfiguration = siteConfiguration;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportAsJson(UserDetails principal) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
        final String site = EmailUtils.siteUrl(this.siteConfiguration.getBaseUrl());

        final Map<String, Object> account = new LinkedHashMap<>();
        account.put("fullName", user.getFullName());
        account.put("email", user.getEmail());
        account.put("createdOn", text(user.getCreatedOn()));
        account.put("modifiedOn", text(user.getModifiedOn()));
        account.put("roles", user.getRoles().stream().map(role -> role.getName().name()).toList());
        account.put("about", user.getAbout());
        account.put("profilePicture", user.getProfilePicture() == null ? null
                : site + "/media/profiles/" + user.getProfilePicture().getId());

        final List<Map<String, Object>> articles = user.getArticles().stream().map(article -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("title", article.getTitle());
            entry.put("content", article.getContent());
            entry.put("place", article.getPlace() == null ? null : article.getPlace().getLabel());
            entry.put("tags", List.copyOf(article.getTags()));
            entry.put("categories", article.getCategories().stream().map(c -> c.getName().name()).toList());
            entry.put("createdOn", text(article.getCreatedOn()));
            entry.put("modifiedOn", text(article.getModifiedOn()));
            entry.put("url", site + "/articles/single-article/" + article.getId());
            entry.put("photos", pictureUrls(site, article));
            return entry;
        }).toList();

        final List<Map<String, Object>> comments = user.getComments().stream().map(comment -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("comment", comment.getCommentContent());
            entry.put("createdOn", text(comment.getCreatedOn()));
            entry.put("modifiedOn", text(comment.getModifiedOn()));
            entry.put("isReply", comment.getReplyTo() != null);
            entry.put("onArticle", articleRef(site, comment.getArticle()));
            return entry;
        }).toList();

        final List<StoryMark> marks = this.storyMarkRepository.findByUser_IdOrderByCreatedOnDesc(user.getId());

        final List<Map<String, Object>> dreams = this.dreamRepository.findByUser_IdOrderByCreatedOnDesc(user.getId()).stream().map(dream -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("dream", dream.getWords());
            entry.put("createdOn", text(dream.getCreatedOn()));
            entry.put("cameTrueOn", text(dream.getCameTrueOn()));
            entry.put("story", articleRef(site, dream.getStory()));
            entry.put("photo", dream.getPicture() == null ? null : site + "/media/articles/" + dream.getPicture().getId());
            entry.put("url", site + "/dreams/" + dream.getId());
            return entry;
        }).toList();

        final List<Map<String, Object>> meToos = this.meTooRepository.findByUser_IdOrderByCreatedOnDesc(user.getId()).stream().map(meToo -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("addedOn", text(meToo.getCreatedOn()));
            entry.put("url", site + "/dreams/" + meToo.getDream().getId());
            return entry;
        }).toList();

        final List<Map<String, Object>> following = this.followRepository.findByFollower_IdOrderByCreatedOnDesc(user.getId()).stream().map(follow -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("followedOn", text(follow.getCreatedOn()));
            entry.put("member", follow.getMember().getFullName());
            entry.put("url", site + "/members/" + follow.getMember().getId());
            return entry;
        }).toList();

        // Who follows you stays with the follower, so a new follower isn't named here either.
        final List<Map<String, Object>> notifications = this.notificationRepository.findByUser_IdOrderByCreatedOnDesc(user.getId()).stream().map(notification -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("kind", notification.getKind().name());
            entry.put("from", notification.getKind() == NotificationKind.FOLLOW ? null : notification.getActor().getFullName());
            entry.put("createdOn", text(notification.getCreatedOn()));
            entry.put("readOn", text(notification.getReadOn()));
            return entry;
        }).toList();

        final Map<String, Object> export = new LinkedHashMap<>();
        export.put("exportedOn", text(LocalDateTime.now()));
        export.put("site", site);
        export.put("note", "Everything " + site + " keeps about your account. Your password is stored only "
                + "as a one-way hash, so it isn't included. Photos are listed as links.");
        export.put("account", account);
        export.put("articles", articles);
        export.put("comments", comments);
        export.put("dreams", dreams);
        export.put("dreamsYouShare", meToos);
        export.put("following", following);
        export.put("notifications", notifications);
        export.put("savedStories", list(site, marks, StoryMarkKind.SAVED));
        export.put("wantToGo", list(site, marks, StoryMarkKind.WANT_TO_GO));

        return JSON.writeValueAsBytes(export);
    }

    private static List<String> pictureUrls(String site, Article article) {
        if (article.getPictures() == null) {
            return List.of();
        }
        return article.getPictures().stream().map(ArticlePicture::getId).map(id -> site + "/media/articles/" + id).toList();
    }

    private static List<Map<String, Object>> list(String site, List<StoryMark> marks, StoryMarkKind kind) {
        return marks.stream().filter(mark -> mark.getKind() == kind).map(mark -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("addedOn", text(mark.getCreatedOn()));
            entry.put("story", articleRef(site, mark.getArticle()));
            return entry;
        }).toList();
    }

    private static Map<String, Object> articleRef(String site, Article article) {
        if (article == null) {
            return null;
        }
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("title", article.getTitle());
        ref.put("url", site + "/articles/single-article/" + article.getId());
        return ref;
    }

    private static String text(LocalDateTime time) {
        return time == null ? null : time.withNano(0).toString();
    }
}
