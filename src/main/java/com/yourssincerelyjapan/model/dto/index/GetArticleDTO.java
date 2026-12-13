package com.yourssincerelyjapan.model.dto.index;

import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.dto.CommentDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetArticleDTO {

    private Long id;

    private String title;

    private String content;

    private LocalDateTime createdOn;

    private LocalDateTime modifiedOn;

    private List<GetArticlePictureDTO> pictures;

    private GetUserDTO user;

    private List<GetCategoryNameDTO> categories;

    private Prefecture place;

    private List<String> tags;
}
