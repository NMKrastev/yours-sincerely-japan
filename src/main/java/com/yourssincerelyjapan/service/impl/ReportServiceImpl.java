package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.ReportDTO;
import com.yourssincerelyjapan.model.dto.ReportedItemDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Report;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.ReportRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.CommentService;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.yourssincerelyjapan.constant.AppConstants.ARTICLE_WITH_ID_NOT_FOUND;
import static com.yourssincerelyjapan.constant.AppConstants.COMMENT_WITH_ID_NOT_FOUND;

@Service
public class ReportServiceImpl implements ReportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportServiceImpl.class);

    private final ReportRepository reportRepository;
    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ArticleService articleService;
    private final CommentService commentService;
    private final EmailService emailService;

    public ReportServiceImpl(ReportRepository reportRepository, ArticleRepository articleRepository,
                             CommentRepository commentRepository, UserRepository userRepository,
                             ArticleService articleService, CommentService commentService,
                             EmailService emailService) {

        this.reportRepository = reportRepository;
        this.articleRepository = articleRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.articleService = articleService;
        this.commentService = commentService;
        this.emailService = emailService;
    }

    @Override
    @Transactional(readOnly = true)
    public ReportedItemDTO findItem(boolean story, Long id) {

        // What readers can't see, they can't report either.
        final ReportedItemDTO item = story ? toItem(this.findArticle(id), List.of()) : toItem(this.findComment(id), List.of());
        final User writer = story ? this.findArticle(id).getUser() : this.findComment(id).getUser();
        final User storyWriter = this.findArticle(item.storyId()).getUser();
        if (isHidden(writer) || isHidden(storyWriter)) {
            throw new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, item.storyId()));
        }
        return item;
    }

    @Override
    @Transactional
    public void report(boolean story, Long id, ReportDTO report, UserDetails principal) {

        final Article article = story ? this.findArticle(id) : null;
        final Comment comment = story ? null : this.findComment(id);
        final User reporter = principal == null ? null
                : this.userRepository.findByEmail(principal.getUsername()).orElse(null);

        if (reporter != null && (story
                ? this.reportRepository.existsByArticle_IdAndReporter_Id(id, reporter.getId())
                : this.reportRepository.existsByComment_IdAndReporter_Id(id, reporter.getId()))) {
            return;
        }

        final boolean first = !(story
                ? this.reportRepository.existsByArticle_Id(id)
                : this.reportRepository.existsByComment_Id(id));

        this.reportRepository.save(Report.builder()
                .article(article)
                .comment(comment)
                .reporter(reporter)
                .reason(report.getReason())
                .note(report.getNote() == null || report.getNote().isBlank() ? null : report.getNote().trim())
                .createdOn(LocalDateTime.now())
                .build());

        if (first) {
            this.emailService.sendReportNotice(
                    describe(story, story ? article.getTitle() : comment.getArticle().getTitle()),
                    report.getReason().getLabel());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportedItemDTO> findReportedItems() {

        final Map<String, List<Report>> byItem = this.reportRepository.findAllByOrderByCreatedOnAsc()
                .stream()
                .collect(Collectors.groupingBy(
                        report -> report.getArticle() != null
                                ? "story " + report.getArticle().getId()
                                : "comment " + report.getComment().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        return byItem.values()
                .stream()
                .map(reports -> {
                    final List<ReportedItemDTO.Entry> entries = reports.stream().map(ReportServiceImpl::toEntry).toList();
                    final Report any = reports.get(0);
                    return any.getArticle() != null
                            ? toItem(any.getArticle(), entries)
                            : toItem(any.getComment(), entries);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countReportedItems() {

        return this.reportRepository.countReportedItems();
    }

    @Override
    @Transactional
    public void keep(boolean story, Long id) {

        if (story) {
            this.reportRepository.deleteByArticle_Id(id);
        } else {
            this.reportRepository.deleteByComment_Id(id);
        }
        LOGGER.info("Reported {} {} was kept", story ? "story" : "comment", id);
    }

    @Override
    @Transactional
    public Long remove(boolean story, Long id, ReportReason reason, boolean tellWriter, UserDetails admin) {

        final User writer = story ? this.findArticle(id).getUser() : this.findComment(id).getUser();
        final String what = describe(story, story ? this.findArticle(id).getTitle() : this.findComment(id).getArticle().getTitle());

        // The reports go with it: see ON DELETE CASCADE in V10__reports.sql.
        if (story) {
            this.articleService.deleteArticle(id, admin);
        } else {
            this.commentService.deleteComment(id, admin);
        }
        LOGGER.info("Reported {} {} was removed: {}", story ? "story" : "comment", id, reason);

        if (tellWriter && writer != null) {
            this.emailService.sendRemovedNotice(writer.getFullName(), writer.getEmail(), what, reason.getLabel());
        }

        return canBeBlocked(writer) ? writer.getId() : null;
    }

    private Article findArticle(Long id) {

        return this.articleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));
    }

    private Comment findComment(Long id) {

        return this.commentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(COMMENT_WITH_ID_NOT_FOUND, id)));
    }

    /** For emails: 'story "Kyoto"' or 'comment on "Kyoto"'. */
    private static String describe(boolean story, String storyTitle) {

        return String.format(story ? "story \"%s\"" : "comment on \"%s\"", storyTitle);
    }

    private static ReportedItemDTO toItem(Article article, List<ReportedItemDTO.Entry> reports) {

        return new ReportedItemDTO(true, article.getId(), article.getId(), article.getTitle(), article.getContent(),
                nameOf(article.getUser()), canBeBlocked(article.getUser()) ? article.getUser().getId() : null, article.getCreatedOn(), reports);
    }

    private static ReportedItemDTO toItem(Comment comment, List<ReportedItemDTO.Entry> reports) {

        return new ReportedItemDTO(false, comment.getId(), comment.getArticle().getId(), comment.getArticle().getTitle(),
                comment.getCommentContent(), nameOf(comment.getUser()),
                canBeBlocked(comment.getUser()) ? comment.getUser().getId() : null, comment.getCreatedOn(), reports);
    }

    private static ReportedItemDTO.Entry toEntry(Report report) {

        return new ReportedItemDTO.Entry(report.getReason(), report.getNote(), nameOf(report.getReporter()), report.getCreatedOn());
    }

    private static boolean isHidden(User user) {

        return user != null && user.isPostsHidden();
    }

    private static boolean canBeBlocked(User user) {

        return user != null && !user.isBlocked()
                && user.getRoles().stream().noneMatch(role -> role.getName() == UserRoleEnum.ADMIN);
    }

    private static String nameOf(User user) {

        return user == null ? null : user.getFullName();
    }
}
