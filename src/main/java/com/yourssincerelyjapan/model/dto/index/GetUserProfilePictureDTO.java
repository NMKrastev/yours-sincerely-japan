package com.yourssincerelyjapan.model.dto.index;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A profile picture as pages see it: the image itself is served from /media/profiles/{id}.
 * Only the id, so mapping it never loads the picture's data.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetUserProfilePictureDTO {

    private Long id;
}
