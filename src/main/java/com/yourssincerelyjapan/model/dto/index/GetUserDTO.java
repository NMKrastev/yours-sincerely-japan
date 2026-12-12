package com.yourssincerelyjapan.model.dto.index;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetUserDTO {

    private Long id;

    private String fullName;

    private String email;

    private GetUserProfilePictureDTO profilePicture;

    /** Their stories, comments and dreams are shown to admins only. */
    private boolean postsHidden;
}
