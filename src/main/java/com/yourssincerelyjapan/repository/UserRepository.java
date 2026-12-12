package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByEmail(String email);

    Optional<User> findByPendingEmailToken(String pendingEmailToken);

    Optional<User> findByPasswordResetTokenHash(String passwordResetTokenHash);
}
