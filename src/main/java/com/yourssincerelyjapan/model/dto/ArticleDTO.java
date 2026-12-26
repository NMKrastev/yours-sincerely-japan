package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.validation.SomethingWritten;
import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.model.entity.ArticlePicture;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.validation.FewTags;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.yourssincerelyjapan.constant.DTOValidationMessage.*;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ArticleDTO {

    @SomethingWritten(message = ARTICLE_TITLE_LENGTH)
    @Size(min = 1, max = 50, message = ARTICLE_TITLE_LENGTH)
    private String title;

    @SomethingWritten(message = ARTICLE_CONTENT_LENGTH)
    @Size(min = 20, message = ARTICLE_CONTENT_LENGTH)
    private String content;

    private List<MultipartFile> uploadImages;

    /** When editing: the ids of the story's photos to take out. */
    private List<Long> removePictures;

    /** What the photos already in the story show, by their id. A photo that isn't here keeps its description. */
    private Map<Long, String> pictureDescriptions;

    /** What the new photos show: 0 is the first of {@link #uploadImages}. */
    private Map<Integer, String> newDescriptions;

    @NotEmpty(message = ARTICLE_CATEGORIES_SELECT)
    @NotNull
    private List<String> selected;

    /** Where in Japan it happens, if the writer says so. */
    private Prefecture place;

    /** As the writer types them, see Tags. */
    @Size(max = 1000, message = ARTICLE_TAGS)
    @FewTags(message = ARTICLE_TAGS)
    private String tags;

    /** When editing: when the story was last changed as the form was opened, empty if never. See {@link #changedOn}. */
    private String lastChanged;

    public static String changedOn(LocalDateTime modifiedOn) {
        return modifiedOn == null ? "" : modifiedOn.toString();
    }

    public void setTitle(String title) {
        this.title = FormText.cut(title, 50);
    }

    /** At most 50,000 characters, where a line break arrives as two (see ArticleController). */
    public void setContent(String content) {
        this.content = FormText.cut(content, 100_000);
    }

    /** The form's fields take no more. A made-up one that does isn't shown again whole. */
    public void cutDescriptions() {
        if (this.pictureDescriptions != null) {
            this.pictureDescriptions.replaceAll((id, words) -> words == null ? null
                    : FormText.start(words, ArticlePicture.MAX_DESCRIPTION_LENGTH));
        }
    }

    public void setTags(String tags) {
        this.tags = FormText.cut(tags, 1000);
    }

}
