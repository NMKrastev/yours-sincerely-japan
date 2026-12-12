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

    @Column(name = "image_data", columnDefinition = "LONGTEXT")
    private String imageDataBase64;

    /** True when the picture's files are on disk (see MediaStorage); older pictures may still be only in image_data. */
    @Column(name = "stored_on_disk", nullable = false)
    private boolean storedOnDisk;

    @OneToOne(mappedBy = "profilePicture")
    private User user;
}
