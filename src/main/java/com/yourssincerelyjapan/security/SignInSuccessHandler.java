package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

import java.io.IOException;

/** After a sign-in with the password: remembers the browser (see {@link KnownBrowsers}) and opens the home page. */
public class SignInSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final KnownBrowsers knownBrowsers;

    public SignInSuccessHandler(UserRepository userRepository, KnownBrowsers knownBrowsers) {
        this.userRepository = userRepository;
        this.knownBrowsers = knownBrowsers;
        this.setDefaultTargetUrl("/");
        this.setAlwaysUseDefaultTargetUrl(true);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {

        this.userRepository.findByEmailIgnoreCase(authentication.getName()).map(User::getId)
                .ifPresent(id -> this.knownBrowsers.remember(id, request, response));

        super.onAuthenticationSuccess(request, response, authentication);
    }
}
