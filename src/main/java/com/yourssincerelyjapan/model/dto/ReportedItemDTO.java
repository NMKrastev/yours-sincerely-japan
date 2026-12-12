package com.yourssincerelyjapan.model.dto;

import com.yourssincerelyjapan.model.enums.ReportReason;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A story or comment as the report pages show it. For a comment, storyId and storyTitle are the story it is under.
 * authorId is empty when the writer can't be blocked (an admin, or blocked already). The reports are only filled in for admins.
 */
public record ReportedItemDTO(boolean story, Long id, Long storyId, String storyTitle, String text, String author, Long authorId,
                              LocalDateTime createdOn, List<Entry> reports) {

    /** One report. reporter is empty for a visitor. */
    public record Entry(ReportReason reason, String note, String reporter, LocalDateTime createdOn) {
    }
}
