package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.entity.UserAccountConfirmation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ConfirmationRepository extends JpaRepository<UserAccountConfirmation, Long> {

    UserAccountConfirmation findByToken(String token);

    Optional<UserAccountConfirmation> findByUser(User user);

    @Query("SELECT c.user.id FROM UserAccountConfirmation c WHERE c.createdOn < :before")
    List<Long> findUserIdsSentBefore(@Param("before") LocalDateTime before);

    @Modifying
    @Query("DELETE FROM UserAccountConfirmation c WHERE c.user.id = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
