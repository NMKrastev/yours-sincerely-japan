package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Email;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface EmailRepository extends JpaRepository<Email, Long> {

    /** Removes the saved copies of emails sent to or received from this address (on account deletion). */
    @Modifying
    @Query("DELETE FROM Email e WHERE LOWER(e.emailTo) = LOWER(:address) OR LOWER(e.emailFrom) = LOWER(:address)")
    int deleteAllFor(@Param("address") String address);

    /** Removes the saved copies of emails the site sent to this address, but not messages received from it. */
    @Modifying
    @Query("DELETE FROM Email e WHERE e.sent = true AND LOWER(e.emailTo) = LOWER(:address)")
    int deleteSentTo(@Param("address") String address);

    /** Removes saved copies older than the given time (sent or received). */
    @Modifying
    @Query("DELETE FROM Email e WHERE COALESCE(e.createdOn, e.receivedOn) < :before")
    int deleteOlderThan(@Param("before") java.time.LocalDateTime before);

}
