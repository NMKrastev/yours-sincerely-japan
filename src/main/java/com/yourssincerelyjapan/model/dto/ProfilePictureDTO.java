package com.yourssincerelyjapan.model.dto;

import lombok.*;

/**
 * A profile picture as pages see it: the image itself is served from /media/profiles/{id}.
 * Only the id, so mapping it never loads the picture's data.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfilePictureDTO {

    private Long id;
}
