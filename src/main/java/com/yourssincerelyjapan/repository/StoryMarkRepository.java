package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.StoryMark;
import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StoryMarkRepository extends JpaRepository<StoryMark, Long> {

    List<StoryMark> findByUser_EmailAndArticle_Id(String email, Long articleId);

    List<StoryMark> findByUser_IdOrderByCreatedOnDesc(Long userId);

    boolean existsByUser_IdAndArticle_IdAndKind(Long userId, Long articleId, StoryMarkKind kind);

    // One DELETE: reading the row first and then deleting it fails when a second click has just deleted it.
    @Modifying
    @Query("delete from StoryMark m where m.user.id = :userId and m.article.id = :articleId and m.kind = :kind")
    void deleteByUser_IdAndArticle_IdAndKind(@Param("userId") Long userId, @Param("articleId") Long articleId,
                                             @Param("kind") StoryMarkKind kind);

    long countByArticle_IdAndKind(Long articleId, StoryMarkKind kind);

    /** Last added first, without the stories of members whose posts are hidden (User.postsHidden). */
    @Query(value = "select a from StoryMark m join m.article a left join a.user u "
            + "where m.user.email = :email and m.kind = :kind and (u is null or u.postsHidden = false) "
            + "order by m.createdOn desc, m.id desc",
            countQuery = "select count(m) from StoryMark m join m.article a left join a.user u "
                    + "where m.user.email = :email and m.kind = :kind and (u is null or u.postsHidden = false)")
    Page<Article> findStories(@Param("email") String email, @Param("kind") StoryMarkKind kind, Pageable pageable);
}
