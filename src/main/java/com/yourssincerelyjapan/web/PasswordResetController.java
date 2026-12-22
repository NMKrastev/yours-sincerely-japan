package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.model.enums.PasswordResetStatus;
import com.yourssincerelyjapan.service.PasswordResetService;
import com.yourssincerelyjapan.security.KnownBrowsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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
    private final ReCaptchaService reCaptchaService;
    private final ReCaptchaConfig reCaptchaConfig;

    public PasswordResetController(PasswordResetService passwordResetService, KnownBrowsers knownBrowsers,
                                   ReCaptchaService reCaptchaService, ReCaptchaConfig reCaptchaConfig) {
        this.passwordResetService = passwordResetService;
        this.knownBrowsers = knownBrowsers;
        this.reCaptchaService = reCaptchaService;
        this.reCaptchaConfig = reCaptchaConfig;
    }

    @ModelAttribute("reCaptchaSiteKey")
    public String reCaptchaSiteKey() {
        return this.reCaptchaConfig.getSiteKey();
    }

    @GetMapping("/forgot")
    public ModelAndView forgotPassword(ModelAndView modelAndView) {

        modelAndView.setViewName("forgot-password");
        return modelAndView;
    }

    @PostMapping("/forgot")
    public ModelAndView requestLink(ModelAndView modelAndView,
                                    @RequestParam(value = "email", required = false) String email,
                                    @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                                    HttpServletRequest request) {

        // The form again, with the address still in it. The same for every address, so nobody learns who has an account.
        if (!this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.FORGOT_PASSWORD_ACTION)) {
            modelAndView.addObject("notChecked", true);
            modelAndView.addObject("typedEmail", FormText.cut(email, 255));
            modelAndView.setViewName("forgot-password");
            return modelAndView;
        }

        final boolean accepted = this.passwordResetService.requestReset(email, request.getRemoteAddr());

        modelAndView.setViewName(accepted ? "redirect:/users/password/forgot?sent=true"
                : "redirect:/users/password/forgot?tooMany=true");
        return modelAndView;
    }

    @GetMapping("/reset")
    public ModelAndView resetPassword(ModelAndView modelAndView,
                                      @RequestParam(value = "token", required = false) String token) {

        // The page was loaded again: its address no longer has the link's secret (hideLinkSecret.js). The link may be fine.
        if (token == null || token.isBlank()) {
            modelAndView.setViewName("redirect:/users/password/forgot?openAgain=true");
            return modelAndView;
        }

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
                                       @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                                       HttpServletRequest request, HttpServletResponse response) {

        final Optional<Long> member = this.passwordResetService.memberOf(token);

        // Said at once, before they type the password again for nothing.
        if (member.isEmpty()) {
            modelAndView.setViewName("redirect:/users/password/forgot?linkInvalid=true");
            return modelAndView;
        }

        final PasswordResetStatus status =
                this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.PASSWORD_RESET_ACTION)
                        ? this.passwordResetService.resetPassword(token, password, confirmPassword)
                        : PasswordResetStatus.NOT_CHECKED;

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
