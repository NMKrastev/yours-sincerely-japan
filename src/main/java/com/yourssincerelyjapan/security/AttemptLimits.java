package com.yourssincerelyjapan.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * The site's limits on repeated attempts:
 * <ul>
 *     <li>sign-in: 5 wrong passwords for one email, or 20 from one IP address, in 15 minutes. A browser that has
 *     signed in to the account before has its own 5 instead, so strangers can't lock the owner out;</li>
 *     <li>"forgot password" emails: 3 for one email, or 10 from one IP address, per hour;</li>
 *     <li>reports about stories, comments and dreams: 10 from one IP address per hour;</li>
 *     <li>contact messages: 5 from one IP address per hour, and 50 from everyone together per day. Each is an email,
 *     and the mail service's daily limit is needed for password resets too;</li>
 *     <li>comments and replies: 30 by one member per hour;</li>
 *     <li>new stories: 10 by one member per day, and new dreams: 20. Their photos take up the server's disk;</li>
 *     <li>new photos in an edited story, and new profile pictures: 20 times for one member per day. Each one is
 *     work for the server and room on its disk;</li>
 *     <li>links to a new email address: 5 for one member per day;</li>
 *     <li>the member's own password, asked for again on My profile: 5 wrong ones in 15 minutes;</li>
 *     <li>new accounts: 10 from one IP address per hour, because each one sends an email;</li>
 *     <li>emails that say "you already have an account": 3 to one address per day.</li>
 * </ul>
 */
@Component
public class AttemptLimits {

    private static final String EVERYONE = "everyone";

    private final AttemptLimiter signInByEmail;
    private final AttemptLimiter signInByIp;
    private final AttemptLimiter signInByKnownBrowser;
    private final AttemptLimiter resetByEmail;
    private final AttemptLimiter resetByIp;
    private final AttemptLimiter reportByIp;
    private final AttemptLimiter contactByIp;
    private final AttemptLimiter contactByEveryone;
    private final AttemptLimiter commentByMember;
    private final AttemptLimiter storyByMember;
    private final AttemptLimiter dreamByMember;
    private final AttemptLimiter photoChangeByMember;
    private final AttemptLimiter emailChangeByMember;
    private final AttemptLimiter ownPasswordByMember;
    private final AttemptLimiter signUpByIp;
    private final AttemptLimiter accountExistsByEmail;

    public AttemptLimits(@Value("${yours.sincerely.japan.limits.sign-in-per-email:5}") int signInPerEmail,
                         @Value("${yours.sincerely.japan.limits.sign-in-per-ip:20}") int signInPerIp,
                         @Value("${yours.sincerely.japan.limits.reset-per-email:3}") int resetPerEmail,
                         @Value("${yours.sincerely.japan.limits.reset-per-ip:10}") int resetPerIp,
                         @Value("${yours.sincerely.japan.limits.report-per-ip:10}") int reportPerIp,
                         @Value("${yours.sincerely.japan.limits.contact-per-ip:5}") int contactPerIp,
                         @Value("${yours.sincerely.japan.limits.contact-per-day:50}") int contactPerDay,
                         @Value("${yours.sincerely.japan.limits.comment-per-member:30}") int commentPerMember,
                         @Value("${yours.sincerely.japan.limits.story-per-member:10}") int storyPerMember,
                         @Value("${yours.sincerely.japan.limits.dream-per-member:20}") int dreamPerMember,
                         @Value("${yours.sincerely.japan.limits.email-change-per-member:5}") int emailChangePerMember,
                         @Value("${yours.sincerely.japan.limits.own-password-per-member:5}") int ownPasswordPerMember,
                         @Value("${yours.sincerely.japan.limits.sign-up-per-ip:10}") int signUpPerIp,
                         @Value("${yours.sincerely.japan.limits.photo-change-per-member:20}") int photoChangePerMember) {

        this.signInByEmail = new AttemptLimiter(signInPerEmail, Duration.ofMinutes(15));
        this.signInByIp = new AttemptLimiter(signInPerIp, Duration.ofMinutes(15));
        this.signInByKnownBrowser = new AttemptLimiter(signInPerEmail, Duration.ofMinutes(15));
        this.resetByEmail = new AttemptLimiter(resetPerEmail, Duration.ofHours(1));
        this.resetByIp = new AttemptLimiter(resetPerIp, Duration.ofHours(1));
        this.reportByIp = new AttemptLimiter(reportPerIp, Duration.ofHours(1));
        this.contactByIp = new AttemptLimiter(contactPerIp, Duration.ofHours(1));
        this.contactByEveryone = new AttemptLimiter(contactPerDay, Duration.ofDays(1));
        this.commentByMember = new AttemptLimiter(commentPerMember, Duration.ofHours(1));
        this.storyByMember = new AttemptLimiter(storyPerMember, Duration.ofDays(1));
        this.dreamByMember = new AttemptLimiter(dreamPerMember, Duration.ofDays(1));
        this.emailChangeByMember = new AttemptLimiter(emailChangePerMember, Duration.ofDays(1));
        this.ownPasswordByMember = new AttemptLimiter(ownPasswordPerMember, Duration.ofMinutes(15));
        this.signUpByIp = new AttemptLimiter(signUpPerIp, Duration.ofHours(1));
        this.photoChangeByMember = new AttemptLimiter(photoChangePerMember, Duration.ofDays(1));
        this.accountExistsByEmail = new AttemptLimiter(3, Duration.ofDays(1));
    }

    /** IP addresses and emails are kept no longer than the limits need them, as the privacy policy says. */
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    void forgetOld() {
        all().forEach(AttemptLimiter::prune);
    }

    List<AttemptLimiter> all() {
        return List.of(this.signInByEmail, this.signInByIp, this.signInByKnownBrowser,
                this.resetByEmail, this.resetByIp, this.reportByIp,
                this.contactByIp, this.contactByEveryone, this.commentByMember, this.storyByMember, this.dreamByMember,
                this.emailChangeByMember, this.ownPasswordByMember, this.signUpByIp, this.photoChangeByMember,
                this.accountExistsByEmail);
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

    /** For a browser that has signed in to the account before: only its own wrong passwords count. */
    public boolean isKnownBrowserBlocked(String knownBrowser) {
        return this.signInByKnownBrowser.isBlocked(knownBrowser);
    }

    public void recordFailedSignInOfKnownBrowser(String knownBrowser, String ip) {
        this.signInByKnownBrowser.record(knownBrowser);
        this.signInByIp.record(ip);
    }

    public void recordSuccessfulSignInOfKnownBrowser(String knownBrowser) {
        this.signInByKnownBrowser.reset(knownBrowser);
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
        return tryOnce(this.commentByMember, email);
    }

    /** Records a new story and says whether it may be posted. */
    public boolean tryStory(String email) {
        return tryOnce(this.storyByMember, email);
    }

    /** Records a new dream and says whether it may be posted. */
    public boolean tryDream(String email) {
        return tryOnce(this.dreamByMember, email);
    }

    /** Records new photos in an edited story, or a new profile picture, and says whether they may be saved. */
    public boolean tryPhotoChange(String email) {
        return tryOnce(this.photoChangeByMember, email);
    }

    /** Records a request for a link to a new email address and says whether it may be sent. */
    public boolean tryEmailChange(Long memberId) {
        return tryOnce(this.emailChangeByMember, String.valueOf(memberId));
    }

    /** Records a new account and says whether it may be made. */
    public boolean trySignUp(String ip) {
        return tryOnce(this.signUpByIp, ip);
    }

    /** Records an "you already have an account" email and says whether it may be sent. */
    public boolean tryAccountExistsNotice(String email) {
        return tryOnce(this.accountExistsByEmail, email);
    }

    public boolean isOwnPasswordBlocked(Long memberId) {
        return this.ownPasswordByMember.isBlocked(String.valueOf(memberId));
    }

    public void recordWrongOwnPassword(Long memberId) {
        this.ownPasswordByMember.record(String.valueOf(memberId));
    }

    public void recordRightOwnPassword(Long memberId) {
        this.ownPasswordByMember.reset(String.valueOf(memberId));
    }

    private static boolean tryOnce(AttemptLimiter limiter, String key) {
        return limiter.tryRecord(key);
    }

    public boolean isResetBlockedForIp(String ip) {
        return this.resetByIp.isBlocked(ip);
    }
}
