package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.utils.FormText;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

/** The report form. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReportDTO {

    @NotNull(message = "Please choose a reason.")
    private ReportReason reason;

    @Size(max = 500, message = "Please keep it under 500 characters.")
    private String note;

    public void setNote(String note) {
        this.note = FormText.cutLines(note, 500);
    }
}
