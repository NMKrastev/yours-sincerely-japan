package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.model.enums.ReportReason;
import com.yourssincerelyjapan.model.enums.ReportedType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A story, comment or dream as the report pages show it. For a comment, storyId and storyTitle are the story it is
 * under; a dream has neither. authorId is empty when the writer can't be blocked (an admin, or blocked already).
 * The reports are only filled in for admins.
 */
public record ReportedItemDTO(ReportedType type, Long id, Long storyId, String storyTitle, String text, String author, Long authorId,
                              LocalDateTime createdOn, List<Entry> reports) {

    /** The page where readers see it. */
    public String link() {

        return this.type == ReportedType.DREAM ? "/dreams/" + this.id : "/articles/single-article/" + this.storyId;
    }

    /** One report. reporter is empty for a visitor. */
    public record Entry(ReportReason reason, String note, String reporter, LocalDateTime createdOn) {
    }
}
