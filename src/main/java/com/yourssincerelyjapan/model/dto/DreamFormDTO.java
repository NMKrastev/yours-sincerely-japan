package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.validation.SomethingWritten;
import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.model.entity.Dream;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
public class DreamFormDTO {

    @SomethingWritten(message = "Please write what you dream of.")
    @Size(max = Dream.MAX_LENGTH, message = "Please keep it under 280 characters.")
    private String words;

    private MultipartFile photo;

    /** Browsers send a line break as two characters but count it as one, so the limit would be off. */
    public void setWords(String words) {

        this.words = words == null ? null : FormText.cutLines(words.trim(), Dream.MAX_LENGTH);
    }
}
