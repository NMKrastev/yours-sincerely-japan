package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.ArticlePicture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ArticlePictureRepository extends JpaRepository<ArticlePicture, Long> {

    /** Pictures saved before they were stored on disk: still only in the database. */
    @Query("SELECT p.id FROM ArticlePicture p WHERE p.storedOnDisk = false AND p.imageData IS NOT NULL")
    List<Long> findIdsNotOnDisk();
}
