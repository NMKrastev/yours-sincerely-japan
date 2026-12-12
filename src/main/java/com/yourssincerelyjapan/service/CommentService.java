package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.dto.CommentDTO;
import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.model.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

public interface CommentService {

    /** Conversations on one page of a story's comments. */
    int COMMENTS_PER_PAGE = 5;

    boolean createComment(CommentDTO commentDTO, Long articleId, UserDetails principal);

    /** Answers a comment. Answering a reply joins the same conversation. Returns the reply's id. */
    Long reply(Long commentId, String content, UserDetails principal);

    /** The story's conversations, the newest first, with their replies. */
    Page<GetCommentDTO> getArticleComments(Pageable pageable, Long id);

    /** Every comment readers can see on a story, replies included. */
    long countArticleComments(Long articleId);

    /** Where a comment stands: the address of its story, at the right page of comments. */
    String findLink(Long commentId, UserDetails principal);

    void deleteCommentsFromDeletedArticle(List<Comment> comments);

    Long editComment(Long id, String commentContent, UserDetails principal);

    Long deleteComment(Long id, UserDetails principal);
}
