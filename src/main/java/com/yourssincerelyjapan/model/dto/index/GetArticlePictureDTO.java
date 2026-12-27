package com.yourssincerelyjapan.model.dto.index;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * An article picture as pages see it: the image itself is served from /media/articles/{id}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetArticlePictureDTO {

    private Long id;

    private String name;

    private String description;
}
