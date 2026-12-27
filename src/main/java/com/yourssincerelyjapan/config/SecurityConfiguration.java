package com.yourssincerelyjapan.config;

import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.DisabledException;
import com.yourssincerelyjapan.model.enums.UserRoleEnum;
import com.yourssincerelyjapan.repository.UserRepository;
import com.yourssincerelyjapan.user.AppUserDetailsService;
import com.yourssincerelyjapan.security.AccountEmails;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.security.NotFoundOrSignIn;
import com.yourssincerelyjapan.security.KeepSignedIn;
import com.yourssincerelyjapan.security.KnownBrowsers;
import com.yourssincerelyjapan.security.SignInDetails;
import com.yourssincerelyjapan.security.SignInLimitFilter;
import com.yourssincerelyjapan.security.SignInSuccessHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.web.servlet.PathRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.Clock;
import java.time.Duration;

@Configuration
public class SecurityConfiguration {

    /** How long "Keep me signed in" lasts without visiting the site. */
    static final int REMEMBER_ME_DAYS = 30;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity httpSecurity,
                                           UserDetailsService userDetailsService,
                                           PersistentTokenRepository rememberMeTokens,
                                           AttemptLimits attemptLimits,
                                           AccountEmails accountEmails,
                                           KnownBrowsers knownBrowsers,
                                           UserRepository userRepository,
                                           PathPatternRequestMatcher.Builder paths,
                                           @Qualifier("requestMappingHandlerMapping")
                                           ObjectProvider<RequestMappingHandlerMapping> pages,
                                           @Value("${yours.sincerely.japan.remember-me.key:#{T(java.util.UUID).randomUUID().toString()}}")
                                           String rememberMeKey) throws Exception {

        return httpSecurity
                // Too many wrong passwords: answer before the password is even checked.
                .addFilterBefore(new SignInLimitFilter(attemptLimits, accountEmails, knownBrowsers, paths,
                                "/users/login", "/users/login-error"),
                        UsernamePasswordAuthenticationFilter.class)
                // The sign-in link itself says where to go afterwards (SignInReturn), so nothing is kept in the session for it.
                .requestCache(cache -> cache.disable())
                // On top of Spring's own headers (no framing, no guessing of file types, HTTPS only)
                .headers(headers -> headers
                        .contentSecurityPolicy(policy -> policy.policyDirectives(BrowserRules.CONTENT_SECURITY_POLICY))
                        .referrerPolicy(policy -> policy.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(policy -> policy.policy(BrowserRules.PERMISSIONS_POLICY)))
                .sessionManagement(session -> {
                    // Sessions only when something needs one (login, a form's CSRF token), not for every visitor and bot.
                    session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED);
                    // Keep Spring's default session-fixation protection (new session ID on login).
                    // Concurrency control registers sessions with the SessionRegistry bean below,
                    // so no custom SessionAuthenticationStrategy is needed.
                    session.sessionFixation(fixation -> fixation.changeSessionId());
                    // No limit on devices per user (-1): signing in on a phone no longer signs the laptop out.
                    // Concurrency control stays on so every session is in the SessionRegistry, which the admin
                    // pages use to sign out a user they edit or delete.
                    session.sessionConcurrency(s -> s
                            .maximumSessions(-1)
                            .expiredUrl("/users/login")
                            .sessionRegistry(sessionRegistry()));
                })
                .authorizeHttpRequests(
                        // Define which urls are visible by which users
                        authorizeRequests -> authorizeRequests
                                // All static resources which are situated in js, images, css are available for anyone
                                .requestMatchers(PathRequest.toStaticResources().atCommonLocations()).permitAll()
                                // The site's icons, which Spring's list above doesn't include
                                .requestMatchers(HttpMethod.GET, "/favicon/**").permitAll()
                                // What search engines ask for
                                .requestMatchers(HttpMethod.GET, "/robots.txt", "/sitemap.xml").permitAll()
                                .requestMatchers(HttpMethod.HEAD, "/robots.txt", "/sitemap.xml").permitAll()
                                // The RSS feed of new stories, for feed readers and posting tools
                                .requestMatchers(HttpMethod.GET, "/feed.xml").permitAll()
                                // Feed readers and checkers may ask with HEAD first
                                .requestMatchers(HttpMethod.HEAD, "/feed.xml").permitAll()
                                .requestMatchers("/contacts", "/about", "/house-rules", "/privacy-policy").permitAll()
                                // Anyone can report a story, a comment or a dream, also without an account
                                .requestMatchers("/report/story/{id}", "/report/comment/{id}", "/report/dream/{id}").permitAll()
                                // Pages everyone can read, asked for with HEAD: link checkers and preview tools do that first.
                                // They get the answer GET would get, not the sign-in page. Adding a dream stays for members.
                                .requestMatchers(HttpMethod.HEAD, "/dreams/new").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.HEAD, "/dreams", "/dreams/{id}", "/members/{id}", "/members/{id}/stamps",
                                        "/search", "/places", "/places/{place}", "/tags", "/tags/{tag}", "/comments/{id}",
                                        "/favicon/**", "/actuator/health").permitAll()
                                // Everyone can read dreams; members add their own and press "Me too"
                                .requestMatchers("/dreams/new").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.GET, "/dreams", "/dreams/{id}").permitAll()
                                .requestMatchers("/dreams/**").hasRole(UserRoleEnum.USER.name())
                                // Everyone can read members' pages; members follow them
                                .requestMatchers(HttpMethod.GET, "/members/{id}", "/members/{id}/stamps").permitAll()
                                .requestMatchers("/members/{id}/follow", "/users/page", "/users/stamps", "/users/following", "/users/notifications",
                                        "/users/profile/about").hasRole(UserRoleEnum.USER.name())
                                // Error pages (404, 500...) must render for everyone, not redirect to the login page
                                .requestMatchers("/error").permitAll()
                                // Keeps the session and the forms' security code fresh while somebody writes a long text.
                                .requestMatchers(HttpMethod.GET, com.yourssincerelyjapan.web.SessionKeepAliveController.PATH).permitAll()
                                // Health check for Docker and the uptime monitor: only says UP or DOWN
                                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                                // Allow anyone to see the home page, the registration page and the login form
                                .requestMatchers("/", "/users/registration", "/users/login", "/users/login-error", "/users/account-verification").permitAll()
                                // Forgot password: asking for a link, and setting a new password with it
                                .requestMatchers("/users/password/forgot", "/users/password/reset").permitAll()
                                .requestMatchers("/japan/news", "/japan/history", "/japan/regions", "/japan/seasons",
                                        "/japan/manners", "/japan/phrases", "/japan/good-to-know").permitAll()
                                // Article and profile pictures shown on public pages
                                .requestMatchers(HttpMethod.GET, "/media/articles/{id}", "/media/articles/{id}/wide", "/media/articles/{id}/medium", "/media/articles/{id}/thumb",
                                        "/media/profiles/{id}", "/media/profiles/{id}/small").permitAll()
                                // Link preview tools may ask with HEAD first; answer them as GET would, not with the login page
                                .requestMatchers(HttpMethod.HEAD, "/media/articles/{id}", "/media/articles/{id}/wide", "/media/articles/{id}/medium", "/media/articles/{id}/thumb",
                                        "/media/profiles/{id}", "/media/profiles/{id}/small").permitAll()
                                .requestMatchers(HttpMethod.GET, "/search", "/places", "/places/{place}", "/tags", "/tags/{tag}").permitAll()
                                .requestMatchers("/categories/all", "/categories/{category}").permitAll()
                                .requestMatchers("/articles/single-article", "/articles/single-article/{id}").permitAll()
                                .requestMatchers("/articles/new").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers("/articles/single-article/comment/{articleID}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers("/articles/single-article/comment/reply/{id}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.GET, "/comments/{id}").permitAll()
                                .requestMatchers("/articles/single-article/comment/edit/{id}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers("/articles/single-article/comment/delete/{id}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.PATCH, "/articles/edit/{id}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.DELETE, "/articles/delete/{id}").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers("/users/profile").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.PATCH, "/users/profile/fullName").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.PATCH, "/users/profile/email").hasRole(UserRoleEnum.USER.name())
                                // The link in the confirmation email: the token is the proof, so any device may open it.
                                .requestMatchers("/users/profile/email/confirm").permitAll()
                                .requestMatchers(HttpMethod.DELETE, "/users/profile/deleteProfilePicture").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.PATCH, "/users/profile/profilePicture").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.PATCH, "/users/profile/password").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers("/users/articles").hasRole(UserRoleEnum.USER.name())
                                // A member's own lists: saved stories and "I want to go"
                                .requestMatchers("/users/saved", "/users/want-to-go", "/articles/single-article/{id}/saved",
                                        "/articles/single-article/{id}/want-to-go").hasRole(UserRoleEnum.USER.name())
                                // Your own data: download it, or delete the account
                                .requestMatchers(HttpMethod.GET, "/users/profile/export").hasRole(UserRoleEnum.USER.name())
                                .requestMatchers(HttpMethod.DELETE, "/users/profile/account").hasRole(UserRoleEnum.USER.name())
                                // Every admin page and action, for every HTTP method, requires the ADMIN role
                                .requestMatchers("/admin/**").hasRole(UserRoleEnum.ADMIN.name())
                                // all other requests are authenticated.
                                .anyRequest()
                                .authenticated()
                )
                // Not signed in: the sign-in page for real pages, "page not found" for addresses that don't exist.
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new NotFoundOrSignIn(pages, "/users/login")))
                .formLogin(
                        formLogin -> {
                            formLogin
                                    // redirect here when we access something which is not allowed.
                                    // also this is the page where we perform login.
                                    .loginPage("/users/login")
                                    // The names of the input fields in login.html
                                    .usernameParameter("email")
                                    .passwordParameter("password")
                                    .authenticationDetailsSource((HttpServletRequest request) -> new SignInDetails(request,
                                            knownBrowsers.find(request, request.getParameter("email")).orElse(null)))
                                    // To the page the sign-in link was on, or the home page
                                    .successHandler(new SignInSuccessHandler(userRepository, knownBrowsers))
                                    .failureForwardUrl("/users/login-error");
                        }
                )
                .logout(
                        logout -> {
                            logout
                                    // the URL where we should POST something in order to perform the logout
                                    .logoutUrl("/users/logout")
                                    // where to go when logged out?
                                    .logoutSuccessUrl("/")
                                    // invalidate the HTTP session
                                    .invalidateHttpSession(true)
                                    .deleteCookies("JSESSIONID");
                        }
                )
                // "Keep me signed in": a cookie plus a token in the database, renewed on every automatic sign-in
                // and forgotten on sign-out, on a password or email change, and when an admin edits the user.
                .rememberMe(rememberMe -> rememberMe
                        .key(rememberMeKey)
                        .rememberMeServices(keepSignedIn(rememberMeKey, userDetailsService, rememberMeTokens)))
                .build();

    }

    private static KeepSignedIn keepSignedIn(String key, UserDetailsService userDetailsService,
                                             PersistentTokenRepository tokens) {

        final KeepSignedIn keepSignedIn = new KeepSignedIn(key, userDetailsService, tokens, Clock.systemUTC());
        keepSignedIn.setParameter("remember-me");
        keepSignedIn.setCookieName("remember-me");
        keepSignedIn.setTokenValiditySeconds((int) Duration.ofDays(REMEMBER_ME_DAYS).toSeconds());
        return keepSignedIn;
    }

    @Bean
    public UserDetailsService userDetailsService(UserRepository userRepository) {
        // This service translates the application users and roles
        // to representation which spring security understands.
        return new AppUserDetailsService(userRepository);
    }

    /**
     * Checks the password before refusing an account that isn't confirmed or is blocked (Spring's default does that
     * first), so nobody can find out which addresses have such accounts by trying them.
     */
    @Bean
    public DaoAuthenticationProvider authenticationProvider(UserDetailsService userDetailsService,
                                                            PasswordEncoder passwordEncoder) {

        final DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setPreAuthenticationChecks(user -> { });
        provider.setPostAuthenticationChecks(user -> {
            if (!user.isEnabled()) {
                throw new DisabledException("The email address is not confirmed");
            }
            if (!user.isAccountNonLocked()) {
                throw new LockedException("The member is blocked");
            }
        });
        return provider;
    }

    /** Announces sign-ins, so the limits can take back one with the right password. */
    @Bean
    public AuthenticationEventPublisher authenticationEventPublisher(ApplicationEventPublisher publisher) {

        return new DefaultAuthenticationEventPublisher(publisher);
    }

    @Bean
    public SessionRegistry sessionRegistry() {

        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {

        return new HttpSessionEventPublisher();
    }

    @Bean
    public PasswordEncoder createPasswordEncoder() {

        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }
}
