package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.model.dto.ContactDTO;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.EmailService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class ContactController {

    private final EmailService emailService;
    private final AttemptLimits attemptLimits;
    private final ReCaptchaService reCaptchaService;
    private final ReCaptchaConfig reCaptchaConfig;

    public ContactController(EmailService emailService, AttemptLimits attemptLimits,
                             ReCaptchaService reCaptchaService, ReCaptchaConfig reCaptchaConfig) {
        this.emailService = emailService;
        this.attemptLimits = attemptLimits;
        this.reCaptchaService = reCaptchaService;
        this.reCaptchaConfig = reCaptchaConfig;
    }

    @ModelAttribute("reCaptchaSiteKey")
    public String reCaptchaSiteKey() {
        return this.reCaptchaConfig.getSiteKey();
    }

    @ModelAttribute("contactDTO")
    public void initContactDtoModel(Model model) {
        model.addAttribute("contactDTO", new ContactDTO());
    }

    @GetMapping("/contacts")
    public ModelAndView getContactForm(ModelAndView modelAndView,
                                       @SessionAttribute(value = "fullName", required = false) String fullName,
                                       HttpSession session) {

        if (fullName != null) {
            modelAndView.addObject("fullName", fullName);
            session.removeAttribute("fullName");
        }

        modelAndView.setViewName("contacts");

        return modelAndView;
    }

    @PostMapping("/contacts")
    public ModelAndView createNewContactMessage(ModelAndView modelAndView,
                                                @Valid ContactDTO contactDTO,
                                                BindingResult bindingResult,
                                                HttpServletRequest request,
                                                HttpSession session,
                                                @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse) {

        // The form again, with what they wrote still in it. Shown at once, without a redirect: for that the text would
        // have to wait in the server's memory, where many long ones from a stranger could fill it.
        if (bindingResult.hasErrors()) {

            modelAndView.setViewName("contacts");

            return modelAndView;
        }

        // Adverts sent by programs would go out through the site's email service, which then takes the site for a
        // spammer. Checked before the limit, so they don't use up the day's messages. No answer at all means the
        // browser didn't load Google's script, so there is nothing to ask Google.
        if (reCaptchaResponse.isBlank()
                || !this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.CONTACT_ACTION)) {

            modelAndView.addObject("notChecked", true);
            modelAndView.setViewName("contacts");

            return modelAndView;
        }

        // The form again, with what they wrote still in it.
        if (!this.attemptLimits.tryContact(request.getRemoteAddr())) {
            modelAndView.addObject("tooMany", true);
            modelAndView.setStatus(HttpStatus.TOO_MANY_REQUESTS);
            modelAndView.setViewName("contacts");
            return modelAndView;
        }

        this.emailService.sendSimpleEmail(contactDTO);

        modelAndView.setViewName("redirect:/contacts?emailSent=true");

        session.setAttribute("fullName", contactDTO.getFullName());

        return modelAndView;
    }
}
