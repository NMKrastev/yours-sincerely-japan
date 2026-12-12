package com.yourssincerelyjapan.model.dto;

import java.time.LocalDateTime;

/**
 * A member as their public page shows them to one viewer.
 *
 * @param about    a few words about themselves (may be empty)
 * @param mine     it is the viewer's own page
 * @param followed the viewer follows them
 * @param hidden   only admins can see the page, because the member is blocked
 */
public record MemberDTO(Long id, String name, Long pictureId, LocalDateTime joinedOn, String about,
                        long followers, boolean mine, boolean followed, boolean hidden) {
}
