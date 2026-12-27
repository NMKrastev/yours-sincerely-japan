package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.enums.NotificationKind;
import com.yourssincerelyjapan.repository.NotificationRepository;
import com.yourssincerelyjapan.config.SiteConfiguration;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.media.PictureKind;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.entity.Report;
import com.yourssincerelyjapan.model.entity.StoryMark;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import com.yourssincerelyjapan.repository.DreamMeTooRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.EmailRepository;
import com.yourssincerelyjapan.repository.FollowRepository;
import com.yourssincerelyjapan.repository.RememberMeTokenRepository;
import com.yourssincerelyjapan.repository.ReportRepository;
import com.yourssincerelyjapan.repository.StoryMarkRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.AccountExportService;
import com.yourssincerelyjapan.utils.EmailUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class AccountExportServiceImpl implements AccountExportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AccountExportServiceImpl.class);
    private static final int MAX_FILE_NAME = 40;
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final UserRepository userRepository;
    private final StoryMarkRepository storyMarkRepository;
    private final DreamRepository dreamRepository;
    private final FollowRepository followRepository;
    private final NotificationRepository notificationRepository;
    private final DreamMeTooRepository meTooRepository;
    private final ReportRepository reportRepository;
    private final EmailRepository emailRepository;
    private final RememberMeTokenRepository rememberMeTokenRepository;
    private final PictureFiles pictureFiles;
    private final SiteConfiguration siteConfiguration;

    public AccountExportServiceImpl(UserRepository userRepository, StoryMarkRepository storyMarkRepository,
                                    DreamRepository dreamRepository, DreamMeTooRepository meTooRepository,
                                    FollowRepository followRepository, NotificationRepository notificationRepository,
                                    ReportRepository reportRepository, EmailRepository emailRepository,
                                    RememberMeTokenRepository rememberMeTokenRepository, PictureFiles pictureFiles,
                                    SiteConfiguration siteConfiguration) {
        this.userRepository = userRepository;
        this.storyMarkRepository = storyMarkRepository;
        this.dreamRepository = dreamRepository;
        this.followRepository = followRepository;
        this.notificationRepository = notificationRepository;
        this.meTooRepository = meTooRepository;
        this.reportRepository = reportRepository;
        this.emailRepository = emailRepository;
        this.rememberMeTokenRepository = rememberMeTokenRepository;
        this.pictureFiles = pictureFiles;
        this.siteConfiguration = siteConfiguration;
    }

    @Override
    @Transactional(readOnly = true)
    public Export export(UserDetails principal) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
        final String site = EmailUtils.siteUrl(this.siteConfiguration.getBaseUrl());

        final Map<String, Path> photos = new LinkedHashMap<>();

        final Map<String, Object> account = new LinkedHashMap<>();
        account.put("fullName", user.getFullName());
        account.put("email", user.getEmail());
        account.put("newEmailWaitingForConfirmation", user.getPendingEmail());
        account.put("newEmailAskedOn", text(user.getPendingEmailRequestedOn()));
        account.put("newPasswordAskedOn", text(user.getPasswordResetRequestedOn()));
        account.put("createdOn", text(user.getCreatedOn()));
        account.put("modifiedOn", text(user.getModifiedOn()));
        account.put("roles", user.getRoles().stream().map(role -> role.getName().name()).toList());
        account.put("about", user.getAbout());
        account.put("emailsAboutComments", user.isCommentEmails());
        final UserProfilePicture profilePicture = user.getProfilePicture();
        account.put("profilePicture", profilePicture == null ? null : this.photo(photos, PictureKind.PROFILE,
                profilePicture.getId(), profilePicture.getName(), site + "/media/profiles/"));
        account.put("keepMeSignedInLastUsedOn", this.rememberMeTokenRepository
                .findByUsernameIgnoreCaseOrderByLastUsedDesc(user.getEmail()).stream()
                .map(token -> text(token.getLastUsed())).toList());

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
            entry.put("photos", article.getPictures() == null ? List.of()
                    : article.getPictures().stream().map(picture -> this.photo(photos, site, picture)).toList());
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
            entry.put("photo", dream.getPicture() == null ? null : this.photo(photos, site, dream.getPicture()));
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

        final List<Map<String, Object>> reports = this.reportRepository.findByReporter_IdOrderByCreatedOnDesc(user.getId()).stream().map(report -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("about", reportedUrl(site, report));
            entry.put("reason", report.getReason().getLabel());
            entry.put("note", report.getNote());
            entry.put("createdOn", text(report.getCreatedOn()));
            return entry;
        }).toList();

        final List<Map<String, Object>> emails = this.emailRepository.findAllFor(user.getEmail()).stream().map(email -> {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("kind", email.isReceived() ? "message sent to us with your address" : "email we sent you");
            entry.put("subject", email.getEmailSubject());
            entry.put("text", email.getEmailContent());
            entry.put("on", text(email.isReceived() ? email.getReceivedOn() : email.getCreatedOn()));
            return entry;
        }).toList();

        final Map<String, Object> export = new LinkedHashMap<>();
        export.put("exportedOn", text(LocalDateTime.now()));
        export.put("site", site);
        export.put("note", "What " + site + " keeps about your account. It leaves out what would tell you about "
                + "other people: who follows you, and reports others made. Your password is stored only as a one-way "
                + "hash, so it isn't included either. Your photos, as you uploaded them, are in the folder photos. A photo "
                + "that is not there was no longer on our server.");
        export.put("account", account);
        export.put("articles", articles);
        export.put("comments", comments);
        export.put("dreams", dreams);
        export.put("dreamsYouShare", meToos);
        export.put("following", following);
        export.put("notifications", notifications);
        export.put("reportsYouMade", reports);
        export.put("emails", emails);
        export.put("savedStories", list(site, marks, StoryMarkKind.SAVED));
        export.put("wantToGo", list(site, marks, StoryMarkKind.WANT_TO_GO));

        return new Export(JSON.writeValueAsBytes(export), photos);
    }

    @Override
    public void writeZip(Export export, OutputStream output) throws IOException {

        // Closed only when all went well: closing would finish the zip, and one without all its photos would look whole.
        final ZipOutputStream zip = new ZipOutputStream(output);
        zip.putNextEntry(new ZipEntry("my-data.json"));
        zip.write(export.json());
        zip.closeEntry();

        // Photos are compressed already.
        zip.setLevel(Deflater.NO_COMPRESSION);
        for (Map.Entry<String, Path> photo : export.photos().entrySet()) {
            // Opened first: one deleted meanwhile is left out, without spoiling the rest.
            try (InputStream file = Files.newInputStream(photo.getValue())) {
                zip.putNextEntry(new ZipEntry(photo.getKey()));
                file.transferTo(zip);
                zip.closeEntry();
            } catch (NoSuchFileException e) {
                LOGGER.info("A photo was deleted while its owner downloaded their data");
            }
        }
        zip.close();
    }

    private Map<String, Object> photo(Map<String, Path> photos, String site, ArticlePicture picture) {
        final Map<String, Object> entry =
                this.photo(photos, PictureKind.ARTICLE, picture.getId(), picture.getName(), site + "/media/articles/");
        entry.put("description", picture.getDescription());
        return entry;
    }

    /** Describes a photo, and adds its file to those that go in the zip. */
    private Map<String, Object> photo(Map<String, Path> photos, PictureKind kind, Long id, String name, String url) {

        final String file = "photos/" + (kind == PictureKind.PROFILE ? "profile-" : "") + id + "-" + safe(name);
        final Optional<Path> original = this.pictureFiles.original(kind, id);
        original.ifPresent(path -> photos.put(file, path));

        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", name);
        entry.put("file", original.isPresent() ? file : null);
        entry.put("url", url + id);
        return entry;
    }

    /** The name comes from whoever uploaded the photo: only what every computer accepts in a file name, and its end, with the .jpg. */
    private static String safe(String name) {
        final String safe = name == null ? "" : name.replaceAll("[^\\p{L}\\p{M}\\p{N}._-]+", "-");
        final String end = safe.substring(Math.max(0, safe.length() - MAX_FILE_NAME));
        // The cut may have split a letter that takes two places; a zip can't hold half of one.
        final String whole = end.replaceAll("\\p{Cs}", "");
        return whole.isEmpty() ? "photo" : whole;
    }

    private static String reportedUrl(String site, Report report) {
        if (report.getArticle() != null) {
            return site + "/articles/single-article/" + report.getArticle().getId();
        }
        if (report.getComment() != null) {
            return site + "/comments/" + report.getComment().getId();
        }
        return report.getDream() == null ? null : site + "/dreams/" + report.getDream().getId();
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
