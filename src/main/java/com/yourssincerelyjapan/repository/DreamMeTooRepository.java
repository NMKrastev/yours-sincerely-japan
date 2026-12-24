package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.DreamMeToo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface DreamMeTooRepository extends JpaRepository<DreamMeToo, Long> {

    /** Without members whose posts are hidden (User.postsHidden). */
    @Query("select m from DreamMeToo m join fetch m.user u where m.dream.id in :dreamIds and u.postsHidden = false "
            + "order by m.createdOn, m.id")
    List<DreamMeToo> findVisible(@Param("dreamIds") Collection<Long> dreamIds);

    List<DreamMeToo> findByUser_IdOrderByCreatedOnDesc(Long userId);

    boolean existsByDream_IdAndUser_Id(Long dreamId, Long userId);

    // One DELETE: reading the row first and then deleting it fails when a second click has just deleted it.
    @Modifying
    @Query("delete from DreamMeToo m where m.dream.id = :dreamId and m.user.id = :userId")
    void deleteByDream_IdAndUser_Id(@Param("dreamId") Long dreamId, @Param("userId") Long userId);
}
