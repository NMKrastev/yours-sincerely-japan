package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Dream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DreamRepository extends JpaRepository<Dream, Long> {

    /** Without the dreams of members whose posts are hidden (User.postsHidden). */
    @Query(value = "select d from Dream d join fetch d.user u where u.postsHidden = false order by d.createdOn desc, d.id desc",
            countQuery = "select count(d) from Dream d where d.user.postsHidden = false")
    Page<Dream> findVisible(Pageable pageable);

    List<Dream> findByUser_IdOrderByCreatedOnDesc(Long userId);

    List<Dream> findTop6ByUser_IdOrderByCreatedOnDesc(Long userId);

    @Query("select count(d) > 0 from Dream d where d.picture.id = :pictureId and d.user.postsHidden = true")
    boolean isPictureHidden(@Param("pictureId") Long pictureId);
}
