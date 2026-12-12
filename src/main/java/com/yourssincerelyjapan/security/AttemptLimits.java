package com.yourssincerelyjapan.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The site's limits on repeated attempts:
 * <ul>
 *     <li>sign-in: 5 wrong passwords for one email, or 20 from one IP address, in 15 minutes;</li>
 *     <li>"forgot password" emails: 3 for one email, or 10 from one IP address, per hour;</li>
 *     <li>reports about stories, comments and dreams: 10 from one IP address per hour.</li>
 * </ul>
 */
@Component
public class AttemptLimits {

    private final AttemptLimiter signInByEmail;
    private final AttemptLimiter signInByIp;
    private final AttemptLimiter resetByEmail;
    private final AttemptLimiter resetByIp;
    private final AttemptLimiter reportByIp;

    public AttemptLimits(@Value("${yours.sincerely.japan.limits.sign-in-per-email:5}") int signInPerEmail,
                         @Value("${yours.sincerely.japan.limits.sign-in-per-ip:20}") int signInPerIp,
                         @Value("${yours.sincerely.japan.limits.reset-per-email:3}") int resetPerEmail,
                         @Value("${yours.sincerely.japan.limits.reset-per-ip:10}") int resetPerIp,
                         @Value("${yours.sincerely.japan.limits.report-per-ip:10}") int reportPerIp) {

        this.signInByEmail = new AttemptLimiter(signInPerEmail, Duration.ofMinutes(15));
        this.signInByIp = new AttemptLimiter(signInPerIp, Duration.ofMinutes(15));
        this.resetByEmail = new AttemptLimiter(resetPerEmail, Duration.ofHours(1));
        this.resetByIp = new AttemptLimiter(resetPerIp, Duration.ofHours(1));
        this.reportByIp = new AttemptLimiter(reportPerIp, Duration.ofHours(1));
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

    public boolean isResetBlockedForIp(String ip) {
        return this.resetByIp.isBlocked(ip);
    }
}
