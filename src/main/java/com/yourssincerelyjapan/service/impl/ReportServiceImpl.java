package com.yourssincerelyjapan.service.impl;

import com.yourssincerelyjapan.utils.AfterCommit;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.ReportDTO;
import com.yourssincerelyjapan.model.dto.ReportedItemDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.Dream;
import com.yourssincerelyjapan.model.entity.Report;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.ReportedType;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.DreamRepository;
import com.yourssincerelyjapan.repository.ReportRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.CommentService;
import com.yourssincerelyjapan.service.DreamService;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReportService;
import com.yourssincerelyjapan.utils.FormText;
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
import static com.yourssincerelyjapan.constant.AppConstants.DREAM_WITH_ID_NOT_FOUND;

@Service
public class ReportServiceImpl implements ReportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportServiceImpl.class);

    private final ReportRepository reportRepository;
    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ArticleService articleService;
    private final CommentService commentService;
    private final DreamRepository dreamRepository;
    private final DreamService dreamService;
    private final EmailService emailService;

    public ReportServiceImpl(ReportRepository reportRepository, ArticleRepository articleRepository,
                             CommentRepository commentRepository, UserRepository userRepository,
                             ArticleService articleService, CommentService commentService,
                             DreamRepository dreamRepository, DreamService dreamService,
                             EmailService emailService) {

        this.reportRepository = reportRepository;
        this.articleRepository = articleRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.articleService = articleService;
        this.commentService = commentService;
        this.dreamRepository = dreamRepository;
        this.dreamService = dreamService;
        this.emailService = emailService;
    }

    @Override
    @Transactional(readOnly = true)
    public ReportedItemDTO findItem(ReportedType type, Long id) {

        // What readers can't see, they can't report either.
        final boolean hidden = isHidden(this.findWriter(type, id))
                || type == ReportedType.COMMENT && isHidden(this.findComment(id).getArticle().getUser());
        if (hidden) {
            throw new ResourceNotFoundException(String.format("Reported %s %d is hidden", type.word(), id));
        }

        return switch (type) {
            case STORY -> toItem(this.findArticle(id), List.of());
            case COMMENT -> toItem(this.findComment(id), List.of());
            case DREAM -> toItem(this.findDream(id), List.of());
        };
    }

    @Override
    @Transactional
    public void report(ReportedType type, Long id, ReportDTO report, UserDetails principal) {

        final User reporter = principal == null ? null
                : this.userRepository.findByEmail(principal.getUsername()).orElse(null);

        if (reporter != null && this.hasReported(type, id, reporter.getId())) {
            return;
        }

        final boolean first = !switch (type) {
            case STORY -> this.reportRepository.existsByArticle_Id(id);
            case COMMENT -> this.reportRepository.existsByComment_Id(id);
            case DREAM -> this.reportRepository.existsByDream_Id(id);
        };

        this.reportRepository.save(Report.builder()
                .article(type == ReportedType.STORY ? this.findArticle(id) : null)
                .comment(type == ReportedType.COMMENT ? this.findComment(id) : null)
                .dream(type == ReportedType.DREAM ? this.findDream(id) : null)
                .reporter(reporter)
                .reason(report.getReason())
                .note(report.getNote() == null || report.getNote().isBlank() ? null : report.getNote().trim())
                .createdOn(LocalDateTime.now())
                .build());

        if (first) {
            final String what = this.describe(type, id);
            AfterCommit.send(() -> this.emailService.sendReportNotice(what, report.getReason().getLabel()));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportedItemDTO> findReportedItems() {

        final Map<String, List<Report>> byItem = this.reportRepository.findAllByOrderByCreatedOnAsc()
                .stream()
                .collect(Collectors.groupingBy(
                        report -> report.getArticle() != null ? "story " + report.getArticle().getId()
                                : report.getComment() != null ? "comment " + report.getComment().getId()
                                : "dream " + report.getDream().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        return byItem.values()
                .stream()
                .map(reports -> {
                    final List<ReportedItemDTO.Entry> entries = reports.stream().map(ReportServiceImpl::toEntry).toList();
                    final Report any = reports.get(0);
                    return any.getArticle() != null ? toItem(any.getArticle(), entries)
                            : any.getComment() != null ? toItem(any.getComment(), entries)
                            : toItem(any.getDream(), entries);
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
    public void keep(ReportedType type, Long id) {

        switch (type) {
            case STORY -> this.reportRepository.deleteByArticle_Id(id);
            case COMMENT -> this.reportRepository.deleteByComment_Id(id);
            case DREAM -> this.reportRepository.deleteByDream_Id(id);
        }
        LOGGER.info("Reported {} {} was kept", type.word(), id);
    }

    @Override
    @Transactional
    public Long remove(ReportedType type, Long id, ReportReason reason, boolean tellWriter, UserDetails admin) {

        final User writer = this.findWriter(type, id);
        final String what = this.describe(type, id);

        // The reports go with it: see ON DELETE CASCADE in V10__reports.sql and V14__dreams.sql.
        switch (type) {
            case STORY -> this.articleService.deleteArticle(id, admin);
            case COMMENT -> this.commentService.deleteComment(id, admin);
            case DREAM -> this.dreamService.delete(id, admin);
        }
        LOGGER.info("Reported {} {} was removed: {}", type.word(), id, reason);

        if (tellWriter && writer != null) {
            final String name = writer.getFullName();
            final String email = writer.getEmail();
            AfterCommit.send(() -> this.emailService.sendRemovedNotice(name, email, what, reason.getLabel()));
        }

        return canBeBlocked(writer) ? writer.getId() : null;
    }

    private boolean hasReported(ReportedType type, Long id, Long reporterId) {

        return switch (type) {
            case STORY -> this.reportRepository.existsByArticle_IdAndReporter_Id(id, reporterId);
            case COMMENT -> this.reportRepository.existsByComment_IdAndReporter_Id(id, reporterId);
            case DREAM -> this.reportRepository.existsByDream_IdAndReporter_Id(id, reporterId);
        };
    }

    private User findWriter(ReportedType type, Long id) {

        return switch (type) {
            case STORY -> this.findArticle(id).getUser();
            case COMMENT -> this.findComment(id).getUser();
            case DREAM -> this.findDream(id).getUser();
        };
    }

    private Article findArticle(Long id) {

        return this.articleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, id)));
    }

    private Comment findComment(Long id) {

        return this.commentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(COMMENT_WITH_ID_NOT_FOUND, id)));
    }

    private Dream findDream(Long id) {

        return this.dreamRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(DREAM_WITH_ID_NOT_FOUND, id)));
    }

    /** For emails: 'story "Kyoto"', 'comment on "Kyoto"' or 'dream "See the snow monkeys"'. */
    private String describe(ReportedType type, Long id) {

        return switch (type) {
            case STORY -> String.format("story \"%s\"", this.findArticle(id).getTitle());
            case COMMENT -> String.format("comment on \"%s\"", this.findComment(id).getArticle().getTitle());
            case DREAM -> {
                final String words = this.findDream(id).getWords().replaceAll("\\s+", " ");
                yield String.format("dream \"%s\"", words.length() <= 60 ? words : FormText.start(words, 59) + "…");
            }
        };
    }

    private static ReportedItemDTO toItem(Article article, List<ReportedItemDTO.Entry> reports) {

        return new ReportedItemDTO(ReportedType.STORY, article.getId(), article.getId(), article.getTitle(), article.getContent(),
                nameOf(article.getUser()), canBeBlocked(article.getUser()) ? article.getUser().getId() : null, article.getCreatedOn(), reports);
    }

    private static ReportedItemDTO toItem(Comment comment, List<ReportedItemDTO.Entry> reports) {

        return new ReportedItemDTO(ReportedType.COMMENT, comment.getId(), comment.getArticle().getId(), comment.getArticle().getTitle(),
                comment.getCommentContent(), nameOf(comment.getUser()),
                canBeBlocked(comment.getUser()) ? comment.getUser().getId() : null, comment.getCreatedOn(), reports);
    }

    private static ReportedItemDTO toItem(Dream dream, List<ReportedItemDTO.Entry> reports) {

        return new ReportedItemDTO(ReportedType.DREAM, dream.getId(), null, null, dream.getWords(), nameOf(dream.getUser()),
                canBeBlocked(dream.getUser()) ? dream.getUser().getId() : null, dream.getCreatedOn(), reports);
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
