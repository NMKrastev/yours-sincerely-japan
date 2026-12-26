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
 *     <li>new passwords on the account page: 5 for one member per day, because each one sends an email;</li>
 *     <li>the member's own password, asked for again on My profile: 5 wrong ones in 15 minutes;</li>
 *     <li>new accounts: 10 from one IP address per hour, because each one sends an email;</li>
 *     <li>forms that Google checks for programs: 60 from one IP address per hour, before Google is asked. More than
 *     all the limits above that count such forms by address together, so people hardly ever meet it first;</li>
 *     <li>emails that say "you already have an account": 3 to one address per day;</li>
 *     <li>emails about new comments: 1 to one member per day while they have notifications they haven't seen, and 100
 *     to everyone together per day, for the same reason as the contact messages.</li>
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
    private final AttemptLimiter passwordChangeByMember;
    private final AttemptLimiter signUpByIp;
    private final AttemptLimiter accountExistsByEmail;
    private final AttemptLimiter personCheckByIp;
    private final AttemptLimiter commentEmailByMember;
    private final AttemptLimiter commentEmailByEveryone;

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
        this.passwordChangeByMember = new AttemptLimiter(5, Duration.ofDays(1));
        this.signUpByIp = new AttemptLimiter(signUpPerIp, Duration.ofHours(1));
        this.photoChangeByMember = new AttemptLimiter(photoChangePerMember, Duration.ofDays(1));
        this.accountExistsByEmail = new AttemptLimiter(3, Duration.ofDays(1));
        this.personCheckByIp = new AttemptLimiter(60, Duration.ofHours(1));
        this.commentEmailByMember = new AttemptLimiter(1, Duration.ofDays(1));
        this.commentEmailByEveryone = new AttemptLimiter(100, Duration.ofDays(1));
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
                this.passwordChangeByMember, this.accountExistsByEmail, this.personCheckByIp,
                this.commentEmailByMember, this.commentEmailByEveryone);
    }

    /**
     * Counts a sign-in and says whether its password may be checked. It is counted before the check, so many sent at
     * the same moment can't all get in; {@link #signedIn} takes it back when the password was right.
     */
    public boolean trySignIn(String email, String ip) {
        return tryBoth(this.signInByIp, ip, this.signInByEmail, email);
    }

    public void signedIn(String email, String ip) {
        this.signInByEmail.reset(email);
        this.signInByIp.giveBack(ip);
    }

    /** For a browser that has signed in to the account before: only its own wrong passwords stop it. */
    public boolean trySignInOfKnownBrowser(String knownBrowser, String ip) {
        if (!this.signInByKnownBrowser.tryRecord(knownBrowser)) {
            return false;
        }
        this.signInByIp.record(ip);
        return true;
    }

    public void signedInFromKnownBrowser(String knownBrowser, String ip) {
        this.signInByKnownBrowser.reset(knownBrowser);
        this.signInByIp.giveBack(ip);
    }

    /** Records a "forgot password" request and says whether it may send an email. */
    public boolean tryResetRequest(String email, String ip) {
        return tryBoth(this.resetByIp, ip, this.resetByEmail, email);
    }

    /** Records a report and says whether it may be saved. */
    public boolean tryReport(String ip) {
        return tryOnce(this.reportByIp, ip);
    }

    /** Records a contact message and says whether it may be sent. */
    public boolean tryContact(String ip) {
        return tryBoth(this.contactByIp, ip, this.contactByEveryone, EVERYONE);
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

    /** Records a new password and says whether it may be saved: each one sends an email. */
    public boolean tryPasswordChange(Long memberId) {
        return tryOnce(this.passwordChangeByMember, String.valueOf(memberId));
    }

    /** Records a new account and says whether it may be made. */
    public boolean trySignUp(String ip) {
        return tryOnce(this.signUpByIp, ip);
    }

    /** Records an "you already have an account" email and says whether it may be sent. */
    public boolean tryAccountExistsNotice(String email) {
        return tryOnce(this.accountExistsByEmail, email);
    }

    /**
     * Records an email about a new comment and says whether it may be sent.
     *
     * @param seenAll the member has seen all their earlier notifications, so this one is news again
     */
    public boolean tryCommentEmail(Long memberId, boolean seenAll) {
        if (seenAll) {
            this.commentEmailByMember.reset(String.valueOf(memberId));
        }
        return tryBoth(this.commentEmailByMember, String.valueOf(memberId), this.commentEmailByEveryone, EVERYONE);
    }

    /** Counts a form that Google would check for programs, and says whether it may be asked. */
    public boolean tryPersonCheck(String ip) {
        return tryOnce(this.personCheckByIp, ip);
    }

    /** Counts a try at the member's own password, before it is checked, and says whether it may be. */
    public boolean tryOwnPassword(Long memberId) {
        return tryOnce(this.ownPasswordByMember, String.valueOf(memberId));
    }

    public void ownPasswordWasRight(Long memberId) {
        this.ownPasswordByMember.reset(String.valueOf(memberId));
    }

    /** Counts in both, or in neither when one of them has none left. */
    private static boolean tryBoth(AttemptLimiter first, String firstKey, AttemptLimiter second, String secondKey) {
        if (!first.tryRecord(firstKey)) {
            return false;
        }
        if (!second.tryRecord(secondKey)) {
            first.giveBack(firstKey);
            return false;
        }
        return true;
    }

    private static boolean tryOnce(AttemptLimiter limiter, String key) {
        return limiter.tryRecord(key);
    }

    public boolean isResetBlockedForIp(String ip) {
        return this.resetByIp.isBlocked(ip);
    }
}
