package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Notification;
import com.yourssincerelyjapan.model.enums.NotificationKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // Without what readers can't see: anything by, or under the posts of, members whose posts are hidden (User.postsHidden).
    String VISIBLE = " from Notification n join n.actor a left join n.comment c left join c.article s left join s.user w "
            + "left join c.replyTo p left join p.user pu where n.user.email = :email and a.postsHidden = false "
            + "and (w is null or w.postsHidden = false) and (pu is null or pu.postsHidden = false)";

    @Query(value = "select n" + VISIBLE + " order by n.createdOn desc, n.id desc", countQuery = "select count(n)" + VISIBLE)
    Page<Notification> findVisible(@Param("email") String email, Pageable pageable);

    @Query("select count(n)" + VISIBLE + " and n.readOn is null")
    long countUnread(@Param("email") String email);

    @Modifying
    @Query("update Notification n set n.readOn = :now where n.readOn is null and n.user.id = :userId and n.id in :ids")
    void markRead(@Param("userId") Long userId, @Param("ids") List<Long> ids, @Param("now") LocalDateTime now);

    List<Notification> findByUser_IdOrderByCreatedOnDesc(Long userId);

    // One DELETE: reading the row first and then deleting it fails when a second click has just deleted it.
    @Modifying
    @Query("delete from Notification n where n.kind = :kind and n.actor.id = :actorId and n.dream.id = :dreamId")
    void deleteByKindAndActor_IdAndDream_Id(@Param("kind") NotificationKind kind, @Param("actorId") Long actorId,
                                            @Param("dreamId") Long dreamId);

    // One DELETE: reading the row first and then deleting it fails when a second click has just deleted it.
    @Modifying
    @Query("delete from Notification n where n.kind = :kind and n.actor.id = :actorId and n.user.id = :userId")
    void deleteByKindAndActor_IdAndUser_Id(@Param("kind") NotificationKind kind, @Param("actorId") Long actorId,
                                           @Param("userId") Long userId);

    @Modifying
    @Query("delete from Notification n where n.createdOn < :limit")
    int deleteOlderThan(@Param("limit") LocalDateTime limit);
}
