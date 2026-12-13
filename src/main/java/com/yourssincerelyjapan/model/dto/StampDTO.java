package com.yourssincerelyjapan.model.dto;

import java.time.LocalDateTime;

/** A stamp in a member's stamp book, and the story that earned it. */
public record StampDTO(Long storyId, String storyTitle, LocalDateTime earnedOn) {
}
