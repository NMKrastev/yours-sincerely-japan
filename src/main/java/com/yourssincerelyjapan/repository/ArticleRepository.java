package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.enums.Prefecture;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.Category;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ArticleRepository extends JpaRepository<Article, Long>, JpaSpecificationExecutor<Article> {

    /** For an edit: of two at the same moment, the second waits here and then sees what the first saved. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.id = :id")
    Optional<Article> findToEdit(@Param("id") Long id);

    Page<Article> findArticleByUserOrderByCreatedOnDesc(Pageable pageable, User user);

    Page<Article> findByUser_IdOrderByCreatedOnDesc(Long userId, Pageable pageable);

    // The lists readers see leave out the stories of members whose posts are hidden (User.postsHidden).

    @Query("select a from Article a join a.categories c left join a.user u "
            + "where c = :category and (u is null or u.postsHidden = false) order by a.createdOn desc")
    Page<Article> findArticleByCategoriesOrderByCreatedOnDesc(Pageable pageable, @Param("category") Category category);

    @Query("select a from Article a left join a.user u where a.place = :place and (u is null or u.postsHidden = false) "
            + "order by a.createdOn desc, a.id desc")
    Page<Article> findByPlace(@Param("place") Prefecture place, Pageable pageable);

    @Query("select a from Article a join a.tags t left join a.user u where t = :tag and (u is null or u.postsHidden = false) "
            + "order by a.createdOn desc, a.id desc")
    Page<Article> findByTag(@Param("tag") String tag, Pageable pageable);

    /** The oldest first. */
    @Query("select a.place as place, a.id as id, a.title as title, a.createdOn as createdOn from Article a "
            + "where a.user.id = :userId and a.place is not null order by a.createdOn, a.id")
    List<PlacedStory> findPlacedStories(@Param("userId") Long userId);

    @Query("select a.place as place, count(a) as stories from Article a left join a.user u "
            + "where a.place is not null and (u is null or u.postsHidden = false) group by a.place")
    List<PlaceCount> countByPlace();

    /** The most used first. */
    @Query("select t as tag, count(a) as stories from Article a join a.tags t left join a.user u "
            + "where u is null or u.postsHidden = false group by t order by count(a) desc, t")
    List<TagCount> countByTag();

    /** For the sitemap, the newest first. */
    @Query("select a.id as id, a.createdOn as createdOn, a.modifiedOn as modifiedOn from Article a left join a.user u "
            + "where u is null or u.postsHidden = false order by a.createdOn desc, a.id desc")
    List<StoryDates> findStoryDates();

    @Query("select distinct c.name from Article a join a.categories c left join a.user u "
            + "where u is null or u.postsHidden = false")
    List<CategoryEnum> findCategoriesWithStories();

    interface StoryDates {

        Long getId();

        LocalDateTime getCreatedOn();

        LocalDateTime getModifiedOn();
    }

    interface PlacedStory {

        Prefecture getPlace();

        Long getId();

        String getTitle();

        LocalDateTime getCreatedOn();
    }

    interface PlaceCount {

        Prefecture getPlace();

        long getStories();
    }

    interface TagCount {

        String getTag();

        long getStories();
    }

    void deleteByUserId(Long id);

    /** Only the titles, for choosing one of your own stories. */
    @Query("select a.id as id, a.title as title from Article a where a.user.email = :email order by a.createdOn desc")
    List<StoryTitle> findTitles(@Param("email") String email);

    interface StoryTitle {

        Long getId();

        String getTitle();
    }

    @Query("select a from Article a left join a.user u where u is null or u.postsHidden = false "
            + "order by a.createdOn desc limit 6")
    List<Article> findTop6ByOrderByCreatedOnDesc();

    /** For the RSS feed. */
    @Query("select a from Article a left join a.user u where u is null or u.postsHidden = false "
            + "order by a.createdOn desc, a.id desc limit 20")
    List<Article> findTop20ByOrderByCreatedOnDesc();

    @Query("select a from Article a join a.categories c left join a.user u "
            + "where c = :category and (u is null or u.postsHidden = false) order by a.createdOn desc limit 10")
    List<Article> findTop10ByCategoriesOrderByCreatedOnDesc(@Param("category") Category category);

    /** The newest stories in the category, without the given ones (at least one id). */
    @Query("select a from Article a left join a.user u where :category member of a.categories and a.id not in :leftOut "
            + "and (u is null or u.postsHidden = false) order by a.createdOn desc")
    List<Article> findNewestInCategory(@Param("category") Category category,
                                       @Param("leftOut") Collection<Long> leftOut, Limit limit);

    /** The newest stories of all, without the given ones (at least one id). */
    @Query("select a from Article a left join a.user u where a.id not in :leftOut "
            + "and (u is null or u.postsHidden = false) order by a.createdOn desc")
    List<Article> findNewest(@Param("leftOut") Collection<Long> leftOut, Limit limit);

    /** The three newest stories in any of these categories; a story in two of them comes once. */
    @Query("select a from Article a left join a.user u where (u is null or u.postsHidden = false) "
            + "and exists (select c.id from Article b join b.categories c where b = a and c.name in :categories) "
            + "order by a.createdOn desc limit 3")
    List<Article> findNewestInCategories(@Param("categories") Collection<CategoryEnum> categories);

    @Query("select count(a) > 0 from Article a join a.pictures p where p.id = :pictureId and a.user.postsHidden = true")
    boolean isPictureHidden(@Param("pictureId") Long pictureId);

}
