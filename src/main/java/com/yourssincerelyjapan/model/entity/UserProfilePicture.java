package com.yourssincerelyjapan.model.entity;

import com.yourssincerelyjapan.media.PictureFileCleanup;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.*;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@EntityListeners(PictureFileCleanup.class)
@Table(name = "profile_pictures")
public class UserProfilePicture extends BaseEntity {

    @Column
    private String name;

    @Column
    private String type;

    /** True when the picture's files are on disk (see MediaStorage); without them it isn't served. */
    @Column(name = "stored_on_disk", nullable = false)
    private boolean storedOnDisk;

    @OneToOne(mappedBy = "profilePicture")
    private User user;
}
