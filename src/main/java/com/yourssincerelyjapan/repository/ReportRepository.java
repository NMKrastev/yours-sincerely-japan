package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findAllByOrderByCreatedOnAsc();

    boolean existsByArticle_Id(Long articleId);

    boolean existsByComment_Id(Long commentId);

    boolean existsByArticle_IdAndReporter_Id(Long articleId, Long reporterId);

    boolean existsByComment_IdAndReporter_Id(Long commentId, Long reporterId);

    void deleteByArticle_Id(Long articleId);

    void deleteByComment_Id(Long commentId);

    @Query("select count(distinct r.article.id) + count(distinct r.comment.id) from Report r")
    long countReportedItems();
}
