package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.Email;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface EmailRepository extends JpaRepository<Email, Long> {

    /** The saved copies of emails the site sent to this address, and of messages received from it. */
    @Query("SELECT e FROM Email e WHERE (e.sent = true AND LOWER(e.emailTo) = LOWER(:address)) "
            + "OR (e.received = true AND LOWER(e.emailFrom) = LOWER(:address)) ORDER BY e.id DESC")
    List<Email> findAllFor(@Param("address") String address);

    /** Contact messages that haven't reached the site's inbox. */
    List<Email> findTop20ByWaitingTrueAndReceivedOnBetweenOrderByIdDesc(LocalDateTime from, LocalDateTime to);

    /** Does nothing if the message was deleted in the meantime. */
    @Modifying
    @Transactional
    @Query("UPDATE Email e SET e.waiting = false WHERE e.id = :id")
    void markPassedOn(@Param("id") Long id);

    /** Contact messages that have been waiting since before {@code to}. */
    long countByWaitingTrueAndReceivedOnBetween(LocalDateTime from, LocalDateTime to);

    /** Somebody changed their address: their messages that still wait must arrive, and the answer must reach them. */
    @Modifying
    @Query("UPDATE Email e SET e.emailFrom = :newAddress WHERE e.waiting = true AND LOWER(e.emailFrom) = LOWER(:oldAddress)")
    void moveWaitingMessages(@Param("oldAddress") String oldAddress, @Param("newAddress") String newAddress);

    /**
     * Removes the saved copies of emails sent to or received from this address. On account deletion also a message
     * that still waits: they asked for everything to go.
     */
    @Modifying
    @Query("DELETE FROM Email e WHERE (e.sent = true AND LOWER(e.emailTo) = LOWER(:address)) OR LOWER(e.emailFrom) = LOWER(:address)")
    int deleteAllFor(@Param("address") String address);

    /** Removes the saved copies of emails the site sent to this address, but not messages received from it. */
    @Modifying
    @Query("DELETE FROM Email e WHERE e.sent = true AND LOWER(e.emailTo) = LOWER(:address)")
    int deleteSentTo(@Param("address") String address);

    /** Removes saved copies older than the given time (sent or received). */
    @Modifying
    @Query("DELETE FROM Email e WHERE COALESCE(e.createdOn, e.receivedOn) < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);

}
