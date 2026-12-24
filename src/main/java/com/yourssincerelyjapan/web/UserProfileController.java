package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.config.ReCaptchaConfig;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.security.KnownBrowsers;
import com.yourssincerelyjapan.utils.SecurityUtils;
import org.springframework.http.MediaType;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.model.dto.UserDTO;
import com.yourssincerelyjapan.model.enums.EmailChangeStatus;
import com.yourssincerelyjapan.model.enums.PasswordChangeStatus;
import com.yourssincerelyjapan.service.EmailChangeService;
import com.yourssincerelyjapan.service.PasswordChangeService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import com.yourssincerelyjapan.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/users")
public class UserProfileController {

    private final UserService userService;
    private final EmailChangeService emailChangeService;
    private final PasswordChangeService passwordChangeService;
    private final AttemptLimits attemptLimits;
    private final KnownBrowsers knownBrowsers;
    private final ReCaptchaService reCaptchaService;
    private final ReCaptchaConfig reCaptchaConfig;

    public UserProfileController(UserService userService, EmailChangeService emailChangeService,
                                 PasswordChangeService passwordChangeService, AttemptLimits attemptLimits,
                                 KnownBrowsers knownBrowsers, ReCaptchaService reCaptchaService,
                                 ReCaptchaConfig reCaptchaConfig) {

        this.userService = userService;
        this.emailChangeService = emailChangeService;
        this.passwordChangeService = passwordChangeService;
        this.attemptLimits = attemptLimits;
        this.knownBrowsers = knownBrowsers;
        this.reCaptchaService = reCaptchaService;
        this.reCaptchaConfig = reCaptchaConfig;
    }

    @GetMapping("/profile")
    public ModelAndView getUserProfile(ModelAndView modelAndView,
                                       @AuthenticationPrincipal UserDetails principal,
                                       @SessionAttribute(name = "badNameData", required = false) boolean badNameData,
                                       @SessionAttribute(name = "badProfilePictureData", required = false) boolean badProfilePictureData,
                                       @SessionAttribute(name = "badProfilePictureDelete", required = false) boolean badProfilePictureDelete,
                                       HttpSession session) {

        if (badNameData) {
            modelAndView.addObject("badNameData", true);
            session.removeAttribute("badNameData");
        }

        if (badProfilePictureData) {
            modelAndView.addObject("badProfilePictureData", true);
            session.removeAttribute("badProfilePictureData");
        }

        if (badProfilePictureDelete) {
            modelAndView.addObject("badProfilePictureDelete", true);
            session.removeAttribute("badProfilePictureDelete");
        }

        final UserDTO userDTO = this.userService.getUserDtoByEmail(principal);

        modelAndView.addObject("userDTO", userDTO);
        modelAndView.addObject("reCaptchaSiteKey", this.reCaptchaConfig.getSiteKey());

        modelAndView.setViewName("user-profile");

        return modelAndView;
    }

    @PatchMapping("/profile/fullName")
    public ModelAndView updateFullName(ModelAndView modelAndView,
                                       @AuthenticationPrincipal UserDetails principal,
                                       @RequestParam("fullName") String fullName,
                                       HttpSession session) {

        final boolean isNameUpdated = this.userService.updateFullName(principal, fullName);

        if (isNameUpdated) {

            modelAndView.setViewName("redirect:/users/profile");

        } else {

            session.setAttribute("badNameData", true);
            modelAndView.setViewName("redirect:/users/profile");

        }

        return modelAndView;
    }

    /**
     * Step 1 of an email change: checks the password and sends a confirmation link to the new address.
     * The email itself changes only in {@link #confirmEmailChange}.
     */
    @PatchMapping("/profile/email")
    public ModelAndView updateEmail(ModelAndView modelAndView,
                                    @AuthenticationPrincipal UserDetails principal,
                                    @RequestParam("email") String email,
                                    @RequestParam(name = "currentPassword", required = false) String currentPassword,
                                    @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                                    RedirectAttributes redirectAttributes) {

        final EmailChangeStatus status =
                this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.EMAIL_CHANGE_ACTION)
                        ? this.emailChangeService.requestChange(principal, email, currentPassword)
                        : EmailChangeStatus.NOT_CHECKED;

        redirectAttributes.addFlashAttribute("emailChangeStatus", status.name());
        modelAndView.setViewName("redirect:/users/profile");

        return modelAndView;
    }

    /**
     * Step 2: the link from the email. Works without being signed in, so it can be opened on any device.
     * It only shows a button: programs that check emails open the links in them too.
     */
    @GetMapping("/profile/email/confirm")
    public ModelAndView askToConfirmEmailChange(@RequestParam(name = "token", required = false) String token) {

        return this.emailChangeService.isLinkValid(token)
                ? new ModelAndView("confirm-email", "token", token).addObject("change", true)
                : new ModelAndView("redirect:/users/login?emailChange=link_invalid");
    }

    /** Step 3: the button. Every session of the account ends, because they are tied to the old address. */
    @PostMapping("/profile/email/confirm")
    public ModelAndView confirmEmailChange(ModelAndView modelAndView,
                                           @RequestParam(name = "token", required = false) String token,
                                           HttpServletRequest request) throws ServletException {

        final EmailChangeStatus status = this.emailChangeService.confirmChange(token);

        if (status == EmailChangeStatus.CONFIRMED) {
            request.logout();
        }

        modelAndView.setViewName("redirect:/users/login?emailChange=" + status.name().toLowerCase());

        return modelAndView;
    }

    @PatchMapping(value = "/profile/profilePicture", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ModelAndView updateProfilePicture(ModelAndView modelAndView,
                                             @AuthenticationPrincipal UserDetails principal,
                                             @RequestParam("profilePicture") MultipartFile profilePicture,
                                             HttpSession session,
                                             RedirectAttributes redirectAttributes) {

        // Each new picture is work for the server and room on its disk.
        if (profilePicture != null && !profilePicture.isEmpty() && !SecurityUtils.isAdmin(principal)
                && !this.attemptLimits.tryPhotoChange(principal.getUsername())) {
            redirectAttributes.addFlashAttribute("profilePictureProblem",
                    "You have changed pictures many times today, so this one was not saved. Please try again tomorrow.");
            modelAndView.setViewName("redirect:/users/profile");
            return modelAndView;
        }

        final boolean isProfilePictureUpdated;
        try {
            isProfilePictureUpdated = this.userService.updateProfilePicture(principal, profilePicture);
        } catch (UnreadablePictureException e) {
            redirectAttributes.addFlashAttribute("profilePictureProblem", e.getMessage());
            modelAndView.setViewName("redirect:/users/profile");
            return modelAndView;
        }

        if (isProfilePictureUpdated) {

            modelAndView.setViewName("redirect:/users/profile");

        } else {

            session.setAttribute("badProfilePictureData", true);
            modelAndView.setViewName("redirect:/users/profile");

        }

        return modelAndView;
    }

    @PatchMapping("/profile/password")
    public ModelAndView updatePassword(ModelAndView modelAndView,
                                       @AuthenticationPrincipal UserDetails principal,
                                       @RequestParam(name = "currentPassword", required = false) String currentPassword,
                                       @RequestParam("password") String password,
                                       @RequestParam(name = "confirmPassword", required = false) String confirmPassword,
                                       @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                                       HttpSession session,
                                       HttpServletRequest request,
                                       HttpServletResponse response,
                                       RedirectAttributes redirectAttributes) {

        final PasswordChangeStatus status =
                this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.PASSWORD_CHANGE_ACTION)
                        ? this.passwordChangeService.changePassword(principal, currentPassword, password,
                                confirmPassword, session.getId())
                        : PasswordChangeStatus.NOT_CHECKED;

        if (status == PasswordChangeStatus.CHANGED) {
            // The new password ended every known browser. This one is the owner's: it keeps its own tries.
            this.knownBrowsers.remember(this.userService.getUserDtoByEmail(principal).getId(), request, response);
        }

        redirectAttributes.addFlashAttribute("passwordChangeStatus", status.name());
        modelAndView.setViewName("redirect:/users/profile");

        return modelAndView;
    }

    @DeleteMapping("/profile/deleteProfilePicture")
    public ModelAndView deleteProfilePicture(ModelAndView modelAndView,
                                             @AuthenticationPrincipal UserDetails principal,
                                             HttpSession session) {

        boolean isProfilePictureDeleted = this.userService.deleteProfilePicture(principal);

        if (isProfilePictureDeleted) {

            modelAndView.setViewName("redirect:/users/profile");

        } else {

            session.setAttribute("badProfilePictureDelete", true);
            modelAndView.setViewName("redirect:/users/profile");

        }

        return modelAndView;
    }
}
