package com.yourssincerelyjapan.model.email;

import java.util.List;

/**
 * One transactional email, rendered both as HTML (templates/emails/message.html) and as plain text.
 *
 * @param subject    subject line
 * @param preheader  short summary that inbox lists show next to the subject
 * @param name       the recipient's name for the greeting
 * @param paragraphs body text, one entry per paragraph
 * @param buttonText label of the call-to-action button, or {@code null} for none
 * @param buttonUrl  where the button leads, or {@code null} for none
 * @param footerNote why the recipient got this email
 * @param offUrl     where such emails can be switched off, or {@code null} for those about the account itself
 */
public record EmailMessage(String subject,
                           String preheader,
                           String name,
                           List<String> paragraphs,
                           String buttonText,
                           String buttonUrl,
                           String footerNote,
                           String offUrl) {

    public EmailMessage(String subject, String preheader, String name, List<String> paragraphs, String buttonText,
                        String buttonUrl, String footerNote) {
        this(subject, preheader, name, paragraphs, buttonText, buttonUrl, footerNote, null);
    }

    public boolean hasButton() {
        return buttonText != null && buttonUrl != null;
    }

    /**
     * The plain-text alternative, sent alongside the HTML for mail apps and spam filters that read text.
     */
    public String toPlainText(String siteName, String siteUrl) {

        final StringBuilder text = new StringBuilder();
        text.append("Hi ").append(name).append(",\n\n");
        paragraphs.forEach(p -> text.append(p).append("\n\n"));
        if (hasButton()) {
            text.append(buttonText).append(":\n").append(buttonUrl).append("\n\n");
        }
        text.append("— ").append(siteName).append("\n").append(siteUrl).append("\n\n");
        text.append(footerNote).append("\n");
        if (offUrl != null) {
            text.append("Switch these emails off under Emails in your account settings: ").append(offUrl).append("\n");
        }
        return text.toString();
    }
}
