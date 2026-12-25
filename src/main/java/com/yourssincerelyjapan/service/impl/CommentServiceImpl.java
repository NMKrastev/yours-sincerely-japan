package com.yourssincerelyjapan.service.impl;

import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.service.NotificationService;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.CommentDTO;
import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Comment;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.mapper.CommentMapper;
import com.yourssincerelyjapan.repository.ArticleRepository;
import com.yourssincerelyjapan.repository.CommentRepository;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.service.CommentService;
import com.yourssincerelyjapan.utils.SecurityUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static com.yourssincerelyjapan.constant.AppConstants.*;

@Service
public class CommentServiceImpl implements CommentService {

    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ArticleRepository articleRepository;
    private final CommentMapper commentMapper;
    private final NotificationService notificationService;

    public CommentServiceImpl(CommentRepository commentRepository, UserRepository userRepository,
                              ArticleRepository articleRepository, CommentMapper commentMapper,
                              NotificationService notificationService) {

        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.articleRepository = articleRepository;
        this.commentMapper = commentMapper;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional
    public boolean createComment(CommentDTO commentDTO, Long articleId, UserDetails principal) {

        final Comment comment = this.commentMapper.commentDtoToComment(commentDTO);

        final User user = this.userRepository
                .findByEmail(principal.getUsername())
                .orElseThrow(() -> new IllegalArgumentException(String.format(USER_WITH_EMAIL_NOT_FOUND, principal.getUsername())));

        final Article article = this.articleRepository
                .findById(articleId)
                .filter(found -> SecurityUtils.isAdmin(principal) || !isHidden(found.getUser()))
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ARTICLE_WITH_ID_NOT_FOUND, articleId)));

        comment.setUser(user);
        comment.setArticle(article);
        comment.setCreatedOn(LocalDateTime.now());

        this.commentRepository.save(comment);
        this.notificationService.commented(comment, List.of());

        return true;
    }

    @Override
    @Transactional
    public Long reply(Long commentId, String content, UserDetails principal) {

        final User user = this.userRepository.findByEmail(principal.getUsername()).orElseThrow();
        final Comment answered = this.findVisible(commentId, principal);
        final Comment start = answered.getReplyTo() == null ? answered : answered.getReplyTo();

        final List<User> conversation = new ArrayList<>();
        conversation.add(start.getUser());
        this.commentRepository.findReplies(List.of(start.getId())).forEach(reply -> conversation.add(reply.getUser()));
        conversation.removeIf(Objects::isNull);

        final Comment reply = this.commentRepository.save(Comment.builder()
                .commentContent(content)
                .user(user)
                .article(start.getArticle())
                .replyTo(start)
                .createdOn(LocalDateTime.now())
                .build());
        this.notificationService.commented(reply, conversation);

        return reply.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public long countArticleComments(Long articleId) {

        return this.commentRepository.countVisible(articleId);
    }

    @Override
    @Transactional(readOnly = true)
    public String findLink(Long commentId, UserDetails principal) {

        final Comment comment = this.findVisible(commentId, principal);
        final Comment start = comment.getReplyTo() == null ? comment : comment.getReplyTo();
        final long before = this.commentRepository.countNewer(start.getArticle().getId(), start.getCreatedOn(), start.getId());

        return String.format("/articles/single-article/%d?page=%d#comment-%d",
                start.getArticle().getId(), before / COMMENTS_PER_PAGE, commentId);
    }

    /** What readers can't see, they can't open or answer either. */
    private Comment findVisible(Long id, UserDetails principal) {

        return this.commentRepository.findById(id)
                .filter(comment -> SecurityUtils.isAdmin(principal)
                        || !isHidden(comment.getUser()) && !isHidden(comment.getArticle().getUser())
                        && (comment.getReplyTo() == null || !isHidden(comment.getReplyTo().getUser())))
                .orElseThrow(() -> new ResourceNotFoundException(String.format(COMMENT_WITH_ID_NOT_FOUND, id)));
    }

    private static boolean isHidden(User user) {

        return user != null && user.isPostsHidden();
    }

    @Override
    public Page<GetCommentDTO> getArticleComments(Pageable pageable, Long id) {

        final Page<Comment> comments = this.commentRepository
                .findByArticle_IdOrderByCreatedOnDesc(pageable, id);

        final List<GetCommentDTO> articleComments = comments
                .getContent()
                .stream()
                .map(this.commentMapper::commentToGetCommentDto)
                .toList();

        final Map<Long, GetCommentDTO> byId = new HashMap<>();
        articleComments.forEach(comment -> byId.put(comment.getId(), comment));
        if (!byId.isEmpty()) {
            this.commentRepository.findReplies(byId.keySet()).forEach(reply ->
                    byId.get(reply.getReplyTo().getId()).getReplies().add(this.commentMapper.commentToGetCommentDto(reply)));
        }

        return new PageImpl<>(articleComments, pageable, comments.getTotalElements());
    }

    @Override
    public void deleteCommentsFromDeletedArticle(List<Comment> comments) {

        comments.forEach(c -> c.setArticle(null));
        comments.forEach(c -> c.setUser(null));

        this.commentRepository.saveAll(comments);

        this.commentRepository.deleteAll(comments.stream().sorted(Comment.REPLIES_FIRST).toList());
    }

    @Override
    public Long editComment(Long id, String commentContent, UserDetails principal) {

        final Comment comment = this.commentRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(COMMENT_WITH_ID_NOT_FOUND, id)));

        if (!SecurityUtils.isOwnerOrAdmin(comment.getUser(), principal)) {
            throw new AccessDeniedException(COMMENT_EDIT_NOT_ALLOWED);
        }

        final Long articleId = comment.getArticle().getId();

        if (FormText.isEmpty(commentContent)) {
            return articleId;
        }

        comment.setCommentContent(commentContent);
        comment.setModifiedOn(LocalDateTime.now());

        this.commentRepository.save(comment);

        return articleId;
    }

    @Override
    @Transactional
    public Long deleteComment(Long id, UserDetails principal) throws IllegalArgumentException {

        final Comment comment = this.commentRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(COMMENT_WITH_ID_NOT_FOUND, id)));

        if (!SecurityUtils.isOwnerOrAdmin(comment.getUser(), principal)) {
            throw new AccessDeniedException(COMMENT_DELETE_NOT_ALLOWED);
        }

        final Long articleId = comment.getArticle().getId();

        comment.setUser(null);
        comment.setArticle(null);

        this.commentRepository.delete(comment);

        return articleId;
    }
}
