package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.PasswordResetStatus;
import com.yourssincerelyjapan.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** "Forgot password": ask for a link by email, then choose a new password with it. */
@Controller
@RequestMapping("/users/password")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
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
                                       @RequestParam(value = "confirmPassword", required = false) String confirmPassword) {

        final PasswordResetStatus status = this.passwordResetService.resetPassword(token, password, confirmPassword);

        switch (status) {
            case RESET -> modelAndView.setViewName("redirect:/users/login?passwordReset=true");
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
