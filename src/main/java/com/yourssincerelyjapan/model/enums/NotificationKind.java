package com.yourssincerelyjapan.model.enums;

/** What somebody did that a member may want to know about. */
public enum NotificationKind {
    /** Wrote a comment on the member's story. */
    COMMENT,
    /** Wrote in a conversation the member is part of. */
    REPLY,
    /** Pressed "Me too" on the member's dream. */
    ME_TOO,
    /** Follows the member. Only the follower may know who it is, so the page doesn't name them. */
    FOLLOW
}
