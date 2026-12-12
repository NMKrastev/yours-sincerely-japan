package com.yourssincerelyjapan.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.yourssincerelyjapan.model.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    // Readers don't see the comments of members whose posts are hidden (User.postsHidden), nor the replies to them.

    /** The comments that start a conversation, the newest first. */
    @Query("select c from Comment c left join c.user u "
            + "where c.article.id = :id and c.replyTo is null and (u is null or u.postsHidden = false) "
            + "order by c.createdOn desc, c.id desc")
    Page<Comment> findByArticle_IdOrderByCreatedOnDesc(Pageable pageable, @Param("id") Long id);

    /** The replies to these comments, the oldest first. */
    @Query("select c from Comment c left join c.user u "
            + "where c.replyTo.id in :ids and (u is null or u.postsHidden = false) order by c.createdOn, c.id")
    List<Comment> findReplies(@Param("ids") Collection<Long> ids);

    /** Every visible comment on a story, replies included. */
    @Query("select count(c) from Comment c left join c.user u left join c.replyTo p left join p.user pu "
            + "where c.article.id = :id and (u is null or u.postsHidden = false) and (pu is null or pu.postsHidden = false)")
    long countVisible(@Param("id") Long id);

    /** How many comments stand before this one in the story's list. */
    @Query("select count(c) from Comment c left join c.user u "
            + "where c.article.id = :articleId and c.replyTo is null and (u is null or u.postsHidden = false) "
            + "and (c.createdOn > :createdOn or (c.createdOn = :createdOn and c.id > :id))")
    long countNewer(@Param("articleId") Long articleId, @Param("createdOn") LocalDateTime createdOn, @Param("id") Long id);
}
