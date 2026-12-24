package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByEmail(String email);

    boolean existsByRolesName(UserRoleEnum role);

    /** Whether an admin other than this one can sign in. */
    @Query("select count(u) > 0 from User u join u.roles r where r.name = :admin and u.id <> :id "
            + "and u.enabled = true and u.blockedOn is null")
    boolean existsAnotherWorking(@Param("admin") UserRoleEnum admin, @Param("id") Long id);

    Optional<User> findByPendingEmailToken(String pendingEmailToken);

    Optional<User> findByPasswordResetTokenHash(String passwordResetTokenHash);

    /** Whether their name already stands somewhere on the site: on a story, a comment, a dream or a "Me too". */
    @Query("select exists (select a.id from Article a where a.user.id = :id) "
            + "or exists (select c.id from Comment c where c.user.id = :id) "
            + "or exists (select d.id from Dream d where d.user.id = :id) "
            + "or exists (select m.id from DreamMeToo m where m.user.id = :id) from User u where u.id = :id")
    boolean hasPosted(@Param("id") Long id);

    @Modifying
    @Query("UPDATE User u SET u.pendingEmail = NULL, u.pendingEmailToken = NULL, u.pendingEmailRequestedOn = NULL "
            + "WHERE u.pendingEmailRequestedOn < :before")
    int clearEmailChangesRequestedBefore(@Param("before") java.time.LocalDateTime before);

    @Modifying
    @Query("UPDATE User u SET u.passwordResetTokenHash = NULL, u.passwordResetRequestedOn = NULL "
            + "WHERE u.passwordResetRequestedOn < :before")
    int clearPasswordResetsRequestedBefore(@Param("before") java.time.LocalDateTime before);
}
