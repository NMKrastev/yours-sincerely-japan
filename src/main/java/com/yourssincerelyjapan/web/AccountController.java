package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.AccountDeletionStatus;
import com.yourssincerelyjapan.service.AccountDeletionService;
import com.yourssincerelyjapan.service.AccountExportService;
import com.yourssincerelyjapan.service.ReCaptchaService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.LocalDate;

/** Your own data from My profile: download it, or delete the account. */
@Controller
@RequestMapping("/users/profile")
public class AccountController {

    private final AccountDeletionService accountDeletionService;
    private final AccountExportService accountExportService;
    private final ReCaptchaService reCaptchaService;

    public AccountController(AccountDeletionService accountDeletionService, AccountExportService accountExportService,
                             ReCaptchaService reCaptchaService) {
        this.accountDeletionService = accountDeletionService;
        this.accountExportService = accountExportService;
        this.reCaptchaService = reCaptchaService;
    }

    @GetMapping("/export")
    public void export(@AuthenticationPrincipal UserDetails principal, HttpServletResponse response) throws IOException {

        final AccountExportService.Export export = this.accountExportService.export(principal);
        final String fileName = "yours-sincerely-japan-my-data-" + LocalDate.now() + ".zip";

        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        // Sent while it's made: with many photos it would not fit in the memory.
        this.accountExportService.writeZip(export, response.getOutputStream());
    }

    @DeleteMapping("/account")
    public ModelAndView deleteAccount(ModelAndView modelAndView,
                                      @AuthenticationPrincipal UserDetails principal,
                                      @RequestParam(name = "currentPassword", required = false) String currentPassword,
                                      @RequestParam(name = "confirmDeletion", required = false) boolean confirmDeletion,
                                      @RequestParam(value = "g-recaptcha-response", defaultValue = "") String reCaptchaResponse,
                                      HttpServletRequest request,
                                      RedirectAttributes redirectAttributes) throws ServletException {

        final AccountDeletionStatus status =
                this.reCaptchaService.isHuman(reCaptchaResponse, ReCaptchaService.ACCOUNT_DELETION_ACTION)
                        ? this.accountDeletionService.deleteOwnAccount(principal, currentPassword, confirmDeletion)
                        : AccountDeletionStatus.NOT_CHECKED;

        if (status == AccountDeletionStatus.DELETED) {
            request.logout();
            modelAndView.setViewName("redirect:/?accountDeleted=true");
            return modelAndView;
        }

        redirectAttributes.addFlashAttribute("accountDeletionStatus", status.name());
        modelAndView.setViewName("redirect:/users/profile");
        return modelAndView;
    }
}
