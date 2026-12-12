package com.yourssincerelyjapan.model.dto.index;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetCommentDTO {

    private Long id;

    private String commentContent;

    private LocalDateTime createdOn;

    private GetUserDTO user;

    /** The oldest first. Replies have none of their own. */
    private List<GetCommentDTO> replies = new ArrayList<>();
}
