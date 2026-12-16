package com.yourssincerelyjapan.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The site's limits on repeated attempts:
 * <ul>
 *     <li>sign-in: 5 wrong passwords for one email, or 20 from one IP address, in 15 minutes;</li>
 *     <li>"forgot password" emails: 3 for one email, or 10 from one IP address, per hour;</li>
 *     <li>reports about stories, comments and dreams: 10 from one IP address per hour;</li>
 *     <li>contact messages: 5 from one IP address per hour, and 50 from everyone together per day. Each is an email,
 *     and the mail service's daily limit is needed for password resets too;</li>
 *     <li>comments and replies: 30 by one member per hour.</li>
 * </ul>
 */
@Component
public class AttemptLimits {

    private static final String EVERYONE = "everyone";

    private final AttemptLimiter signInByEmail;
    private final AttemptLimiter signInByIp;
    private final AttemptLimiter resetByEmail;
    private final AttemptLimiter resetByIp;
    private final AttemptLimiter reportByIp;
    private final AttemptLimiter contactByIp;
    private final AttemptLimiter contactByEveryone;
    private final AttemptLimiter commentByMember;

    public AttemptLimits(@Value("${yours.sincerely.japan.limits.sign-in-per-email:5}") int signInPerEmail,
                         @Value("${yours.sincerely.japan.limits.sign-in-per-ip:20}") int signInPerIp,
                         @Value("${yours.sincerely.japan.limits.reset-per-email:3}") int resetPerEmail,
                         @Value("${yours.sincerely.japan.limits.reset-per-ip:10}") int resetPerIp,
                         @Value("${yours.sincerely.japan.limits.report-per-ip:10}") int reportPerIp,
                         @Value("${yours.sincerely.japan.limits.contact-per-ip:5}") int contactPerIp,
                         @Value("${yours.sincerely.japan.limits.contact-per-day:50}") int contactPerDay,
                         @Value("${yours.sincerely.japan.limits.comment-per-member:30}") int commentPerMember) {

        this.signInByEmail = new AttemptLimiter(signInPerEmail, Duration.ofMinutes(15));
        this.signInByIp = new AttemptLimiter(signInPerIp, Duration.ofMinutes(15));
        this.resetByEmail = new AttemptLimiter(resetPerEmail, Duration.ofHours(1));
        this.resetByIp = new AttemptLimiter(resetPerIp, Duration.ofHours(1));
        this.reportByIp = new AttemptLimiter(reportPerIp, Duration.ofHours(1));
        this.contactByIp = new AttemptLimiter(contactPerIp, Duration.ofHours(1));
        this.contactByEveryone = new AttemptLimiter(contactPerDay, Duration.ofDays(1));
        this.commentByMember = new AttemptLimiter(commentPerMember, Duration.ofHours(1));
    }

    public boolean isSignInBlocked(String email, String ip) {
        return this.signInByEmail.isBlocked(email) || this.signInByIp.isBlocked(ip);
    }

    public void recordFailedSignIn(String email, String ip) {
        this.signInByEmail.record(email);
        this.signInByIp.record(ip);
    }

    public void recordSuccessfulSignIn(String email) {
        this.signInByEmail.reset(email);
    }

    /** Records a "forgot password" request and says whether it may send an email. */
    public boolean tryResetRequest(String email, String ip) {
        if (this.resetByEmail.isBlocked(email) || this.resetByIp.isBlocked(ip)) {
            return false;
        }
        this.resetByEmail.record(email);
        this.resetByIp.record(ip);
        return true;
    }

    /** Records a report and says whether it may be saved. */
    public boolean tryReport(String ip) {
        if (this.reportByIp.isBlocked(ip)) {
            return false;
        }
        this.reportByIp.record(ip);
        return true;
    }

    /** Records a contact message and says whether it may be sent. */
    public boolean tryContact(String ip) {
        if (this.contactByIp.isBlocked(ip) || this.contactByEveryone.isBlocked(EVERYONE)) {
            return false;
        }
        this.contactByIp.record(ip);
        this.contactByEveryone.record(EVERYONE);
        return true;
    }

    /** Records a comment or reply and says whether it may be saved. */
    public boolean tryComment(String email) {
        if (this.commentByMember.isBlocked(email)) {
            return false;
        }
        this.commentByMember.record(email);
        return true;
    }

    public boolean isResetBlockedForIp(String ip) {
        return this.resetByIp.isBlocked(ip);
    }
}
