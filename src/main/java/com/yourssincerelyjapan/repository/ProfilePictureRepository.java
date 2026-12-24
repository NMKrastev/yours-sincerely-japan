package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.entity.UserProfilePicture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProfilePictureRepository extends JpaRepository<UserProfilePicture, Long> {

    /**
     * Whether anyone may see this picture: its member is on the site, and an admin didn't hide their posts. Somebody
     * who never confirmed their sign-up isn't, unless their name already stands somewhere (switched off later).
     */
    @Query("select count(u) > 0 from User u where u.profilePicture.id = :pictureId and u.postsHidden = false "
            + "and (u.enabled = true "
            + "or exists (select a.id from Article a where a.user = u) "
            + "or exists (select c.id from Comment c where c.user = u) "
            + "or exists (select d.id from Dream d where d.user = u) "
            + "or exists (select m.id from DreamMeToo m where m.user = u))")
    boolean isPublic(@Param("pictureId") Long pictureId);
}
