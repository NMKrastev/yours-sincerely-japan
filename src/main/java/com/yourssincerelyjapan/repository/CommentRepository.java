package com.yourssincerelyjapan.repository;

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

    /** Without the comments of members whose posts are hidden (User.postsHidden). */
    @Query("select c from Comment c left join c.user u "
            + "where c.article.id = :id and (u is null or u.postsHidden = false) order by c.createdOn desc")
    Page<Comment> findByArticle_IdOrderByCreatedOnDesc(Pageable pageable, @Param("id") Long id);
}
