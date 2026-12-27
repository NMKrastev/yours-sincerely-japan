package com.yourssincerelyjapan.service;

import com.yourssincerelyjapan.model.entity.Email;

public interface EmailService {

    /**
     * Emails a saved contact message to the site's inbox, in the background.
     *
     * @param again whether it was tried before, so the log already has the error
     */
    void sendContactMessage(Email message, String name, boolean again);

    void sendHtmlVerificationEmail(String name, String to, String token);

    void sendEmailChangeConfirmation(String name, String newEmail, String token);

    void sendEmailChangedNotice(String name, String oldEmail, String newEmail);

    /** Tells the account's current address that someone asked to move the account to another one. */
    void sendEmailChangeRequestedNotice(String name, String currentEmail, String newEmail);

    /** To a member whose address someone entered to sign up, or to move another account to. The site itself doesn't say. */
    void sendAccountExistsNotice(String name, String email);

    void sendPasswordChangedNotice(String name, String email);

    void sendPasswordResetLink(String name, String email, String token);
    void sendAccountDeletedNotice(String name, String email);

    /** To the site's own inbox: something was reported. what is 'story "Title"' or 'comment on "Title"'. */
    void sendReportNotice(String what, String reason);

    /** To the writer: an admin removed their story or comment. */
    void sendRemovedNotice(String name, String email, String what, String reason);

    void sendBlockedNotice(String name, String email, String reason, boolean postsHidden);

    void sendUnblockedNotice(String name, String email);

    /**
     * To a member who hasn't switched these off: somebody commented on their story, or replied in a conversation they
     * take part in. It says neither who nor what: that is on the site, where it can still be edited or removed.
     */
    void sendCommentNotice(String name, String email, String storyTitle, Long commentId, boolean ownStory);

}
