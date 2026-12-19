package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.PasswordResetStatus;
import com.yourssincerelyjapan.service.PasswordResetService;
import com.yourssincerelyjapan.security.KnownBrowsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import java.util.Optional;

/** "Forgot password": ask for a link by email, then choose a new password with it. */
@Controller
@RequestMapping("/users/password")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final KnownBrowsers knownBrowsers;

    public PasswordResetController(PasswordResetService passwordResetService, KnownBrowsers knownBrowsers) {
        this.passwordResetService = passwordResetService;
        this.knownBrowsers = knownBrowsers;
    }

    @GetMapping("/forgot")
    public ModelAndView forgotPassword(ModelAndView modelAndView) {

        modelAndView.setViewName("forgot-password");
        return modelAndView;
    }

    @PostMapping("/forgot")
    public ModelAndView requestLink(ModelAndView modelAndView,
                                    @RequestParam(value = "email", required = false) String email,
                                    HttpServletRequest request) {

        final boolean accepted = this.passwordResetService.requestReset(email, request.getRemoteAddr());

        modelAndView.setViewName(accepted ? "redirect:/users/password/forgot?sent=true"
                : "redirect:/users/password/forgot?tooMany=true");
        return modelAndView;
    }

    @GetMapping("/reset")
    public ModelAndView resetPassword(ModelAndView modelAndView,
                                      @RequestParam(value = "token", required = false) String token) {

        if (!this.passwordResetService.isLinkValid(token)) {
            modelAndView.setViewName("redirect:/users/password/forgot?linkInvalid=true");
            return modelAndView;
        }

        modelAndView.addObject("token", token);
        modelAndView.setViewName("reset-password");
        return modelAndView;
    }

    @PostMapping("/reset")
    public ModelAndView setNewPassword(ModelAndView modelAndView,
                                       @RequestParam(value = "token", required = false) String token,
                                       @RequestParam(value = "password", required = false) String password,
                                       @RequestParam(value = "confirmPassword", required = false) String confirmPassword,
                                       HttpServletRequest request, HttpServletResponse response) {

        final Optional<Long> member = this.passwordResetService.memberOf(token);
        final PasswordResetStatus status = this.passwordResetService.resetPassword(token, password, confirmPassword);

        switch (status) {
            case RESET -> {
                // They opened the link from their inbox, so this browser is theirs: it can sign in with the new password
                // even while somebody else's wrong ones block the email.
                member.ifPresent(id -> this.knownBrowsers.remember(id, request, response));
                modelAndView.setViewName("redirect:/users/login?passwordReset=true");
            }
            case LINK_INVALID -> modelAndView.setViewName("redirect:/users/password/forgot?linkInvalid=true");
            default -> {
                modelAndView.addObject("token", token);
                modelAndView.addObject("resetStatus", status.name());
                modelAndView.setViewName("reset-password");
            }
        }
        return modelAndView;
    }
}
