package com.yourssincerelyjapan.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ArticleRepository extends JpaRepository<Article, Long> {

    Page<Article> findArticleByUserOrderByCreatedOnDesc(Pageable pageable, User user);

    // The lists readers see leave out the stories of members whose posts are hidden (User.postsHidden).

    @Query("select a from Article a join a.categories c left join a.user u "
            + "where c = :category and (u is null or u.postsHidden = false) order by a.createdOn desc")
    Page<Article> findArticleByCategoriesOrderByCreatedOnDesc(Pageable pageable, @Param("category") Category category);

    void deleteByUserId(Long id);

    List<Article> findAllByUser(User user);

    @Query("select a from Article a left join a.user u where u is null or u.postsHidden = false "
            + "order by a.createdOn desc limit 6")
    List<Article> findTop6ByOrderByCreatedOnDesc();

    @Query("select a from Article a join a.categories c left join a.user u "
            + "where c = :category and (u is null or u.postsHidden = false) order by a.createdOn desc limit 10")
    List<Article> findTop10ByCategoriesOrderByCreatedOnDesc(@Param("category") Category category);

    @Query("select count(a) > 0 from Article a join a.pictures p where p.id = :pictureId and a.user.postsHidden = true")
    boolean isPictureHidden(@Param("pictureId") Long pictureId);

}
