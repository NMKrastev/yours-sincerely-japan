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
@Table(name = "article_pictures")
public class ArticlePicture extends BaseEntity {

    @Column
    private String name;

    @Column
    private String type;

    @Column(name = "image_data", columnDefinition = "LONGTEXT")
    private String imageData;

    /** True when the picture's files are on disk (see MediaStorage); older pictures may still be only in image_data. */
    @Column(name = "stored_on_disk", nullable = false)
    private boolean storedOnDisk;

}
