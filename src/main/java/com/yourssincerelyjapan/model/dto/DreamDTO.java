package com.yourssincerelyjapan.model.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A dream as its pages show it to one viewer.
 *
 * @param storyId  the story about the trip, once it came true (may be empty)
 * @param meToos   the members who share it, the first one first
 * @param mine     the viewer wrote it
 * @param meToo    the viewer shares it
 * @param hidden   only admins can see it, because its writer is blocked
 */
public record DreamDTO(Long id, String words, Long pictureId, Long writerId, String writer, Long writerPictureId,
                       LocalDateTime createdOn, LocalDateTime cameTrueOn, Long storyId, String storyTitle,
                       List<Person> meToos, boolean mine, boolean meToo, boolean hidden) {

    private static final int NAMES_SHOWN = 3;

    public record Person(Long id, String name) {
    }

    /** One link in "Elena, Daniel and 2 others dream of this too". memberId is empty for "2 others". */
    public record NamePart(Long memberId, String name, String after) {
    }

    /**
     * Who shares the dream, as the parts of one sentence. Empty when nobody does.
     *
     * @param all every name, instead of the first three and how many others
     */
    public List<NamePart> meTooParts(boolean all) {

        final int total = this.meToos.size();
        final int shown = all || total <= NAMES_SHOWN ? total : NAMES_SHOWN;
        final List<NamePart> parts = new ArrayList<>();

        this.meToos.subList(0, shown).forEach(person -> parts.add(new NamePart(person.id(), person.name(), null)));
        if (shown < total) {
            final int others = total - shown;
            parts.add(new NamePart(null, others == 1 ? "1 other" : others + " others", null));
        }

        for (int i = 0; i < parts.size(); i++) {
            final int left = parts.size() - 1 - i;
            final String after = left > 1 ? ", " : left == 1 ? " and " : total == 1 ? " dreams of this too" : " dream of this too";
            parts.set(i, new NamePart(parts.get(i).memberId(), parts.get(i).name(), after));
        }

        return parts;
    }
}
