package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.RememberMeToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RememberMeTokenRepository extends JpaRepository<RememberMeToken, String> {

    @Modifying
    @Query("DELETE FROM RememberMeToken t WHERE LOWER(t.username) = LOWER(:username)")
    int deleteByUsername(@Param("username") String username);

    @Modifying
    @Query("DELETE FROM RememberMeToken t WHERE t.lastUsed < :before")
    int deleteUnusedSince(@Param("before") java.time.LocalDateTime before);

    long countByUsernameIgnoreCase(String username);

    List<RememberMeToken> findByUsernameIgnoreCaseOrderByLastUsedDesc(String username);
}
