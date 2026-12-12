package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfilePictureRepository extends JpaRepository<UserProfilePicture, Long> {

    /** Pictures saved before they were stored on disk: still only in the database. */
    @Query("SELECT p.id FROM UserProfilePicture p WHERE p.storedOnDisk = false AND p.imageDataBase64 IS NOT NULL")
    List<Long> findIdsNotOnDisk();
}
