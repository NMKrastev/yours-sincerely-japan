package com.yourssincerelyjapan.constant;

public enum EmailConstant {

    ;
    public static final String VERIFICATION_URL = "/users/account-verification?token=%s";
    public static final String EMAIL_CHANGE_URL = "/users/profile/email/confirm?token=%s";
    public static final String PASSWORD_RESET_URL = "/users/password/reset?token=%s";

    public static final String MESSAGE_TEMPLATE = "emails/message";
    public static final String EMAIL_ENCODING = "UTF-8";
    public static final String MESSAGE_FROM = "Message from: %s";

    public static final String SUBJECT_CONFIRM_EMAIL = "Confirm your email address";
    public static final String PREHEADER_CONFIRM_EMAIL = "Your account is ready once you confirm it.";
    public static final String TEXT_WELCOME = "Thanks for joining %s.";
    public static final String TEXT_CONFIRM_EMAIL = "Please confirm your email address to activate your account. "
            + "Once it's confirmed, you can sign in, write articles and join the conversation.";
    public static final String BUTTON_CONFIRM_EMAIL = "Confirm email";
    public static final String FOOTER_SIGN_UP = "You received this email because this address was used to sign up at %s. "
            + "If that wasn't you, you can safely ignore it.";

    public static final String SUBJECT_CONFIRM_NEW_EMAIL = "Confirm your new email address";
    public static final String PREHEADER_CONFIRM_NEW_EMAIL = "Your email changes once you confirm it.";
    public static final String TEXT_CONFIRM_NEW_EMAIL = "You asked to change the email address of your %s account to this one.";
    public static final String TEXT_CONFIRM_NEW_EMAIL_HOW = "Click the button below within 24 hours, and confirm on the page that opens. "
            + "Until then, keep signing in with your current address.";
    public static final String BUTTON_CONFIRM_NEW_EMAIL = "Confirm new email";
    public static final String FOOTER_EMAIL_CHANGE = "You received this email because someone asked to use this address "
            + "for an account at %s. If that wasn't you, ignore it and nothing will change.";

    public static final String SUBJECT_ACCOUNT_EXISTS = "You already have an account";
    public static final String PREHEADER_ACCOUNT_EXISTS = "Someone entered your email address on our site.";
    public static final String TEXT_ACCOUNT_EXISTS = "Someone entered your email address at %s, to sign up or to use it "
            + "for another account. You already have an account with this address, so nothing was changed.";
    public static final String TEXT_ACCOUNT_EXISTS_HOW = "If it was you, sign in with this address. If you don't remember "
            + "your password or never confirmed your address, choose a new password: that does both. "
            + "If it wasn't you, there is nothing to do.";
    public static final String BUTTON_CHOOSE_PASSWORD = "Choose a new password";
    public static final String FOOTER_ACCOUNT_EXISTS = "You received this because someone entered this email address at %s.";

    public static final String SUBJECT_EMAIL_CHANGE_REQUESTED = "Someone asked to change your email address";
    public static final String PREHEADER_EMAIL_CHANGE_REQUESTED = "If it wasn't you, change your password now.";
    public static final String TEXT_EMAIL_CHANGE_REQUESTED = "Someone signed in to your %s account asked to change "
            + "its email address to %s. The change happens only once it is confirmed from that address.";
    public static final String TEXT_EMAIL_CHANGE_REQUESTED_NOT_YOU = "If it was you, there is nothing to do here. "
            + "If it wasn't, change your password now: that cancels the change and signs everyone else out.";
    public static final String BUTTON_CHANGE_PASSWORD = "Change my password";

    public static final String SUBJECT_EMAIL_CHANGED = "Your email address was changed";
    public static final String PREHEADER_EMAIL_CHANGED = "Your account now uses a different email address.";
    public static final String TEXT_EMAIL_CHANGED = "The email address of your %s account was changed to %s. "
            + "From now on, sign in with the new address.";
    public static final String TEXT_EMAIL_CHANGED_NOT_YOU = "If you didn't make this change, contact us right away "
            + "so we can secure your account.";
    public static final String BUTTON_CONTACT_US = "Contact us";
    public static final String FOOTER_EMAIL_CHANGED = "You received this security notice because this address "
            + "was the email of your account at %s.";

    public static final String SUBJECT_PASSWORD_CHANGED = "Your password was changed";
    public static final String PREHEADER_PASSWORD_CHANGED = "A security notice about your account.";
    public static final String TEXT_PASSWORD_CHANGED = "The password of your %s account was just changed, "
            + "and any other devices were signed out.";
    public static final String TEXT_PASSWORD_CHANGED_NOT_YOU = "If you didn't do this, contact us right away "
            + "so we can secure your account.";
    public static final String FOOTER_PASSWORD_CHANGED = "You received this security notice because this is "
            + "the email of your account at %s.";

    public static final String SUBJECT_PASSWORD_RESET = "Reset your password";
    public static final String PREHEADER_PASSWORD_RESET = "Choose a new password. The link works for one hour.";
    public static final String TEXT_PASSWORD_RESET = "We received a request to reset the password of your %s account. "
            + "Click the button below to choose a new one.";
    public static final String TEXT_PASSWORD_RESET_HOW = "The link works once, for one hour. After the reset, "
            + "every device signed in to your account is signed out.";
    public static final String BUTTON_PASSWORD_RESET = "Choose a new password";
    public static final String FOOTER_PASSWORD_RESET = "Didn't ask for this? You can ignore this email: your password "
            + "stays the same. It was sent from %s.";
    public static final String SUBJECT_ACCOUNT_DELETED = "Your account was deleted";
    public static final String PREHEADER_ACCOUNT_DELETED = "Your stories, comments, dreams and pictures have been removed.";
    public static final String TEXT_ACCOUNT_DELETED = "As you asked, your %s account has been deleted, together with "
            + "your stories, comments, dreams and pictures.";
    public static final String TEXT_ACCOUNT_DELETED_COME_BACK = "Thank you for sharing your Japan with us. "
            + "You're always welcome back.";
    public static final String FOOTER_ACCOUNT_DELETED = "This is the last email you'll receive from %s about this account.";

    public static final String SUBJECT_REPORT = "Something was reported";
    public static final String PREHEADER_REPORT = "A reader asks you to look at a story, comment or dream.";
    public static final String TEXT_REPORT = "A reader reported the %s.";
    public static final String TEXT_REPORT_REASON = "Reason: %s. More reports about it are added to the same "
            + "entry, without another email.";
    public static final String BUTTON_REPORT = "See the report";
    public static final String FOOTER_REPORT = "You received this because you look after %s.";

    public static final String SUBJECT_REMOVED = "Something you wrote was removed";
    public static final String PREHEADER_REMOVED = "Why it was removed, and what you can do.";
    public static final String TEXT_REMOVED = "We removed your %s, because it goes against our house rules. Reason: %s.";
    public static final String TEXT_REMOVED_MISTAKE = "If you think this is a mistake, write to us through the contact "
            + "page and we'll look at it again.";
    public static final String BUTTON_HOUSE_RULES = "Read the house rules";
    public static final String FOOTER_REMOVED = "You received this because you have an account on %s.";

    public static final String SUBJECT_BLOCKED = "Your account was blocked";
    public static final String PREHEADER_BLOCKED = "Why it was blocked, and what you can do.";
    public static final String TEXT_BLOCKED = "We blocked your %s account, because something posted from it goes against "
            + "our house rules. Reason: %s. You can't sign in while it is blocked.";
    public static final String TEXT_BLOCKED_POSTS_HIDDEN = "Your stories, comments and dreams are kept, but readers can't see them.";
    public static final String TEXT_BLOCKED_POSTS_VISIBLE = "Your stories, comments and dreams stay on the site.";
    public static final String TEXT_BLOCKED_MISTAKE = "If you think this is a mistake, or want a copy of your data or "
            + "your account deleted, write to us through the contact page.";
    public static final String SUBJECT_UNBLOCKED = "You can sign in again";
    public static final String PREHEADER_UNBLOCKED = "Your account isn't blocked any more.";
    public static final String TEXT_UNBLOCKED = "Your %s account isn't blocked any more. You can sign in and write again, "
            + "and readers can see your stories, comments and dreams.";
    public static final String TEXT_UNBLOCKED_RULES = "Please keep to the house rules. The link is at the bottom of every page.";
    public static final String BUTTON_SIGN_IN = "Sign in";

    public static final String SUBJECT_COMMENT = "A new comment on your story";
    public static final String SUBJECT_REPLY = "A new reply in your conversation";
    public static final String PREHEADER_COMMENT = "It is waiting for you on the site.";
    public static final String TEXT_COMMENT = "Somebody wrote a comment on your story \u201c%s\u201d.";
    public static final String TEXT_REPLY = "Somebody wrote a reply in a conversation you take part in, under the story \u201c%s\u201d.";
    public static final String TEXT_COMMENT_HOW_OFTEN = "While you have notifications you haven't seen, we send at most one "
            + "of these emails a day.";
    public static final String BUTTON_COMMENT = "Read it";
}
