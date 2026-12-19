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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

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
                                         RedirectAttributes redirectAttributes,
                                         HttpServletRequest request,
                                         @RequestParam("g-recaptcha-response") String reCaptchaResponse) throws UnsupportedEncodingException {

        boolean isBot = !this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.REGISTER_ACTION);

        if (isBot) {

            modelAndView.setViewName("redirect:/");

            return modelAndView;
        }

        if (bindingResult.hasErrors()) {

            return backToForm(userRegistrationDTO, bindingResult, redirectAttributes);
        }

        if (!this.attemptLimits.trySignUp(request.getRemoteAddr())) {

            redirectAttributes.addFlashAttribute("tooMany", true);

            return backToForm(userRegistrationDTO, bindingResult, redirectAttributes);
        }

        boolean isUserRegistered;

        try {

            isUserRegistered = this.userService.registerUser(userRegistrationDTO);

        } catch (UnreadablePictureException e) {

            redirectAttributes.addFlashAttribute("pictureProblem", e.getMessage());

            return backToForm(userRegistrationDTO, bindingResult, redirectAttributes);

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

    /** The form again, with what they wrote still in it. */
    private static ModelAndView backToForm(UserRegistrationDTO userRegistrationDTO, BindingResult bindingResult,
                                           RedirectAttributes redirectAttributes) {

        redirectAttributes.addFlashAttribute("userRegistrationDTO", userRegistrationDTO);

        redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.userRegistrationDTO", bindingResult);

        return new ModelAndView("redirect:/users/registration");
    }

    @GetMapping("/account-verification")
    public ModelAndView confirmRegistration(ModelAndView modelAndView,
                                            @RequestParam("token") String token) {

        boolean isVerificationSuccess = this.confirmationService.accountVerification(token);

        if (!isVerificationSuccess) {

            modelAndView.setViewName("redirect:/users/login?isInvalidToken=true");

            return modelAndView;
        }

        modelAndView.setViewName("redirect:/users/login");

        return modelAndView;

    }
}
