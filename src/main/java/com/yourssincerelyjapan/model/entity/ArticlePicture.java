package com.yourssincerelyjapan.model.entity;

import com.yourssincerelyjapan.media.PictureFileCleanup;
import com.yourssincerelyjapan.utils.FormText;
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

    public static final int MAX_DESCRIPTION_LENGTH = 200;

    @Column
    private String name;

    @Column
    private String type;

    /** True when the picture's files are on disk (see MediaStorage); without them it isn't served. */
    @Column(name = "stored_on_disk", nullable = false)
    private boolean storedOnDisk;

    /** What it shows, in the writer's words, for people who can't see it. Empty if they left it out. */
    @Column(length = MAX_DESCRIPTION_LENGTH)
    private String description;

    public void describe(String words) {
        this.description = FormText.isEmpty(words) ? null
                : FormText.start(words.strip().replaceAll("\\s+", " "), MAX_DESCRIPTION_LENGTH);
    }

}
