package com.yourssincerelyjapan.model.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A dream as its pages show it to one viewer.
 *
 * @param storyId  the story about the trip, once it came true (may be empty)
 * @param meToos   the names of members who share it, the first one first
 * @param mine     the viewer wrote it
 * @param meToo    the viewer shares it
 * @param hidden   only admins can see it, because its writer is blocked
 */
public record DreamDTO(Long id, String words, Long pictureId, String writer, Long writerPictureId,
                       LocalDateTime createdOn, LocalDateTime cameTrueOn, Long storyId, String storyTitle,
                       List<String> meToos, boolean mine, boolean meToo, boolean hidden) {

    private static final int NAMES_SHOWN = 3;

    /** "Elena, Daniel, Mira and 2 others dream of this too", or empty when nobody does. */
    public String meTooWords() {

        if (this.meToos.isEmpty()) {
            return "";
        }
        if (this.meToos.size() == 1) {
            return this.meToos.get(0) + " dreams of this too";
        }

        final int others = this.meToos.size() - NAMES_SHOWN;
        final List<String> first = this.meToos.subList(0, others > 0 ? NAMES_SHOWN : this.meToos.size() - 1);
        final String last = others <= 0 ? this.meToos.get(this.meToos.size() - 1)
                : others == 1 ? "1 other" : others + " others";

        return String.join(", ", first) + " and " + last + " dream of this too";
    }
}
