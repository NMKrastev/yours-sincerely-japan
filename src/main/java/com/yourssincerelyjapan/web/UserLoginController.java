package com.yourssincerelyjapan.web;

import org.springframework.security.web.WebAttributes;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.LockedException;
import com.yourssincerelyjapan.security.SignInLimitFilter;
import com.yourssincerelyjapan.security.SignInReturn;
import com.yourssincerelyjapan.utils.FormText;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/users")
public class UserLoginController {

    @GetMapping("/login")
    public ModelAndView userLogin(ModelAndView modelAndView,
                                  @RequestParam(value = SignInReturn.PARAMETER, required = false) String from) {

        SignInReturn.page(from).ifPresent(page -> modelAndView.addObject("returnTo", page));
        modelAndView.setViewName("login");

        return modelAndView;
    }

    @PostMapping("/login-error")
    public ModelAndView onLoginFailure(ModelAndView modelAndView, @ModelAttribute("email") String email,
                                       @RequestAttribute(value = SignInLimitFilter.TOO_MANY_ATTEMPTS, required = false)
                                       Boolean tooManyAttempts,
                                       @RequestAttribute(value = WebAttributes.AUTHENTICATION_EXCEPTION, required = false)
                                       AuthenticationException reason,
                                       @RequestParam(value = SignInReturn.PARAMETER, required = false) String from) {

        SignInReturn.page(from).ifPresent(page -> modelAndView.addObject("returnTo", page));
        modelAndView.addObject("email", FormText.cut(email, 255));

        if (Boolean.TRUE.equals(tooManyAttempts)) {
            modelAndView.addObject("tooManyAttempts", true);
        } else if (reason instanceof LockedException) {
            modelAndView.addObject("blocked", true);
        } else {
            // An unconfirmed account gets the same answer as a wrong password. Otherwise somebody could sign up with
            // another person's address, sign in with the password they chose, and see whether it already had an account.
            modelAndView.addObject("badCredentials", true);
        }

        modelAndView.setViewName("login");

        return modelAndView;
    }
}
