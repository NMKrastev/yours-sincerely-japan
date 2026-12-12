package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.NewsData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Repository
public interface NewsDataRepository extends JpaRepository<NewsData, Long> {

    List<NewsData> findTop10ByOrderByCreatedOnDesc();

    /**
     * Which of these newsdata.io article ids are already saved, in one query.
     */
    @Query("SELECT n.fetchArticleId FROM NewsData n WHERE n.fetchArticleId IN :ids")
    Set<String> findExistingFetchArticleIds(@Param("ids") Collection<String> ids);

    @Modifying
    @Transactional
    @Query("DELETE FROM NewsData n WHERE n.createdOn < :cutoff")
    int deleteByCreatedOnBefore(@Param("cutoff") LocalDateTime cutoff);
}
