package com.yourssincerelyjapan.web;

import jakarta.servlet.http.HttpServletRequest;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.model.dto.UserRegistrationDTO;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.UserAccountConfirmationService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import java.io.UnsupportedEncodingException;

@Controller
@RequestMapping("/users")
public class UserRegistrationController {

    private final UserService userService;
    private final UserAccountConfirmationService confirmationService;
    private final ReCaptchaService reCaptchaService;
    private final ReCaptchaConfig reCaptchaConfig;
    private final AttemptLimits attemptLimits;

    public UserRegistrationController(UserService userService, UserAccountConfirmationService confirmationService,
                                      ReCaptchaService reCaptchaService, ReCaptchaConfig reCaptchaConfig,
                                      AttemptLimits attemptLimits) {

        this.userService = userService;
        this.confirmationService = confirmationService;
        this.reCaptchaService = reCaptchaService;
        this.reCaptchaConfig = reCaptchaConfig;
        this.attemptLimits = attemptLimits;
    }

    // Thymeleaf no longer lets templates call Spring beans in attributes, so the page gets the key from the model.
    @ModelAttribute("reCaptchaSiteKey")
    public String reCaptchaSiteKey() {

        return this.reCaptchaConfig.getSiteKey();
    }

    @ModelAttribute("userRegistrationDTO")
    public void initUserRegistrationDTO(Model model) {

        model.addAttribute("userRegistrationDTO", new UserRegistrationDTO());
    }

    @GetMapping("/registration")
    public ModelAndView userRegistration(ModelAndView modelAndView) {

        modelAndView.setViewName("registration");

        return modelAndView;
    }

    @PostMapping("/registration")
    public ModelAndView userRegistration(ModelAndView modelAndView,
                                         @Valid UserRegistrationDTO userRegistrationDTO,
                                         BindingResult bindingResult,
                                         HttpServletRequest request,
                                         @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse) throws UnsupportedEncodingException {

        final boolean isHuman =
                this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.REGISTER_ACTION);

        if (!isHuman) {

            modelAndView.addObject("notChecked", true);

            return backToForm(modelAndView);
        }

        if (bindingResult.hasErrors()) {

            return backToForm(modelAndView);
        }

        if (!this.attemptLimits.trySignUp(request.getRemoteAddr())) {

            modelAndView.addObject("tooMany", true);

            return backToForm(modelAndView);
        }

        boolean isUserRegistered;

        try {

            isUserRegistered = this.userService.registerUser(userRegistrationDTO);

        } catch (UnreadablePictureException e) {

            modelAndView.addObject("pictureProblem", e.getMessage());

            return backToForm(modelAndView);

        } catch (DataIntegrityViolationException e) {

            // The form was sent twice at the same moment, and the other one made the account.
            if (this.userService.findUserByEmail(userRegistrationDTO.getEmail()).isEmpty()) {
                throw e;
            }
            isUserRegistered = true;
        }

        if (isUserRegistered) {

            modelAndView.setViewName("redirect:/users/login?isRegistered=true");

        } else {

            modelAndView.setViewName("redirect:/users/registration");

        }

        return modelAndView;
    }

    /**
     * The form again, with what they wrote still in it. Shown at once, without a redirect: for that their words would
     * have to wait in the server's memory, where many long ones from a stranger could fill it.
     */
    private static ModelAndView backToForm(ModelAndView modelAndView) {

        modelAndView.setViewName("registration");

        return modelAndView;
    }

    /** The link from the email only shows a button: programs that check emails open the links in them too. */
    @GetMapping("/account-verification")
    public ModelAndView askToConfirm(@RequestParam("token") String token) {

        return this.confirmationService.isLinkValid(token)
                ? new ModelAndView("confirm-email", "token", token)
                : new ModelAndView("redirect:/users/login?isInvalidToken=true");
    }

    @PostMapping("/account-verification")
    public ModelAndView confirmRegistration(ModelAndView modelAndView,
                                            @RequestParam("token") String token) {

        boolean isVerificationSuccess = this.confirmationService.accountVerification(token);

        if (!isVerificationSuccess) {

            modelAndView.setViewName("redirect:/users/login?isInvalidToken=true");

            return modelAndView;
        }

        modelAndView.setViewName("redirect:/users/login?emailConfirmed=true");

        return modelAndView;

    }
}
